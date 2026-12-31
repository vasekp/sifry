package cz.absolutno.sifry.zapisnik;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small JSON reader and writer for the files of the logbook. The files are plain JSON so that they can be read
 * (and rescued by hand) with anything; the code is here and not in {@code org.json} so that the JVM tests of the
 * logbook need no Android classes.
 *
 * <p>The values are {@link String}, {@link Long} (a number without a fraction or exponent), {@link Double},
 * {@link Boolean}, {@code null}, {@link List} and {@link Map} (an object; the order of the keys is kept).
 */
final class Json {

    private Json() {
    }

    // ---------------------------------------------------------------- writing

    static String write(Object value) {
        StringBuilder sb = new StringBuilder();
        write(sb, value);
        return sb.toString();
    }

    private static void write(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            writeString(sb, (String) value);
        } else if (value instanceof Boolean) {
            sb.append(((Boolean) value) ? "true" : "false");
        } else if (value instanceof Double || value instanceof Float) {
            double d = ((Number) value).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d))
                sb.append("null");
            else
                sb.append(d);
        } else if (value instanceof Number) {
            sb.append(((Number) value).longValue());
        } else if (value instanceof List) {
            sb.append('[');
            boolean first = true;
            for (Object item : (List<?>) value) {
                if (!first)
                    sb.append(',');
                first = false;
                write(sb, item);
            }
            sb.append(']');
        } else if (value instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                if (!first)
                    sb.append(',');
                first = false;
                writeString(sb, String.valueOf(e.getKey()));
                sb.append(':');
                write(sb, e.getValue());
            }
            sb.append('}');
        } else {
            throw new IllegalArgumentException("Not a JSON value: " + value.getClass());
        }
    }

    private static void writeString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    // ---------------------------------------------------------------- files

    static final Charset UTF8 = Charset.forName("UTF-8");

    /**
     * Writes into a temporary file and renames it, so an interrupted write never leaves a half-written file. Returns
     * whether the file was written.
     */
    static boolean writeFile(File target, Object value) {
        File dir = target.getParentFile();
        if (dir != null)
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        File tmp = new File(target.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(write(value).getBytes(UTF8));
            out.getFD().sync();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
        if (!tmp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            if (!tmp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
        }
        return true;
    }

    static String readText(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0)
                out.write(buffer, 0, n);
            return new String(out.toByteArray(), UTF8);
        }
    }

    // ---------------------------------------------------------------- reading

    /** Parses a complete JSON text; anything after the value (but white space) is an error. */
    static Object parse(String text) throws IOException {
        Parser p = new Parser(text);
        p.skipSpace();
        Object value = p.value();
        p.skipSpace();
        if (p.pos != text.length())
            throw p.error("Unexpected text after the value");
        return value;
    }

    private static final class Parser {
        private final String s;
        private int pos;

        Parser(String s) {
            this.s = s;
        }

        IOException error(String message) {
            return new IOException(message + " at " + pos);
        }

        void skipSpace() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == 0xFEFF /* byte order mark */)
                    pos++;
                else
                    break;
            }
        }

        Object value() throws IOException {
            if (pos >= s.length())
                throw error("Unexpected end");
            char c = s.charAt(pos);
            switch (c) {
                case '{':
                    return object();
                case '[':
                    return array();
                case '"':
                    return string();
                case 't':
                    literal("true");
                    return Boolean.TRUE;
                case 'f':
                    literal("false");
                    return Boolean.FALSE;
                case 'n':
                    literal("null");
                    return null;
                default:
                    if (c == '-' || (c >= '0' && c <= '9'))
                        return number();
                    throw error("Unexpected character '" + c + "'");
            }
        }

        private void literal(String word) throws IOException {
            if (!s.startsWith(word, pos))
                throw error("Unexpected text");
            pos += word.length();
        }

        private Map<String, Object> object() throws IOException {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // {
            skipSpace();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipSpace();
                if (pos >= s.length() || s.charAt(pos) != '"')
                    throw error("Expected a key");
                String key = string();
                skipSpace();
                if (pos >= s.length() || s.charAt(pos) != ':')
                    throw error("Expected ':'");
                pos++;
                skipSpace();
                map.put(key, value());
                skipSpace();
                if (pos >= s.length())
                    throw error("Unexpected end");
                char c = s.charAt(pos++);
                if (c == '}')
                    return map;
                if (c != ',')
                    throw error("Expected ',' or '}'");
            }
        }

        private List<Object> array() throws IOException {
            List<Object> list = new ArrayList<>();
            pos++; // [
            skipSpace();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                skipSpace();
                list.add(value());
                skipSpace();
                if (pos >= s.length())
                    throw error("Unexpected end");
                char c = s.charAt(pos++);
                if (c == ']')
                    return list;
                if (c != ',')
                    throw error("Expected ',' or ']'");
            }
        }

        private String string() throws IOException {
            StringBuilder sb = new StringBuilder();
            pos++; // opening quote
            while (true) {
                if (pos >= s.length())
                    throw error("Unterminated string");
                char c = s.charAt(pos++);
                if (c == '"')
                    return sb.toString();
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                if (pos >= s.length())
                    throw error("Unterminated string");
                char e = s.charAt(pos++);
                switch (e) {
                    case '"':
                    case '\\':
                    case '/':
                        sb.append(e);
                        break;
                    case 'b':
                        sb.append('\b');
                        break;
                    case 'f':
                        sb.append('\f');
                        break;
                    case 'n':
                        sb.append('\n');
                        break;
                    case 'r':
                        sb.append('\r');
                        break;
                    case 't':
                        sb.append('\t');
                        break;
                    case 'u':
                        if (pos + 4 > s.length())
                            throw error("Bad \\u escape");
                        try {
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw error("Bad \\u escape");
                        }
                        pos += 4;
                        break;
                    default:
                        throw error("Bad escape");
                }
            }
        }

        private Object number() throws IOException {
            int start = pos;
            if (s.charAt(pos) == '-')
                pos++;
            boolean fraction = false;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    fraction = true;
                    pos++;
                } else {
                    break;
                }
            }
            String text = s.substring(start, pos);
            try {
                return fraction ? (Object) Double.valueOf(text) : (Object) Long.valueOf(text);
            } catch (NumberFormatException e) {
                pos = start;
                throw error("Bad number");
            }
        }
    }

    // ---------------------------------------------------------------- reading values out of an object

    /** The string under the key; {@code fallback} when it is missing or not a string. */
    static String string(Map<?, ?> map, String key, String fallback) {
        Object v = map.get(key);
        return v instanceof String ? (String) v : fallback;
    }

    /** The integer under the key, or null when it is missing or not a number. */
    static Long number(Map<?, ?> map, String key) {
        Object v = map.get(key);
        return v instanceof Number ? Long.valueOf(((Number) v).longValue()) : null;
    }

    /** The list under the key; an empty list when it is missing or not a list. */
    static List<?> list(Map<?, ?> map, String key) {
        Object v = map.get(key);
        return v instanceof List ? (List<?>) v : new ArrayList<Object>();
    }
}
