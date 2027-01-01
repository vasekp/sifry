package cz.absolutno.sifry.kody;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.zxing.common.BitMatrix;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Every code that is created is read back (the codes made here are read by the library, so one checks the other). */
public class CodecTest {

    static final int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF;

    static GreyImage image(CodeDrawing d, int scale) {
        return GreyImage.ofColors(d.pixels(scale, BLACK, WHITE), d.width() * scale, d.height() * scale);
    }

    static CodeDrawing make(String text, CodeType type) {
        return make(text, type, QrCorrection.M);
    }

    static CodeDrawing make(String text, CodeType type, QrCorrection correction) {
        try {
            return CodeEncoder.encode(text, type, correction);
        } catch (CodeException e) {
            throw new AssertionError(type + " " + text + ": " + e.getMessage());
        }
    }

    static List<String> texts(List<ReadCode> codes) {
        List<String> r = new ArrayList<>();
        for (ReadCode c : codes)
            r.add(c.type.title + " " + c.content());
        return r;
    }

    static ReadCode read(String name, GreyImage image, CodeType type, String text) {
        List<ReadCode> codes = CodeReader.read(image);
        assertEquals(name, Collections.singletonList(type.title + " " + text), texts(codes));
        return codes.get(0);
    }

    private static ReadCode read(CodeDrawing d, CodeType type) {
        return read(type.title, image(d, 4), type, d.content);
    }

    static String sampleText(CodeType type) {
        switch (type) {
            case EAN_13:
                return "859402100105";
            case EAN_8:
                return "1234567";
            case UPC_A:
                return "03600029145";
            case UPC_E:
            case ITF:
                return "123456";
            case CODABAR:
                return "12-34";
            default:
                return "AHOJ 42";
        }
    }

    // ---------------------------------------------------------------- creating and reading

    @Test
    public void everyKindIsReadBack() {
        for (CodeType type : CodeType.CREATABLE) {
            CodeDrawing d = make(sampleText(type), type);
            ReadCode code = read(d, type);
            assertFalse(type.title, code.inverted);
            if (type.matrix && type != CodeType.PDF417) {
                assertEquals(type.title, d.columns, code.columns);
                assertEquals(type.title, d.rows, code.rows);
            }
        }
    }

    /** The examples in the Reference are real codes, also the finished pictures and those with the longer bars. */
    @Test
    public void samplesAreReadable() throws CodeException {
        assertEquals(16, CodeSample.all().size());
        Set<CodeType> created = new HashSet<>();
        for (CodeSample sample : CodeSample.all()) {
            if (sample.type.isCreatable()) {
                created.add(sample.type);
                assertEquals(sample.text, CodeEncoder.encode(sample.text, sample.type, QrCorrection.M).content);
            }
            assertTrue(CodeSample.isSample(sample.text));
            if (sample.type.isReadable())
                read(sample.type.title, image(sample.drawing, 4), sample.type, sample.text);
            else
                assertEquals("only the kinds the app does not read", CodeType.MICRO_QR, sample.type);
        }
        assertEquals(new HashSet<>(CodeType.CREATABLE), created);
    }

    /** What the app cannot create is at the bottom, and what it cannot even read is the last. */
    @Test
    public void kindsForInformationAreLast() {
        for (CodeSample sample : CodeSample.MATRIX)
            assertTrue(sample.type.title, sample.type.isCreatable());
        for (CodeSample sample : CodeSample.BARS)
            assertTrue(sample.type.title, sample.type.isCreatable());
        boolean readable = true;
        for (CodeSample sample : CodeSample.INFO_ONLY) {
            assertFalse(sample.type.title, sample.type.isCreatable());
            assertTrue(sample.type.title, readable || !sample.type.isReadable());
            readable = sample.type.isReadable();
        }
        assertFalse(readable);
    }

    @Test
    public void accentsAndLongTexts() {
        for (String text : new String[]{"Příliš žluťoučký kůň", "š", "🙂 A"})
            for (CodeType type : new CodeType[]{CodeType.QR, CodeType.AZTEC, CodeType.DATA_MATRIX, CodeType.PDF417})
                read(make(text, type), type);
        for (QrCorrection c : QrCorrection.values())
            assertEquals(c, read(make("Příliš žluťoučký kůň", CodeType.QR, c), CodeType.QR).correction);
        // Each size of Data Matrix, also those of more parts and blocks of the correction.
        for (int length : new int[]{1, 3, 5, 8, 12, 18, 22, 30, 36, 44, 62, 86, 114, 144, 174, 204, 280, 368, 456, 576, 696, 816, 1050, 1304}) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < length; i++)
                sb.append((char) (65 + (i * 7 + i / 26) % 26));
            read(make(sb.toString(), CodeType.DATA_MATRIX), CodeType.DATA_MATRIX);
        }
        for (CodeType type : new CodeType[]{CodeType.QR, CodeType.AZTEC, CodeType.PDF417, CodeType.DATA_MATRIX}) {
            assertMistake(repeat("a", 5000), type, CodeException.Reason.TOO_LONG, "", 0);
            assertMistake(repeat("ž", 5000), type, CodeException.Reason.TOO_LONG, "", 0);
            read(make(repeat("Aa1 ", 100), type), type);
        }
        assertMistake(repeat("a", 1305), CodeType.DATA_MATRIX, CodeException.Reason.TOO_LONG, "", 0);
    }

    private static String repeat(String s, int times) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < times; i++)
            sb.append(s);
        return sb.toString();
    }

    @Test
    public void alphabetsOfBarcodes() {
        for (int start = 33; start < 127; start += 20) {
            StringBuilder part = new StringBuilder();
            for (int c = start; c < Math.min(start + 20, 127); c++)
                part.append((char) c);
            read(make(part.toString(), CodeType.CODE_128), CodeType.CODE_128);
            // The library mixes up the grave accent and the at sign.
            read(make(part.toString().replace("`", ""), CodeType.CODE_93), CodeType.CODE_93);
        }
        for (String text : new String[]{"12", "123", "ab12345", "x1234567y", "12ab", "123456a"})
            read(make(text, CodeType.CODE_128), CodeType.CODE_128);
        assertEquals("AHOJ $+%/.-", read(make("Ahoj $+%/.-", CodeType.CODE_39), CodeType.CODE_39).text);
        for (int first = 0; first < 10; first++) {
            CodeDrawing ean = make(first + "23456789012", CodeType.EAN_13);
            read("EAN " + first, image(ean, 4), first == 0 ? CodeType.UPC_A : CodeType.EAN_13, first == 0 ? ean.content.substring(1) : ean.content);
            read(make("12345" + first, CodeType.UPC_E), CodeType.UPC_E);
        }
        assertEquals("11234562", read(make("1123456", CodeType.UPC_E), CodeType.UPC_E).text);
        for (String digits : new String[]{"1234", "00000000", "9876543210", "123456789012345678"})
            read(make(digits, CodeType.ITF), CodeType.ITF);
    }

    @Test
    public void contentIsCompleted() {
        assertEquals("8594021001051", make("859-4021 001051", CodeType.EAN_13).content);
        assertEquals("0123", make("123", CodeType.ITF).content);
        assertEquals("A12A", make("12", CodeType.CODABAR).content);
        assertEquals("B12C", make("b12c", CodeType.CODABAR).content);
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5, 0, 0, 0, 0, 6}, CodeEncoder.upcADigits(new int[]{0, 1, 2, 3, 4, 5, 6}));
        assertArrayEquals(new int[]{0, 1, 2, 2, 0, 0, 0, 0, 3, 4, 5}, CodeEncoder.upcADigits(new int[]{0, 1, 2, 3, 4, 5, 2}));
    }

    private static void assertMistake(String text, CodeType type, CodeException.Reason reason, String characters, int expected) {
        try {
            CodeEncoder.encode(text, type, QrCorrection.M);
            fail(type + " " + text);
        } catch (CodeException e) {
            assertEquals(text, reason, e.reason);
            assertEquals(text, characters, e.characters);
            assertEquals(text, expected, e.expected);
        }
    }

    @Test
    public void mistakesAreExplained() {
        CodeException.Reason wrong = CodeException.Reason.CHARACTERS;
        assertMistake("123", CodeType.EAN_13, CodeException.Reason.LENGTH, "", 0);
        assertMistake("8594021001052", CodeType.EAN_13, CodeException.Reason.CHECK_DIGIT, "", 1);
        assertMistake("85a4b21a0105", CodeType.EAN_13, wrong, "ab", 0);
        assertMistake("91234567", CodeType.UPC_E, CodeException.Reason.LENGTH, "", 0);
        assertMistake("-", CodeType.ITF, CodeException.Reason.LENGTH, "", 0);
        assertMistake("čau č🙂", CodeType.CODE_128, wrong, "č🙂", 0);
        assertMistake("a#b#", CodeType.CODE_39, wrong, "#", 0);
        assertMistake("1x2", CodeType.CODABAR, wrong, "X", 0);
        assertMistake("žába", CodeType.CODE_93, wrong, "žá", 0);
        assertMistake(repeat("1", 81), CodeType.CODE_128, CodeException.Reason.TOO_LONG, "", 0);
    }

    /** The example of the standard ISO/IEC 16022 (the text "123456"): the words of the data and of the correction. */
    @Test
    public void correctionOfDataMatrixMatchesTheStandard() {
        assertArrayEquals(new int[]{142, 164, 186}, DataMatrix.codewords("123456"));
        assertArrayEquals(new int[]{114, 25, 5, 88, 102}, DataMatrix.reedSolomon(new int[]{142, 164, 186}, 5));
    }

    /** The mask is told right for all of them (the code of the team games says which one it has chosen). */
    @Test
    public void detailsOfQr() {
        ReadCode code = read(make("AŽ", CodeType.QR, QrCorrection.H), CodeType.QR);
        assertEquals(1, code.version);
        assertEquals(21, code.columns);
        assertEquals(QrCorrection.H, code.correction);
        assertTrue(code.mask >= 0 && code.mask < 8);
        assertNotNull(code.raw);
        for (int mask = 0; mask < 8; mask++) {
            int rest = mask;
            for (int i = 0; i < 10; i++)
                rest = rest << 1 ^ (rest >> 9) * 0x537;
            int bits = (mask << 10 | rest) ^ 0x5412;
            BitMatrix matrix = new BitMatrix(21);
            for (int i = 0; i < 15; i++)
                if ((bits >> i & 1) == 1)
                    matrix.set(i < 8 ? 8 : i == 8 ? 7 : 14 - i, i < 6 ? i : i < 8 ? i + 1 : 8);
            matrix.flip(8, 3); // a damaged place does not matter
            assertEquals(mask, CodeReader.mask(matrix, false));
        }
    }

    @Test
    public void bytesWithoutATextAreData() {
        // A QR code of three bytes that are no text.
        ReadCode code = new ReadCode(CodeType.QR, null);
        code.data = new byte[]{0, (byte) 0xFF, 0x1B};
        assertEquals("00 FF 1B", code.content());
        ReadCode read = CodeReader.read(image(make("\u0001\u0002\u0003", CodeType.DATA_MATRIX), 5)).get(0);
        assertEquals("01 02 03", read.content());
        assertEquals(null, read.text);
        assertEquals("žluť", CodeReader.repaired("Å¾luÅ¥"));
        assertEquals("ahoj", CodeReader.repaired("ahoj"));
        assertEquals("café", CodeReader.repaired("café"));
    }

    @Test
    public void svgOfASmallDrawing() {
        CodeDrawing d = new CodeDrawing(3, 2, new boolean[]{true, true, false, false, false, true}, 2, 1, "");
        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"50\" height=\"60\" viewBox=\"0 0 5 6\" shape-rendering=\"crispEdges\">\n"
                + "<path fill=\"#fff\" d=\"M0 0h5v6h-5z\"/>\n"
                + "<path fill=\"#000\" d=\"M1 1h2v2h-2zM3 3h1v2h-1z\"/>\n</svg>\n", d.svg(10));
    }

    /** The rectangles of the vector cover just the modules that are dark in the picture. */
    @Test
    public void svgMatchesThePictureOfEveryType() {
        for (CodeType type : CodeType.CREATABLE) {
            CodeDrawing d = make(sampleText(type), type);
            int w = d.width(), h = d.height();
            int[] cells = new int[w * h];
            Arrays.fill(cells, WHITE);
            String svg = d.svg(1), start = "fill=\"#000\" d=\"";
            String path = svg.substring(svg.indexOf(start) + start.length(), svg.lastIndexOf("\"/>"));
            for (String rectangle : path.split("z")) {
                String[] n = rectangle.substring(1).split("[ hv-]+");
                int x = Integer.parseInt(n[0]), y = Integer.parseInt(n[1]), width = Integer.parseInt(n[2]), height = Integer.parseInt(n[3]);
                assertEquals(n[2], n[4]);
                for (int row = y; row < y + height; row++)
                    Arrays.fill(cells, row * w + x, row * w + x + width, BLACK);
            }
            assertArrayEquals(type.title, d.pixels(1, BLACK, WHITE), cells);
        }
    }

    @Test
    public void vectorIsNamedAfterTheType() {
        KodyModel model = new KodyModel();
        assertNull(model.vector());
        model.set("AHOJ", CodeType.CODE_128, QrCorrection.M);
        assertEquals("Code 128", model.vector().name);
        assertEquals(model.drawing().svg(model.drawing().scale(1000)), model.vector().svg);
    }
}
