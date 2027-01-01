package cz.absolutno.sifry.frekvence;

import android.os.Bundle;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.activity.ComponentFragment;

public final class FrekvComponent extends ComponentFragment {

    private static final int REF = 0;
    private static final int ANALYZA = 1;
    private static final int ESUBS = 2;

    @Override
    protected void onSetUp(Bundle state) {
        if (state == null) {
            getBBar().setEntries(new String[]{getString(R.string.tRef), getString(R.string.tFDAnalyza), getString(R.string.tFDESubs)}, ANALYZA);
            AbstractDFragment frag = new FrekvDFragment();
            FragmentTransaction trans = getChildFragmentManager().beginTransaction();
            trans.replace(R.id.content, frag, "D");
            trans.commit();
        }
    }

    /** The reference is opened over the substitution too, so that nothing of it is lost when the user looks there. */
    @Override
    protected boolean leadsThroughRoot(int curIx, int lastIx) {
        return false;
    }

    @Override
    protected void onBottomBarChange(int curIx, int lastIx) {
        FragmentManager fm = getChildFragmentManager();
        switch (curIx) {
            case ANALYZA:
                fm.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
                break;
            case ESUBS:
                if (lastIx == REF) {
                    fm.popBackStackImmediate();
                    if (fm.findFragmentByTag("ES") != null)
                        break;
                }
                Bundle args = new Bundle();
                if (!getCurrFragment().saveData(args)) {
                    Utils.toast(R.string.tErrVar);
                    getBBar().goTo(ANALYZA);
                    break;
                }
                open(new EmpirSubstFragment(), args, "ES");
                break;
            case REF:
                open(new FrekvRFragment(), null, "R");
                break;
        }
    }

    private void open(AbstractDFragment frag, Bundle args, String tag) {
        if (args != null)
            frag.setArguments(args);
        FragmentTransaction trans = getChildFragmentManager().beginTransaction();
        trans.replace(R.id.content, frag, tag);
        trans.addToBackStack(null);
        trans.commit();
    }

    @Override
    protected boolean onBackHandled() {
        FragmentManager fm = getChildFragmentManager();
        if (fm.getBackStackEntryCount() == 0)
            return false;
        getBBar().goTo(fm.getBackStackEntryCount() > 1 ? ESUBS : ANALYZA);
        return true;
    }

    @Override
    protected int getPrefID() {
        return R.xml.pref_parse;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpFrekv;
    }

}