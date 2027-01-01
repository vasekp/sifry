package cz.absolutno.sifry.zapisnik;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Base64: the standard form (in the JSON of the server) and the form for addresses ({@code -} and {@code _}, without
 * {@code =} at the end). The class of Java needs Android 8 and that of Android does not run in the tests on the computer.
 */
final class Base64Text {

    private static final String STANDARD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    private static final String URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";

    private Base64Text() {
    }

    static String encode(byte[] data) {
        return encode(data, STANDARD, true);
    }

    static String encodeUrl(byte[] data) {
        return encode(data, URL, false);
    }

    private static String encode(byte[] data, String alphabet, boolean padding) {
        StringBuilder sb = new StringBuilder((data.length + 2) / 3 * 4);
        for (int i = 0; i < data.length; i += 3) {
            int left = data.length - i;
            int bits = (data[i] & 0xFF) << 16 | (left > 1 ? (data[i + 1] & 0xFF) << 8 : 0) | (left > 2 ? data[i + 2] & 0xFF : 0);
            sb.append(alphabet.charAt(bits >> 18)).append(alphabet.charAt(bits >> 12 & 63));
            if (left > 1)
                sb.append(alphabet.charAt(bits >> 6 & 63));
            else if (padding)
                sb.append('=');
            if (left > 2)
                sb.append(alphabet.charAt(bits & 63));
            else if (padding)
                sb.append('=');
        }
        return sb.toString();
    }

    static byte[] decode(String text) throws IOException {
        return decode(text, STANDARD);
    }

    static byte[] decodeUrl(String text) throws IOException {
        return decode(text, URL);
    }

    private static byte[] decode(String text, String alphabet) throws IOException {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '=')
            end--;
        if (end % 4 == 1 || text.length() - end > 2)
            throw new IOException("Bad Base64");
        ByteArrayOutputStream out = new ByteArrayOutputStream(end / 4 * 3 + 3);
        int bits = 0, count = 0;
        for (int i = 0; i < end; i++) {
            int v = alphabet.indexOf(text.charAt(i));
            if (v < 0)
                throw new IOException("Bad Base64");
            bits = bits << 6 | v;
            if (++count == 4) {
                out.write(bits >> 16);
                out.write(bits >> 8);
                out.write(bits);
                bits = 0;
                count = 0;
            }
        }
        if (count == 2) {
            out.write(bits >> 4);
        } else if (count == 3) {
            out.write(bits >> 10);
            out.write(bits >> 2);
        }
        return out.toByteArray();
    }
}
