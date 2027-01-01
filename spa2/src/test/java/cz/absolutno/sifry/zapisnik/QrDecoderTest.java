package cz.absolutno.sifry.zapisnik;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Random;

/** The code the app draws for a team game is read back from a picture of a camera. */
public class QrDecoderTest {

    private static final int WIDTH = 1280, HEIGHT = 720;
    private static final String LINK = new TeamLink("https://team.domofmuz.cz", secret()).toString();

    private static byte[] secret() {
        byte[] s = new byte[32];
        for (int i = 0; i < s.length; i++)
            s[i] = (byte) (i * 37);
        return s;
    }

    /** The code on a white square on a grey table: {@code scale} pixels a module, turned by {@code degrees}, seen from aside. */
    private static byte[] picture(String text, double scale, double degrees, double tilt, int noise) {
        QrCode code = QrCode.of(text);
        byte[] data = new byte[WIDTH * HEIGHT * 3 / 2]; // the colours after the brightness do not matter
        Random random = new Random(1);
        double cos = Math.cos(Math.toRadians(degrees)), sin = Math.sin(Math.toRadians(degrees));
        for (int y = 0; y < HEIGHT; y++)
            for (int x = 0; x < WIDTH; x++) {
                int sum = 0; // soft edges
                for (int k = 0; k < 4; k++) {
                    double dx = x + (k & 1) * 0.5 - WIDTH / 2.0, dy = (y + (k >> 1) * 0.5 - HEIGHT / 2.0) * (1 + tilt);
                    double mx = (dx * cos + dy * sin) / scale + code.size / 2.0, my = (dy * cos - dx * sin) / scale + code.size / 2.0;
                    int ix = (int) Math.floor(mx), iy = (int) Math.floor(my);
                    boolean inside = ix >= 0 && iy >= 0 && ix < code.size && iy < code.size;
                    boolean paper = ix >= -4 && iy >= -4 && ix < code.size + 4 && iy < code.size + 4;
                    sum += inside && code.isDark(ix, iy) ? 50 : paper ? 210 : 120;
                }
                int light = sum / 4 + (noise == 0 ? 0 : random.nextInt(2 * noise + 1) - noise);
                data[y * WIDTH + x] = (byte) Math.max(0, Math.min(255, light));
            }
        return data;
    }

    private static String read(byte[] picture) {
        return QrDecoder.decode(picture, WIDTH, HEIGHT);
    }

    @Test
    public void linkIsReadWhicheverWayItIsTurned() {
        for (int degrees : new int[]{0, 17, 90, 135, 180, 270})
            assertEquals("turned by " + degrees, LINK, read(picture(LINK, 9, degrees, 0, 0)));
    }

    @Test
    public void linkIsReadFromFarFromAsideAndInTheDark() {
        assertEquals("far", LINK, read(picture(LINK, 4, 3, 0, 0)));
        assertEquals("near", LINK, read(picture(LINK, 13, 0, 0, 0)));
        assertEquals("from aside", LINK, read(picture(LINK, 9, 5, 0.25, 0)));
        for (int noise : new int[]{8, 15, 25, 40})
            assertEquals("noise " + noise, LINK, read(picture(LINK, 9, 5, 0, noise)));
    }

    @Test
    public void otherCodesAreReadButAreNoTeamLinks() {
        for (String text : new String[]{"ŠIFRA 42", "https://example.com/", "WIFI:S:doma;T:WPA;P:x;;"}) {
            assertEquals(text, read(picture(text, 12, 0, 0, 0)));
            assertNull(TeamLink.parse(text));
        }
        assertEquals(LINK, TeamLink.parse(read(picture(LINK, 9, 0, 0, 0))).toString());
    }

    @Test
    public void pictureWithoutACodeIsNothing() {
        byte[] empty = new byte[WIDTH * HEIGHT * 3 / 2];
        assertNull(read(empty));
        new Random(5).nextBytes(empty);
        assertNull(read(empty));
        assertNull("a broken size does not stop the camera", QrDecoder.decode(new byte[10], WIDTH, HEIGHT));
    }
}
