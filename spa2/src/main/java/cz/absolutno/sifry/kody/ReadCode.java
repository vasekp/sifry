package cz.absolutno.sifry.kody;

import java.io.Serializable;
import java.util.Arrays;
import java.util.regex.Pattern;

/** A code that was read. */
final class ReadCode implements Serializable {

    private static final long serialVersionUID = 1;
    private static final Pattern LINK = Pattern.compile("(?i)https?://([^\\s/?#@]*@)?[^\\s/?#@:]+(:\\d+)?([/?#]\\S*)?");

    final CodeType type;
    /** Null when there is no text in the code, only data. */
    final String text;
    /** The data of a code without a text. */
    byte[] data;
    /** The data as they are written in the code (without the correction); null when the library does not tell them. */
    byte[] raw;
    /** A light code on a dark background. */
    boolean inverted;
    /** The small code on the right of an EAN (the number of a magazine, the price of a book); null for none. */
    String supplement;
    /** 0 = unknown. */
    int columns, rows, version;
    QrCorrection correction;
    /** -1 = unknown. */
    int mask = -1;
    /** The middle in the picture, from 0 to 1 from the left and from the top. */
    float x = 0.5f, y = 0.5f;

    ReadCode(CodeType type, String text) {
        this.type = type;
        this.text = text;
    }

    /** The same one read again, for example from another picture of the camera. */
    boolean isSame(ReadCode other) {
        return type == other.type && (text == null ? other.text == null && Arrays.equals(data, other.data) : text.equals(other.text));
    }

    /** The text, or at least the data in hexadecimal. */
    String content() {
        return text != null ? text : hex(data);
    }

    static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data == null ? new byte[0] : data) {
            if (sb.length() > 0)
                sb.append(' ');
            sb.append(Character.toUpperCase(Character.forDigit(b >> 4 & 0xF, 16))).append(Character.toUpperCase(Character.forDigit(b & 0xF, 16)));
        }
        return sb.toString();
    }

    /** The address of a web page when the whole text is one, otherwise null. */
    String link() {
        String t = text == null ? "" : text.trim();
        return LINK.matcher(t).matches() ? t : null;
    }
}
