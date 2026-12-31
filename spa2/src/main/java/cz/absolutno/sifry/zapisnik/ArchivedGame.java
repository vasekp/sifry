package cz.absolutno.sifry.zapisnik;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A game in the archive of the logbook: a named group of checkpoints that were put aside from the main list
 * (usually one puzzlehunt), or a team game that is on. It is a view of the records ({@link LogbookDocument#views}). The files of the checkpoints
 * stay in the folders named by the {@link Checkpoint#id}, whichever list the checkpoint is in: archiving moves only the
 * records.
 */
public final class ArchivedGame {

    public final String id;
    public String name = "";
    /** When something was last archived into the game (milliseconds); the archive shows the newest games first. */
    public long archivedAt;
    public final List<Checkpoint> stations = new ArrayList<>();

    public ArchivedGame(String id) {
        this.id = Wire.normalId(id);
    }

    public ArchivedGame() {
        this(Wire.newId());
    }

    /** The date of the first event of the game (arrival, else departure, of the earliest checkpoint); else the date of archiving. */
    public long startDate() {
        Long best = null;
        for (Checkpoint c : stations) {
            Long t = c.prichod != null ? c.prichod : c.odchod;
            if (t != null && (best == null || t < best))
                best = t;
        }
        return best != null ? best : archivedAt;
    }

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("archivedAt", archivedAt);
        List<Object> list = new ArrayList<>();
        for (Checkpoint c : stations)
            list.add(c.toJson());
        m.put("stations", list);
        return m;
    }

    static ArchivedGame fromJson(Map<?, ?> m, long now) {
        String id = Json.string(m, "id", null);
        ArchivedGame g = new ArchivedGame(id == null || id.isEmpty() ? Wire.newId() : id);
        g.name = Json.string(m, "name", "");
        Long at = Json.number(m, "archivedAt");
        g.archivedAt = at != null ? at : now;
        for (Object o : Json.list(m, "stations"))
            if (o instanceof Map)
                g.stations.add(Checkpoint.fromJson((Map<?, ?>) o));
        return g;
    }
}
