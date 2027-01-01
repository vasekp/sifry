package cz.absolutno.sifry.common.scan;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class CameraPictureTest {

    @Test
    public void sizeOfThePicturesIsNeitherTinyNorHuge() {
        assertEquals(2, CameraPicture.bestSize(Arrays.asList(new int[]{4000, 3000}, new int[]{1920, 1080}, new int[]{1280, 720}, new int[]{320, 240}), 1280 * 720));
        assertEquals(1, CameraPicture.bestSize(Arrays.asList(new int[]{176, 144}, new int[]{640, 480}), 1280 * 720));
        assertEquals(-1, CameraPicture.bestSize(Collections.<int[]>emptyList(), 1280 * 720));
    }

    /** The usual back camera is turned by 90 degrees, the front one by 270. */
    @Test
    public void pictureIsTurnedWithTheDisplay() {
        assertEquals(90, CameraPicture.turn(90, false, 0));
        assertEquals(0, CameraPicture.turn(90, false, 90));
        assertEquals(180, CameraPicture.turn(90, false, 270));
        assertEquals(90, CameraPicture.turn(270, true, 0));
        assertEquals(0, CameraPicture.turn(270, true, 90));
    }
}
