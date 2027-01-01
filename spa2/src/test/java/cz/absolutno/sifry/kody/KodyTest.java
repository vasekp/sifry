package cz.absolutno.sifry.kody;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import cz.absolutno.sifry.R;

/** What the component does with the codes. */
public class KodyTest {

    private static ReadCode code(CodeType type, String text) {
        return new ReadCode(type, text);
    }

    private static List<ReadCode> list(ReadCode... codes) {
        return new ArrayList<>(Arrays.asList(codes));
    }

    // ---------------------------------------------------------------- the list

    @Test
    public void newCodesAreOnTopAndTheSameOneOnlyOnce() {
        KodyModel model = new KodyModel();
        final int[] changes = {0};
        model.setListener(new KodyModel.Listener() {
            public void onCodesChanged() {
                changes[0]++;
            }

            public void onNothing(boolean picture) {
            }
        });
        ReadCode a = code(CodeType.QR, "A"), b = code(CodeType.QR, "B"), c = code(CodeType.CODE_39, "A");
        model.add(list(a));
        model.add(list(b, c));
        assertEquals(list(b, c, a), model.codes());
        ReadCode again = code(CodeType.QR, "A");
        model.add(list(again));
        assertEquals(list(again, b, c), model.codes());
        model.remove(b);
        assertEquals(list(again, c), model.codes());
        model.clearCodes();
        assertTrue(model.codes().isEmpty());
        assertEquals(5, changes[0]);
    }

    @Test
    public void dataWithoutATextAreCompared() {
        ReadCode a = code(CodeType.QR, null), b = code(CodeType.QR, null);
        a.data = new byte[]{1, 2};
        b.data = new byte[]{1, 2};
        assertTrue(a.isSame(b));
        b.data = new byte[]{1, 3};
        assertFalse(a.isSame(b));
        assertFalse(a.isSame(code(CodeType.QR, "01 02")));
    }

    /** The camera hands the code over in an intent, and the list survives the end of the process. */
    @Test
    public void codeCanBeStored() throws IOException, ClassNotFoundException {
        ReadCode code = code(CodeType.QR, "Ž");
        code.raw = new byte[]{4, 5};
        code.correction = QrCorrection.H;
        code.mask = 3;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new ObjectOutputStream(out).writeObject(code);
        ReadCode back = (ReadCode) new ObjectInputStream(new ByteArrayInputStream(out.toByteArray())).readObject();
        assertTrue(code.isSame(back));
        assertEquals(QrCorrection.H, back.correction);
        assertEquals(3, back.mask);
        assertEquals("04 05", ReadCode.hex(back.raw));
    }

    // ---------------------------------------------------------------- creating

    @Test
    public void codeFollowsTheText() {
        KodyModel model = new KodyModel();
        assertNull(model.drawing());
        assertTrue(model.set("ahoj", CodeType.QR, QrCorrection.M));
        assertNotNull(model.drawing());
        assertNull(model.differentContent());
        assertFalse(model.set("ahoj", CodeType.QR, QrCorrection.M));
        model.set("ahoj", CodeType.CODE_39, QrCorrection.M);
        assertEquals("AHOJ", model.differentContent());
        model.set("ahoj", CodeType.EAN_13, QrCorrection.M);
        assertNull(model.drawing());
        assertEquals(CodeException.Reason.CHARACTERS, model.error().reason);
        model.set("", CodeType.EAN_13, QrCorrection.M);
        assertNull(model.error());
        assertNull(model.drawing());
    }

    @Test
    public void tryingAKindKeepsTheTextOfThePerson() {
        KodyModel model = new KodyModel();
        CodeSample ean = null, qr = null;
        for (CodeSample s : CodeSample.all()) {
            ean = s.type == CodeType.EAN_13 ? s : ean;
            qr = s.type == CodeType.QR ? s : qr;
        }
        assertNotNull(ean);
        model.tryOut(ean);
        assertEquals(ean.text, model.text());
        assertNotNull(model.drawing());
        model.tryOut(qr); // an example is replaced by another
        assertEquals(CodeType.QR, model.type());
        assertEquals("Absolutno", model.text());
        model.set("moje", CodeType.QR, QrCorrection.L);
        model.tryOut(ean);
        assertEquals("moje", model.text());
        assertEquals(CodeType.EAN_13, model.type());
        assertEquals(QrCorrection.L, model.correction());
        assertNotNull(model.error());
    }

    // ---------------------------------------------------------------- the texts

    /** Instead of the texts of the app: the number of the text and what is put into it. */
    private static final KodyTexts.Strings STRINGS = (id, args) -> id + Arrays.toString(args);

    private static String error(String text, CodeType type) {
        KodyModel model = new KodyModel();
        model.set(text, type, QrCorrection.M);
        return KodyTexts.error(model.error(), type, STRINGS);
    }

    @Test
    public void mistakesAreExplained() {
        assertEquals(R.string.tKodyErrChars + "[Code 39, #]", error("a#", CodeType.CODE_39));
        assertEquals(R.string.tKodyErrDigits + "[EAN-13, 13, 12]", error("123", CodeType.EAN_13));
        assertEquals(R.string.tKodyErrDigits + "[EAN-8, 8, 7]", error("123", CodeType.EAN_8));
        assertEquals(R.string.tKodyErrDigits + "[UPC-A, 12, 11]", error("123", CodeType.UPC_A));
        assertEquals(R.string.tKodyErrUpce + "[]", error("123", CodeType.UPC_E));
        assertEquals(R.string.tKodyErrItf + "[ITF (2/5)]", error("-", CodeType.ITF));
        assertEquals(R.string.tKodyErrCheck + "[1]", error("8594021001052", CodeType.EAN_13));
    }

    private static String fact(ReadCode code, int title) {
        for (KodyTexts.Fact f : KodyTexts.facts(code, new Locale("cs"), STRINGS))
            if (f.title == title)
                return f.value;
        return null;
    }

    @Test
    public void details() {
        ReadCode qr = code(CodeType.QR, "Až");
        qr.columns = qr.rows = 21;
        qr.version = 1;
        qr.mask = 0;
        qr.correction = QrCorrection.Q;
        qr.raw = new byte[]{(byte) 0xEC, 0x11};
        qr.inverted = true;
        List<Integer> titles = new ArrayList<>();
        for (KodyTexts.Fact f : KodyTexts.facts(qr, Locale.ENGLISH, STRINGS))
            titles.add(f.title);
        assertEquals(Arrays.asList(R.string.tKodyCount, R.string.tKodyVersion, R.string.tKodySize, R.string.tKodyCorrection, R.string.tKodyMask,
                R.string.tKodyColours, R.string.tKodyHex, R.string.tKodyRaw), titles);
        assertEquals("2", fact(qr, R.string.tKodyCount));
        assertEquals("21 × 21", fact(qr, R.string.tKodySize));
        assertEquals("Q (25 %)", fact(qr, R.string.tKodyCorrection));
        assertEquals("41 C5 BE", fact(qr, R.string.tKodyHex));
        assertEquals("EC 11", fact(qr, R.string.tKodyRaw));

        ReadCode ean = code(CodeType.EAN_13, "8594021001051");
        ean.supplement = "12";
        assertEquals("1", fact(ean, R.string.tKodyCheckDigit));
        assertEquals("12", fact(ean, R.string.tKodySupplement));
        assertEquals(new Locale("", "CZ").getDisplayCountry(new Locale("cs")), fact(ean, R.string.tKodyPrefix));
        assertEquals(R.string.tKodyBook + "[]", fact(code(CodeType.EAN_13, "9788072603138"), R.string.tKodyPrefix));
        assertEquals(R.string.tKodyMusic + "[]", fact(code(CodeType.EAN_13, "9790260000438"), R.string.tKodyPrefix));
        assertEquals(R.string.tKodyMagazine + "[]", fact(code(CodeType.EAN_13, "9770322788013"), R.string.tKodyPrefix));
        assertEquals(R.string.tKodyStore + "[]", fact(code(CodeType.EAN_13, "2123456789012"), R.string.tKodyPrefix));
        assertNull("952 is reserved for examples", fact(code(CodeType.EAN_13, "9521234567899"), R.string.tKodyPrefix));
        assertNotNull(fact(code(CodeType.UPC_A, "036000291452"), R.string.tKodyPrefix));
        assertNull(fact(code(CodeType.CODE_128, "abc"), R.string.tKodyRaw));
    }

    @Test
    public void onlyWebAddressesAreLinks() {
        assertEquals("https://www.absolutno.cz/x?y=1#z", code(CodeType.QR, " https://www.absolutno.cz/x?y=1#z\n").link());
        assertEquals("HTTP://EXAMPLE.COM", code(CodeType.QR, "HTTP://EXAMPLE.COM").link());
        assertEquals("http://10.0.0.1:8080/a", code(CodeType.QR, "http://10.0.0.1:8080/a").link());
        for (String text : new String[]{"example.com", "https://", "https:///x", "ftp://example.com", "javascript:alert(1)", "tel:123",
                "viz https://example.com", "https://example.com a", "WIFI:S:x;;", "market://details?id=x", ""})
            assertNull(text, code(CodeType.QR, text).link());
        assertNull(code(CodeType.QR, null).link());
    }

    // ---------------------------------------------------------------- the camera

    private static ReadCode at(String text, float x, float y) {
        ReadCode c = code(CodeType.QR, text);
        c.x = x;
        c.y = y;
        return c;
    }

    @Test
    public void codeInTheFrameIsTaken() {
        ReadCode middle = at("middle", 0.55f, 0.5f), near = at("near", 0.35f, 0.4f), outside = at("outside", 0.1f, 0.5f);
        assertSame(middle, CodeAim.aimed(list(outside, near, middle), 0.5f, 0.5f));
        assertSame(near, CodeAim.aimed(list(outside, near), 0.5f, 0.5f));
        assertNull(CodeAim.aimed(list(outside), 0.5f, 0.5f));
        assertSame("the picture is not wider than the frame", outside, CodeAim.aimed(list(outside), 1, 0.5f));
        assertNull(CodeAim.aimed(Collections.<ReadCode>emptyList(), 0.5f, 0.5f));
    }

    /** A matrix code at once, a barcode when it is read twice the same. */
    @Test
    public void barcodeHasToBeReadTwice() throws CodeException {
        for (CodeType type : new CodeType[]{CodeType.QR, CodeType.CODE_128}) {
            GreyImage image = CodecTest.image(CodeEncoder.encode("AHOJ 42", type, QrCorrection.M), type.matrix ? 8 : 4);
            byte[] frame = CodeFramesTest.frame(image, 1920, 1080, 4, 1);
            CodeAim aim = new CodeAim();
            ReadCode read = null;
            int frames = 0;
            while (read == null && frames < 20) {
                read = aim.read(frame, 1920, 1080, 90, 500);
                frames++;
            }
            assertNotNull(type + "", read);
            assertEquals("AHOJ 42", read.text);
            assertTrue(type + " " + frames, type.matrix ? frames == 1 : frames > 1);
        }
        assertNull(new CodeAim().read(new byte[10], 1920, 1080, 90, 500));
    }
}
