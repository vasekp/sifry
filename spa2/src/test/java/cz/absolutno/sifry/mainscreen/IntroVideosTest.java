package cz.absolutno.sifry.mainscreen;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The two intro videos in res/raw (light and dark): they must be what the player and the layout count on. The player
 * of the system takes MP4 with H.264 and no audio; a "faststart" file (moov before mdat) starts at once; the layout
 * makes the video square to cover the screen, so the video itself must be square; and the length is what the rest of
 * the intro (the timeouts) is counted from. The test reads the files from the source tree by the working directory
 * of the module, so it is skipped where the tree is not there.
 */
public class IntroVideosTest {

    private static final String[] NAMES = {"intro.mp4", "intro_dark.mp4"};

    private static File file(String name) {
        for (String dir : new String[]{"src/main/res/raw/", "spa2/src/main/res/raw/"}) {
            File f = new File(dir + name);
            if (f.isFile())
                return f;
        }
        return null;
    }

    private static byte[] read(String name) throws IOException {
        File f = file(name);
        Assume.assumeTrue("res/raw/" + name + " is not reachable from " + new File(".").getAbsolutePath(), f != null);
        return Files.readAllBytes(f.toPath());
    }

    private static int be32(byte[] d, int at) {
        return ((d[at] & 0xFF) << 24) | ((d[at + 1] & 0xFF) << 16) | ((d[at + 2] & 0xFF) << 8) | (d[at + 3] & 0xFF);
    }

    private static int be16(byte[] d, int at) {
        return ((d[at] & 0xFF) << 8) | (d[at + 1] & 0xFF);
    }

    private static int indexOf(byte[] d, String tag, int from) {
        byte[] t = tag.getBytes(StandardCharsets.ISO_8859_1);
        outer:
        for (int i = Math.max(0, from); i + t.length <= d.length; i++) {
            for (int k = 0; k < t.length; k++)
                if (d[i + k] != t[k])
                    continue outer;
            return i;
        }
        return -1;
    }

    /** The types of the boxes at the top level of the file, in order. */
    private static List<String> topLevel(byte[] d) {
        List<String> out = new ArrayList<>();
        int pos = 0;
        while (pos + 8 <= d.length) {
            long size = be32(d, pos) & 0xFFFFFFFFL;
            out.add(new String(d, pos + 4, 4, StandardCharsets.ISO_8859_1));
            if (size == 0)
                break;
            pos += (int) size;
        }
        return out;
    }

    @Test
    public void bothVideosAreThereAndSmall() throws IOException {
        for (String name : NAMES) {
            byte[] d = read(name);
            assertTrue(name + " is only " + d.length + " bytes", d.length > 10_000);
            assertTrue(name + " is too big for an intro: " + d.length + " bytes", d.length < 1_000_000);
        }
        assertFalse("the light and the dark video are the same file", Arrays.equals(read(NAMES[0]), read(NAMES[1])));
    }

    @Test
    public void filesAreMp4WithTheIndexInFront() throws IOException {
        for (String name : NAMES) {
            List<String> boxes = topLevel(read(name));
            assertEquals(name, "ftyp", boxes.get(0));
            assertTrue(name + ": no moov in " + boxes, boxes.contains("moov"));
            assertTrue(name + ": no mdat in " + boxes, boxes.contains("mdat"));
            assertTrue(name + ": moov must come before mdat (faststart): " + boxes, boxes.indexOf("moov") < boxes.indexOf("mdat"));
        }
    }

    @Test
    public void videoIsSquareH264WithoutSound() throws IOException {
        for (String name : NAMES) {
            byte[] d = read(name);
            int stsd = indexOf(d, "stsd", 0);
            assertTrue(name + ": no sample description", stsd > 0);
            int avc1 = indexOf(d, "avc1", stsd);
            assertEquals(name + ": the video is not H.264 (avc1)", stsd + 16, avc1);
            // the sample entry: 4 bytes of type, 8 of the box header, then width and height 28 bytes from the type
            assertEquals(name + ": width", 2048, be16(d, avc1 + 28));
            assertEquals(name + ": height", 2048, be16(d, avc1 + 30));
            for (int at = indexOf(d, "hdlr", 0); at >= 0; at = indexOf(d, "hdlr", at + 4)) {
                String handler = new String(d, at + 12, 4, StandardCharsets.ISO_8859_1);
                assertFalse(name + " has a sound track", handler.equals("soun"));
            }
            assertTrue(name + ": no picture track", indexOf(d, "vide", 0) > 0);
        }
    }

    @Test
    public void bothVideosAreTheSameLength() throws IOException {
        double[] seconds = new double[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            byte[] d = read(NAMES[i]);
            int mvhd = indexOf(d, "mvhd", 0);
            assertTrue(NAMES[i] + ": no movie header", mvhd > 0);
            assertEquals("only version 0 of the header is read here", 0, d[mvhd + 4]);
            int timescale = be32(d, mvhd + 16);
            int duration = be32(d, mvhd + 20);
            seconds[i] = duration / (double) timescale;
            assertTrue(NAMES[i] + " lasts " + seconds[i] + " s", seconds[i] > 2.0 && seconds[i] < 4.0);
        }
        assertEquals(seconds[0], seconds[1], 0.001);
    }

    @Test
    public void probeKnowsTheBoxLayoutItReads() {
        // the offsets above were taken from the ISO base media format; this keeps the helpers honest on a known sample
        byte[] sample = new byte[]{0, 0, 0, 12, 'f', 't', 'y', 'p', 'a', 'b', 'c', 'd', 0, 0, 0, 8, 'm', 'o', 'o', 'v'};
        assertArrayEquals(new String[]{"ftyp", "moov"}, topLevel(sample).toArray(new String[0]));
        assertEquals(16, indexOf(sample, "moov", 0));
        assertEquals(0x0102, be16(new byte[]{1, 2}, 0));
        assertEquals(0x01020304, be32(new byte[]{1, 2, 3, 4}, 0));
    }
}
