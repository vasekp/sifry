package cz.absolutno.sifry.zapisnik;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The client of the server of the team game (HTTP and JSON, see {@code absolutno-relay/PROTOCOL.md}). The encryption and
 * the merging are done by {@link ZapisnikTeam}; here is only the transfer. The calls block, so they belong to a background
 * thread; {@link #abort} and {@link #abortWaiting} may come from any.
 */
final class TeamRelay {

    private static final int CONNECT_TIMEOUT = 15_000;

    static final class Health {
        final int maxRecord;
        final int maxBlob;

        Health(int maxRecord, int maxBlob) {
            this.maxRecord = maxRecord;
            this.maxBlob = maxBlob;
        }
    }

    /** A record of the server: its name, the number of its version there and the encrypted content (null when it is not sent). */
    static final class Item {
        final String id;
        final long seq;
        final byte[] data;

        Item(String id, long seq, byte[] data) {
            this.id = id;
            this.seq = seq;
            this.data = data;
        }
    }

    static final class Changes {
        long seq;
        boolean more;
        /** When the server deletes the room (ms), or null. */
        Long expires;
        final List<Item> records = new ArrayList<>();
    }

    static final class PostResult {
        final List<Item> saved = new ArrayList<>();
        final List<Item> conflicts = new ArrayList<>();
        final List<String> rejected = new ArrayList<>();
    }

    /** The waiting for changes was interrupted by {@link #abortWaiting}, or everything by {@link #abort}. */
    static final class Aborted extends IOException {
    }

    private final String server;
    private final String token;
    private final String roomPath;

    private final Object lock = new Object();
    private HttpURLConnection current;
    private boolean currentWaits;
    private boolean aborted;
    private boolean waitingAborted;

    TeamRelay(String server, TeamKeys keys) {
        this.server = server;
        token = keys.token;
        roomPath = "/v1/rooms/" + keys.room;
    }

    // ---------------------------------------------------------------- interrupting

    /** Interrupts the running request; every other one fails too. */
    void abort() {
        synchronized (lock) {
            aborted = true;
            disconnect(current);
        }
    }

    /** Before a waiting for changes: only an {@link #abortWaiting} that comes from now on interrupts it (even when it comes before the request is made). */
    void expectWaiting() {
        synchronized (lock) {
            waitingAborted = false;
        }
    }

    void abortWaiting() {
        synchronized (lock) {
            waitingAborted = true;
            if (currentWaits)
                disconnect(current);
        }
    }

    /** Closing a secured connection may write into it, which is not allowed on the main thread. */
    private static void disconnect(final HttpURLConnection connection) {
        if (connection == null)
            return;
        new Thread("team-abort") {
            @Override
            public void run() {
                connection.disconnect();
            }
        }.start();
    }

    private void checkAborted(boolean waits) throws Aborted {
        synchronized (lock) {
            if (aborted || (waits && waitingAborted))
                throw new Aborted();
        }
    }

    // ---------------------------------------------------------------- the requests

    Health health() throws IOException {
        Map<?, ?> m = json(send("GET", "/v1/health", null, null, 60_000, false));
        return new Health((int) number(m, "maxRecord"), (int) number(m, "maxBlob"));
    }

    /** Creates the room, or changes its end (the server deletes it then). Times are in milliseconds; returns the end the server set. */
    long putRoom(long expires) throws IOException {
        Map<String, Object> body = Collections.<String, Object>singletonMap("expires", expires / 1000);
        return number(json(send("PUT", roomPath, bytes(body), "application/json", 60_000, false)), "expires") * 1000;
    }

    /** When the server deletes the room. */
    long roomExpires() throws IOException {
        return number(json(send("GET", roomPath, null, null, 60_000, false)), "expires") * 1000;
    }

    /** The changes after {@code since}; with {@code wait} the server waits (at most so many seconds) until there is one. */
    Changes changes(long since, int wait) throws IOException {
        Map<?, ?> m = json(send("GET", roomPath + "/changes?since=" + since + "&wait=" + wait, null, null,
                (wait + 30) * 1000, wait > 0));
        Changes c = new Changes();
        c.seq = number(m, "seq");
        c.more = Boolean.TRUE.equals(m.get("more"));
        Long expires = Json.number(m, "expires");
        c.expires = expires == null ? null : Long.valueOf(expires * 1000);
        items(m, "records", c.records);
        return c;
    }

    PostResult post(List<Item> records) throws IOException {
        List<Object> list = new ArrayList<>();
        for (Item r : records) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("id", r.id);
            o.put("base", r.seq);
            o.put("data", Base64Text.encode(r.data));
            list.add(o);
        }
        byte[] body = bytes(Collections.<String, Object>singletonMap("records", list));
        Map<?, ?> m = json(send("POST", roomPath + "/records", body, "application/json", 120_000, false));
        PostResult result = new PostResult();
        items(m, "saved", result.saved);
        items(m, "conflicts", result.conflicts);
        for (Object o : Json.list(m, "rejected"))
            result.rejected.add(string(o, "id"));
        return result;
    }

    boolean hasBlob(String id) throws IOException {
        try {
            send("HEAD", roomPath + "/blobs/" + id, null, null, 60_000, false);
            return true;
        } catch (TeamRelayException e) {
            if (e.code == 404)
                return false;
            throw e;
        }
    }

    void putBlob(String id, byte[] data) throws IOException {
        send("PUT", roomPath + "/blobs/" + id, data, "application/octet-stream", 300_000, false);
    }

    /** A file from the server, or null when it is not there. */
    byte[] blob(String id) throws IOException {
        try {
            return send("GET", roomPath + "/blobs/" + id, null, null, 300_000, false);
        } catch (TeamRelayException e) {
            if (e.code == 404)
                return null;
            throw e;
        }
    }

    // ---------------------------------------------------------------- HTTP

    private byte[] send(String method, String path, byte[] body, String type, int timeout, boolean waits) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(server + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(CONNECT_TIMEOUT);
        c.setReadTimeout(timeout);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false); // the token belongs to no other server
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("User-Agent", "Absolutno");
        synchronized (lock) {
            checkAborted(waits);
            current = c;
            currentWaits = waits;
        }
        try {
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", type);
                if (body.length > 1024 * 1024)
                    c.setFixedLengthStreamingMode(body.length); // no other copy in the memory
            }
            c.connect();
            checkAborted(waits); // an interruption during the connecting closed nothing
            if (body != null) {
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body);
                }
            }
            int code = c.getResponseCode();
            byte[] answer = read(code < 400 ? c.getInputStream() : c.getErrorStream());
            if (code >= 200 && code < 300)
                return answer;
            throw new TeamRelayException(kind(code, path), code);
        } catch (TeamRelayException e) {
            throw e;
        } catch (IOException e) {
            checkAborted(waits);
            throw e;
        } catch (RuntimeException e) {
            // Some versions of Android report a connection closed from another thread like this.
            checkAborted(waits);
            throw new IOException(e);
        } finally {
            synchronized (lock) {
                current = null;
                currentWaits = false;
            }
        }
    }

    private TeamRelayException.Kind kind(int code, String path) {
        switch (code) {
            case 401:
            case 403:
                return TeamRelayException.Kind.UNAUTHORIZED;
            case 404:
                return path.startsWith(roomPath) && !path.contains("/blobs/") ? TeamRelayException.Kind.ROOM_GONE
                        : TeamRelayException.Kind.SERVER;
            case 410:
                return TeamRelayException.Kind.ROOM_GONE;
            case 413:
                return TeamRelayException.Kind.TOO_LARGE;
            case 429:
                return TeamRelayException.Kind.RATE_LIMITED;
            case 507:
                return TeamRelayException.Kind.QUOTA;
            default:
                return TeamRelayException.Kind.SERVER;
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        if (in == null)
            return new byte[0];
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0)
                out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    // ---------------------------------------------------------------- JSON

    static byte[] bytes(Object json) {
        return Json.write(json).getBytes(Json.UTF8);
    }

    private static TeamRelayException badAnswer() {
        return new TeamRelayException(TeamRelayException.Kind.SERVER, 0);
    }

    private static Map<?, ?> json(byte[] answer) throws IOException {
        try {
            return Wire.object(Json.parse(new String(answer, Json.UTF8)));
        } catch (IOException e) {
            throw badAnswer();
        }
    }

    private static long number(Map<?, ?> m, String key) throws IOException {
        Long v = Json.number(m, key);
        if (v == null)
            throw badAnswer();
        return v;
    }

    private static String string(Object o, String key) throws IOException {
        String v = o instanceof Map ? Json.string((Map<?, ?>) o, key, null) : null;
        if (v == null)
            throw badAnswer();
        return v;
    }

    private static void items(Map<?, ?> m, String key, List<Item> into) throws IOException {
        for (Object o : Json.list(m, key)) {
            String id = string(o, "id");
            String data = Json.string((Map<?, ?>) o, "data", null);
            try {
                into.add(new Item(id, number((Map<?, ?>) o, "seq"), data == null ? null : Base64Text.decode(data)));
            } catch (TeamRelayException e) {
                throw e;
            } catch (IOException e) {
                throw badAnswer();
            }
        }
    }
}
