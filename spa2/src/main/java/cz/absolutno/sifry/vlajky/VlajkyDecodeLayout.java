package cz.absolutno.sifry.vlajky;

/**
 * The sizes of the tab "Dešifrovat" of the flags (dp), as in the iOS app. Upright: the chosen flags with the solution on
 * top, below them the area for the sketch, the guesses and the delete key. On its side: the flags and the solution with
 * the guesses on the left, the area with the delete key below it on the right, as big as the height allows.
 */
final class VlajkyDecodeLayout {

    static final float MAX_WIDTH = 700, PADDING = 12, SIDE_TOP = 8, SPACING = 6, BOTTOM = 8;
    static final float DELETE_WIDTH = 60, DELETE_HEIGHT = 44;
    /** The row of the chosen flags: a flag (at most 34) with the free space above and below it. */
    static final int FLAG_ROW = 50;
    /** The row of the flags and a line of the solution, both with their captions. */
    static final float MIN_SOLUTION = 148;
    static final float MIN_GESTURE = 120;
    /** The least part of the width for the solution when it is on the left. */
    static final float MIN_LEFT_SHARE = 0.35f;
    /** The area for the sketch is 3 : 2. */
    static final float RATIO = 1.5f;

    final boolean side;
    final float column, leftWidth, gestureWidth, gestureHeight;

    /**
     * @param caption     the height of a caption
     * @param predictions the height of the guesses with their caption
     */
    VlajkyDecodeLayout(float w, float h, float caption, float predictions) {
        side = w > h;
        float width, height;
        if (side) {
            column = w;
            width = w * (1 - MIN_LEFT_SHARE) - PADDING;
            height = h - SIDE_TOP - caption - DELETE_HEIGHT - BOTTOM;
        } else {
            column = Math.min(w, MAX_WIDTH);
            width = column;
            height = h - PADDING - MIN_SOLUTION - (SPACING + caption + SPACING + SPACING + predictions + SPACING + DELETE_HEIGHT + BOTTOM);
        }
        gestureWidth = Math.min(Math.max(width, 0), Math.max(height, MIN_GESTURE) * RATIO);
        gestureHeight = gestureWidth / RATIO;
        leftWidth = side ? w - gestureWidth - PADDING : column;
    }

}
