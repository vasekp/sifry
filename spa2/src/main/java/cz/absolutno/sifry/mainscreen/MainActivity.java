package cz.absolutno.sifry.mainscreen;

import static android.content.pm.PackageManager.GET_META_DATA;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.View;
import android.view.inputmethod.InputMethodManager;

import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.panels.PanelFragment;
import cz.absolutno.sifry.panels.PanelHost;
import cz.absolutno.sifry.panels.PanelModel;
import cz.absolutno.sifry.panels.PanelsLayout;
import cz.absolutno.sifry.panels.PrefsStore;

/**
 * The window of the app. It holds two panes A and B (one visible on a phone, both side by side in a big window),
 * each with its own menu of components and the component that is open in it. Everything the user does in the app
 * happens in this window; the settings, help and licence are screens of their own on top of it.
 */
public final class MainActivity extends FragmentActivity implements PanelHost, PanelsLayout.Listener {

    private static final String STATE_FOCUS = "focus";
    private static final String STATE_SWAPPED = "swapped";

    private PanelModel model;
    private PanelsLayout panels;
    private final PanelFragment[] panes = new PanelFragment[PanelModel.PANES];
    /** Which panes were visible when the window last looked (to take the keyboard away when that changes). */
    private int shownMask = -1;
    /** The window has its content; under the intro it is empty at first (see {@link IntroActivity}). */
    private boolean loaded;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
    }

    @Override
    public void onCreate(Bundle state) {
        // The model exists before the fragments of the panes are restored (they ask for it).
        model = new PanelModel(new PrefsStore(getSharedPreferences(PrefsStore.FILE, MODE_PRIVATE)));
        if (state != null)
            model.restore(state.getInt(STATE_FOCUS, 0), state.getBoolean(STATE_SWAPPED, false));
        super.onCreate(state);
        App.updateLocale();
        if (state == null && IntroActivity.isHoldingApp())
            IntroActivity.holdApp(loadUnderIntro);
        else
            load();
    }

    /** The intro plays over this window now: a good time for the slow part. */
    private final Runnable loadUnderIntro = new Runnable() {
        @Override
        public void run() {
            // In the background by now (Home during the intro): onStart does it when the person comes back.
            if (loaded || isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved())
                return;
            load();
            getSupportFragmentManager().executePendingTransactions();
            refreshPanes();
        }
    };

    /** The content of the window. */
    private void load() {
        loaded = true;
        setContentView(R.layout.panels_layout);

        panels = findViewById(R.id.panels);
        panels.setModel(model, this);
        IntroActivity.watchAppStart(panels);

        FragmentManager fm = getSupportFragmentManager();
        for (int p = 0; p < PanelModel.PANES; p++) {
            PanelFragment pane = (PanelFragment) fm.findFragmentByTag(paneTag(p));
            if (pane == null) {
                pane = PanelFragment.create(p);
                fm.beginTransaction().add(p == 0 ? R.id.paneA : R.id.paneB, pane, paneTag(p)).commit();
            }
            panes[p] = pane;
        }
        getOnBackPressedDispatcher().addCallback(this, backCallback);

        try {
            SharedPreferences sp = getPreferences(MODE_PRIVATE);
            int thisVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            int lastVersion = sp.getInt("last_version", 0);
            if (lastVersion > 0 && lastVersion < 2100 && thisVersion >= 2100)
                new NewsFragment().show(getSupportFragmentManager(), "news");
            SharedPreferences.Editor editor = sp.edit();
            editor.putInt("last_version", thisVersion);
            editor.apply();
        } catch (NameNotFoundException e) {
            e.printStackTrace();
        }

        try {
            setTitle(getPackageManager().getActivityInfo(getComponentName(), GET_META_DATA).labelRes);
        } catch (PackageManager.NameNotFoundException e) {
            // leave title as it is
        }
    }

    private static String paneTag(int pane) {
        return "pane" + pane;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_FOCUS, model.focus());
        outState.putBoolean(STATE_SWAPPED, model.swapped());
    }

    // ---------------------------------------------------------------- Back

    /**
     * Back goes to the pane that was used last: the component in it goes to its first tab, or it is closed. When
     * that pane shows the menu, the callback is off, so that the system leaves the app (with its own animation).
     */
    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            PanelFragment pane = panes[model.focus()];
            if (pane != null && pane.handleBack())
                return;
            setEnabled(false);
            getOnBackPressedDispatcher().onBackPressed();
        }
    };

    private void updateBackCallback() {
        PanelFragment pane = panes[model.focus()];
        backCallback.setEnabled(pane != null && pane.hasComponent());
    }

    // ---------------------------------------------------------------- PanelHost

    public PanelModel model() {
        return model;
    }

    public void paneChanged(int pane, boolean byUser) {
        if (byUser)
            model.activate(pane);
        refreshPanes();
    }

    public void switchPane() {
        model.switchPane();
        visibilityChanged(true);
    }

    public void openBoth() {
        model.openBoth();
        visibilityChanged(false);
    }

    public void closePane(int pane) {
        model.close(pane);
        visibilityChanged(false);
    }

    public void swapPanes() {
        model.swap();
        visibilityChanged(false);
    }

    public void switchToPane(int component, int from) {
        model.switchToPane(component, from);
        visibilityChanged(true);
    }

    public String titleOf(int pane) {
        return panes[pane] != null ? panes[pane].titleText() : "";
    }

    private void visibilityChanged(boolean animate) {
        panels.update(animate);
        refreshPanes();
    }

    /** The bars of the panes, the greyed tiles and the Back callback follow what the model says. */
    private void refreshPanes() {
        int mask = model.shownMask();
        boolean changed = mask != shownMask && shownMask >= 0;
        if (changed)
            hideKeyboard();
        shownMask = mask;
        for (PanelFragment pane : panes)
            if (pane != null)
                pane.refresh();
        updateBackCallback();
        // Where the user was writing before they left the pane, the keyboard comes up again.
        PanelFragment front = panes[model.focus()];
        if (changed && front != null)
            front.dispatchPaneShown();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        View view = panels;
        if (imm != null && view != null)
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    // ---------------------------------------------------------------- PanelsLayout.Listener

    public void onLayoutModeChanged() {
        if (isFinishing() || isDestroyed())
            return;
        visibilityChanged(false);
    }

    public void onPaneTouched(int pane) {
        if (model.focus() != pane) {
            model.activate(pane);
            refreshPanes();
        }
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onStart() {
        super.onStart();
        if (!loaded && !IntroActivity.isHoldingApp())
            load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        if (sp == null) return;
        if (sp.getBoolean("pref_changed", false))
            for (PanelFragment pane : panes)
                if (pane != null)
                    pane.dispatchPreferencesChanged();
        SharedPreferences.Editor editor = sp.edit();
        editor.putBoolean("pref_changed", false);
        editor.apply();
        refreshPanes();
    }

    @Override
    protected void onResumeFragments() {
        super.onResumeFragments();
        for (PanelFragment pane : panes)
            if (pane != null)
                pane.dispatchResumeFragments();
    }

}
