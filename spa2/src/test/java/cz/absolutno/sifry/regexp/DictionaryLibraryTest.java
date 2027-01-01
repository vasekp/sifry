package cz.absolutno.sifry.regexp;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** The whole life of a download against a tiny local HTTP server (the real network is never touched). */
public class DictionaryLibraryTest {

    /** What the test server does with one request. */
    private interface Handler {
        void handle(OutputStream out) throws IOException;
    }

    /** Just enough HTTP/1.1 for the tests: reads the request head, lets a handler answer, closes the connection. */
    private static final class TestServer implements Closeable {
        private final ServerSocket socket;
        private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
            Thread thread = new Thread(r, "test-server");
            thread.setDaemon(true);
            return thread;
        });
        volatile Handler handler;
        final AtomicInteger requests = new AtomicInteger();
        volatile String acceptEncoding;

        TestServer(Handler handler) throws IOException {
            this.handler = handler;
            socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
            Thread acceptor = new Thread(() -> {
                try {
                    while (true) {
                        final Socket client = socket.accept();
                        pool.execute(() -> serve(client));
                    }
                } catch (IOException ignored) {
                    // closed
                }
            }, "test-server-accept");
            acceptor.setDaemon(true);
            acceptor.start();
        }

        int port() {
            return socket.getLocalPort();
        }

        private void serve(Socket client) {
            try (Socket c = client) {
                InputStream in = c.getInputStream();
                ByteArrayOutputStream head = new ByteArrayOutputStream();
                int last4 = 0;
                int b;
                while ((b = in.read()) >= 0 && head.size() < 16_384) {
                    head.write(b);
                    last4 = (last4 << 8) | b;
                    if (last4 == 0x0D0A0D0A)
                        break;
                }
                for (String line : head.toString("ISO-8859-1").split("\r\n"))
                    if (line.toLowerCase(Locale.ROOT).startsWith("accept-encoding:"))
                        acceptEncoding = line.substring(line.indexOf(':') + 1).trim();
                requests.incrementAndGet();
                OutputStream out = c.getOutputStream();
                handler.handle(out);
                out.flush();
            } catch (IOException ignored) {
                // the client has gone
            }
        }

        @Override
        public void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
                // nothing to do
            }
            pool.shutdownNow();
        }
    }

    private static void head(OutputStream out, int status, long length) throws IOException {
        out.write(("HTTP/1.1 " + status + " X\r\nContent-Type: application/octet-stream\r\nContent-Length: " + length
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    }

    private static Handler ok(final byte[] body) {
        return out -> {
            head(out, 200, body.length);
            out.write(body);
        };
    }

    private static Handler status(final int code) {
        return out -> {
            byte[] page = "<html>error</html>".getBytes(StandardCharsets.US_ASCII);
            head(out, code, page.length);
            out.write(page);
        };
    }

    /** Runs what the background threads post, on the test thread (the "main thread" of the library). */
    private static final class Pump implements Executor {
        final LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();

        @Override
        public void execute(Runnable command) {
            queue.add(command);
        }

        boolean runUntil(BooleanSupplier condition, long timeoutMillis) throws InterruptedException {
            long end = System.nanoTime() + timeoutMillis * 1_000_000L;
            while (!condition.getAsBoolean()) {
                long left = (end - System.nanoTime()) / 1_000_000L;
                if (left <= 0)
                    return false;
                Runnable task = queue.poll(Math.min(left, 20), TimeUnit.MILLISECONDS);
                if (task != null)
                    task.run();
            }
            return true;
        }

        void drain() {
            Runnable task;
            while ((task = queue.poll()) != null)
                task.run();
        }
    }

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private TestServer server;
    private ExecutorService background;
    private Pump pump;
    private File folder;
    private DictionaryStore store;
    private DictionaryLibrary library;
    private DownloadableDictionary dictionary;
    private byte[] payload;
    private final List<DictionaryLibrary.State> seen = new CopyOnWriteArrayList<>();

    @Before
    public void setUp() throws Exception {
        payload = new byte[600_000];
        for (int i = 0; i < payload.length; i++)
            payload[i] = (byte) (i * 7 + i / 13);
        dictionary = new DownloadableDictionary("test.canon", "https://example.org/test.canon.gz", payload.length,
                DictionaryStoreTest.sha256Hex(payload));
        server = new TestServer(ok(payload));
        background = Executors.newSingleThreadExecutor();
        pump = new Pump();
        folder = new File(temp.getRoot(), "dictionaries");
        store = new DictionaryStore(folder);
        library = newLibrary();
    }

    @After
    public void tearDown() {
        server.close();
        background.shutdownNow();
    }

    private DictionaryLibrary newLibrary() {
        DictionaryLibrary l = new DictionaryLibrary(store, Collections.singletonList(dictionary), pump, background,
                d -> new URL("http://127.0.0.1:" + server.port() + "/test.canon.gz"));
        l.addListener((d, state) -> seen.add(state));
        return l;
    }

    private boolean await(DictionaryLibrary.Kind kind) throws InterruptedException {
        return pump.runUntil(() -> library.state(dictionary).kind == kind, 15_000);
    }

    private Set<String> filesInFolder() {
        String[] names = folder.list();
        return names == null ? new HashSet<String>() : new HashSet<>(Arrays.asList(names));
    }

    // Tests

    @Test
    public void downloadInstallsTheDictionary() throws Exception {
        assertEquals(DictionaryLibrary.Kind.NOT_INSTALLED, library.state(dictionary).kind);
        assertNull(library.installedFile(dictionary));
        assertEquals(dictionary, library.pendingDownload("test.canon"));
        assertNull("only known dictionaries are downloaded", library.pendingDownload("en.canon"));

        library.start(dictionary);
        DictionaryLibrary.State first = library.state(dictionary);
        assertEquals(DictionaryLibrary.Kind.DOWNLOADING, first.kind);
        assertEquals(0, first.received);
        assertEquals(payload.length, first.expected);

        assertTrue(await(DictionaryLibrary.Kind.INSTALLED));
        File installed = library.installedFile(dictionary);
        assertNotNull(installed);
        assertArrayEquals(payload, Files.readAllBytes(installed.toPath()));
        assertEquals(1, server.requests.get());
        assertEquals("the file is a gzip already: no transfer compression", "identity", server.acceptEncoding);
        assertEquals(Collections.singleton(dictionary.fileName()), filesInFolder());
        assertNull("an installed dictionary is not pending", library.pendingDownload("test.canon"));

        // the states went from downloading through verifying to installed
        List<DictionaryLibrary.Kind> kinds = new ArrayList<>();
        for (DictionaryLibrary.State s : seen)
            if (kinds.isEmpty() || kinds.get(kinds.size() - 1) != s.kind)
                kinds.add(s.kind);
        assertEquals(Arrays.asList(DictionaryLibrary.Kind.DOWNLOADING, DictionaryLibrary.Kind.VERIFYING,
                DictionaryLibrary.Kind.INSTALLED), kinds);
    }

    @Test
    public void progressGrowsUpToTheSizeOfTheFile() throws Exception {
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.INSTALLED));
        long last = -1;
        for (DictionaryLibrary.State s : seen) {
            if (s.kind != DictionaryLibrary.Kind.DOWNLOADING)
                continue;
            assertTrue("progress never goes back", s.received >= last);
            assertTrue(s.received <= s.expected);
            assertEquals(payload.length, s.expected);
            last = s.received;
        }
    }

    @Test
    public void httpErrorFailsAndInstallsNothing() throws Exception {
        server.handler = status(404);
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.FAILED));
        assertEquals(DictionaryFailure.http(404), library.state(dictionary).failure);
        assertNull(library.installedFile(dictionary));
        assertTrue("the text of the error page is not kept as a file", filesInFolder().isEmpty());
    }

    @Test
    public void damagedFileIsRejected() throws Exception {
        byte[] damaged = payload.clone();
        damaged[1000] ^= 0x55;
        server.handler = ok(damaged);
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.FAILED));
        assertEquals(DictionaryFailure.corrupted(), library.state(dictionary).failure);
        assertNull(library.installedFile(dictionary));
        assertTrue(filesInFolder().isEmpty());
    }

    @Test
    public void truncatedAnswerMeansTheConnectionWasLost() throws Exception {
        server.handler = out -> { // promises the whole file, sends a bit and hangs up
            head(out, 200, payload.length);
            out.write(payload, 0, 1000);
        };
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.FAILED));
        assertEquals(DictionaryFailure.offline(), library.state(dictionary).failure);
        assertNull(library.installedFile(dictionary));
        assertTrue(filesInFolder().isEmpty());
    }

    @Test
    public void unreachableServerMeansOffline() throws Exception {
        server.close();
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.FAILED));
        assertEquals(DictionaryFailure.offline(), library.state(dictionary).failure);
        assertTrue(filesInFolder().isEmpty());
    }

    @Test
    public void downloadCanBeRetriedAfterAFailure() throws Exception {
        server.handler = status(503);
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.FAILED));
        assertEquals(DictionaryFailure.http(503), library.state(dictionary).failure);

        server.handler = ok(payload);
        library.start(dictionary);
        assertEquals(DictionaryLibrary.Kind.DOWNLOADING, library.state(dictionary).kind);
        assertTrue(await(DictionaryLibrary.Kind.INSTALLED));
        assertNotNull(library.installedFile(dictionary));
    }

    @Test
    public void startIsIgnoredWhileRunningOrInstalled() throws Exception {
        library.start(dictionary);
        library.start(dictionary); // already running
        assertTrue(await(DictionaryLibrary.Kind.INSTALLED));
        library.start(dictionary); // already installed
        pump.drain();
        assertEquals(1, server.requests.get());
        assertEquals(DictionaryLibrary.Kind.INSTALLED, library.state(dictionary).kind);
    }

    @Test
    public void cancelStopsTheDownloadAndLeavesNothingBehind() throws Exception {
        server.handler = out -> {
            head(out, 200, 50_000_000L);
            byte[] chunk = new byte[64 * 1024];
            try {
                while (true) { // slowly, until the client goes away
                    out.write(chunk);
                    out.flush();
                    Thread.sleep(10);
                }
            } catch (InterruptedException ignored) {
                // the server is being shut down
            }
        };
        library.start(dictionary);
        assertTrue("some data arrives", pump.runUntil(() -> library.state(dictionary).received > 0, 15_000));
        library.cancel(dictionary);
        assertEquals(DictionaryLibrary.Kind.NOT_INSTALLED, library.state(dictionary).kind);

        // late reports and the end of the transfer change nothing, and the unfinished file is deleted
        long end = System.nanoTime() + 10_000_000_000L;
        while (!filesInFolder().isEmpty() && System.nanoTime() < end) {
            pump.drain();
            Thread.sleep(20);
        }
        pump.drain();
        assertEquals(DictionaryLibrary.Kind.NOT_INSTALLED, library.state(dictionary).kind);
        assertTrue("the unfinished file is gone", filesInFolder().isEmpty());
        assertNull(library.installedFile(dictionary));
    }

    @Test
    public void cancelIsIgnoredWhenNothingIsRunning() {
        library.cancel(dictionary);
        assertEquals(DictionaryLibrary.State.NOT_INSTALLED, library.state(dictionary));
        assertTrue(seen.isEmpty());
    }

    @Test
    public void removeDeletesTheFileAndResetsTheState() throws Exception {
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.INSTALLED));
        library.remove(dictionary);
        assertEquals(DictionaryLibrary.Kind.NOT_INSTALLED, library.state(dictionary).kind);
        assertNull(library.installedFile(dictionary));
        assertTrue(filesInFolder().isEmpty());
        assertEquals(dictionary, library.pendingDownload("test.canon"));
    }

    @Test
    public void aNewLibraryFindsTheInstalledDictionaryAndTidiesUp() throws Exception {
        library.start(dictionary);
        assertTrue(await(DictionaryLibrary.Kind.INSTALLED));
        // leftovers: an interrupted download and an old version
        assertTrue(new File(folder, "dictionary-123.part").createNewFile());
        assertTrue(new File(folder, "test.canon-00000000.gz").createNewFile());

        DictionaryLibrary again = newLibrary();
        assertEquals(DictionaryLibrary.Kind.INSTALLED, again.state(dictionary).kind);
        assertNotNull(again.installedFile(dictionary));
        assertEquals(Collections.singleton(dictionary.fileName()), filesInFolder());
    }

    @Test
    public void aNewLibraryDoesNotTrustAnUnfinishedFile() throws Exception {
        assertTrue(folder.mkdirs());
        Files.write(new File(folder, dictionary.fileName()).toPath(), new byte[]{1, 2, 3});
        DictionaryLibrary again = newLibrary();
        assertEquals(DictionaryLibrary.Kind.NOT_INSTALLED, again.state(dictionary).kind);
        assertNull(again.installedFile(dictionary));
    }

}
