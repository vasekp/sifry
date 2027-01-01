package cz.absolutno.sifry.panels;

/**
 * Two panes A and B, both of which live in the window all the time (each has its own stack and the state of its
 * component), but of which only one is visible, or both side by side in a big window (tablet, unfolded phone).
 * The state shared by both panes of one window. It is a port of the iOS SplitModel, with the same rules.
 *
 * <p>Each pane has a number: 0 = A, 1 = B. A hidden pane is never thrown away: it keeps what was open in it and
 * goes on from there when shown again. Closing a pane ({@link #close}) only hides it.
 *
 * <p>What is visible follows from three things: the wish for two panes side by side ({@link #wanted()}), the size
 * of the window ({@link #canSplit()}) and the pane shown when there are not two ({@link #focus()}). On a phone, and in
 * a narrow window, only the pane {@code focus} is therefore visible and the user switches between A and B
 * ({@link #switchPane}). Between the panes side by side there is a divider, with which the user changes how much
 * room each pane gets ({@link #fraction()}); the panes can be swapped ({@link #swap}).
 *
 * <p>Pure Java without Android classes so that it can be tested on the JVM.
 */
public final class PanelModel {

    public static final int PANES = 2;
    /** Nothing open in a pane: it shows the menu of components. */
    public static final int NONE = -1;
    /** How far (in dp) one step of an accessibility scroll action moves the divider. */
    public static final float NUDGE_STEP = 40;

    /** Where the two settings that outlive a run of the app are kept. */
    public interface Store {
        boolean wanted();

        void setWanted(boolean wanted);

        /** The stored share of the left pane, or NaN when none is stored. */
        double fraction();

        void setFraction(double fraction);
    }

    private final Store store;

    /**
     * The user wants both panes side by side (remembered between runs). It takes effect only when they fit; in a
     * narrower window the wish stays remembered, and when the window widens the panes return side by side.
     */
    private boolean wanted;
    /**
     * The pane shown on the whole window when there are not two side by side: 0 = A, 1 = B. It is also the pane
     * used last, so the window shows it when it narrows. It is not remembered between runs (the state of the
     * components in the panes would not be restored anyway).
     */
    private int focus = 0;
    /** The panes side by side are swapped: B on the left, A on the right. Only during a run. */
    private boolean swapped = false;
    /**
     * How much of the available width (window without the divider) the left pane gets: 0.5 = equal. It is a share,
     * not dp, so the ratio stays when the device is rotated; it is clipped to the limits only by {@link #leftWidth},
     * so a narrowed window does not lose the user's setting.
     */
    private double fraction;
    /** Width of the window in dp as measured by the layout; zero until the first measure, so one pane to begin with. */
    private float width = 0;
    /** The window is low (phone in landscape): two panes would be only about 400 dp high, without the keyboard. */
    private boolean verticalCompact = false;
    /** What is open in each pane (a component number), or {@link #NONE}. */
    private final int[] open = {NONE, NONE};

    public PanelModel(Store store) {
        this.store = store;
        wanted = store.wanted();
        double stored = store.fraction();
        fraction = (stored >= 0 && stored <= 1) ? stored : 0.5;
    }

    public boolean wanted() {
        return wanted;
    }

    public int focus() {
        return focus;
    }

    public boolean swapped() {
        return swapped;
    }

    public double fraction() {
        return fraction;
    }

    public float width() {
        return width;
    }

    public boolean verticalCompact() {
        return verticalCompact;
    }

    /** The window is big enough for two panes. */
    public boolean canSplit() {
        return width >= PanelGeometry.MIN_WIDTH && !verticalCompact;
    }

    /** Both panes are visible side by side. */
    public boolean isSplit() {
        return wanted && canSplit();
    }

    /** The pane is visible: either both are, or it is the one the window shows alone. */
    public boolean isShown(int pane) {
        return isSplit() || pane == focus;
    }

    /** Which panes are visible, as a number that changes whenever that changes (bit 0 = A, bit 1 = B). */
    public int shownMask() {
        return (isShown(0) ? 1 : 0) | (isShown(1) ? 2 : 0);
    }

    /** The pane on the left and the pane on the right, when side by side. */
    public int leftPane() {
        return swapped ? 1 : 0;
    }

    public int rightPane() {
        return swapped ? 0 : 1;
    }

    /** Width of the left pane in dp at the current width of the window. */
    public float leftWidth() {
        return PanelGeometry.leftWidth(fraction, width);
    }

    /** Width of the right pane in dp. */
    public float rightWidth() {
        return PanelGeometry.available(width) - leftWidth();
    }

    /** The panes are equally wide. */
    public boolean isCentered() {
        return Math.abs(leftWidth() - PanelGeometry.available(width) / 2) < 0.5;
    }

    /** Switches to the other pane (A to B and back) when there are not two visible. Deletes nothing. */
    public void switchPane() {
        if (isSplit())
            return;
        focus = 1 - focus;
    }

    /** Hides the pane from the two side by side; the other stays visible on the whole window. */
    public void close(int pane) {
        if (!isSplit() || pane < 0 || pane >= PANES)
            return;
        wanted = false;
        store.setWanted(false);
        focus = 1 - pane;
    }

    /**
     * Shows both panes side by side if they fit in the window. A hidden pane returns to its place (A on the
     * left, B on the right, after {@link #swap} the other way) in the state in which the user left it.
     */
    public void openBoth() {
        if (!canSplit())
            return;
        wanted = true;
        store.setWanted(true);
    }

    /** Swaps the panes side by side. */
    public void swap() {
        swapped = !swapped;
    }

    /**
     * Marks the pane as used last: it is shown when the window narrows so that only one pane fits. A hidden pane
     * is never revealed by it (it is called only from a pane that is visible).
     */
    public void activate(int pane) {
        if (pane < 0 || pane >= PANES || !isShown(pane))
            return;
        focus = pane;
    }

    /**
     * The window changed its size. No pane is thrown away by it: in a window where two do not fit, the pane
     * {@code focus} is shown and the other stays hidden; when the window widens (and it is the user's wish), the
     * panes return side by side.
     */
    public void layoutChanged(float width, boolean verticalCompact) {
        this.width = width;
        this.verticalCompact = verticalCompact;
    }

    /** Brings back what the model should remember over a re-creation of the window (rotation and the like). */
    public void restore(int focus, boolean swapped) {
        if (focus >= 0 && focus < PANES)
            this.focus = focus;
        this.swapped = swapped;
    }

    /**
     * Moves the divider so that the left pane has {@code proposed} dp. Keeps both panes above
     * {@link PanelGeometry#MIN_PANE} and snaps to equal widths near the middle. Stores nothing, that happens after
     * the drag ends ({@link #endDrag}).
     */
    public void drag(float proposed) {
        float available = PanelGeometry.available(width);
        if (!(available > 0))
            return;
        float left = Math.min(Math.max(proposed, PanelGeometry.leftMin(width)), PanelGeometry.leftMax(width));
        if (Math.abs(left - available / 2) < PanelGeometry.SNAP_DISTANCE)
            left = available / 2;
        fraction = left / available;
    }

    /** The drag ended: stores the position of the divider. */
    public void endDrag() {
        store.setFraction(fraction);
    }

    /** Back to equal widths. */
    public void resetFraction() {
        fraction = 0.5;
        endDrag();
    }

    /** Moves the divider by {@code steps} steps (positive to the right); for the accessibility actions. */
    public void nudge(int steps) {
        drag(leftWidth() + steps * NUDGE_STEP);
        endDrag();
    }

    /** Records which component (its number) is open in the pane, or {@link #NONE}. */
    public void setOpen(int pane, int component) {
        if (pane >= 0 && pane < PANES)
            open[pane] = component;
    }

    /** The component open in the pane, or {@link #NONE}. */
    public int open(int pane) {
        return (pane >= 0 && pane < PANES) ? open[pane] : NONE;
    }

    /**
     * The component open in the other pane than {@code pane} (even a hidden one, which holds it), or {@link #NONE}.
     * The same component cannot be opened in two panes (the notebook would overwrite its file, the settings are
     * stored per component), so its tile is greyed out in the other pane.
     */
    public int openInOtherPane(int pane) {
        int other = 1 - pane;
        if (other < 0 || other >= PANES)
            return NONE;
        return open[other];
    }

    /**
     * A tap on the greyed-out tile of the component, which is open in the other pane: switches to that pane so
     * that the user sees it. When both panes are visible there is nowhere to switch and nothing happens (the tile
     * stays greyed out). Deletes nothing.
     */
    public void switchToPane(int component, int from) {
        if (!isShown(from) || component == NONE || openInOtherPane(from) != component)
            return;
        switchPane();
    }

    /** Name of the pane for people: "A" or "B". */
    public static String letter(int pane) {
        return pane == 0 ? "A" : "B";
    }

}
