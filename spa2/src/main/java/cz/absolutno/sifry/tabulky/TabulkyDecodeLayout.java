package cz.absolutno.sifry.tabulky;

/**
 * The sizes of the tab "Dešifrovat" of the cipher tables (dp), as in the iOS app. Upright: the choice of the table and the
 * solution on top, below them the board, the digits of the coordinates, and at the very bottom the delete key. On its
 * side: the choice with the solution on the left (on a phone the digits too, so that the board gets all the height), the
 * board and the delete key on the right.
 */
final class TabulkyDecodeLayout {

    static final float MAX_WIDTH = 700, PADDING = 12, SPACING = 6, BOTTOM = 8;
    static final float DELETE_WIDTH = 60, DELETE_HEIGHT = 44;
    /** The height of the digits and the free space above and below them. */
    static final float DIGITS = 46, DIGITS_MARGIN = 5;
    /** The solution with its caption keeps at least two lines. */
    static final float MIN_SOLUTION = 90;
    /**
     * The same for the tables that show the entered symbols above the solution: their row (at most 46) and a line of the
     * solution, both with their captions. It yields down to {@link #MIN_SOLUTION} when a small board would not fit.
     */
    static final float MIN_INPUT_SOLUTION = 144;
    /** With a lower board the delete key goes beside it rather than below it. */
    static final float MIN_STACKED_BOARD = 120;
    /** The part of the width for the choice and the solution when they are on the left. */
    static final float LEFT_SHARE = 0.4f;

    final boolean side;
    /** The digits are on the left below the solution, not below the board. */
    final boolean digitsAside;
    /** The delete key has a column of its own to the right of the board, not a row below it. */
    final boolean deleteBeside;
    final float column, leftWidth, entryWidth, boardWidth, boardHeight;
    /** The whole height, and more when not even the smallest board fits (then the content scrolls). */
    final float contentHeight;

    /**
     * @param compact   a phone on its side (little height)
     * @param relWidth  the ratio of the sides of the board
     * @param minHeight the smallest height of the board
     * @param digits    the table can be entered by coordinates too
     * @param input     the entered symbols are above the solution
     * @param selectors the height of the choice of the table
     * @param caption   the height of a caption
     */
    TabulkyDecodeLayout(float w, float h, boolean compact, float relWidth, float relHeight, float minHeight,
                        boolean digits, boolean input, float selectors, float caption) {
        side = w > h;
        digitsAside = side && compact && digits;
        float sour = digits ? SPACING + caption + DIGITS + 2 * DIGITS_MARGIN : 0;
        float height, left, right;
        if (side) {
            column = w;
            leftWidth = w * LEFT_SHARE;
            float under = digitsAside ? 0 : sour;
            float stacked = PADDING + caption + SPACING + under + SPACING + DELETE_HEIGHT + BOTTOM;
            deleteBeside = h - stacked < Math.max(minHeight, MIN_STACKED_BOARD);
            float free = w - leftWidth - 2 * PADDING;
            entryWidth = Math.max(deleteBeside ? free - DELETE_WIDTH - PADDING : free, 0);
            right = deleteBeside ? PADDING + caption + SPACING + under + BOTTOM : stacked;
            left = PADDING + selectors + SPACING + (digitsAside ? sour : 0) + BOTTOM;
            height = h - right;
        } else {
            column = Math.min(w, MAX_WIDTH);
            leftWidth = column;
            deleteBeside = false;
            entryWidth = Math.max(column - 2 * PADDING, 0);
            left = 0;
            float rest = PADDING + selectors + SPACING + SPACING + caption + SPACING + sour + SPACING + DELETE_HEIGHT + BOTTOM;
            float room = h - rest - Math.max(minHeight, MIN_STACKED_BOARD);
            right = rest + (input ? Math.max(Math.min(MIN_INPUT_SOLUTION, room), MIN_SOLUTION) : MIN_SOLUTION);
            height = h - right;
        }
        float unit = Math.min(entryWidth / relWidth, Math.max(height, minHeight) / relHeight);
        boardWidth = relWidth * unit;
        boardHeight = relHeight * unit;
        contentHeight = Math.max(h, Math.max(right + boardHeight, side ? left + MIN_SOLUTION : 0));
    }

}
