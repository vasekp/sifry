package cz.absolutno.sifry.regexp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Downloads one file in its own thread into a given file and reports the progress. After {@link #start()} the
 * listener is told exactly once, either with the finished file or with a failure; after {@link #cancel()} it is told
 * nothing. A file that appears only after the cancellation is deleted. An HTTP answer outside 2xx is an error,
 * otherwise the text of an error page would be saved as the "file".
 * <p>
 * The callbacks come from the download thread.
 */
final class FileDownload {

    interface Listener {
        void onProgress(long received, long expected);

        /** Exactly one of the arguments is {@code null}. */
        void onFinished(File file, DictionaryFailure failure);
    }

    /** The shortest gap between progress reports (nanoseconds); otherwise they would come by the thousands. */
    private static final long REPORT_INTERVAL = 50_000_000L;
    private static final int TIMEOUT = 30_000;

    private final URL url;
    private final File target;
    private final Listener listener;
    private final Object lock = new Object();
    private boolean finished;
    private HttpURLConnection connection;

    FileDownload(URL url, File target, Listener listener) {
        this.url = url;
        this.target = target;
        this.listener = listener;
    }

    void start() {
        Thread thread = new Thread(this::run, "dictionary-download");
        thread.setDaemon(true);
        thread.start();
    }

    /** Interrupts the download; the listener is not called any more. */
    void cancel() {
        final HttpURLConnection toClose;
        synchronized (lock) {
            if (finished)
                return;
            finished = true;
            toClose = connection;
            connection = null;
        }
        if (toClose != null) {
            // Closing the socket can block; never do it on the caller's (main) thread.
            new Thread(toClose::disconnect, "dictionary-download-cancel").start();
        }
    }

    private boolean isFinished() {
        synchronized (lock) {
            return finished;
        }
    }

    private void run() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(TIMEOUT);
            c.setReadTimeout(TIMEOUT);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(true);
            // The file is a gzip already and the checksum is computed from its exact bytes: no transfer compression.
            c.setRequestProperty("Accept-Encoding", "identity");
            // A generic client name (the default one reveals the device model and Android version).
            c.setRequestProperty("User-Agent", "Sifry");
            synchronized (lock) {
                if (finished)
                    return;
                connection = c;
            }
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) {
                finish(null, DictionaryFailure.http(code));
                return;
            }
            long expected = c.getContentLength();
            long received = 0;
            long lastReport = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[1 << 16];
                while (true) {
                    int n;
                    try {
                        n = in.read(buffer);
                    } catch (IOException e) {
                        if (isFinished())
                            break; // cancelled: the connection was closed under us
                        // The body stopped coming (connection lost, timeout, truncated answer).
                        throw DictionaryFailure.offline();
                    }
                    if (n < 0 || isFinished())
                        break;
                    out.write(buffer, 0, n);
                    received += n;
                    long now = System.nanoTime();
                    if (now - lastReport >= REPORT_INTERVAL) {
                        lastReport = now;
                        report(received, expected);
                    }
                }
            }
            // The answer ended before the promised length (not every HTTP stack notices that itself).
            if (!isFinished() && expected > 0 && received != expected)
                throw DictionaryFailure.offline();
            finish(target, null);
        } catch (DictionaryFailure e) {
            finish(null, e);
        } catch (IOException | RuntimeException e) {
            finish(null, DictionaryFailure.from(e));
        } finally {
            if (c != null)
                c.disconnect();
        }
    }

    private void report(long received, long expected) {
        if (!isFinished())
            listener.onProgress(received, expected);
    }

    private void finish(File file, DictionaryFailure failure) {
        boolean already;
        synchronized (lock) {
            already = finished;
            finished = true;
            connection = null;
        }
        if (already) {
            // Cancelled (or finished before): whatever came late is of no use to anybody.
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            return;
        }
        if (failure != null)
            //noinspection ResultOfMethodCallIgnored
            target.delete();
        listener.onFinished(failure == null ? file : null, failure);
    }

}
