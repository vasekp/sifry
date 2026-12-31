package cz.absolutno.sifry.substituce;

import android.os.Bundle;
import androidx.fragment.app.FragmentTransaction;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.activity.ComponentFragment;

public final class SubstComponent extends ComponentFragment {

    @Override
    protected void onSetUp(Bundle state) {
        if (state == null) {
            getBBar().setEntries(null, 0);
            AbstractDFragment fragment = new SubstDFragment();
            FragmentTransaction trans = getChildFragmentManager().beginTransaction();
            trans.replace(R.id.content, fragment);
            trans.commit();
        }
    }

    @Override
    protected int getPrefID() {
        return R.xml.pref_abc;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpSubst;
    }

    @Override
    protected void onBottomBarChange(int curIx, int lastIx) {
    }
}
