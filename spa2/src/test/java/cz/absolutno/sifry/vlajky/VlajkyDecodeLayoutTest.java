package cz.absolutno.sifry.vlajky;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The sizes of the tab "Dešifrovat" of the flags; the cases of the iOS VlajkyDecodeLayoutTests. */
public class VlajkyDecodeLayoutTest {

    private static final float EPS = 0.01f, CAPTION = 18, PREDICTIONS = 66;

    private static VlajkyDecodeLayout layout(float w, float h) {
        return new VlajkyDecodeLayout(w, h, CAPTION, PREDICTIONS);
    }

    private static float below() {
        return 4 * VlajkyDecodeLayout.SPACING + CAPTION + PREDICTIONS + VlajkyDecodeLayout.DELETE_HEIGHT + VlajkyDecodeLayout.BOTTOM;
    }

    @Test
    public void uprightPhoneFillsTheWidth() {
        VlajkyDecodeLayout l = layout(411, 740);
        assertFalse(l.side);
        assertEquals(411, l.column, EPS);
        assertEquals(411, l.gestureWidth, EPS);
        assertEquals(274, l.gestureHeight, EPS);
    }

    @Test
    public void areaShrinksOnAShortScreenButLeavesTheSolutionItsMinimum() {
        VlajkyDecodeLayout l = layout(400, 440);
        assertEquals(440 - VlajkyDecodeLayout.PADDING - VlajkyDecodeLayout.MIN_SOLUTION - below(), l.gestureHeight, EPS);
        assertTrue(l.gestureHeight > VlajkyDecodeLayout.MIN_GESTURE && l.gestureWidth < 400);
    }

    @Test
    public void areaIsNeverLowerThanTheMinimum() {
        VlajkyDecodeLayout l = layout(300, 301);
        assertEquals(VlajkyDecodeLayout.MIN_GESTURE, l.gestureHeight, EPS);
    }

    @Test
    public void tabletCapsTheColumn() {
        VlajkyDecodeLayout l = layout(820, 1100);
        assertEquals(VlajkyDecodeLayout.MAX_WIDTH, l.column, EPS);
        assertEquals(VlajkyDecodeLayout.MAX_WIDTH, l.gestureWidth, EPS);
    }

    @Test
    public void everySizeKeepsTheRules() {
        for (int w = 320; w <= 1300; w += 20)
            for (int h = 300; h <= 1300; h += 20) {
                VlajkyDecodeLayout l = layout(w, h);
                String note = w + " x " + h;
                assertEquals(note, w > h, l.side);
                assertEquals(note, VlajkyDecodeLayout.RATIO, l.gestureWidth / l.gestureHeight, EPS);
                assertTrue(note, l.gestureWidth <= l.column + EPS);
                if (l.side) {
                    // The solution on the left and the area on the right fill the width and do not overlap.
                    assertEquals(note, w, l.leftWidth + l.gestureWidth + VlajkyDecodeLayout.PADDING, EPS);
                    assertTrue(note, l.leftWidth >= VlajkyDecodeLayout.MIN_LEFT_SHARE * w - EPS);
                } else if (l.gestureHeight > VlajkyDecodeLayout.MIN_GESTURE + EPS)
                    assertTrue(note, h - VlajkyDecodeLayout.PADDING - below() - l.gestureHeight
                            >= VlajkyDecodeLayout.MIN_SOLUTION - EPS);
            }
    }

}
