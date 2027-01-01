package cz.absolutno.sifry.kody;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static cz.absolutno.sifry.kody.CodecTest.BLACK;
import static cz.absolutno.sifry.kody.CodecTest.WHITE;
import static cz.absolutno.sifry.kody.CodecTest.image;
import static cz.absolutno.sifry.kody.CodecTest.make;
import static cz.absolutno.sifry.kody.CodecTest.read;
import static cz.absolutno.sifry.kody.CodecTest.sampleText;
import static cz.absolutno.sifry.kody.CodecTest.texts;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

/** Reading of pictures that are not easy. */
public class CodeReaderTest {

    private static GreyImage tight(CodeDrawing d, int scale) {
        return image(d, scale).part(d.quiet * scale, d.quiet * scale, d.columns * scale, d.rows * d.rowHeight * scale);
    }

    @Test
    public void invertedMirroredTurnedAndTightlyCropped() {
        for (CodeType type : CodeType.CREATABLE) {
            CodeDrawing d = make(type == CodeType.UPC_A || type == CodeType.EAN_8 || type == CodeType.UPC_E ? sampleText(type)
                    : type == CodeType.EAN_13 || type == CodeType.ITF || type == CodeType.CODABAR ? "123456789012" : "AHOJ 42", type);
            GreyImage plain = image(d, 4), cropped = tight(d, 4);
            assertFalse(read(type + " cropped", cropped, type, d.content).inverted);
            assertTrue(read(type + " inverted", plain.inverted(), type, d.content).inverted);
            assertTrue(read(type + " inverted and cropped", cropped.inverted(), type, d.content).inverted);
            read(type + " mirrored", plain.mirrored(), type, d.content);
            read(type + " turned", plain.turnedLeft(), type, d.content);
            read(type + " upside down", plain.turnedLeft().turnedLeft(), type, d.content);
        }
    }

    /** Pictures put on a page of the given size. */
    private static GreyImage page(int width, int height, int paper, Object... imagesAndPlaces) {
        int[] page = new int[width * height];
        Arrays.fill(page, paper);
        for (int i = 0; i < imagesAndPlaces.length; i += 4) {
            CodeDrawing d = (CodeDrawing) imagesAndPlaces[i];
            int scale = (Integer) imagesAndPlaces[i + 1], left = (Integer) imagesAndPlaces[i + 2], top = (Integer) imagesAndPlaces[i + 3];
            int[] pixels = d.pixels(scale, BLACK, WHITE);
            for (int y = 0; y < d.height() * scale; y++)
                System.arraycopy(pixels, y * d.width() * scale, page, (top + y) * width + left, d.width() * scale);
        }
        return GreyImage.ofColors(page, width, height);
    }

    @Test
    public void moreCodesAreReadFromTheTop() {
        GreyImage page = page(600, 600, WHITE, make("PRVNI", CodeType.QR), 6, 10, 10, make("DRUHY", CodeType.QR), 6, 300, 20,
                make("TRETI", CodeType.QR), 6, 10, 300, make("CTVRTY", CodeType.QR), 6, 300, 310);
        assertEquals(Arrays.asList("QR PRVNI", "QR DRUHY", "QR TRETI", "QR CTVRTY"), texts(CodeReader.read(page)));
        page = page(900, 900, WHITE, make("859402100105", CodeType.EAN_13), 3, 20, 20, make("KOD", CodeType.CODE_128), 4, 30, 500,
                make("SIFRA", CodeType.QR), 6, 600, 520);
        assertEquals(Arrays.asList("EAN-13 8594021001051", "Code 128 KOD", "QR SIFRA"), texts(CodeReader.read(page)));
        page = page(1000, 1000, WHITE, make("JEDNA", CodeType.AZTEC), 6, 40, 30, make("DVE", CodeType.DATA_MATRIX), 6, 700, 40,
                make("TRI", CodeType.DATA_MATRIX), 6, 40, 700, make("CTYRI", CodeType.PDF417), 3, 400, 750);
        assertEquals(Arrays.asList("Aztec JEDNA", "Data Matrix DVE", "Data Matrix TRI", "PDF417 CTYRI"), texts(CodeReader.read(page)));
        // Small ones at the edge of a large picture, on a grey table.
        for (CodeType type : new CodeType[]{CodeType.QR, CodeType.AZTEC, CodeType.DATA_MATRIX, CodeType.PDF417, CodeType.CODE_128}) {
            CodeDrawing d = make("U KRAJE", type);
            int side = d.width() * 5;
            read(type + " at the edge", page(2000, 1500, 0xFF909090, d, 5, 1900 - side, 1450 - d.height() * 5), type, "U KRAJE");
            read(type + " at the other", page(2000, 1500, 0xFF909090, d, 5, 60, 40), type, "U KRAJE");
        }
    }

    @Test
    public void nothingIsFoundWhereNothingIs() {
        assertTrue(CodeReader.read(GreyImage.ofColors(new int[50 * 50], 50, 50)).isEmpty());
        assertTrue(CodeReader.read(GreyImage.ofColors(new int[1], 1, 1)).isEmpty());
        Random random = new Random(7);
        for (int kind = 0; kind < 6; kind++) {
            int w = 900, h = 700;
            int[] noise = new int[w * h];
            Arrays.fill(noise, WHITE);
            if (kind < 2) {
                for (int i = 0; i < noise.length; i++)
                    noise[i] = BLACK | random.nextInt(256) * 0x10101;
            } else if (kind < 4) { // like lines of a text
                for (int i = 0; i < 30000; i++) {
                    int x = random.nextInt(w - 8), y = random.nextInt(h / 24) * 24 + random.nextInt(12);
                    for (int k = 0; k < 2 + random.nextInt(6); k++)
                        noise[y * w + x + k] = BLACK;
                }
            } else { // stripes
                for (int x = 0; x < w; ) {
                    int bar = 1 + random.nextInt(6), space = 1 + random.nextInt(6);
                    for (int k = x; k < Math.min(w, x + bar); k++)
                        for (int y = 0; y < h; y++)
                            noise[y * w + k] = BLACK;
                    x += bar + space;
                }
            }
            assertEquals("kind " + kind, Collections.emptyList(), texts(CodeReader.read(GreyImage.ofColors(noise, w, h))));
        }
    }
}
