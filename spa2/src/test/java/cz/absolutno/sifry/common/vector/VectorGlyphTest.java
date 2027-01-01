package cz.absolutno.sifry.common.vector;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import cz.absolutno.sifry.braille.BrailleGlyph;
import cz.absolutno.sifry.semafor.SemaforGlyph;
import cz.absolutno.sifry.semafor.SemaforPose;
import cz.absolutno.sifry.tabulky.TabulkyGlyph;
import cz.absolutno.sifry.vlajky.FlagSource;

/** The graphic characters as SVG. The same strings and digests are checked by {@code VectorGlyphTests} in the iOS version. */
public class VectorGlyphTest {

    /** The rows with all characters that the components can draw. */
    private static Map<String, List<VectorGlyph>> rows() throws Exception {
        Map<String, List<VectorGlyph>> rows = new LinkedHashMap<>();
        for (String name : new String[]{"braille", "semafor", "velky", "velkyalt", "maly", "ctverec", "vnitrni", "vlajky"})
            rows.put(name, new ArrayList<>());
        for (int i = 0; i < 64; i++)
            rows.get("braille").add(BrailleGlyph.vector(i));
        for (int i = 0; i < 256; i++)
            rows.get("semafor").add(SemaforGlyph.vector(new SemaforPose(i)));
        for (int y = 0; y < 3; y++)
            for (int x = 0; x < 3; x++)
                for (int z = 0; z < 3; z++) {
                    rows.get("velky").add(TabulkyGlyph.large(x, y, z, false));
                    rows.get("velkyalt").add(TabulkyGlyph.large(x, y, z, true));
                }
        for (int dot = 0; dot < 2; dot++) {
            for (int y = -1; y <= 1; y++)
                for (int x = -1; x <= 1; x++)
                    rows.get("maly").add(TabulkyGlyph.small(x, y, dot, 0));
            for (int[] s : new int[][]{{0, -1}, {-1, 0}, {1, 0}, {0, 1}, {-1, 1}, {1, 1}, {1, -1}, {-1, -1}})
                rows.get("maly").add(TabulkyGlyph.small(s[0], s[1], dot, 1));
        }
        for (int y = 0; y < 5; y++)
            for (int x = 0; x < 5; x++) {
                rows.get("ctverec").add(TabulkyGlyph.square(x, y, false));
                rows.get("vnitrni").add(TabulkyGlyph.square(x, y, true));
            }
        for (char c : "abcdefghijklmnopqrstuvwxyz0123456789".toCharArray()) {
            File file = new File("src/main/assets/vlajky/" + (c >= 'a' ? "pismena/" : "cisla1/") + c + ".svg");
            rows.get("vlajky").add(new FlagSource(new String(Files.readAllBytes(file.toPath()), "UTF-8")).vector());
        }
        return rows;
    }

    @Test
    public void numbers() {
        double[] values = {0, 5, 7.5, 1 / 3., 2 / 3., -2.0005, -0.0001, 33.3333333, 19.99999, 1.05};
        String[] texts = {"0", "5", "7.5", "0.333", "0.667", "-2.001", "0", "33.333", "20", "1.05"};
        for (int i = 0; i < values.length; i++)
            assertEquals(texts[i], VectorGlyph.number(values[i]));
        assertEquals("0.055556", VectorGlyph.number(50 / 900., 1000000));
    }

    @Test
    public void rowOfTwoCells() {
        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"234\" height=\"114\" viewBox=\"0 0 78 38\">\n"
                + "<path fill=\"#fff\" d=\"M0 0h78v38h-78z\"/>\n"
                + "<g transform=\"translate(9 4)\" fill=\"none\" stroke=\"#000\" stroke-width=\"0.7\"><circle cx=\"5\" cy=\"5\" r=\"3\" fill=\"#000\"/>"
                + "<circle cx=\"5\" cy=\"15\" r=\"3\"/><circle cx=\"5\" cy=\"25\" r=\"3\"/><circle cx=\"15\" cy=\"5\" r=\"3\"/>"
                + "<circle cx=\"15\" cy=\"15\" r=\"3\"/><circle cx=\"15\" cy=\"25\" r=\"3\"/></g>\n"
                + "<g transform=\"translate(39 4)\" fill=\"none\" stroke=\"#000\" stroke-linecap=\"round\">"
                + "<rect x=\"0.5\" y=\"0.5\" width=\"29\" height=\"29\"/>"
                + "<rect x=\"6\" y=\"0\" width=\"6\" height=\"6\" fill=\"#000\" stroke=\"none\"/></g>\n</svg>\n",
                VectorGlyph.row(Arrays.asList(BrailleGlyph.vector(1), TabulkyGlyph.square(1, 0, false))));
    }

    /** Everything that can be drawn comes out exactly as in the iOS version, where it was compared with the pictures. */
    @Test
    public void rowsAreTheSameAsInTheOtherVersion() throws Exception {
        StringBuilder digests = new StringBuilder();
        for (Map.Entry<String, List<VectorGlyph>> row : rows().entrySet()) {
            byte[] svg = VectorGlyph.row(row.getValue()).getBytes("UTF-8");
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(svg));
            assertEquals(row.getKey(), row.getValue().size(), new String(svg, "UTF-8").split("\n<g transform=\"translate\\(").length - 1);
            digests.append(row.getKey()).append(' ');
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(svg);
            for (int i = 0; i < 8; i++)
                digests.append(String.format("%02x", digest[i]));
            digests.append('\n');
        }
        assertEquals(DIGESTS, digests.toString());
    }

    private static final String DIGESTS = ""
            + "braille f2dbccd5ec4960b2\n"
            + "semafor ec959bd905379df2\n"
            + "velky 0968158ae2c78326\n"
            + "velkyalt 4c6a47c0a6d66fd0\n"
            + "maly 7408bcc28a93f87e\n"
            + "ctverec 469fe8c9a166ef51\n"
            + "vnitrni 7c2e7ae69069e7e9\n"
            + "vlajky 2a99be0a6b1f1a2f\n";

}
