package cz.absolutno.sifry.braille;

/**
 * The six dots of the input area and what the fingers do with them: a tap switches a dot, a drag marks all the dots on
 * its way and never clears any. The methods that return a boolean tell whether a dot has changed.
 */
final class BrailleTouch {

    /** The area that reacts is a bit larger than the circle (the dots are four radii apart, so the areas stay apart). */
    private static final float HIT = 1.6f;

    private final boolean[] in = new boolean[6];
    private float w, h, r;

    /** The first finger is down. */
    private boolean active = false;
    /** Where the first finger was at the last event. */
    private float lastX, lastY;
    /** The marked dot where the touch began: a tap clears it when the finger goes up, a drag leaves it marked. */
    private int unmark = -1;

    void setSize(float w, float h) {
        this.w = w;
        this.h = h;
        r = h / 12;
    }

    float getRadius() {
        return r;
    }

    float getX(int ix) {
        return ((ix / 3) * 2 - 1) * h / 6 + w / 2;
    }

    float getY(int ix) {
        return (ix % 3) * h / 3 + h / 6;
    }

    boolean isMarked(int ix) {
        return in[ix];
    }

    int getVal() {
        int x = 0;
        for (int i = 0; i < 6; i++)
            if (in[i]) x += 1 << i;
        return x;
    }

    void setVal(int x) {
        for (int i = 0; i < 6; i++)
            in[i] = ((x & (1 << i)) != 0);
    }

    /** The first finger touched the area. */
    boolean down(float x, float y) {
        active = true;
        lastX = x;
        lastY = y;
        unmark = -1;
        int ix = index(x, y);
        if (ix >= 0 && in[ix]) {
            unmark = ix;
            return false;
        }
        return mark(ix);
    }

    /**
     * The first finger moved: all the dots on its way are marked, a quick finger may jump over a whole dot between two
     * events. With more fingers down ({@code alone} is false) only its position is remembered.
     */
    boolean move(float x, float y, boolean alone) {
        if (!active)
            return false;
        boolean changed = false;
        int steps = alone ? Math.max(1, (int) (Math.hypot(x - lastX, y - lastY) / Math.max(r / 2, 1))) : 0;
        for (int i = 1; i <= steps; i++) {
            int ix = index(lastX + (x - lastX) * i / steps, lastY + (y - lastY) * i / steps);
            if (ix < 0 || ix == unmark)
                continue;
            unmark = -1;
            changed |= mark(ix);
        }
        lastX = x;
        lastY = y;
        return changed;
    }

    /** The first finger went up. */
    boolean up() {
        boolean changed = active && unmark >= 0 && in[unmark];
        if (changed)
            in[unmark] = false;
        cancel();
        return changed;
    }

    /** The touch was taken away: the dots stay as they are. */
    void cancel() {
        active = false;
        unmark = -1;
    }

    boolean isActive() {
        return active;
    }

    /** Another finger touched the area, also in the middle of a drag. */
    boolean tap(float x, float y) {
        int ix = index(x, y);
        if (ix < 0)
            return false;
        in[ix] = !in[ix];
        return true;
    }

    private boolean mark(int ix) {
        if (ix < 0 || in[ix])
            return false;
        in[ix] = true;
        return true;
    }

    private int index(float x, float y) {
        for (int ix = 0; ix < 6; ix++)
            if (Math.hypot(getX(ix) - x, getY(ix) - y) < HIT * r)
                return ix;
        return -1;
    }

}
