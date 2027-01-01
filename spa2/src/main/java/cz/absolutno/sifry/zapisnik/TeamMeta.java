package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** The name and the end of a team game: common to the whole team (the record {@code meta} in the room), merged like the other data. */
final class TeamMeta {

    final Stamped<String> name;
    /** The planned end (seconds, see {@link Wire}). When it passes, the game goes on until somebody ends it or the server deletes it. */
    final Stamped<Double> ends;
    /** Somebody ended the game: every device of the team moves the checkpoints into the archive and leaves. There is no way back. May be null. */
    final Stamped<Boolean> closed;

    TeamMeta(Stamped<String> name, Stamped<Double> ends, Stamped<Boolean> closed) {
        this.name = name;
        this.ends = ends;
        this.closed = closed;
    }

    boolean isClosed() {
        return closed != null && closed.value;
    }

    long endsMs() {
        return Wire.msOf(ends.value);
    }

    TeamMeta merged(TeamMeta o) {
        return new TeamMeta(name.merged(o.name), ends.merged(o.ends),
                closed == null ? o.closed : o.closed == null ? closed : closed.merged(o.closed));
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof TeamMeta))
            return false;
        TeamMeta o = (TeamMeta) other;
        return name.equals(o.name) && ends.equals(o.ends) && Objects.equals(closed, o.closed);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", Wire.json(name));
        m.put("ends", Wire.json(ends));
        if (closed != null)
            m.put("closed", Wire.json(closed));
        return m;
    }

    static TeamMeta fromJson(Map<?, ?> m) throws IOException {
        return new TeamMeta(Wire.stampedText(m, "name"), Wire.stampedDate(m, "ends", false),
                m.get("closed") == null ? null : Wire.stampedFlag(m, "closed"));
    }
}
