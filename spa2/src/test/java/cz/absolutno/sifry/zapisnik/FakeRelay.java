package cz.absolutno.sifry.zapisnik;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The server of the team games in the memory, with the protocol of {@code absolutno-relay/PROTOCOL.md}, on a local port. */
final class FakeRelay implements AutoCloseable {

    static final class Room {
        String token;
        long expires;
        long seq;
        final Map<String, Object[]> records = new LinkedHashMap<>(); // id -> {seq, data}
        final Map<String, byte[]> blobs = new HashMap<>();
    }

    final Map<String, Room> rooms = new HashMap<>();
    int maxBlob = 25 * 1024 * 1024;
    int maxRecord = 1024 * 1024;
    int saves;
    int blobUploads;
    /** How many times a client is waiting for changes just now. */
    int waiting;
    boolean offline;
    boolean offlineAfterPutRoom;
    /** All the bodies of the requests, to check that nothing readable is sent. */
    final ByteArrayOutputStream traffic = new ByteArrayOutputStream();

    private final ServerSocket socket;

    FakeRelay() throws IOException {
        socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            while (!socket.isClosed()) {
                try {
                    Socket s = socket.accept();
                    Thread c = new Thread(() -> serve(s));
                    c.setDaemon(true);
                    c.start();
                } catch (IOException e) {
                    return;
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    String address() {
        return "http://127.0.0.1:" + socket.getLocalPort();
    }

    Room room() {
        return rooms.values().iterator().next();
    }

    @Override
    public void close() throws IOException {
        socket.close();
        synchronized (this) {
            notifyAll();
        }
    }

    private void serve(Socket s) {
        try (Socket c = s) {
            InputStream in = new BufferedInputStream(c.getInputStream());
            String[] first = line(in).split(" ");
            Map<String, String> headers = new HashMap<>();
            for (String l = line(in); !l.isEmpty(); l = line(in))
                headers.put(l.substring(0, l.indexOf(':')).toLowerCase(), l.substring(l.indexOf(':') + 1).trim());
            byte[] body = new byte[Integer.parseInt(headers.getOrDefault("content-length", "0"))];
            for (int at = 0; at < body.length; ) {
                int n = in.read(body, at, body.length - at);
                if (n < 0)
                    return;
                at += n;
            }
            synchronized (this) {
                if (offline)
                    return;
                traffic.write(body);
            }
            Object[] answer = handle(first[0], first[1], headers.getOrDefault("authorization", "").replace("Bearer ", ""), body);
            byte[] data = answer[1] instanceof byte[] ? (byte[]) answer[1] : TeamRelay.bytes(answer[1]);
            OutputStream out = c.getOutputStream();
            out.write(("HTTP/1.1 " + answer[0] + " X\r\nContent-Length: " + data.length + "\r\nConnection: close\r\n\r\n").getBytes());
            if (!first[0].equals("HEAD"))
                out.write(data);
            out.flush();
        } catch (IOException | InterruptedException e) {
            // the client went away
        }
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int b = in.read(); b != '\n'; b = in.read()) {
            if (b < 0)
                throw new IOException("closed");
            if (b != '\r')
                sb.append((char) b);
        }
        return sb.toString();
    }

    private static Object[] json(int status, Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2)
            m.put((String) pairs[i], pairs[i + 1]);
        return new Object[]{status, m};
    }

    private synchronized Object[] handle(String method, String target, String token, byte[] body) throws IOException, InterruptedException {
        String path = target.contains("?") ? target.substring(0, target.indexOf('?')) : target;
        String[] parts = path.substring(1).split("/");
        if (path.equals("/v1/health"))
            return json(200, "ok", true, "protocol", 1L, "maxRecord", (long) maxRecord, "maxBlob", (long) maxBlob, "maxDays", 60L);
        if (parts.length < 3 || !parts[1].equals("rooms"))
            return json(404);
        String id = parts[2];
        Room room = rooms.get(id);
        if (parts.length == 3 && method.equals("PUT")) {
            long expires = Json.number((Map<?, ?>) Json.parse(new String(body, Json.UTF8)), "expires");
            if (room == null) {
                room = new Room();
                room.token = token;
                rooms.put(id, room);
            } else if (!room.token.equals(token)) {
                return json(403);
            }
            room.expires = expires;
            if (offlineAfterPutRoom) {
                offline = true;
                offlineAfterPutRoom = false;
            }
            return json(200, "room", id, "expires", expires, "seq", room.seq);
        }
        if (room == null)
            return json(404, "error", "room not found");
        if (!room.token.equals(token))
            return json(403);
        String what = parts.length > 3 ? parts[3] : "";
        if (what.isEmpty())
            return json(200, "room", id, "expires", room.expires, "seq", room.seq);
        if (what.equals("changes")) {
            Map<String, Long> query = new HashMap<>();
            for (String q : target.substring(target.indexOf('?') + 1).split("&"))
                query.put(q.substring(0, q.indexOf('=')), Long.valueOf(q.substring(q.indexOf('=') + 1)));
            long since = query.get("since");
            long until = System.currentTimeMillis() + query.get("wait") * 1000;
            waiting++;
            notifyAll();
            while (room.seq <= since && System.currentTimeMillis() < until && !offline && !socket.isClosed() && rooms.containsKey(id))
                wait(Math.max(1, until - System.currentTimeMillis()));
            waiting--;
            if (offline)
                throw new IOException("offline");
            if (!rooms.containsKey(id))
                return json(404);
            List<Map<String, Object>> list = new ArrayList<>();
            for (Map.Entry<String, Object[]> e : room.records.entrySet())
                if ((Long) e.getValue()[0] > since)
                    list.add(item(e.getKey(), e.getValue()));
            Collections.sort(list, (a, b) -> Long.compare((Long) a.get("seq"), (Long) b.get("seq")));
            boolean more = list.size() > 3; // small pages, to try the paging too
            if (more)
                list = new ArrayList<>(list.subList(0, 3));
            return json(200, "seq", list.isEmpty() ? (Object) since : list.get(list.size() - 1).get("seq"), "more", more,
                    "expires", room.expires, "records", list);
        }
        if (what.equals("records")) {
            List<Object> saved = new ArrayList<>(), conflicts = new ArrayList<>();
            for (Object o : Json.list((Map<?, ?>) Json.parse(new String(body, Json.UTF8)), "records")) {
                Map<?, ?> r = (Map<?, ?>) o;
                String rid = (String) r.get("id");
                Object[] current = room.records.get(rid);
                long seq = current == null ? 0 : (Long) current[0];
                if (seq != (Long) r.get("base")) {
                    conflicts.add(current == null ? json(0, "id", rid, "seq", 0L, "data", null)[1] : item(rid, current));
                    continue;
                }
                room.seq++;
                saves++;
                room.records.put(rid, new Object[]{room.seq, r.get("data")});
                saved.add(json(0, "id", rid, "seq", room.seq)[1]);
            }
            notifyAll();
            return json(200, "seq", room.seq, "saved", saved, "conflicts", conflicts, "rejected", new ArrayList<>());
        }
        if (what.equals("blobs")) {
            if (method.equals("PUT")) {
                if (body.length > maxBlob)
                    return json(413);
                room.blobs.put(parts[4], body);
                blobUploads++;
                return json(201, "id", parts[4]);
            }
            byte[] blob = room.blobs.get(parts[4]);
            return blob == null ? json(404) : new Object[]{200, blob};
        }
        return json(405);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> item(String id, Object[] record) {
        return (Map<String, Object>) json(0, "id", id, "seq", record[0], "data", record[1])[1];
    }

    /** Lets the room vanish, as the server does after the end. */
    synchronized void deleteRooms() {
        rooms.clear();
        notifyAll();
    }

    synchronized void setOffline(boolean value) {
        offline = value;
        notifyAll();
    }

    synchronized void awaitWaiting(int count) throws InterruptedException {
        long until = System.currentTimeMillis() + 10_000;
        while (waiting != count && System.currentTimeMillis() < until)
            wait(50);
        if (waiting != count)
            throw new AssertionError("waiting " + waiting + ", expected " + count);
    }
}
