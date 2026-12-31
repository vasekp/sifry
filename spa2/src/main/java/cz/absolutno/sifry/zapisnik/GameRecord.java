package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** A game of the archive, or a team game that is on (without its checkpoints: those refer to the game). */
final class GameRecord implements LogbookRecord {

    final String id;
    Stamped<String> name;
    /** When something was last archived into the game (seconds, see {@link Wire}). */
    Stamped<Double> archivedAt;
    /** A team game that is on: it is not in the archive, it has a row of its own below it. Null for the ordinary games. */
    Stamped<Boolean> team;
    /** The creation of the game: the order of the games. */
    SyncStamp created;
    SyncStamp deleted;

    private GameRecord(String id) {
        this.id = id;
    }

    GameRecord(String id, String name, long archivedAtMs, SyncStamp at) {
        this(id);
        this.name = new Stamped<>(name, at);
        archivedAt = new Stamped<>(Wire.secondsOf(archivedAtMs), at);
        created = at;
    }

    GameRecord copy() {
        GameRecord r = new GameRecord(id);
        r.name = name;
        r.archivedAt = archivedAt;
        r.team = team;
        r.created = created;
        r.deleted = deleted;
        return r;
    }

    boolean isTeam() {
        return team != null && team.value;
    }

    long archivedAtMs() {
        return Wire.msOf(archivedAt.value);
    }

    void setArchivedAt(long ms, SyncStamp at) {
        if (archivedAtMs() != ms)
            archivedAt = new Stamped<>(Wire.secondsOf(ms), at);
    }

    @Override
    public SyncId syncId() {
        return SyncId.game(id);
    }

    private SyncStamp latestEdit() {
        SyncStamp s = SyncStamp.max(SyncStamp.max(name.stamp, archivedAt.stamp), created);
        return team == null ? s : SyncStamp.max(s, team.stamp);
    }

    @Override
    public SyncStamp version() {
        return SyncStamp.max(latestEdit(), deleted);
    }

    @Override
    public boolean isDeleted() {
        return deleted != null && deleted.isAfter(latestEdit());
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof GameRecord))
            return false;
        GameRecord o = (GameRecord) other;
        return id.equals(o.id) && name.equals(o.name) && archivedAt.equals(o.archivedAt) && Objects.equals(team, o.team)
                && created.equals(o.created) && Objects.equals(deleted, o.deleted);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", Wire.json(name));
        m.put("archivedAt", Wire.json(archivedAt));
        if (team != null)
            m.put("team", Wire.json(team));
        m.put("created", created.toString());
        if (deleted != null)
            m.put("deleted", deleted.toString());
        return m;
    }

    static GameRecord fromJson(Map<?, ?> m) throws IOException {
        GameRecord r = new GameRecord(Wire.id(m, "id"));
        r.name = Wire.stampedText(m, "name");
        r.archivedAt = Wire.stampedDate(m, "archivedAt", false);
        r.team = m.get("team") == null ? null : Wire.stampedFlag(m, "team");
        r.created = Wire.stamp(m, "created");
        r.deleted = Wire.optionalStamp(m, "deleted");
        return r;
    }
}
