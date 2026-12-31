package cz.absolutno.sifry.common.activity;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.preference.PreferenceActivity;
import android.text.ClipboardManager;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.widget.BottomBarView;

/**
 * One component of the app (Morse code, Braille, ...) shown in a pane. It used to be an Activity of its own
 * (BottomBarActivity); as a fragment it can live in either of the two panes A and B next to the other one.
 *
 * <p>The component keeps its tabs (the bar at the bottom) and the fragments of the tabs in its own child fragment
 * manager. The bar with the title and the menu belongs to the pane; the pane asks the component for the state of the
 * menu ({@link #prepareMenu}), passes the menu commands to it ({@link #onMenuItem}) and the Back button
 * ({@link #handleBack}).
 */
@SuppressWarnings("deprecation")
public abstract class ComponentFragment extends Fragment implements FragmentManager.OnBackStackChangedListener {

    private static final int HAS_COPY = 0x1;
    private static final int HAS_PASTE = 0x2;
    private static final int HAS_CLEAR = 0x4;

    /** What the pane that hosts the component needs to be told. */
    public interface Host {
        /** What the menu of the component offers may have changed (another tab, another fragment). */
        void onComponentChanged();

        /** The component cannot go on and asks to be closed. */
        void onCloseRequested();
    }

    private BottomBarView bbar;

    protected abstract int getPrefID();

    /** The component keeps a history of solutions: its settings have the switch (even when there is nothing else). */
    protected boolean hasHistory() {
        return false;
    }

    protected abstract int getHelpID();

    protected abstract void onBottomBarChange(int curIx, int lastIx);

    /**
     * The views exist: set up the bar and add the first fragment. {@code state} is null when the component is
     * created from scratch, and not null when it is restored after the window was re-created (rotation and the like).
     */
    protected void onSetUp(Bundle state) {
    }

    /**
     * Hook for the Back button or gesture: return true when the press was consumed here (e.g. by switching to
     * another tab), false to let the pane close the component.
     */
    protected boolean onBackHandled() {
        return false;
    }

    /**
     * Whether the component shows its first screen: the arrow in the bar of the pane then closes the component, otherwise
     * it works like the Back button (a component with more screens, such as the logbook, overrides it).
     */
    public boolean isAtTopLevel() {
        return true;
    }

    protected void onPreferencesChanged() {
    }

    /** Hook for the items of the bar that belong to a single component (they are hidden before this). */
    protected void onPrepareMenu(Menu menu) {
    }

    /** One of the items of {@link #onPrepareMenu} was chosen: true when it was one of them. */
    protected boolean onOwnMenuItem(int id) {
        return false;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        View v = inflater.inflate(R.layout.bottom_bar_layout, container, false);
        bbar = v.findViewById(R.id.bottom_bar);
        bbar.setOnChangeListener(new BottomBarView.OnChangeListener() {
            public void onChange(int curIx, int lastIx) {
                tabChanged(curIx, lastIx);
            }
        });
        return v;
    }

    /**
     * Another tab was chosen. The fragments of the tabs lie over the fragment of the first tab ("D"), so the way from one
     * of them to another leads through it: it takes over what the tab left behind and gives it to the next one.
     */
    private void tabChanged(int curIx, int lastIx) {
        if (!isAdded() || bbar == null || getChildFragmentManager().isStateSaved())
            return;
        int root = bbar.getRoot();
        if (curIx != root && lastIx != root && leadsThroughRoot(curIx, lastIx)) {
            onBottomBarChange(root, lastIx);
            getChildFragmentManager().executePendingTransactions();
            lastIx = root;
        }
        onBottomBarChange(curIx, lastIx);
    }

    /** Whether the way between two tabs leads through the first one; false when the component deals with it itself. */
    protected boolean leadsThroughRoot(int curIx, int lastIx) {
        return true;
    }

    @Override
    public void onViewCreated(View view, Bundle state) {
        super.onViewCreated(view, state);
        onSetUp(state);
        getChildFragmentManager().addOnBackStackChangedListener(this);
    }

    @Override
    public void onDestroyView() {
        getChildFragmentManager().removeOnBackStackChangedListener(this);
        bbar = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        notifyHost();
    }

    public void onBackStackChanged() {
        notifyHost();
    }

    private void notifyHost() {
        Fragment parent = getParentFragment();
        if (parent instanceof Host)
            ((Host) parent).onComponentChanged();
    }

    /** What the menu of the component offers has changed (the fragment of a tab calls it through its own invalidateMenu). */
    final void invalidateMenu() {
        notifyHost();
    }

    /** The same for the items of the component itself (see {@link #onPrepareMenu}). */
    protected final void refreshMenu() {
        notifyHost();
    }

    public final BottomBarView getBBar() {
        return bbar;
    }

    /** The component cannot go on (e.g. its data are missing): asks the pane to close it. */
    public final void requestClose() {
        Fragment parent = getParentFragment();
        if (parent instanceof Host)
            ((Host) parent).onCloseRequested();
    }

    protected final AbstractDFragment getCurrFragment() {
        return (AbstractDFragment) getChildFragmentManager().findFragmentById(R.id.content);
    }

    /** The Back button was pressed while this component is open: true when the component dealt with it. */
    public final boolean handleBack() {
        return bbar != null && onBackHandled();
    }

    /** Called by the window after a return from the settings in which something was changed. */
    public final void dispatchPreferencesChanged() {
        onPreferencesChanged();
        AbstractDFragment f = getCurrFragment();
        if (f != null)
            f.onPreferencesChanged();
    }

    /** The pane of the component was uncovered (the user switched to it). */
    public final void dispatchPaneShown() {
        AbstractDFragment f = getCurrFragment();
        if (f != null)
            f.onPaneShown();
    }

    /** Called by the window once its fragments are resumed (to find the dialogs that survived a re-creation). */
    public final void dispatchResumeFragments() {
        AbstractDFragment f = getCurrFragment();
        if (f != null)
            f.onResumeFragments();
    }

    /** Shows or hides the items of the component's menu according to what the current fragment can do. */
    public final void prepareMenu(Menu menu) {
        AbstractDFragment f = getCurrFragment();
        int caps = (f != null) ? f.getMenuCaps() : 0;
        setVisible(menu, R.id.mCtxSettings, getPrefID() != 0 || hasHistory());
        setVisible(menu, R.id.mCtxCopy, (caps & HAS_COPY) != 0);
        setVisible(menu, R.id.mCtxPaste, (caps & HAS_PASTE) != 0);
        setVisible(menu, R.id.mCtxClear, (caps & HAS_CLEAR) != 0);
        MenuItem clear = menu.findItem(R.id.mCtxClear);
        if (clear != null && isAdded()) {
            CharSequence title = (f != null) ? f.getClearTitle() : null;
            clear.setTitle(title != null ? title : getString(R.string.tClear));
        }
        CharSequence[] extras = (f != null) ? f.getExtraCommands() : null;
        for (int i = 0; i < EXTRA_IDS.length; i++) {
            MenuItem item = menu.findItem(EXTRA_IDS[i]);
            if (item == null)
                continue;
            boolean show = extras != null && i < extras.length && extras[i] != null;
            item.setVisible(show);
            if (show)
                item.setTitle(extras[i]);
        }
        setVisible(menu, R.id.mCtxTeam, false);
        onPrepareMenu(menu);
    }

    private static final int[] EXTRA_IDS = {R.id.mCtxExtra0, R.id.mCtxExtra1, R.id.mCtxExtra2, R.id.mCtxExtra3};

    private static void setVisible(Menu menu, int id, boolean visible) {
        MenuItem item = menu.findItem(id);
        if (item != null)
            item.setVisible(visible);
    }

    /** A command of the component's menu was chosen. */
    @SuppressLint("InlinedApi") /* EXTRA_*, using the value of EXTRA_SHOW_FRAGMENT_ARGUMENTS in SettingsActivity */
    public final boolean onMenuItem(MenuItem item) {
        Activity activity = getActivity();
        if (activity == null)
            return false;
        AbstractDFragment currFragment = getCurrFragment();
        int id = item.getItemId();
        if (id == R.id.mCtxSettings) {
            Intent intent = new Intent(activity, SettingsActivity.class);
            Bundle b = new Bundle();
            b.putInt(App.SPEC, getPrefID());
            b.putBoolean(App.HISTORY, hasHistory());
            intent.putExtra(PreferenceActivity.EXTRA_NO_HEADERS, true);
            /* Class does not exist in Gingerbread => getName() results in a NoClassDefFoundError */
            intent.putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT, "cz.absolutno.sifry.common.activity.SettingsFragment");
            intent.putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS, b);
            startActivity(intent);
            return true;
        } else if (id == R.id.mCtxHelp) {
            Intent intent = new Intent(activity, HelpActivity.class);
            intent.putExtra(App.SPEC, getHelpID());
            startActivity(intent);
            return true;
        } else if (id == R.id.mCtxCopy && currFragment != null) {
            String s = currFragment.onCopy();
            if (s != null && !s.equals(""))
                //noinspection ConstantConditions
                ((ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE)).setText(s.replace('·', ' '));
            else
                Utils.toast(R.string.tErrCopy);
            return true;
        } else if (id == R.id.mCtxPaste && currFragment != null) {
            //noinspection ConstantConditions
            CharSequence cs = ((ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE)).getText();
            if (cs != null && cs.length() != 0)
                currFragment.onPaste(cs.toString());
            else
                Utils.toast(R.string.tErrPaste);
            return true;
        } else if (id == R.id.mCtxClear && currFragment != null) {
            currFragment.onClear();
            return true;
        }
        for (int i = 0; i < EXTRA_IDS.length; i++) {
            if (id == EXTRA_IDS[i] && currFragment != null) {
                currFragment.onExtraCommand(i);
                return true;
            }
        }
        return onOwnMenuItem(id);
    }

}
