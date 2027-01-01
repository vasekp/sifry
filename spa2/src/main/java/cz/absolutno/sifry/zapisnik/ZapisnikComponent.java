package cz.absolutno.sifry.zapisnik;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.ComponentFragment;

/**
 * The logbook of the checkpoints. It has no tabs: it is a stack of screens (the list; over it the detail of a
 * checkpoint, the page of a team game, or the archive and a game in it) in the child fragment manager, and Back goes down
 * the stack. The icon in the bar opens the team games over the list (starting and joining one) and over the page of a game.
 */
public final class ZapisnikComponent extends ComponentFragment implements ZapisnikTeams.Listener {

    private AlertDialog finishedDialog;

    @Override
    protected void onSetUp(Bundle state) {
        getBBar().setEntries(null, 0);
        if (state == null) {
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.content, new ZapisnikListFragment())
                    .commit();
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        ZapisnikTeams.shared().addListener(this);
        onTeamsChanged();
    }

    @Override
    public void onStop() {
        ZapisnikTeams.shared().removeListener(this);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (finishedDialog != null) {
            finishedDialog.setOnDismissListener(null);
            finishedDialog.dismiss();
            finishedDialog = null;
        }
        super.onDestroyView();
    }

    /** Somebody else ended a game: the person learns it over whatever screen is open (one after another when there are more). */
    @Override
    public void onTeamsChanged() {
        if (finishedDialog != null || !isAdded())
            return;
        ZapisnikTeams.Finished finished = ZapisnikTeams.shared().takeFinished();
        if (finished == null)
            return;
        finishedDialog = ZapisnikTeamActivity.finishedDialog(requireActivity(), finished).show();
        finishedDialog.setOnDismissListener(d -> {
            finishedDialog = null;
            onTeamsChanged();
        });
    }

    private ZapisnikScreen screen() {
        Fragment f = getChildFragmentManager().findFragmentById(R.id.content);
        return f instanceof ZapisnikScreen ? (ZapisnikScreen) f : null;
    }

    @Override
    protected void onPrepareMenu(Menu menu) {
        MenuItem item = menu.findItem(R.id.mCtxTeam);
        ZapisnikScreen screen = screen();
        int icon = screen == null ? 0 : screen.getTeamIcon();
        if (item == null || icon == 0)
            return;
        item.setVisible(true);
        item.setIcon(icon);
    }

    @Override
    protected boolean onOwnMenuItem(int id) {
        if (id != R.id.mCtxTeam)
            return false;
        ZapisnikScreen screen = screen();
        if (screen != null)
            screen.onTeamIcon();
        return true;
    }

    @Override
    protected int getPrefID() {
        return R.xml.pref_zapisnik;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpZapisnik;
    }

    @Override
    protected void onBottomBarChange(int curIx, int lastIx) {
    }

    @Override
    public boolean isAtTopLevel() {
        return getChildFragmentManager().getBackStackEntryCount() == 0;
    }

    @Override
    protected boolean onBackHandled() {
        ZapisnikScreen screen = screen();
        if (screen != null && screen.onBack())
            return true;
        FragmentManager fm = getChildFragmentManager();
        if (fm.getBackStackEntryCount() > 0) {
            fm.popBackStack();
            return true;
        }
        return false;
    }

    /** Puts another screen over the current one. */
    void show(ZapisnikScreen screen) {
        FragmentManager fm = getChildFragmentManager();
        if (fm.isStateSaved())
            return;
        fm.beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.content, screen)
                .addToBackStack(null)
                .commit();
    }

    /** The screen is finished (its checkpoint was deleted, its game is over): goes back, but only when it is the one that is shown. */
    void leave(ZapisnikScreen screen) {
        FragmentManager fm = getChildFragmentManager();
        if (fm.isStateSaved() || fm.getBackStackEntryCount() == 0)
            return;
        if (fm.findFragmentById(R.id.content) == screen)
            fm.popBackStack();
    }
}
