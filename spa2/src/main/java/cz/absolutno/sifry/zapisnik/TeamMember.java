package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A player of a team game, which is one device in it: the record {@code member:<device>} in the room. Only the device it is
 * about writes it, so nothing is merged. It is not saved in the logbook.
 */
final class TeamMember {

    static final String RECORD_PREFIX = "member:";
    /** The kind of this device for the others (iOS says "iPhone", "iPad" or "Mac"). */
    static final String THIS_DEVICE = "Android";
    private static final int MAX_NAME = 40;

    /** What the person filled in; empty when nothing. */
    final String name;
    final String device;
    /** When the device was last heard of (ms, by its clock, after a few minutes each time). */
    final long seen;
    /** The device left the game. The record stays, so that the others learn about it. */
    final boolean left;

    TeamMember(String name, String device, long seen, boolean left) {
        this.name = clean(name);
        this.device = clean(device);
        this.seen = seen;
        this.left = left;
    }

    /** A name on a single line, without blanks around and not too long. */
    static String clean(String name) {
        String line = name.replaceAll("[\\r\\n\\u2028\\u2029]+", " ").trim();
        if (line.codePointCount(0, line.length()) > MAX_NAME)
            line = line.substring(0, line.offsetByCodePoints(0, MAX_NAME)).trim();
        return line;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof TeamMember))
            return false;
        TeamMember o = (TeamMember) other;
        return name.equals(o.name) && device.equals(o.device) && seen == o.seen && left == o.left;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, device, seen, left);
    }

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        if (!name.isEmpty())
            m.put("name", name);
        m.put("device", device);
        m.put("seen", Wire.number(Wire.secondsOf(seen)));
        if (left)
            m.put("left", true);
        return m;
    }

    static TeamMember fromJson(Map<?, ?> m) throws IOException {
        if (!(m.get("seen") instanceof Number))
            throw new IOException("Missing seen");
        return new TeamMember(Json.string(m, "name", ""), Wire.text(m, "device"),
                Wire.msOf(((Number) m.get("seen")).doubleValue()), Boolean.TRUE.equals(m.get("left")));
    }
}
