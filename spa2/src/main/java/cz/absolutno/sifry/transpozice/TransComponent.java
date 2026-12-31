package cz.absolutno.sifry.transpozice;

import android.os.Bundle;
import androidx.fragment.app.FragmentTransaction;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.activity.ComponentFragment;

public final class TransComponent extends ComponentFragment {

    @Override
    protected void onSetUp(Bundle state) {
        if (state == null) {
            getBBar().setEntries(null, 0);
            AbstractDFragment fragment = new TransDFragment();
            FragmentTransaction trans = getChildFragmentManager().beginTransaction();
            trans.replace(R.id.content, fragment);
            trans.commit();
        }
    }

    @Override
    protected int getPrefID() {
        return R.xml.pref_parse;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpTrans;
    }

    @Override
    protected void onBottomBarChange(int curIx, int lastIx) {
    }
}
