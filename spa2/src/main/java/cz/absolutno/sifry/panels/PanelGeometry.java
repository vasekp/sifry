package cz.absolutno.sifry.panels;

/**
 * Sizes of the two-pane layout: pure functions without any state, so that the layout class can call them while
 * placing the panes (everything is in dp). Same numbers as on iOS.
 */
public final class PanelGeometry {

    private PanelGeometry() {
    }

    /** Width of the divider between the panes. */
    public static final float GUTTER = 20;
    /**
     * The narrowest a single pane may get. The components are verified from the width of a small phone (360 dp);
     * the divider does not go below it.
     */
    public static final float MIN_PANE = 360;
    /** The narrowest window that offers two panes side by side: both have at least {@link #MIN_PANE}. */
    public static final float MIN_WIDTH = 2 * MIN_PANE + GUTTER;
    /** How close to the middle the divider is when it snaps to equal widths while being dragged. */
    public static final float SNAP_DISTANCE = 14;

    /** The width the two panes share: the window without the divider. */
    public static float available(float width) {
        return Math.max(width - GUTTER, 0);
    }

    /** The smallest width of the left pane in a window of this width. */
    public static float leftMin(float width) {
        return Math.min(MIN_PANE, available(width) / 2);
    }

    /**
     * The largest width of the left pane (the right one must not get narrower than {@link #MIN_PANE}). In a window
     * too narrow for two panes (where they are never shown anyway) min and max both come to the middle.
     */
    public static float leftMax(float width) {
        return available(width) - leftMin(width);
    }

    /** Width of the left pane for the share {@code fraction} (0 to 1) of the available width, kept in the limits. */
    public static float leftWidth(double fraction, float width) {
        float value = (float) (fraction * available(width));
        return Math.min(Math.max(value, leftMin(width)), leftMax(width));
    }

}
