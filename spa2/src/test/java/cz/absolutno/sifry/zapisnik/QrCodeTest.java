package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/** Reads the codes back the way a camera does: the format, the mask, the zigzag, the blocks and their error correction. */
public class QrCodeTest {

    @Test
    public void codesOfAllLengthsReadBack() {
        int versions = 0, last = 0;
        for (int n = 1; n <= 213; n++) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < n; i++)
                sb.append((char) (33 + (i * 31 + n * 7) % 90));
            QrCode code = QrCode.of(sb.toString());
            assertEquals(sb.toString(), read(code));
            if (code.version != last)
                versions++;
            last = code.version;
        }
        assertEquals(10, versions);
        assertEquals("Žluťoučký kůň", read(QrCode.of("Žluťoučký kůň")));
    }

    @Test
    public void linkOfATeamGameIsASmallCode() {
        QrCode code = QrCode.of(new TeamLink("https://team.domofmuz.cz", new byte[32]).toString());
        assertTrue("version " + code.version, code.version <= 6);
    }

    @Test
    public void tooLongTextIsRefused() {
        try {
            QrCode.of(String.join("", Collections.nCopies(214, "x")));
            fail();
        } catch (IllegalArgumentException e) {
            // as expected
        }
    }

    /** With QR_OUT set, writes pictures for a check by a real reader. */
    @Test
    public void picturesForARealReader() throws Exception {
        String dir = System.getenv("QR_OUT");
        if (dir == null)
            return;
        for (int n = 1; n <= 213; n += 4) {
            String text = String.join("", Collections.nCopies(22, "absolutno:")).substring(0, n);
            QrCode c = QrCode.of(text);
            PrintWriter w = new PrintWriter(new File(dir, n + ".pbm"), "US-ASCII");
            int side = c.size + 8, s = 6;
            w.println("P1\n" + side * s + " " + side * s);
            for (int y = 0; y < side * s; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < side * s; x++) {
                    int mx = x / s - 4, my = y / s - 4;
                    row.append(mx >= 0 && my >= 0 && mx < c.size && my < c.size && c.isDark(mx, my) ? "1 " : "0 ");
                }
                w.println(row);
            }
            w.close();
        }
    }

    private static String read(QrCode c) {
        // The format, from both places.
        int one = 0, two = 0;
        for (int i = 14; i >= 0; i--) {
            boolean a = i < 6 ? c.isDark(8, i) : i < 8 ? c.isDark(8, i + 1) : i == 8 ? c.isDark(7, 8) : c.isDark(14 - i, 8);
            boolean b = i < 8 ? c.isDark(c.size - 1 - i, 8) : c.isDark(8, c.size - 15 + i);
            one = one << 1 | (a ? 1 : 0);
            two = two << 1 | (b ? 1 : 0);
        }
        assertEquals(one, two);
        one ^= 0x5412;
        for (int i = 14, r = one; i >= 10; i--) {
            if ((r >> i & 1) != 0)
                r ^= 0x537 << i - 10;
            if (i == 10)
                assertEquals("the check of the format", 0, r);
        }
        assertEquals("the level M", 0, one >> 13);
        int mask = one >> 10 & 7;
        assertEquals(c.mask, mask);
        assertTrue("the lonely black module", c.isDark(8, c.size - 8));

        // The codewords.
        int total = QrCode.totalCodewords(c.version);
        byte[] raw = new byte[total];
        int bit = 0;
        boolean up = true;
        for (int right = c.size - 1; right > 0; right -= 2) {
            if (right == 6)
                right--;
            for (int i = 0; i < c.size; i++) {
                int y = up ? c.size - 1 - i : i;
                for (int x = right; x > right - 2; x--)
                    if (!c.isFixed(x, y)) {
                        if (bit < 8 * total && c.isDark(x, y) != QrCode.maskAt(mask, x, y))
                            raw[bit / 8] |= (byte) (0x80 >> bit % 8);
                        bit++;
                    }
            }
            up = !up;
        }
        assertTrue("the free modules are just enough", bit >= 8 * total && bit < 8 * total + 8);

        // The blocks.
        int count = QrCode.blocks(c.version), ec = QrCode.ecLength(c.version), data = QrCode.dataCodewords(c.version);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (int b = 0; b < count; b++) {
            int length = data / count + (b >= count - data % count ? 1 : 0);
            byte[] block = new byte[length + ec];
            for (int i = 0; i < length; i++)
                block[i] = raw[i < data / count ? i * count + b : data / count * count + b - (count - data % count)];
            for (int i = 0; i < ec; i++)
                block[length + i] = raw[data + i * count + b];
            for (int i = 0, root = 1; i < ec; i++, root = QrCode.multiply(root, 2)) {
                int sum = 0;
                for (byte v : block)
                    sum = QrCode.multiply(sum, root) ^ v & 0xFF;
                assertEquals("the error correction fits", 0, sum);
            }
            all.write(block, 0, length);
        }

        // The content.
        byte[] d = all.toByteArray();
        assertEquals("the mode: bytes", 4, d[0] >> 4 & 15);
        int[] at = {4};
        int length = bits(d, at, c.version < 10 ? 8 : 16);
        byte[] text = new byte[length];
        for (int i = 0; i < length; i++)
            text[i] = (byte) bits(d, at, 8);
        return new String(text, StandardCharsets.UTF_8);
    }

    private static int bits(byte[] d, int[] at, int n) {
        int r = 0;
        for (int i = 0; i < n; i++, at[0]++)
            r = r << 1 | d[at[0] / 8] >> 7 - at[0] % 8 & 1;
        return r;
    }
}
