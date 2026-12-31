package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The common parts of the records in JSON. The same form is used in the file of the logbook and between the devices, and
 * it is the form of the iOS version: a field with a stamp is {@code {"s": stamp, "v": value}} ({@code v} is missing
 * for no value), dates are seconds since the beginning of 2001 (UTC), identifiers are UUIDs in capital letters.
 */
final class Wire {

    private static final double EPOCH_SECONDS = 978307200.0;
    private static final Pattern UUID_PATTERN = Pattern.compile("[0-9A-Fa-f]{8}(-[0-9A-Fa-f]{4}){3}-[0-9A-Fa-f]{12}");

    private Wire() {
    }

    // ---------------------------------------------------------------- identifiers

    static String newId() {
        return UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
    }

    static boolean isUuid(String id) {
        return id != null && UUID_PATTERN.matcher(id).matches();
    }

    /** A UUID in capital letters, the one form used everywhere; anything else stays as it is. */
    static String normalId(String id) {
        return isUuid(id) ? id.toUpperCase(Locale.ROOT) : id;
    }

    // ---------------------------------------------------------------- dates

    /**
     * The dates of records are kept as they came (a number with a fraction): written back rounded, the same change
     * would have two different values on different devices, and they would go on sending it to each other.
     */
    static Double secondsOf(Long ms) {
        return ms == null ? null : Double.valueOf(ms / 1000.0 - EPOCH_SECONDS);
    }

    static Long msOf(Double seconds) {
        return seconds == null ? null : Long.valueOf(Math.round((seconds + EPOCH_SECONDS) * 1000));
    }

    static Object number(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? (Object) Long.valueOf((long) d) : (Object) Double.valueOf(d);
    }

    // ---------------------------------------------------------------- writing

    static Map<String, Object> json(Stamped<?> s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("s", s.stamp.toString());
        if (s.value instanceof Double)
            m.put("v", number((Double) s.value));
        else if (s.value instanceof SyncStamp)
            m.put("v", s.value.toString());
        else if (s.value != null)
            m.put("v", s.value);
        return m;
    }

    // ---------------------------------------------------------------- reading (a missing or wrong part is an error)

    static Map<?, ?> object(Object o) throws IOException {
        if (o instanceof Map)
            return (Map<?, ?>) o;
        throw new IOException("Expected an object");
    }

    static String text(Map<?, ?> m, String key) throws IOException {
        Object v = m.get(key);
        if (v instanceof String)
            return (String) v;
        throw new IOException("Missing " + key);
    }

    /** An identifier (in the normal form). */
    static String id(Map<?, ?> m, String key) throws IOException {
        String id = text(m, key);
        if (id.isEmpty())
            throw new IOException("Empty " + key);
        return normalId(id);
    }

    static SyncStamp stamp(Object o) throws IOException {
        SyncStamp s = o instanceof String ? SyncStamp.parse((String) o) : null;
        if (s == null)
            throw new IOException("Bad stamp");
        return s;
    }

    static SyncStamp stamp(Map<?, ?> m, String key) throws IOException {
        return stamp(m.get(key));
    }

    static SyncStamp optionalStamp(Map<?, ?> m, String key) throws IOException {
        return m.get(key) == null ? null : stamp(m.get(key));
    }

    static Stamped<String> stampedText(Map<?, ?> m, String key) throws IOException {
        Map<?, ?> s = object(m.get(key));
        return new Stamped<>(text(s, "v"), stamp(s, "s"));
    }

    static Stamped<String> stampedOptionalId(Map<?, ?> m, String key) throws IOException {
        Map<?, ?> s = object(m.get(key));
        return new Stamped<>(s.get("v") == null ? null : id(s, "v"), stamp(s, "s"));
    }

    static Stamped<Double> stampedDate(Map<?, ?> m, String key, boolean optional) throws IOException {
        Map<?, ?> s = object(m.get(key));
        Object v = s.get("v");
        if (v == null && !optional || v != null && !(v instanceof Number))
            throw new IOException("Bad date " + key);
        return new Stamped<>(v == null ? null : Double.valueOf(((Number) v).doubleValue()), stamp(s, "s"));
    }

    static Stamped<SyncStamp> stampedStamp(Map<?, ?> m, String key) throws IOException {
        Map<?, ?> s = object(m.get(key));
        return new Stamped<>(stamp(s, "v"), stamp(s, "s"));
    }

    static Stamped<Boolean> stampedFlag(Map<?, ?> m, String key) throws IOException {
        Map<?, ?> s = object(m.get(key));
        if (!(s.get("v") instanceof Boolean))
            throw new IOException("Bad flag " + key);
        return new Stamped<>((Boolean) s.get("v"), stamp(s, "s"));
    }
}
