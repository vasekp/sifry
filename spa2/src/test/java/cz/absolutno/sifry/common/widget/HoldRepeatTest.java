package cz.absolutno.sifry.common.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The delete key that is held: the same times as in the iOS app. */
public class HoldRepeatTest {

    @Test
    public void slowAtFirstThenFaster() {
        for (int i = 0; i < 8; i++)
            assertEquals(100, HoldRepeat.interval(i));
        for (int i = 8; i < 100; i++)
            assertEquals(50, HoldRepeat.interval(i));
    }

    /** A short tap deletes one character only: the repeating starts later than a tap ends, and later than it repeats. */
    @Test
    public void theFirstRepeatWaitsLonger() {
        assertEquals(400, HoldRepeat.DELAY);
        assertTrue(HoldRepeat.DELAY > HoldRepeat.interval(0));
    }

    /** A solution of thirty characters is gone in about two and a half seconds. */
    @Test
    public void longSolutionIsDeletedSoon() {
        long time = HoldRepeat.DELAY; // the first character goes at once, the second after the delay
        for (int i = 1; i < 29; i++)
            time += HoldRepeat.interval(i);
        assertTrue("" + time, time > 1500 && time < 2500);
    }

}
