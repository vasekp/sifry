package cz.absolutno.sifry.panels;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

/**
 * Panes A and B: when both are visible, how one switches between them, what happens when one is closed, swapped
 * or the window is resized, which components they guard, and how the width of panes side by side changes.
 * The same cases as the iOS SplitModelTests.
 */
public class PanelModelTest {

    private static final int MORSE = 0;
    private static final int BRAILLE = 1;
    private static final int ZAPISNIK = 10;

    private static final float EPS = 0.001f;

    /** Settings kept in memory, shared by all models of one test (as the preferences file would be). */
    private static final class MemoryStore implements PanelModel.Store {
        boolean wanted = false;
        double fraction = Double.NaN;

        public boolean wanted() {
            return wanted;
        }

        public void setWanted(boolean wanted) {
            this.wanted = wanted;
        }

        public double fraction() {
            return fraction;
        }

        public void setFraction(double fraction) {
            this.fraction = fraction;
        }
    }

    private MemoryStore store;

    @Before
    public void setUp() {
        store = new MemoryStore();
    }

    private PanelModel model() {
        return new PanelModel(store);
    }

    /** A window of a big tablet: wide, and of normal height (the keyboard does not change the size class). */
    private static void bigWindow(PanelModel m) {
        m.layoutChanged(1180, false);
    }

    @Test
    public void startsWithOnePaneUntilWindowIsMeasured() {
        PanelModel m = model();
        assertFalse(m.canSplit());
        assertFalse(m.isSplit());
        m.openBoth();                           // until we know the size of the window, there is no room for the second pane
        assertFalse(m.wanted());
        assertFalse(m.isSplit());
    }

    @Test
    public void startsWithPaneAShownAndPaneBHidden() {
        PanelModel m = model();
        assertEquals(0, m.focus());
        assertTrue(m.isShown(0));
        assertFalse(m.isShown(1));
        assertEquals(1, m.shownMask());
        assertEquals(PanelModel.NONE, m.open(0));       // both panes exist from the start, B only in the menu
        assertEquals(PanelModel.NONE, m.open(1));
        assertFalse(m.swapped());
        assertEquals(0, m.leftPane());
        assertEquals(1, m.rightPane());
    }

    @Test
    public void onlyBigWindowsCanSplit() {
        PanelModel m = model();
        m.layoutChanged(411, false);                    // phone in portrait
        assertFalse(m.canSplit());
        m.layoutChanged(914, true);                     // phone in landscape: wide but low
        assertFalse(m.canSplit());
        m.layoutChanged(673, false);                    // unfolded small foldable
        assertFalse(m.canSplit());
        m.layoutChanged(600, false);                    // half of a tablet in split screen
        assertFalse(m.canSplit());
        m.layoutChanged(1280, false);                   // tablet in landscape
        assertTrue(m.canSplit());
        m.layoutChanged(800, false);                    // tablet in portrait
        assertTrue(m.canSplit());
        m.layoutChanged(840, false);                    // big foldable, unfolded
        assertTrue(m.canSplit());
        m.layoutChanged(744, false);                    // small tablet in portrait
        assertTrue(m.canSplit());
        m.layoutChanged(PanelGeometry.MIN_WIDTH - 1, false);
        assertFalse(m.canSplit());
        m.layoutChanged(PanelGeometry.MIN_WIDTH, false);
        assertTrue(m.canSplit());
    }

    @Test
    public void splitNeedsWishAndRoom() {
        PanelModel m = model();
        bigWindow(m);
        assertFalse(m.isSplit());               // a big window alone does not turn the second pane on
        m.openBoth();
        assertTrue(m.isSplit());
        m.layoutChanged(540, false);
        assertFalse(m.isSplit());               // a narrowed window hides it, the wish stays
        assertTrue(m.wanted());
        bigWindow(m);
        assertTrue(m.isSplit());                // and when the window widens, it returns
    }

    @Test
    public void wishIsRemembered() {
        PanelModel m = model();
        bigWindow(m);
        assertFalse(m.wanted());
        m.openBoth();
        assertTrue(model().wanted());
        m.close(1);
        assertFalse(model().wanted());
    }

    @Test
    public void componentOpenInOtherPaneIsReported() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        assertEquals(PanelModel.NONE, m.openInOtherPane(0));
        assertEquals(MORSE, m.openInOtherPane(1));
        m.setOpen(1, ZAPISNIK);
        assertEquals(ZAPISNIK, m.openInOtherPane(0));
        assertEquals(MORSE, m.openInOtherPane(1));
        m.setOpen(0, PanelModel.NONE);
        m.setOpen(1, BRAILLE);
        assertEquals(BRAILLE, m.openInOtherPane(0));
        assertEquals(PanelModel.NONE, m.openInOtherPane(1));
    }

    @Test
    public void componentOfHiddenPaneIsStillBlocked() {
        // A hidden pane keeps its state, so the same component (say the notebook) cannot be opened in the visible one.
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        assertEquals(BRAILLE, m.openInOtherPane(0));
        assertEquals(MORSE, m.openInOtherPane(1));
    }

    // Tap on the greyed-out tile of a component open in the other pane

    @Test
    public void tappingTileOfComponentOpenInOtherPaneSwitchesToThatPane() {
        PanelModel m = model();
        m.layoutChanged(411, false);            // phone in portrait: only one pane is visible
        m.setOpen(0, MORSE);                    // Morse runs in A
        m.switchPane();                         // the user is in B, where its tile is greyed out
        assertEquals(1, m.focus());
        m.switchToPane(MORSE, 1);
        assertEquals(0, m.focus());             // the tap switched to A
        assertTrue(m.isShown(0));
        assertFalse(m.isShown(1));
        assertEquals(1, m.shownMask());
    }

    @Test
    public void tappingTileSwitchesFromPaneAToo() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.setOpen(1, ZAPISNIK);                 // the notebook runs in the hidden B, the user is in A
        assertEquals(0, m.focus());
        m.switchToPane(ZAPISNIK, 0);
        assertEquals(1, m.focus());
        assertEquals(2, m.shownMask());
    }

    @Test
    public void tappingTileKeepsTheStateOfBothPanes() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.setOpen(1, BRAILLE);
        m.switchToPane(BRAILLE, 0);
        assertEquals(PanelModel.NONE, m.open(0));   // nothing was closed or opened
        assertEquals(BRAILLE, m.open(1));
    }

    @Test
    public void tappingTileDoesNothingWhenBothPanesAreVisible() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        m.switchToPane(MORSE, 1);               // both panes are visible, there is nowhere to switch
        assertEquals(0, m.focus());
        assertTrue(m.isSplit());
        assertEquals(3, m.shownMask());
        m.setOpen(0, PanelModel.NONE);
        m.setOpen(1, MORSE);
        m.switchToPane(MORSE, 0);
        assertEquals(0, m.focus());
        assertEquals(3, m.shownMask());
        assertEquals(MORSE, m.open(1));
    }

    @Test
    public void tappingTileIgnoresComponentNotOpenInOtherPane() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.setOpen(0, MORSE);
        m.switchPane();                         // the user is in B
        m.switchToPane(BRAILLE, 1);             // Braille is not running in A: its tile is not greyed out
        assertEquals(1, m.focus());
        m.setOpen(0, PanelModel.NONE);
        m.switchToPane(MORSE, 1);               // nor is Morse, when it was closed in A meanwhile
        assertEquals(1, m.focus());
    }

    @Test
    public void tappingTileFromHiddenPaneDoesNothing() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        m.switchToPane(MORSE, 1);               // A is visible, one cannot tap in B
        assertEquals(0, m.focus());
    }

    @Test
    public void tappingTileSwitchesInNarrowWindowEvenWhenSplitIsWanted() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.activate(1);                          // the user worked in B last
        m.setOpen(0, MORSE);
        m.layoutChanged(540, false);            // the window narrowed to a single pane (B)
        assertFalse(m.isSplit());
        assertEquals(1, m.focus());
        m.switchToPane(MORSE, 1);
        assertEquals(0, m.focus());
        assertTrue(m.wanted());                 // the wish for two panes side by side stays
        bigWindow(m);
        assertTrue(m.isSplit());
    }

    // Switching, hiding and swapping panes

    @Test
    public void switchingTogglesBetweenAAndB() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.switchPane();
        assertEquals(1, m.focus());
        assertTrue(m.isShown(1));
        assertFalse(m.isShown(0));
        assertEquals(2, m.shownMask());
        m.switchPane();
        assertEquals(0, m.focus());
        assertEquals(1, m.shownMask());
    }

    @Test
    public void switchingKeepsTheStateOfBothPanes() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.setOpen(0, MORSE);
        m.setOpen(1, ZAPISNIK);
        m.switchPane();
        m.switchPane();
        m.switchPane();
        assertEquals(MORSE, m.open(0));
        assertEquals(ZAPISNIK, m.open(1));
    }

    @Test
    public void switchingDoesNothingWhenBothPanesAreVisible() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.switchPane();
        assertEquals(0, m.focus());
        assertTrue(m.isSplit());
        assertEquals(3, m.shownMask());
    }

    @Test
    public void closingRightPaneKeepsLeftOne() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        m.close(1);
        assertFalse(m.isSplit());
        assertTrue(m.isShown(0));
        assertFalse(m.isShown(1));
        assertEquals(MORSE, m.open(0));         // the hidden pane forgot nothing
        assertEquals(BRAILLE, m.open(1));
    }

    @Test
    public void closingLeftPaneKeepsRightOne() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        m.close(0);
        assertFalse(m.isSplit());
        assertFalse(m.isShown(0));
        assertTrue(m.isShown(1));
        assertEquals(1, m.focus());
        assertEquals(MORSE, m.open(0));
        assertEquals(BRAILLE, m.open(1));
    }

    @Test
    public void closingSwappedPanesHidesTheOneThatWasClosed() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.swap();
        assertEquals(1, m.leftPane());
        m.close(m.leftPane());                  // B is on the left now: B is closed, A stays
        assertEquals(0, m.focus());
        assertTrue(m.isShown(0));
        assertFalse(m.isShown(1));
    }

    @Test
    public void closingNeedsTwoVisiblePanes() {
        PanelModel m = model();
        bigWindow(m);
        m.close(0);                             // the only pane cannot be closed
        assertTrue(m.isShown(0));
        m.openBoth();
        m.close(5);
        assertEquals(0, m.focus());
        assertTrue(m.isSplit());
    }

    @Test
    public void closedPaneComesBackWhereItWas() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        m.close(0);
        m.openBoth();
        assertTrue(m.isSplit());
        assertEquals(0, m.leftPane());          // A on the left again
        assertEquals(MORSE, m.open(0));         // and in what the user left it
        assertEquals(BRAILLE, m.open(1));
    }

    @Test
    public void swapExchangesSidesAndKeepsContent() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        m.swap();
        assertTrue(m.swapped());
        assertEquals(1, m.leftPane());
        assertEquals(0, m.rightPane());
        assertEquals(MORSE, m.open(0));
        assertEquals(BRAILLE, m.open(1));
        assertEquals(3, m.shownMask());
        m.swap();
        assertEquals(0, m.leftPane());
    }

    @Test
    public void openBothNeedsRoom() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.openBoth();
        assertFalse(m.wanted());
        assertFalse(m.isSplit());
        m.layoutChanged(1280, true);            // wide but low window
        m.openBoth();
        assertFalse(m.wanted());
    }

    // Resizing the window

    @Test
    public void narrowedWindowHidesAPaneButKeepsBoth() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        m.layoutChanged(540, false);
        assertFalse(m.isSplit());
        assertEquals(MORSE, m.open(0));         // nothing was thrown away
        assertEquals(BRAILLE, m.open(1));
        assertEquals(1, m.shownMask());
        bigWindow(m);
        assertTrue(m.isSplit());
        assertEquals(MORSE, m.open(0));
        assertEquals(BRAILLE, m.open(1));
    }

    @Test
    public void narrowedWindowShowsThePaneUsedLast() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.activate(1);                          // the user worked in B last
        m.layoutChanged(540, false);
        assertTrue(m.isShown(1));
        assertFalse(m.isShown(0));
    }

    @Test
    public void lowWindowHidesAPaneButKeepsBoth() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.setOpen(0, MORSE);
        m.setOpen(1, BRAILLE);
        m.layoutChanged(1280, true);            // the window got flat
        assertFalse(m.canSplit());
        assertEquals(MORSE, m.open(0));
        assertEquals(BRAILLE, m.open(1));
    }

    @Test
    public void switchingInNarrowWindowDoesNotChangeTheWish() {
        PanelModel m = model();
        bigWindow(m);
        m.openBoth();
        m.layoutChanged(540, false);
        m.switchPane();
        assertTrue(m.wanted());                 // switching in a narrow window does not change the wish
        bigWindow(m);
        assertTrue(m.isSplit());
    }

    @Test
    public void activatingNeverRevealsAHiddenPane() {
        PanelModel m = model();
        m.layoutChanged(411, false);
        m.activate(1);                          // B is hidden: nothing happens
        assertEquals(0, m.focus());
        m.switchPane();
        m.activate(1);
        assertEquals(1, m.focus());
        m.activate(7);
        assertEquals(1, m.focus());
    }

    @Test
    public void restoreBringsBackFocusAndSwap() {
        PanelModel m = model();
        bigWindow(m);
        m.restore(1, true);
        assertEquals(1, m.focus());
        assertTrue(m.swapped());
        m.restore(5, false);                    // a nonsense pane is ignored
        assertEquals(1, m.focus());
        assertFalse(m.swapped());
    }

    @Test
    public void paneLetters() {
        assertEquals("A", PanelModel.letter(0));
        assertEquals("B", PanelModel.letter(1));
    }

    // Divider

    @Test
    public void panesStartEqual() {
        PanelModel m = model();
        bigWindow(m);
        assertEquals(0.5, m.fraction(), 0);
        assertEquals(580, m.leftWidth(), 0);            // (1180 - divider 20) / 2
        assertEquals(580, m.rightWidth(), 0);
        assertTrue(m.isCentered());
    }

    @Test
    public void draggingMovesTheDivider() {
        PanelModel m = model();
        bigWindow(m);
        m.drag(700);
        assertEquals(700, m.leftWidth(), EPS);
        assertEquals(460, m.rightWidth(), EPS);
        assertEquals(1180, m.leftWidth() + PanelGeometry.GUTTER + m.rightWidth(), EPS);
        assertFalse(m.isCentered());
    }

    @Test
    public void dividerStopsWhereAPaneWouldGetTooNarrow() {
        PanelModel m = model();
        bigWindow(m);
        m.drag(100);
        assertEquals(PanelGeometry.MIN_PANE, m.leftWidth(), EPS);
        m.drag(5000);
        assertEquals(PanelGeometry.MIN_PANE, m.rightWidth(), EPS);
        m.drag(-50);
        assertEquals(PanelGeometry.MIN_PANE, m.leftWidth(), EPS);
    }

    @Test
    public void dividerSnapsToTheMiddle() {
        PanelModel m = model();
        bigWindow(m);
        m.drag(700);
        m.drag(590);                            // 10 dp from the middle (580): snaps
        assertTrue(m.isCentered());
        assertEquals(0.5, m.fraction(), 0);
        m.drag(600);                            // 20 dp from the middle: no more
        assertEquals(600, m.leftWidth(), EPS);
    }

    @Test
    public void dividerKeepsPanesWideEnoughOnPortraitTablet() {
        PanelModel m = model();
        m.layoutChanged(820, false);            // tablet in portrait: 800 dp are shared
        m.drag(0);
        assertEquals(PanelGeometry.MIN_PANE, m.leftWidth(), EPS);
        assertEquals(440, m.rightWidth(), EPS);
        m.drag(1000);
        assertEquals(PanelGeometry.MIN_PANE, m.rightWidth(), EPS);
    }

    @Test
    public void dividerPositionIsRememberedAfterDragEnds() {
        PanelModel m = model();
        bigWindow(m);
        m.drag(700);
        assertEquals(0.5, model().fraction(), 0);       // nothing is stored while dragging
        m.endDrag();
        PanelModel again = model();
        bigWindow(again);
        assertEquals(700, again.leftWidth(), EPS);
    }

    @Test
    public void resetRestoresEqualPanesAndRemembersThem() {
        PanelModel m = model();
        bigWindow(m);
        m.drag(700);
        m.endDrag();
        m.resetFraction();
        assertTrue(m.isCentered());
        assertEquals(0.5, model().fraction(), 0);
    }

    @Test
    public void proportionSurvivesNarrowWindowAndComesBack() {
        PanelModel m = model();
        bigWindow(m);
        m.drag(800);                            // 800 of 1160
        m.endDrag();
        double wanted = m.fraction();
        m.layoutChanged(820, false);            // tablet in portrait
        assertTrue(m.leftWidth() >= PanelGeometry.MIN_PANE);
        assertTrue(m.rightWidth() >= PanelGeometry.MIN_PANE - EPS);
        assertEquals(wanted, m.fraction(), 0);  // narrowing the window did not change the setting
        bigWindow(m);
        assertEquals(800, m.leftWidth(), EPS);  // and the divider is where the user left it again
    }

    @Test
    public void brokenStoredFractionFallsBackToMiddle() {
        store.fraction = 7.0;
        assertEquals(0.5, model().fraction(), 0);
        store.fraction = -1.0;
        assertEquals(0.5, model().fraction(), 0);
        store.fraction = Double.NaN;
        assertEquals(0.5, model().fraction(), 0);
    }

    @Test
    public void nudgeMovesDividerByStepAndStaysInRange() {
        PanelModel m = model();
        bigWindow(m);
        m.nudge(1);
        assertEquals(580 + PanelModel.NUDGE_STEP, m.leftWidth(), EPS);
        m.nudge(-1);
        assertTrue(m.isCentered());
        m.nudge(-100);
        assertEquals(PanelGeometry.MIN_PANE, m.leftWidth(), EPS);
        assertEquals(m.fraction(), model().fraction(), 0.0001);     // a move by the screen reader is stored at once
    }

    @Test
    public void geometryIsSaneInWindowTooNarrowToSplit() {
        PanelModel m = model();
        m.layoutChanged(300, false);
        m.drag(10);
        assertEquals(280, m.leftWidth() + m.rightWidth(), EPS);
        assertTrue(m.leftWidth() >= 0);
        assertTrue(m.rightWidth() >= 0);
        PanelModel none = model();              // before the first measure of the window
        none.drag(100);
        assertEquals(0.5, none.fraction(), 0);
    }

    @Test
    public void pureGeometryHelpers() {
        assertEquals(580, PanelGeometry.leftWidth(0.5, 1180), 0);
        assertEquals(PanelGeometry.MIN_PANE, PanelGeometry.leftWidth(0, 1180), 0);
        assertEquals(1160 - PanelGeometry.MIN_PANE, PanelGeometry.leftWidth(1, 1180), 0);
        assertEquals(0, PanelGeometry.available(10), 0);
    }

}
