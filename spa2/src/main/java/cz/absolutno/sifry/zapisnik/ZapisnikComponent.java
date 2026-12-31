package cz.absolutno.sifry.zapisnik;

import android.os.Bundle;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.ComponentFragment;

/**
 * The logbook of the checkpoints. It has no tabs: it is a stack of screens (the list; over it the detail of a
 * checkpoint, or the archive and a game in it) in the child fragment manager, and Back goes down
 * the stack.
 */
public final class ZapisnikComponent extends ComponentFragment {

    @Override
    protected void onSetUp(Bundle state) {
        getBBar().setEntries(null, 0);
        if (state == null) {
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.content, new ZapisnikListFragment())
                    .commit();
        }
    }

    private ZapisnikScreen screen() {
        Fragment f = getChildFragmentManager().findFragmentById(R.id.content);
        return f instanceof ZapisnikScreen ? (ZapisnikScreen) f : null;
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
