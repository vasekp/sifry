package cz.absolutno.sifry.zapisnik;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A geographic position of a checkpoint. The GPS field of a checkpoint is plain text, so people may write the
 * coordinates the way they know them from a map or from the game; here they are read into numbers (to open a map)
 * and, when the app fills the field in itself, written in the default form {@code 50.08804N, 14.42076E}.
 * It follows the iOS version, so that both apps read and write the same.
 */
public final class GPSCoordinate {

    /** Degrees of the latitude, positive to the north. */
    public final double latitude;
    /** Degrees of the longitude, positive to the east. */
    public final double longitude;

    public GPSCoordinate(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof GPSCoordinate))
            return false;
        GPSCoordinate c = (GPSCoordinate) o;
        return Double.compare(latitude, c.latitude) == 0 && Double.compare(longitude, c.longitude) == 0;
    }

    @Override
    public int hashCode() {
        return Double.valueOf(latitude).hashCode() * 31 + Double.valueOf(longitude).hashCode();
    }

    @Override
    public String toString() {
        return formatted();
    }

    // ---------------------------------------------------------------- writing

    /**
     * The default form for filling in automatically: decimal degrees to five places (about a metre) with the letter
     * of the hemisphere, such as {@code 50.08804N, 14.42076E}. The point is always the decimal separator.
     */
    public String formatted() {
        return part(latitude, "N", "S") + ", " + part(longitude, "E", "W");
    }

    private static String part(double value, String positive, String negative) {
        return String.format(Locale.ROOT, "%.5f%s", Math.abs(value), value < 0 ? negative : positive);
    }

    /**
     * A link that opens Mapy.com with a marker at this position (the official {@code fnc/v1/showmap}; on a phone it
     * opens the Mapy.com app when installed, otherwise the web). Note that {@code center} is longitude first.
     */
    public String mapUrl() {
        return String.format(Locale.ROOT, "https://mapy.com/fnc/v1/showmap?center=%.6f,%.6f&zoom=17&marker=true",
                longitude, latitude);
    }

    // ---------------------------------------------------------------- reading

    private static final Pattern SEMICOLON = Pattern.compile("\\s*;\\s*");
    private static final Pattern COMMA_SPACE = Pattern.compile("\\s+,\\s*|,\\s+");
    private static final Pattern PART = Pattern.compile(
            "^\\s*([+-])?\\s*(\\d+(?:[.,]\\d+)?)\\s*°?\\s*(?:(\\d+(?:[.,]\\d+)?)\\s*'?\\s*(?:(\\d+(?:[.,]\\d+)?)\\s*\"?)?)?\\s*$");

    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static String trim(String s, String extra) {
        int start = 0, end = s.length();
        while (start < end && (isSpace(s.charAt(start)) || extra.indexOf(s.charAt(start)) >= 0))
            start++;
        while (end > start && (isSpace(s.charAt(end - 1)) || extra.indexOf(s.charAt(end - 1)) >= 0))
            end--;
        return s.substring(start, end);
    }

    /**
     * Reads coordinates written as
     * <ul>
     * <li>decimal degrees: {@code 50.08804N, 14.42076E}, {@code 50.08804, 14.42076}, {@code -33.86882 151.20929},</li>
     * <li>degrees and decimal minutes: {@code N 50° 05.282′ E 014° 25.246′},</li>
     * <li>degrees, minutes and seconds: {@code 50°5'16.941"N, 14°25'14.742"E}.</li>
     * </ul>
     * The letters N/S/E/W (capital or small) may stand before or after the number, and the latitude and longitude may
     * be in either order; without letters the first one is the latitude. Both the point and the comma may separate
     * the decimals. Anything else (foreign words, a single coordinate, values out of range) gives null.
     */
    public static GPSCoordinate parse(String text) {
        if (text == null)
            return null;
        String s = trim(text, "");
        if (s.isEmpty())
            return null;
        // Typographic marks from maps, web pages and keyboards to the plain ones.
        s = s.replace('′', '\'').replace('’', '\'').replace('‘', '\'').replace('´', '\'')
                .replace('″', '"').replace('”', '"').replace('“', '"')
                .replace('º', '°').replace('˚', '°').replace('−', '-');
        s = s.replace("''", "\"").toUpperCase(Locale.ROOT);

        StringBuilder normal = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (isSpace(c)) {
                normal.append(' ');
            } else if ("0123456789.,;+-°'\"NSEW".indexOf(c) >= 0) {
                normal.append(c);
            } else {
                return null;
            }
        }
        s = normal.toString();

        List<Integer> letters = new ArrayList<>();
        for (int i = 0; i < s.length(); i++)
            if ("NSEW".indexOf(s.charAt(i)) >= 0)
                letters.add(i);

        String first, second;
        switch (letters.size()) {
            case 0: {
                String[] split = splitWithoutLetters(s);
                if (split == null)
                    return null;
                first = split[0];
                second = split[1];
                break;
            }
            case 2: {
                int l0 = letters.get(0), l1 = letters.get(1);
                if (!hasDigit(s.substring(0, l0))) {
                    // The letter before the number: "N 50° 05.282′ E 014° 25.246′".
                    first = s.substring(l0, l1);
                    second = s.substring(l1);
                } else {
                    // The letter after the number: "50.08804N, 14.42076E".
                    first = s.substring(0, l0 + 1);
                    second = s.substring(l0 + 1);
                }
                break;
            }
            default:
                return null;
        }

        Part a = parsePart(first);
        Part b = parsePart(second);
        if (a == null || b == null)
            return null;
        double latitude, longitude;
        if (a.hemisphere == 0 && b.hemisphere == 0) {
            latitude = a.value;
            longitude = b.value;
        } else if (a.hemisphere != 0 && b.hemisphere != 0) {
            boolean firstIsLatitude = "NS".indexOf(a.hemisphere) >= 0;
            if (firstIsLatitude == ("NS".indexOf(b.hemisphere) >= 0))
                return null;
            latitude = firstIsLatitude ? a.value : b.value;
            longitude = firstIsLatitude ? b.value : a.value;
        } else {
            return null;
        }
        if (Math.abs(latitude) > 90 || Math.abs(longitude) > 180)
            return null;
        return new GPSCoordinate(latitude, longitude);
    }

    private static boolean hasDigit(String s) {
        for (int i = 0; i < s.length(); i++)
            if (s.charAt(i) >= '0' && s.charAt(i) <= '9')
                return true;
        return false;
    }

    /**
     * Splits a text without the letters of the hemispheres into two values: at a semicolon, at a comma with a space,
     * at a single comma between numbers with a point, or at a space between two numbers. Ambiguous texts
     * ({@code 50,08804,14,42076}) are refused.
     */
    private static String[] splitWithoutLetters(String s) {
        Matcher m = SEMICOLON.matcher(s);
        if (m.find())
            return new String[]{s.substring(0, m.start()), s.substring(m.end())};
        m = COMMA_SPACE.matcher(s);
        if (m.find())
            return new String[]{s.substring(0, m.start()), s.substring(m.end())};
        int commas = 0;
        for (int i = 0; i < s.length(); i++)
            if (s.charAt(i) == ',')
                commas++;
        if (commas == 1 && s.indexOf(' ') < 0) {
            int c = s.indexOf(',');
            String p0 = s.substring(0, c), p1 = s.substring(c + 1);
            if (p0.indexOf('.') >= 0 && p1.indexOf('.') >= 0)
                return new String[]{p0, p1};
        }
        List<String> tokens = new ArrayList<>();
        for (String t : s.split(" "))
            if (!t.isEmpty())
                tokens.add(t);
        if (tokens.size() == 2)
            return new String[]{tokens.get(0), tokens.get(1)};
        return null;
    }

    private static final class Part {
        final double value;
        /** 'N', 'S', 'E' or 'W'; 0 when there was no letter. */
        final char hemisphere;

        Part(double value, char hemisphere) {
            this.value = value;
            this.hemisphere = hemisphere;
        }
    }

    /**
     * Degrees, possibly minutes and seconds, of one coordinate (at most one letter of the hemisphere and at most one
     * sign, never both).
     */
    private static Part parsePart(String raw) {
        char hemisphere = 0;
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if ("NSEW".indexOf(c) >= 0) {
                if (hemisphere != 0)
                    return null;
                hemisphere = c;
            } else {
                body.append(c);
            }
        }
        Matcher m = PART.matcher(trim(body.toString(), ",;"));
        if (!m.matches())
            return null;

        String degreesText = m.group(2);
        double value = number(degreesText);
        String minutesText = m.group(3);
        if (minutesText != null) {
            // The minutes may have decimals only when no seconds follow; the degrees are whole then.
            if (!isWhole(degreesText))
                return null;
            double minutes = number(minutesText);
            if (minutes >= 60)
                return null;
            value += minutes / 60;
            String secondsText = m.group(4);
            if (secondsText != null) {
                if (!isWhole(minutesText))
                    return null;
                double seconds = number(secondsText);
                if (seconds >= 60)
                    return null;
                value += seconds / 3600;
            }
        }
        boolean minus = "-".equals(m.group(1));
        if (minus && hemisphere != 0)
            return null;
        if (minus || hemisphere == 'S' || hemisphere == 'W')
            value = -value;
        return new Part(value, hemisphere);
    }

    private static double number(String s) {
        return Double.parseDouble(s.replace(',', '.'));
    }

    private static boolean isWhole(String s) {
        return s.indexOf('.') < 0 && s.indexOf(',') < 0;
    }

    // ---------------------------------------------------------------- the button next to the field

    /** What the button next to the GPS field does, according to what is in the field. */
    public static final class FieldAction {
        public static final int LOCATE = 0;
        public static final int OPEN_MAP = 1;
        public static final int UNREADABLE = 2;

        /** {@link #LOCATE}: the field is empty, find the current position and fill it in. */
        public final int kind;
        /** For {@link #OPEN_MAP}: the position to show. */
        public final GPSCoordinate coordinate;

        private FieldAction(int kind, GPSCoordinate coordinate) {
            this.kind = kind;
            this.coordinate = coordinate;
        }

        public static FieldAction forText(String text) {
            String trimmed = text == null ? "" : trim(text, "");
            if (trimmed.isEmpty())
                return new FieldAction(LOCATE, null);
            GPSCoordinate c = parse(trimmed);
            if (c != null)
                return new FieldAction(OPEN_MAP, c);
            return new FieldAction(UNREADABLE, null);
        }
    }
}
