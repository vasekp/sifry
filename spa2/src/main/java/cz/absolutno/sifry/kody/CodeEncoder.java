package cz.absolutno.sifry.kody;

import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.aztec.encoder.AztecCode;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.pdf417.encoder.PDF417;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Creating codes. QR, Aztec and PDF417 are computed by the ZXing library, the others here: the library refuses some texts
 * that can be written, and it does not say what is wrong with those that cannot. The same as in the iOS app.
 */
final class CodeEncoder {

    /** A longer barcode would fit neither the display nor the picture of a camera. */
    static final int MAX_BAR_CHARACTERS = 80;
    static final Charset UTF_8 = Charset.forName("UTF-8");

    private CodeEncoder() {
    }

    static CodeDrawing encode(String text, CodeType type, QrCorrection correction) throws CodeException {
        switch (type) {
            case QR:
                return qr(text, correction);
            case AZTEC:
                return aztec(text);
            case PDF417:
                return pdf417(text);
            case DATA_MATRIX:
                return DataMatrix.encode(text);
            case CODE_128:
                return code128(text);
            case CODE_39:
                return code39(text);
            case CODE_93:
                return code93(text);
            case EAN_13:
                return ean13(checked(text, 12));
            case EAN_8:
                return ean8(checked(text, 7));
            case UPC_A:
                return upcA(checked(text, 11));
            case UPC_E:
                return upcE(text);
            case ITF:
                return itf(text);
            case CODABAR:
                return codabar(text);
            default:
                throw new IllegalArgumentException(type + " can only be read");
        }
    }

    // ---------------------------------------------------------------- the library

    private static boolean isAscii(String text) {
        for (int i = 0; i < text.length(); i++)
            if (text.charAt(i) > 127)
                return false;
        return true;
    }

    private static CodeDrawing qr(String text, QrCorrection correction) throws CodeException {
        // The code says that the text is in UTF-8, but only when it matters: older readers do not know it.
        Map<EncodeHintType, ?> hints = isAscii(text) ? null : Collections.singletonMap(EncodeHintType.CHARACTER_SET, "UTF-8");
        ByteMatrix made;
        try {
            made = Encoder.encode(text, ErrorCorrectionLevel.valueOf(correction.name()), hints).getMatrix();
        } catch (WriterException e) {
            throw CodeException.tooLong();
        }
        boolean[] dark = new boolean[made.getWidth() * made.getHeight()];
        for (int i = 0; i < dark.length; i++)
            dark[i] = made.get(i % made.getWidth(), i / made.getWidth()) == 1;
        return new CodeDrawing(made.getWidth(), made.getHeight(), dark, 1, 4, text);
    }

    private static CodeDrawing aztec(String text) throws CodeException {
        BitMatrix made;
        try {
            made = com.google.zxing.aztec.encoder.Encoder.encode(text.getBytes(UTF_8), 23, 0).getMatrix();
        } catch (IllegalArgumentException e) {
            throw CodeException.tooLong();
        }
        boolean[] dark = new boolean[made.getWidth() * made.getHeight()];
        for (int i = 0; i < dark.length; i++)
            dark[i] = made.get(i % made.getWidth(), i / made.getWidth());
        return new CodeDrawing(made.getWidth(), made.getHeight(), dark, 1, 2, text);
    }

    private static CodeDrawing pdf417(String text) throws CodeException {
        PDF417 code = new PDF417();
        String written = text;
        if (text.codePointCount(0, text.length()) < text.length())
            // The library cannot write these characters (such as emoji), so it gets their bytes one after another.
            written = new String(text.getBytes(UTF_8), Charset.forName("ISO-8859-1"));
        else if (!isAscii(text))
            code.setEncoding(UTF_8);
        int length = text.getBytes(UTF_8).length;
        byte[][] rows;
        try {
            code.generateBarcodeLogic(written, length <= 60 ? 2 : length <= 250 ? 3 : length <= 500 ? 4 : 5);
            rows = code.getBarcodeMatrix().getMatrix();
        } catch (WriterException e) {
            throw CodeException.tooLong();
        }
        int columns = rows[0].length;
        boolean[] dark = new boolean[columns * rows.length];
        for (int i = 0; i < dark.length; i++)
            dark[i] = rows[rows.length - 1 - i / columns][i % columns] == 1; // the library has it upside down
        return new CodeDrawing(columns, rows.length, dark, 3, 4, text);
    }

    // ---------------------------------------------------------------- EAN and UPC

    /** The check digit of EAN, UPC and ITF-14: the weights 3 and 1 take turns from the end. */
    static int checkDigit(int[] digits, int count) {
        int sum = 0;
        for (int i = 0; i < count; i++)
            sum += digits[count - 1 - i] * (i % 2 == 0 ? 3 : 1);
        return (10 - sum % 10) % 10;
    }

    /** The digits of the text; the spaces and hyphens written in numbers for clarity are left out. */
    private static int[] digits(String text) throws CodeException {
        StringBuilder clean = new StringBuilder(), wrong = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (c >= '0' && c <= '9')
                clean.append((char) c);
            else if (c != ' ' && c != '-')
                wrong.appendCodePoint(c);
        }
        if (wrong.length() > 0)
            throw CodeException.characters(unique(wrong.toString()));
        int[] digits = new int[clean.length()];
        for (int i = 0; i < digits.length; i++)
            digits[i] = clean.charAt(i) - '0';
        return digits;
    }

    /** {@code length} digits get their check digit; when it is there already, it is checked. */
    private static int[] checked(String text, int length) throws CodeException {
        int[] given = digits(text);
        if (given.length != length && given.length != length + 1)
            throw CodeException.length();
        int expected = checkDigit(given, length);
        if (given.length == length)
            return with(given, expected);
        if (given[length] != expected)
            throw CodeException.checkDigit(expected);
        return given;
    }

    private static int[] with(int[] digits, int last) {
        int[] out = new int[digits.length + 1];
        System.arraycopy(digits, 0, out, 0, digits.length);
        out[digits.length] = last;
        return out;
    }

    private static final String[] EAN_LEFT = {"0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011"};
    /** The first digit of EAN-13 has no bars: it is told by how two forms (G is the other one) of the left six digits take turns. */
    private static final String[] EAN_PARITY = {"LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL"};
    private static final String[] UPC_E_PARITY = {"GGGLLL", "GGLGLL", "GGLLGL", "GGLLLG", "GLGGLL", "GLLGGL", "GLLLGG", "GLGLGL", "GLGLLG", "GLLGLG"};

    /** Bars being put together. */
    private static final class Bars {
        private final List<Boolean> list = new ArrayList<>();

        Bars add(String modules) {
            for (int i = 0; i < modules.length(); i++)
                list.add(modules.charAt(i) == '1');
            return this;
        }

        /** Bars and spaces of the given widths in turns, a bar first. */
        void widths(int... widths) {
            for (int i = 0; i < widths.length; i++)
                for (int k = 0; k < widths[i]; k++)
                    list.add(i % 2 == 0);
        }

        /** A character of {@code count} bars and spaces; a one in the {@code pattern} means a wide one. */
        void narrowAndWide(int pattern, int count) {
            int[] widths = new int[count];
            for (int i = 0; i < count; i++)
                widths[i] = (pattern >> (count - 1 - i) & 1) == 1 ? 3 : 1;
            widths(widths);
        }

        void ean(int digit, char form) {
            String left = EAN_LEFT[digit];
            for (int i = 0; i < 7; i++)
                list.add(form == 'L' ? left.charAt(i) == '1' : form == 'R' ? left.charAt(i) == '0' : left.charAt(6 - i) == '0');
        }

        CodeDrawing drawing(int quiet, String content) {
            boolean[] bars = new boolean[list.size()];
            for (int i = 0; i < bars.length; i++)
                bars[i] = list.get(i);
            return CodeDrawing.bars(bars, quiet, content);
        }
    }

    private static String text(int[] digits) {
        StringBuilder sb = new StringBuilder();
        for (int d : digits)
            sb.append(d);
        return sb.toString();
    }

    private static CodeDrawing ean13(int[] d) {
        return ean13(d, text(d));
    }

    private static CodeDrawing ean13(int[] d, String content) {
        Bars bars = new Bars().add("101");
        for (int i = 1; i <= 6; i++)
            bars.ean(d[i], EAN_PARITY[d[0]].charAt(i - 1));
        bars.add("01010");
        for (int i = 7; i <= 12; i++)
            bars.ean(d[i], 'R');
        return bars.add("101").drawing(11, content);
    }

    private static CodeDrawing ean8(int[] d) {
        Bars bars = new Bars().add("101");
        for (int i = 0; i < 4; i++)
            bars.ean(d[i], 'L');
        bars.add("01010");
        for (int i = 4; i < 8; i++)
            bars.ean(d[i], 'R');
        return bars.add("101").drawing(10, text(d));
    }

    /** UPC-A has the same bars as EAN-13 with a zero at the start. */
    private static CodeDrawing upcA(int[] d) {
        int[] same = new int[13];
        System.arraycopy(d, 0, same, 1, 12);
        return ean13(same, text(d));
    }

    /** A shortened UPC-A: six digits, a 0 or 1 may be before them and the check digit after them. */
    private static CodeDrawing upcE(String text) throws CodeException {
        int[] d = digits(text);
        if (d.length == 6) {
            int[] longer = new int[7];
            System.arraycopy(d, 0, longer, 1, 6);
            d = longer;
        }
        if (d.length != 7 && d.length != 8 || d[0] > 1)
            throw CodeException.length();
        int expected = checkDigit(upcADigits(d), 11);
        if (d.length == 7)
            d = with(d, expected);
        else if (d[7] != expected)
            throw CodeException.checkDigit(expected);
        Bars bars = new Bars().add("101");
        for (int i = 1; i <= 6; i++) {
            char form = UPC_E_PARITY[expected].charAt(i - 1);
            bars.ean(d[i], d[0] == 0 ? form : form == 'G' ? 'L' : 'G');
        }
        return bars.add("010101").drawing(10, text(d));
    }

    /** The eleven digits of UPC-A from which a UPC-E (its first seven digits) was made by leaving out zeros. */
    static int[] upcADigits(int[] d) {
        switch (d[6]) {
            case 0:
            case 1:
            case 2:
                return new int[]{d[0], d[1], d[2], d[6], 0, 0, 0, 0, d[3], d[4], d[5]};
            case 3:
                return new int[]{d[0], d[1], d[2], d[3], 0, 0, 0, 0, 0, d[4], d[5]};
            case 4:
                return new int[]{d[0], d[1], d[2], d[3], d[4], 0, 0, 0, 0, 0, d[5]};
            default:
                return new int[]{d[0], d[1], d[2], d[3], d[4], d[5], 0, 0, 0, 0, d[6]};
        }
    }

    // ---------------------------------------------------------------- codes of narrow and wide bars

    /** Characters of the text that are not in the {@code alphabet} are a mistake. */
    private static void check(String text, String alphabet) throws CodeException {
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (alphabet.indexOf(c) < 0)
                wrong.appendCodePoint(c);
        }
        if (wrong.length() > 0)
            throw CodeException.characters(unique(wrong.toString()));
    }

    private static void checkLength(int length) throws CodeException {
        if (length > MAX_BAR_CHARACTERS)
            throw CodeException.tooLong();
    }

    /** Every character once, in the order they appear. */
    static String unique(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (sb.indexOf(new String(Character.toChars(c))) < 0)
                sb.appendCodePoint(c);
        }
        return sb.toString();
    }

    private static final String CODE_39 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%";
    private static final int[] CODE_39_PATTERNS = {
            0x034, 0x121, 0x061, 0x160, 0x031, 0x130, 0x070, 0x025, 0x124, 0x064,
            0x109, 0x049, 0x148, 0x019, 0x118, 0x058, 0x00D, 0x10C, 0x04C, 0x01C, 0x103, 0x043, 0x142,
            0x013, 0x112, 0x052, 0x007, 0x106, 0x046, 0x016, 0x181, 0x0C1, 0x1C0, 0x091, 0x190, 0x0D0,
            0x085, 0x184, 0x0C4, 0x0A8, 0x0A2, 0x08A, 0x02A,
    };
    private static final int CODE_39_STOP = 0x094;

    /** Code 39 has no small letters: they are written as capitals. */
    private static CodeDrawing code39(String text) throws CodeException {
        String upper = text.toUpperCase(Locale.ROOT);
        check(upper, CODE_39);
        checkLength(upper.length());
        Bars bars = new Bars();
        bars.narrowAndWide(CODE_39_STOP, 9);
        for (int i = 0; i < upper.length(); i++) {
            bars.add("0");
            bars.narrowAndWide(CODE_39_PATTERNS[CODE_39.indexOf(upper.charAt(i))], 9);
        }
        bars.add("0");
        bars.narrowAndWide(CODE_39_STOP, 9);
        return bars.drawing(10, upper);
    }

    private static final String CODABAR = "0123456789-$:/.+ABCD";
    private static final int[] CODABAR_PATTERNS = {
            0x003, 0x006, 0x009, 0x060, 0x012, 0x042, 0x021, 0x024, 0x030, 0x048,
            0x00C, 0x018, 0x045, 0x051, 0x054, 0x015, 0x01A, 0x029, 0x00B, 0x00E,
    };

    private static boolean isCodabarMark(char c) {
        return c >= 'A' && c <= 'D';
    }

    /** Codabar starts and ends with a letter from A to D; when they are missing, A is added. */
    private static CodeDrawing codabar(String text) throws CodeException {
        String full = text.toUpperCase(Locale.ROOT);
        if (full.length() < 2 || !isCodabarMark(full.charAt(0)) || !isCodabarMark(full.charAt(full.length() - 1)))
            full = "A" + full + "A";
        check(full.substring(1, full.length() - 1), CODABAR.substring(0, CODABAR.length() - 4));
        checkLength(full.length());
        Bars bars = new Bars();
        for (int i = 0; i < full.length(); i++) {
            if (i > 0)
                bars.add("0");
            bars.narrowAndWide(CODABAR_PATTERNS[CODABAR.indexOf(full.charAt(i))], 7);
        }
        return bars.drawing(10, full);
    }

    private static final int[][] ITF_WIDE = {{2, 3}, {0, 4}, {1, 4}, {0, 1}, {2, 4}, {0, 2}, {1, 2}, {3, 4}, {0, 3}, {1, 3}};

    private static int itfWidth(int digit, int element) {
        return ITF_WIDE[digit][0] == element || ITF_WIDE[digit][1] == element ? 3 : 1;
    }

    /** The digits are in pairs (one in the bars, the other in the spaces): an odd number of them gets a zero at the start. */
    private static CodeDrawing itf(String text) throws CodeException {
        int[] d = digits(text);
        if (d.length == 0)
            throw CodeException.length();
        checkLength(d.length);
        if (d.length % 2 == 1) {
            int[] longer = new int[d.length + 1];
            System.arraycopy(d, 0, longer, 1, d.length);
            d = longer;
        }
        Bars bars = new Bars();
        bars.widths(1, 1, 1, 1);
        for (int i = 0; i < d.length; i += 2)
            for (int element = 0; element < 5; element++)
                bars.widths(itfWidth(d[i], element), itfWidth(d[i + 1], element));
        bars.widths(3, 1, 1);
        return bars.drawing(10, text(d));
    }

    // ---------------------------------------------------------------- Code 93

    /** {@code abcd} are the four control characters that change the meaning of the letter after them. */
    private static final String CODE_93 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%abcd";
    private static final int[] CODE_93_PATTERNS = {
            0x114, 0x148, 0x144, 0x142, 0x128, 0x124, 0x122, 0x150, 0x112, 0x10A,
            0x1A8, 0x1A4, 0x1A2, 0x194, 0x192, 0x18A, 0x168, 0x164, 0x162, 0x134, 0x11A, 0x158, 0x14C,
            0x146, 0x12C, 0x116, 0x1B4, 0x1B2, 0x1AC, 0x1A6, 0x196, 0x19A, 0x16C, 0x166, 0x136, 0x13A,
            0x12E, 0x1D4, 0x1D2, 0x1CA, 0x16E, 0x176, 0x1AE, 0x126, 0x1DA, 0x1D6, 0x132,
    };
    private static final int CODE_93_STOP = 0x15E;

    /** An ASCII character as one or two characters of Code 93; null when it cannot be written. */
    private static String code93Symbols(int c) {
        if (c < 'a' && CODE_93.indexOf(c) >= 0)
            return String.valueOf((char) c);
        if (c >= 33 && c <= 44)
            return "c" + (char) ('A' + c - 33);
        if (c == 58)
            return "cZ";
        if (c >= 59 && c <= 63)
            return "b" + (char) ('F' + c - 59);
        if (c == 64)
            return "bV";
        if (c >= 91 && c <= 95)
            return "b" + (char) ('K' + c - 91);
        if (c == 96)
            return "bW";
        if (c >= 97 && c <= 122)
            return "d" + (char) ('A' + c - 97);
        if (c >= 123 && c <= 126)
            return "b" + (char) ('P' + c - 123);
        return null;
    }

    private static CodeDrawing code93(String text) throws CodeException {
        StringBuilder symbols = new StringBuilder(), wrong = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            String s = code93Symbols(c);
            if (s == null)
                wrong.appendCodePoint(c);
            else
                symbols.append(s);
        }
        if (wrong.length() > 0)
            throw CodeException.characters(unique(wrong.toString()));
        checkLength(symbols.length());
        for (int limit = 20; limit >= 15; limit -= 5) {
            int sum = 0, count = symbols.length();
            for (int i = 0; i < count; i++)
                sum += CODE_93.indexOf(symbols.charAt(count - 1 - i)) * (i % limit + 1);
            symbols.append(CODE_93.charAt(sum % 47));
        }
        Bars bars = new Bars();
        bars.add(nineBits(CODE_93_STOP));
        for (int i = 0; i < symbols.length(); i++)
            bars.add(nineBits(CODE_93_PATTERNS[CODE_93.indexOf(symbols.charAt(i))]));
        bars.add(nineBits(CODE_93_STOP)).add("1");
        return bars.drawing(10, text);
    }

    private static String nineBits(int pattern) {
        return Integer.toBinaryString(1 << 9 | pattern).substring(1);
    }

    // ---------------------------------------------------------------- Code 128

    private static final String[] CODE_128_WIDTHS = (""
            + "212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 112232 122132 122231 113222 123122 "
            + "123221 223211 221132 221231 213212 223112 312131 311222 321122 321221 312212 322112 322211 212123 212321 232121 111323 "
            + "131123 131321 112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121 313121 211331 231131 "
            + "213113 213311 213131 311123 311321 331121 312113 312311 332111 314111 221411 431111 111224 111422 121124 121421 141122 "
            + "141221 112214 112412 122114 122411 142112 142211 241211 221114 413111 241112 134111 111242 121142 121241 114212 124112 "
            + "124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 114311 411113 411311 113141 114131 311141 "
            + "411131 211412 211214 211232 2331112").split(" ");

    private static int digitRun(String text, int from) {
        int i = from;
        while (i < text.length() && text.charAt(i) >= '0' && text.charAt(i) <= '9')
            i++;
        return i - from;
    }

    /** The text is written in the set B (a character = a pattern), longer runs of digits in the set C (a pair = a pattern). */
    private static CodeDrawing code128(String text) throws CodeException {
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (c < 32 || c > 126)
                wrong.appendCodePoint(c);
        }
        if (wrong.length() > 0)
            throw CodeException.characters(unique(wrong.toString()));
        checkLength(text.length());
        final int toC = 99, toB = 100, startB = 104, startC = 105, stop = 106;
        List<Integer> values = new ArrayList<>();
        boolean pairs = false;
        int i = 0, count = text.length();
        while (i < count) {
            int run = digitRun(text, i);
            if (!pairs) {
                // Changing to C costs a pattern and going back another, so it pays only with a longer run.
                boolean atEdge = i == 0 || i + run == count;
                if (run >= (atEdge ? 4 : 6) || run == 2 && count == 2) {
                    if (run % 2 == 1 && i > 0) // the odd digit before the change yet
                        values.add(text.charAt(i++) - 32);
                    values.add(values.isEmpty() ? startC : toC);
                    pairs = true;
                } else {
                    if (values.isEmpty())
                        values.add(startB);
                    values.add(text.charAt(i++) - 32);
                }
            } else if (run >= 2) {
                values.add((text.charAt(i) - '0') * 10 + text.charAt(i + 1) - '0');
                i += 2;
            } else {
                values.add(toB);
                pairs = false;
                values.add(text.charAt(i++) - 32);
            }
        }
        if (values.isEmpty())
            values.add(startB);
        int sum = 0;
        for (int k = 0; k < values.size(); k++)
            sum += values.get(k) * Math.max(k, 1);
        values.add(sum % 103);
        values.add(stop);
        Bars bars = new Bars();
        for (int value : values) {
            String pattern = CODE_128_WIDTHS[value];
            int[] widths = new int[pattern.length()];
            for (int k = 0; k < widths.length; k++)
                widths[k] = pattern.charAt(k) - '0';
            bars.widths(widths);
        }
        return bars.drawing(10, text);
    }
}
