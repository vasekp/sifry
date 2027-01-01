package cz.absolutno.sifry.tabulky;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The sizes of the tab "Dešifrovat" of the cipher tables; the cases of the iOS TabulkyLayoutTests. */
public class TabulkyDecodeLayoutTest {

    private static final float EPS = 0.02f, CAPTION = 18, SELECTORS = 58, MIN = 100;
    /** The ratios of the boards: the Polish cross, the square of Polybius with the numbers, the keypad. */
    private static final float[][] BOARDS = {{3, 1}, {1, 1}, {1.2f, 1}, {2.5f, 1}};

    private static TabulkyDecodeLayout layout(float w, float h, boolean compact, float[] board, boolean digits) {
        return layout(w, h, compact, board, digits, true);
    }

    private static TabulkyDecodeLayout layout(float w, float h, boolean compact, float[] board, boolean digits, boolean input) {
        return new TabulkyDecodeLayout(w, h, compact, board[0], board[1], MIN, digits, input, SELECTORS, CAPTION);
    }

    /** What is left for the solution of an upright phone; the board is a square entered by coordinates too. */
    private static float solution(TabulkyDecodeLayout l, float h) {
        return h - l.boardHeight - TabulkyDecodeLayout.PADDING - SELECTORS - 5 * TabulkyDecodeLayout.SPACING - 2 * CAPTION
                - TabulkyDecodeLayout.DIGITS - 2 * TabulkyDecodeLayout.DIGITS_MARGIN
                - TabulkyDecodeLayout.DELETE_HEIGHT - TabulkyDecodeLayout.BOTTOM;
    }

    /** The entered symbols get their room, but only while the board does not get too small. */
    @Test
    public void enteredSymbolsYieldToASmallBoard() {
        TabulkyDecodeLayout l = layout(360, 620, false, BOARDS[1], true);
        assertEquals(TabulkyDecodeLayout.MIN_INPUT_SOLUTION, solution(l, 620), EPS);
        assertEquals(TabulkyDecodeLayout.MIN_SOLUTION, solution(layout(360, 620, false, BOARDS[1], true, false), 620), EPS);
        l = layout(360, 485, false, BOARDS[1], true);
        assertEquals(TabulkyDecodeLayout.MIN_STACKED_BOARD, l.boardHeight, EPS);
        assertTrue(solution(l, 485) > TabulkyDecodeLayout.MIN_SOLUTION && solution(l, 485) < TabulkyDecodeLayout.MIN_INPUT_SOLUTION);
        assertEquals(485, l.contentHeight, EPS);
    }

    @Test
    public void uprightPhoneHasTheBoardOverTheWholeWidth() {
        TabulkyDecodeLayout l = layout(411, 740, false, BOARDS[0], true);
        assertFalse(l.side);
        assertFalse(l.digitsAside);
        assertFalse(l.deleteBeside);
        assertEquals(411 - 2 * TabulkyDecodeLayout.PADDING, l.boardWidth, EPS);
        assertEquals(740, l.contentHeight, EPS);
    }

    @Test
    public void phoneOnItsSideHasTheDigitsOnTheLeft() {
        TabulkyDecodeLayout l = layout(820, 300, true, BOARDS[0], true);
        assertTrue(l.side);
        assertTrue(l.digitsAside);
        assertFalse(layout(820, 300, true, BOARDS[3], false).digitsAside);
        assertFalse(layout(1200, 700, false, BOARDS[0], true).digitsAside);
    }

    @Test
    public void deleteKeyMovesBesideALowBoard() {
        assertTrue(layout(820, 200, true, BOARDS[1], true).deleteBeside);
        assertFalse(layout(820, 300, true, BOARDS[1], true).deleteBeside);
    }

    /** When not even the smallest board fits, the content is higher than the pane and scrolls. */
    @Test
    public void lowPaneScrolls() {
        TabulkyDecodeLayout l = layout(300, 301, false, BOARDS[1], true);
        assertEquals(MIN, l.boardHeight, EPS);
        assertTrue(l.contentHeight > 301);
    }

    @Test
    public void everySizeKeepsTheRules() {
        for (float[] board : BOARDS)
            for (int w = 320; w <= 1300; w += 35)
                for (int h = 240; h <= 1300; h += 35)
                    for (int k = 0; k < 4; k++) {
                        boolean digits = (k & 1) != 0, compact = (k & 2) != 0 && w > h && h < 480;
                        TabulkyDecodeLayout l = layout(w, h, compact, board, digits);
                        String note = w + " x " + h + " / " + board[0] + " " + digits + " " + compact;
                        assertEquals(note, board[0] / board[1], l.boardWidth / l.boardHeight, EPS);
                        assertTrue(note, l.boardWidth <= l.entryWidth + EPS);
                        assertTrue(note, l.column <= (l.side ? w : TabulkyDecodeLayout.MAX_WIDTH) + EPS);
                        assertTrue(note, l.contentHeight >= h);
                        if (l.side) {
                            float right = l.leftWidth + TabulkyDecodeLayout.PADDING + l.entryWidth + TabulkyDecodeLayout.PADDING;
                            if (l.deleteBeside)
                                right += TabulkyDecodeLayout.DELETE_WIDTH + TabulkyDecodeLayout.PADDING;
                            assertTrue(note + ": " + right, right <= w + EPS);
                        }
                    }
    }

}
