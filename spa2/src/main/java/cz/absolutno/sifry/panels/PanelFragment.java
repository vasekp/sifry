package cz.absolutno.sifry.panels;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.Toolbar;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.ComponentFragment;
import cz.absolutno.sifry.common.activity.HelpActivity;
import cz.absolutno.sifry.common.activity.SettingsActivity;
import cz.absolutno.sifry.mainscreen.AboutFragment;

/**
 * One of the two panes: its own bar (logo, title, the commands of the component or of the main menu, and the
 * commands for the panes) and below it the menu of components or the component that is open in it. The panes
 * keep their own back stacks, so what is open in one has nothing to do with the other.
 */
@SuppressWarnings("deprecation")
public final class PanelFragment extends Fragment implements ComponentFragment.Host, LauncherFragment.Owner,
        FragmentManager.OnBackStackChangedListener, Toolbar.OnMenuItemClickListener {

    private static final String ARG_PANE = "pane";
    private static final String TAG_LAUNCHER = "launcher";
    private static final String TAG_COMPONENT = "component";

    public static PanelFragment create(int pane) {
        PanelFragment fragment = new PanelFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_PANE, pane);
        fragment.setArguments(args);
        return fragment;
    }

    private Toolbar toolbar;
    private PaneSwitchView switchView;

    public int pane() {
        Bundle args = getArguments();
        return args != null ? args.getInt(ARG_PANE) : 0;
    }

    private PanelHost host() {
        return (PanelHost) requireActivity();
    }

    public PanelModel model() {
        return host().model();
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        View view = inflater.inflate(R.layout.panel_layout, container, false);
        toolbar = view.findViewById(R.id.panel_toolbar);
        toolbar.inflateMenu(R.menu.main_menu);
        toolbar.inflateMenu(R.menu.komponenty_menu);
        toolbar.inflateMenu(R.menu.panel_menu);
        toolbar.setOnMenuItemClickListener(this);
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // A component with deeper screens (a detail of the logbook) goes up one level first, like Back.
                ComponentFragment component = component();
                if (component != null && !component.isAtTopLevel() && component.handleBack())
                    return;
                closeComponent();
            }
        });
        toolbar.setNavigationContentDescription(R.string.tPaneBackToMenu);

        switchView = (PaneSwitchView) toolbar.getMenu().findItem(R.id.mPaneSwitch).getActionView();
        switchView.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                host().switchPane();
            }
        });
        switchView.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                showPaneMenu(v);
                return true;
            }
        });
        return view;
    }

    @Override
    public void onViewCreated(View view, Bundle state) {
        super.onViewCreated(view, state);
        FragmentManager fm = getChildFragmentManager();
        if (fm.findFragmentById(R.id.panel_content) == null)
            fm.beginTransaction().replace(R.id.panel_content, new LauncherFragment(), TAG_LAUNCHER).commit();
        fm.addOnBackStackChangedListener(this);
        syncModel();
        refresh();
    }

    @Override
    public void onDestroyView() {
        getChildFragmentManager().removeOnBackStackChangedListener(this);
        toolbar = null;
        switchView = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        syncModel();
        refresh();
    }

    // ---------------------------------------------------------------- what is open in the pane

    private Fragment current() {
        return getChildFragmentManager().findFragmentById(R.id.panel_content);
    }

    /** The component that is open in the pane, or null when it shows the menu. */
    public ComponentFragment component() {
        Fragment f = current();
        return (f instanceof ComponentFragment) ? (ComponentFragment) f : null;
    }

    /** The model learns what is really open (it does not know after the window was re-created, or after Back). */
    private void syncModel() {
        Component c = Component.of(current());
        model().setOpen(pane(), c == null ? PanelModel.NONE : c.ordinal());
    }

    public void openComponent(Component component) {
        FragmentManager fm = getChildFragmentManager();
        if (fm.isStateSaved() || hasComponent())
            return;
        fm.beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.panel_content, component.newFragment(), TAG_COMPONENT)
                .addToBackStack(null)
                .commit();
        model().setOpen(pane(), component.ordinal());
        host().paneChanged(pane(), true);
    }

    /** Closes the component that is open in the pane (Back from its first screen, the arrow in the bar). */
    public void closeComponent() {
        FragmentManager fm = getChildFragmentManager();
        if (fm.isStateSaved() || !hasComponent())
            return;
        model().setOpen(pane(), PanelModel.NONE);
        fm.popBackStack();
        host().paneChanged(pane(), true);
    }

    public void showPaneOf(Component component) {
        host().switchToPane(component.ordinal(), pane());
    }

    /**
     * The Back button or gesture: true when something in this pane took it (the component went to its first tab,
     * or it was closed); false when the pane shows the menu of components and there is nothing to go back from.
     */
    public boolean handleBack() {
        ComponentFragment component = component();
        if (component == null)
            return false;
        if (!component.handleBack())
            closeComponent();
        return true;
    }

    /** Something is open in the pane (the model knows at once, the fragment only when the transaction is done). */
    public boolean hasComponent() {
        return model().open(pane()) != PanelModel.NONE;
    }

    /** What the bar of the pane says: the title of the component that is open in it, or of the menu. */
    public String titleText() {
        Component c = Component.at(model().open(pane()));
        return getString(c != null ? c.title : R.string.cptMain);
    }

    public void onBackStackChanged() {
        syncModel();
        host().paneChanged(pane(), false);
    }

    public void onComponentChanged() {
        refresh();
    }

    public void onCloseRequested() {
        closeComponent();
    }

    // ---------------------------------------------------------------- bar

    /** Brings the bar and the menu of components up to date with the model. */
    public void refresh() {
        if (toolbar == null || getView() == null)
            return;
        PanelModel model = model();
        int pane = pane();
        ComponentFragment component = component();
        Component info = Component.of(component);
        boolean split = model.isSplit();

        CharSequence title = (info != null) ? getString(info.title) : getString(R.string.cptMain);
        toolbar.setTitle(split ? PanelModel.letter(pane) + " · " + title : title);
        if (info != null)
            toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        else
            toolbar.setNavigationIcon(null); // the platform's Toolbar does not take 0 as "no icon"

        Menu menu = toolbar.getMenu();
        boolean menuOfComponents = (component == null);
        setVisible(menu, R.id.mMainSettings, menuOfComponents);
        setVisible(menu, R.id.mMainHelp, menuOfComponents);
        setVisible(menu, R.id.mMainAbout, menuOfComponents);
        setVisible(menu, R.id.mCtxHelp, !menuOfComponents);
        if (component != null)
            component.prepareMenu(menu);
        else {
            setVisible(menu, R.id.mCtxSettings, false);
            setVisible(menu, R.id.mCtxCopy, false);
            setVisible(menu, R.id.mCtxPaste, false);
            setVisible(menu, R.id.mCtxClear, false);
            setVisible(menu, R.id.mCtxExtra0, false);
            setVisible(menu, R.id.mCtxExtra1, false);
            setVisible(menu, R.id.mCtxExtra2, false);
            setVisible(menu, R.id.mCtxExtra3, false);
            setVisible(menu, R.id.mCtxTeam, false);
        }

        setVisible(menu, R.id.mPaneSwitch, !split);
        setVisible(menu, R.id.mPaneOpenBoth, !split && model.canSplit());
        MenuItem close = menu.findItem(R.id.mPaneClose);
        if (close != null) {
            close.setVisible(split);
            close.setIcon(pane == model.leftPane() ? R.drawable.ic_pane_close_left : R.drawable.ic_pane_close_right);
        }
        setVisible(menu, R.id.mPaneSwap, split);
        switchView.setCurrent(pane);
        switchView.setContentDescription(getString(R.string.tPaneSwitch, PanelModel.letter(1 - pane)));

        Fragment f = getChildFragmentManager().findFragmentByTag(TAG_LAUNCHER);
        if (f instanceof LauncherFragment)
            ((LauncherFragment) f).refresh();
    }

    private static void setVisible(Menu menu, int id, boolean visible) {
        MenuItem item = menu.findItem(id);
        if (item != null)
            item.setVisible(visible);
    }

    /** A long press on the A|B switch: what is open in the panes, to choose one. */
    private void showPaneMenu(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        for (int p = 0; p < PanelModel.PANES; p++)
            popup.getMenu().add(0, p, p, PanelModel.letter(p) + ": " + host().titleOf(p));
        final int mine = pane();
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem item) {
                if (item.getItemId() != mine)
                    host().switchPane();
                return true;
            }
        });
        popup.show();
    }

    public boolean onMenuItemClick(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.mPaneOpenBoth) {
            host().openBoth();
            return true;
        } else if (id == R.id.mPaneClose) {
            host().closePane(pane());
            return true;
        } else if (id == R.id.mPaneSwap) {
            host().swapPanes();
            return true;
        } else if (id == R.id.mMainSettings) {
            startActivity(new Intent(requireContext(), SettingsActivity.class));
            return true;
        } else if (id == R.id.mMainHelp) {
            Intent intent = new Intent(requireContext(), HelpActivity.class);
            intent.putExtra(App.SPEC, R.string.tHelpMain);
            startActivity(intent);
            return true;
        } else if (id == R.id.mMainAbout) {
            new AboutFragment().show(requireActivity().getSupportFragmentManager(), "about");
            return true;
        }
        ComponentFragment component = component();
        return component != null && component.onMenuItem(item);
    }

    // ---------------------------------------------------------------- what the window passes on

    /** The settings were changed in another screen: the component reads them again. */
    /** The pane was uncovered: the user switched to it. */
    public void dispatchPaneShown() {
        ComponentFragment component = component();
        if (component != null)
            component.dispatchPaneShown();
    }

    public void dispatchPreferencesChanged() {
        ComponentFragment component = component();
        if (component != null)
            component.dispatchPreferencesChanged();
    }

    public void dispatchResumeFragments() {
        ComponentFragment component = component();
        if (component != null)
            component.dispatchResumeFragments();
    }

}
