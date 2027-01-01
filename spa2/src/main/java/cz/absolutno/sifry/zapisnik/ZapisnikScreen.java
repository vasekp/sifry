package cz.absolutno.sifry.zapisnik;

import android.os.Bundle;

import androidx.fragment.app.Fragment;

import cz.absolutno.sifry.common.activity.AbstractDFragment;

/**
 * A screen of the logbook (the list, a team game, the detail of a checkpoint, the archive...). The screens are fragments of the
 * {@link ZapisnikComponent}, which keeps the back stack; each of them follows the {@link ZapisnikModel} (it is told
 * about every change while it is on the screen) and edits only through it.
 */
abstract class ZapisnikScreen extends AbstractDFragment implements ZapisnikModel.Listener {

    protected ZapisnikModel model;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        model = ZapisnikModel.shared();
        // Before anything shows: a team game that cannot go on moves to the archive when they are loaded.
        ZapisnikTeams.shared();
    }

    @Override
    public void onStart() {
        super.onStart();
        model.addListener(this);
        if (getView() != null)
            onLogbookChanged();
    }

    @Override
    public void onStop() {
        model.removeListener(this);
        super.onStop();
    }

    /** The model changed: the screen shows the current state. Called only while the screen has its view. */
    public abstract void onLogbookChanged();

    /** The Back button was pressed: true when the screen dealt with it (it left the selection) and the component should not go back. */
    protected boolean onBack() {
        return false;
    }

    /** The icon of the team games in the bar over this screen; 0 when there is none. */
    protected int getTeamIcon() {
        return 0;
    }

    /** The icon of the team games was tapped. */
    protected void onTeamIcon() {
    }

    protected final ZapisnikComponent component() {
        Fragment parent = getParentFragment();
        return parent instanceof ZapisnikComponent ? (ZapisnikComponent) parent : null;
    }

    /** Opens another screen over this one (Back returns here). */
    protected final void open(ZapisnikScreen next) {
        ZapisnikComponent c = component();
        if (c != null)
            c.show(next);
    }

    /** Leaves this screen for the one below it. */
    protected final void leave() {
        ZapisnikComponent c = component();
        if (c != null)
            c.leave(this);
    }

    protected final int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
