package cz.absolutno.sifry.panels;

/** What a pane (and the menu of components in it) may ask of the window that holds both panes. */
public interface PanelHost {

    PanelModel model();

    /**
     * Something changed in the pane: a component was opened or closed in it (by the user: {@code byUser}), or the pane
     * was restored. The window makes the pane the one used last (if it was the user) and redraws what depends on it.
     */
    void paneChanged(int pane, boolean byUser);

    /** Switches to the other pane (when only one is visible). */
    void switchPane();

    /** Shows both panes side by side (when the window is big enough). */
    void openBoth();

    /** Hides the pane from the two that are side by side. */
    void closePane(int pane);

    /** Swaps the left and the right pane. */
    void swapPanes();

    /** A tap on the greyed-out tile of the component that is open in the other pane: show that pane. */
    void switchToPane(int component, int from);

    /** What the pane shows now: the title of the component, or of the main menu. */
    String titleOf(int pane);

}
