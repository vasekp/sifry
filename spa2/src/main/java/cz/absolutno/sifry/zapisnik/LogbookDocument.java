package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Everything the logbook saves about the checkpoints and games, with the stamps of the changes and the tombstones of what was
 * deleted. The photos and files themselves lie in their folders ({@link AttachmentStore}); only their stamps are here. It
 * is saved as one file, so moving a checkpoint into the archive cannot stay half done.
 */
final class LogbookDocument {

    static final long FORMAT_VERSION = 2;

    final SyncClock clock;
    final Map<String, StationRecord> stations = new TreeMap<>();
    final Map<String, GameRecord> games = new TreeMap<>();
    /** By {@link PhotoRecord#key()}. */
    final Map<String, PhotoRecord> photos = new TreeMap<>();
    /** By {@link FileRecord#key()}. */
    final Map<String, FileRecord> files = new TreeMap<>();
    /**
     * The team games the device is in, by the id of the game: the records of each changed since they were last sent to its
     * team. The changes of a game are noted only while the device is in it.
     */
    final Map<String, TreeSet<SyncId>> teams = new TreeMap<>();
    /**
     * What waited for the only team game of the older version, in which the whole list belonged to the team. It is here only
     * until it is taken over ({@link LogbookSync#adoptOlder}); null otherwise.
     */
    TreeSet<SyncId> olderTeam;

    LogbookDocument(SyncClock clock) {
        this.clock = clock;
    }

    // ---------------------------------------------------------------- views

    List<StationRecord> liveStations() {
        List<StationRecord> r = new ArrayList<>();
        for (StationRecord s : stations.values())
            if (!s.isDeleted())
                r.add(s);
        return r;
    }

    /** The games that are not deleted, in the order they were created. */
    private List<GameRecord> liveGames() {
        List<GameRecord> r = new ArrayList<>();
        for (GameRecord g : games.values())
            if (!g.isDeleted())
                r.add(g);
        Collections.sort(r, new Comparator<GameRecord>() {
            public int compare(GameRecord a, GameRecord b) {
                int c = a.created.compareTo(b.created);
                return c != 0 ? c : a.id.compareTo(b.id);
            }
        });
        return r;
    }

    /** Is the game a team one that is on? */
    boolean isRunningTeam(GameRecord g) {
        return g.isTeam() || teams.containsKey(g.id);
    }

    /**
     * Fills in the list, the games of the archive and the team games (the newest first) as the app shows them. A checkpoint
     * in a game that does not exist (deleted) is in the list: it never vanishes from sight.
     */
    void views(List<Checkpoint> items, List<ArchivedGame> archive, List<ArchivedGame> teamGames) {
        items.clear();
        archive.clear();
        teamGames.clear();
        Map<String, ArchivedGame> byId = new HashMap<>();
        for (GameRecord g : liveGames()) {
            ArchivedGame game = new ArchivedGame(g.id);
            game.name = g.name.value;
            game.archivedAt = g.archivedAtMs();
            byId.put(g.id, game);
            if (isRunningTeam(g))
                teamGames.add(0, game);
            else
                archive.add(game);
        }
        List<StationRecord> live = liveStations();
        Collections.sort(live, new Comparator<StationRecord>() {
            public int compare(StationRecord a, StationRecord b) {
                int c = a.position.value.compareTo(b.position.value);
                return c != 0 ? c : a.id.compareTo(b.id);
            }
        });
        for (StationRecord s : live) {
            ArchivedGame game = s.game.value == null ? null : byId.get(s.game.value);
            (game == null ? items : game.stations).add(s.station());
        }
    }

    // ---------------------------------------------------------------- what waits for the teams

    /**
     * The game the checkpoint of the record belongs to, even a deleted one; null for the list. The record of a game itself
     * belongs to none: the team knows the name and the end of the game from its {@link TeamMeta}.
     */
    String gameOf(SyncId id) {
        String station = null;
        if (id.kind == SyncId.Kind.STATION)
            station = id.key;
        else if (id.kind == SyncId.Kind.PHOTO && photos.containsKey(id.key))
            station = photos.get(id.key).stationId;
        else if (id.kind == SyncId.Kind.FILE && files.containsKey(id.key))
            station = files.get(id.key).stationId;
        StationRecord s = station == null ? null : stations.get(station);
        return s == null ? null : s.game.value;
    }

    /** Notes changed records for the team they belong to (those of the list and of the archive are nobody else's business). Returns whether there were any. */
    boolean addPending(Collection<SyncId> ids) {
        boolean any = false;
        for (SyncId id : ids) {
            String game = teams.isEmpty() ? null : gameOf(id);
            if (game != null && teams.containsKey(game))
                any |= teams.get(game).add(id);
        }
        return any;
    }

    // ---------------------------------------------------------------- the older format

    /**
     * The document from the files of the older format: the list of the checkpoints and the archive of games. The order stays.
     * A checkpoint that is in the list and in the archive (a leftover of an interrupted move) belongs to the archive.
     */
    static LogbookDocument migrated(List<Checkpoint> items, List<ArchivedGame> games, SyncClock clock, long now) {
        LogbookDocument doc = new LogbookDocument(clock);
        for (ArchivedGame g : games) {
            if (doc.games.containsKey(g.id))
                continue;
            doc.games.put(g.id, new GameRecord(g.id, g.name, g.archivedAt, clock.tick(now)));
            for (Checkpoint c : g.stations)
                if (!doc.stations.containsKey(c.id))
                    doc.stations.put(c.id, new StationRecord(c, g.id, clock.tick(now)));
        }
        for (Checkpoint c : items)
            if (!doc.stations.containsKey(c.id))
                doc.stations.put(c.id, new StationRecord(c, null, clock.tick(now)));
        return doc;
    }

    // ---------------------------------------------------------------- the file

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", FORMAT_VERSION);
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("node", clock.node);
        c.put("last", clock.last().toString());
        m.put("clock", c);
        m.put("stations", json(stations.values()));
        m.put("games", json(games.values()));
        m.put("photos", json(photos.values()));
        m.put("files", json(files.values()));
        List<Object> queues = new ArrayList<>();
        for (Map.Entry<String, TreeSet<SyncId>> e : teams.entrySet()) {
            Map<String, Object> team = new LinkedHashMap<>();
            team.put("game", e.getKey());
            team.put("pending", texts(e.getValue()));
            queues.add(team);
        }
        m.put("teams", queues);
        if (olderTeam != null)
            m.put("teamPending", texts(olderTeam));
        return m;
    }

    private static List<Object> texts(Collection<SyncId> ids) {
        List<Object> r = new ArrayList<>();
        for (SyncId id : ids)
            r.add(id.toString());
        return r;
    }

    private static TreeSet<SyncId> ids(List<?> texts) {
        TreeSet<SyncId> r = new TreeSet<>();
        for (Object o : texts) {
            SyncId id = o instanceof String ? SyncId.parse((String) o) : null;
            if (id != null)
                r.add(id);
        }
        return r;
    }

    private static List<Object> json(Collection<? extends LogbookRecord> records) {
        List<Object> r = new ArrayList<>();
        for (LogbookRecord x : records)
            r.add(x.toJson());
        return r;
    }

    /** Whether the content of the file is a document (the older format is something else). */
    static boolean isDocument(Object json) {
        return json instanceof Map && ((Map<?, ?>) json).containsKey("clock");
    }

    static LogbookDocument fromJson(Map<?, ?> m) throws IOException {
        Map<?, ?> c = Wire.object(m.get("clock"));
        LogbookDocument doc = new LogbookDocument(new SyncClock(Wire.text(c, "node"), Wire.stamp(c, "last")));
        for (Object o : Json.list(m, "stations")) {
            StationRecord r = StationRecord.fromJson(Wire.object(o));
            doc.stations.put(r.id, r);
            doc.clock.observe(r.version());
        }
        for (Object o : Json.list(m, "games")) {
            GameRecord r = GameRecord.fromJson(Wire.object(o));
            doc.games.put(r.id, r);
            doc.clock.observe(r.version());
        }
        for (Object o : Json.list(m, "photos")) {
            PhotoRecord r = PhotoRecord.fromJson(Wire.object(o));
            doc.photos.put(r.key(), r);
            doc.clock.observe(r.version());
        }
        for (Object o : Json.list(m, "files")) {
            FileRecord r = FileRecord.fromJson(Wire.object(o));
            doc.files.put(r.key(), r);
            doc.clock.observe(r.version());
        }
        for (Object o : Json.list(m, "teams"))
            doc.teams.put(Wire.id(Wire.object(o), "game"), ids(Json.list((Map<?, ?>) o, "pending")));
        if (m.get("teamPending") instanceof List)
            doc.olderTeam = ids(Json.list(m, "teamPending"));
        return doc;
    }
}
