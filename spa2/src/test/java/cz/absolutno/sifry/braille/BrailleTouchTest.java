package cz.absolutno.sifry.braille;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

/** A tap switches a dot, a drag marks the dots on its way; the cases of the iOS BrailleTouchTests. */
public class BrailleTouchTest {

    /** The area 180 x 300: the columns are at 40 and 140, the rows at 50, 150 and 250, the radius is 25 (40 reacts). */
    private final BrailleTouch t = new BrailleTouch();

    @Before
    public void setUp() {
        t.setSize(180, 300);
    }

    private void swipe(int... dots) {
        t.down(t.getX(dots[0]), t.getY(dots[0]));
        for (int i = 1; i < dots.length; i++)
            t.move(t.getX(dots[i]), t.getY(dots[i]), true);
        t.up();
    }

    @Test
    public void dotsFollowTheOriginalLayout() {
        assertEquals(40, t.getX(0), 0);
        assertEquals(50, t.getY(0), 0);
        assertEquals(140, t.getX(5), 0);
        assertEquals(250, t.getY(5), 0);
        assertEquals(25, t.getRadius(), 0);
    }

    @Test
    public void tapMarksAndAnotherTapClears() {
        assertTrue(t.down(40, 50));
        assertEquals(1, t.getVal());
        assertFalse(t.up());
        assertFalse("may be the beginning of a drag", t.down(40, 50));
        assertEquals(1, t.getVal());
        assertTrue(t.up());
        assertEquals(0, t.getVal());
    }

    @Test
    public void smallMovementOnAMarkedDotIsStillATap() {
        swipe(1);
        t.down(40, 150);
        t.move(46, 142, true);
        t.move(41, 151, true);
        t.up();
        assertEquals(0, t.getVal());
    }

    @Test
    public void reactsAroundTheCircleButNotInTheGaps() {
        assertTrue(t.down(40, 89));
        t.up();
        assertFalse(t.down(40, 100));
        assertFalse(t.down(90, 150));
        assertEquals(1, t.getVal());
    }

    @Test
    public void swipeMarksAllTheDotsOnItsWay() {
        t.down(40, 50);
        assertTrue("jumps over the dot 2", t.move(40, 250, true));
        assertEquals(7, t.getVal());
        t.up();
        assertEquals(7, t.getVal());
        t.setVal(0);
        swipe(0, 3, 4, 1, 0);
        assertEquals(1 + 8 + 16 + 2, t.getVal());
    }

    @Test
    public void swipeMayGoOnWithAnotherSwipeOrATap() {
        swipe(0, 3);
        swipe(2, 5);
        assertEquals("X", 1 + 8 + 4 + 32, t.getVal());
        swipe(4);
        assertEquals(1 + 8 + 4 + 32 + 16, t.getVal());
    }

    @Test
    public void swipeFromAMarkedDotKeepsItMarked() {
        swipe(0);
        swipe(0, 1, 0);
        assertEquals(3, t.getVal());
    }

    @Test
    public void swipeMayStartOutsideTheDots() {
        assertFalse(t.down(90, 100));
        t.move(140, 150, true);
        t.move(140, 250, true);
        t.up();
        assertEquals(16 + 32, t.getVal());
    }

    @Test
    public void anotherFingerSwitchesADotInTheMiddleOfASwipe() {
        t.down(40, 50);
        t.move(40, 150, true);
        assertTrue(t.tap(40, 150));
        assertEquals(1, t.getVal());
        assertFalse(t.tap(90, 100));
        t.up();
        assertEquals(1, t.getVal());
    }

    @Test
    public void movementWithMoreFingersIsNotMarkedAndTheSwipeGoesOnFromTheLatestPosition() {
        t.down(40, 50);
        assertFalse(t.move(140, 250, false));
        assertEquals(1, t.getVal());
        t.move(140, 50, true);
        assertEquals(1 + 32 + 16 + 8, t.getVal());
    }

    @Test
    public void afterTheFirstFingerIsGoneNothingIsMarked() {
        t.down(40, 50);
        t.up();
        assertFalse(t.isActive());
        assertFalse(t.move(40, 250, true));
        assertFalse(t.up());
        assertEquals(1, t.getVal());
    }

    @Test
    public void cancelKeepsTheDots() {
        swipe(0);
        t.down(40, 50);
        t.cancel();
        assertEquals("a cancelled tap clears nothing", 1, t.getVal());
    }

}
