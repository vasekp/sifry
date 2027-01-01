package cz.absolutno.sifry.kody;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static cz.absolutno.sifry.kody.CodecTest.BLACK;
import static cz.absolutno.sifry.kody.CodecTest.WHITE;
import static cz.absolutno.sifry.kody.CodecTest.image;
import static cz.absolutno.sifry.kody.CodecTest.make;
import static cz.absolutno.sifry.kody.CodecTest.read;
import static cz.absolutno.sifry.kody.CodecTest.sampleText;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;

/** Reading of the frames of a camera. */
public class CodeFramesTest {

    /** What a camera sees: soft edges, noise, the frame lies on its side (the phone is held upright). */
    static byte[] frame(GreyImage code, int width, int height, int noise, long seed) {
        Random random = new Random(seed);
        byte[] out = new byte[width * height * 3 / 2];
        GreyImage turned = code.turnedLeft();
        byte[] pixels = turned.source().getMatrix();
        int left = (width - turned.width) / 2, top = (height - turned.height) / 2;
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) {
                int sum = 0;
                for (int k = 0; k < 4; k++) {
                    int cx = x - left + (k & 1), cy = y - top + (k >> 1);
                    boolean inside = cx >= 0 && cy >= 0 && cx < turned.width && cy < turned.height;
                    sum += inside ? 40 + (pixels[cy * turned.width + cx] & 0xFF) * 170 / 255 : 110;
                }
                out[y * width + x] = (byte) Math.max(0, Math.min(255, sum / 4 + random.nextInt(2 * noise + 1) - noise));
            }
        return out;
    }

    @Test
    public void framesOfTheCamera() {
        for (CodeType type : CodeType.CREATABLE)
            for (int inverted = 0; inverted < 2; inverted++) {
                CodeDrawing d = make(sampleText(type), type);
                GreyImage code = image(d, type.matrix ? 8 : 4);
                byte[] data = frame(inverted == 0 ? code : code.inverted(), 1920, 1080, 12, 3);
                boolean read = false;
                for (int attempt = 0; attempt < 8; attempt++)
                    for (ReadCode c : CodeReader.readFrame(GreyImage.ofFrame(data, 1920, 1080, 1100, 90), attempt)) {
                        assertEquals(type + "", d.content, c.text);
                        assertEquals(type + "", type, c.type);
                        assertEquals(inverted == 1, c.inverted);
                        assertEquals(type + " " + attempt + " " + inverted, 0.5, c.x, 0.1);
                        assertEquals(type + " " + attempt, 0.5, c.y, type.matrix ? 0.1 : 0.25);
                        read = true;
                    }
                assertTrue(type + (inverted == 1 ? " inverted" : ""), read);
            }
    }

    /** How long the slowest things take; only for the eye, the limits are far. */
    @Test
    public void times() throws CodeException {
        CodeDrawing d = make("U KRAJE", CodeType.QR);
        int[] page = new int[2000 * 1500];
        Random random = new Random(1);
        for (int i = 0; i < page.length; i++)
            page[i] = BLACK | (i / 2000 % 40 < 14 && random.nextInt(9) == 0 ? 0 : 0xE0E0E0);
        for (int y = 0; y < d.height() * 5; y++)
            System.arraycopy(d.pixels(5, BLACK, WHITE), y * d.width() * 5, page, (700 + y) * 2000 + 900, d.width() * 5);
        GreyImage image = GreyImage.ofColors(page, 2000, 1500);
        byte[] frame = frame(image(d, 8), 1920, 1080, 12, 3);
        for (int round = 0; round < 3; round++) {
            long t = System.nanoTime();
            assertEquals(1, CodeReader.read(image).size());
            long whole = System.nanoTime() - t;
            StringBuilder sb = new StringBuilder("picture " + whole / 1000000 + " ms, frames");
            for (int attempt = 0; attempt < 8; attempt++) {
                t = System.nanoTime();
                CodeReader.readFrame(GreyImage.ofFrame(frame, 1920, 1080, 1100, 90), attempt);
                sb.append(' ').append((System.nanoTime() - t) / 1000000);
            }
            char[] long1 = new char[1500];
            Arrays.fill(long1, 'k');
            for (CodeType type : new CodeType[]{CodeType.QR, CodeType.AZTEC, CodeType.PDF417, CodeType.DATA_MATRIX}) {
                t = System.nanoTime();
                CodeEncoder.encode(new String(long1, 0, type == CodeType.DATA_MATRIX || type == CodeType.PDF417 ? 900 : 1500), type, QrCorrection.M);
                sb.append(", ").append(type).append(' ').append((System.nanoTime() - t) / 1000000);
            }
            System.out.println(sb);
        }
    }
}
