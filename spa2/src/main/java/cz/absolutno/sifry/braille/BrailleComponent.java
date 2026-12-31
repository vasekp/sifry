package cz.absolutno.sifry.braille;

import android.annotation.TargetApi;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.activity.ComponentFragment;

public final class BrailleComponent extends ComponentFragment {

    private static final int ENCODE = 0;
    private static final int DECODE = 1;
    private static final int REFERENCE = 2;

    @Override
    protected void onSetUp(Bundle state) {
        if (state == null) {
            getBBar().setEntries(new String[]{getString(R.string.tEncode), getString(R.string.tDecode), getString(R.string.tRef)}, DECODE);
            AbstractDFragment frag = new BrailleDFragment();
            FragmentTransaction trans = getChildFragmentManager().beginTransaction();
            trans.replace(R.id.content, frag, "D");
            trans.commit();
        }
    }

    @Override
    protected void onBottomBarChange(int curIx, int lastIx) {
        FragmentManager fm = getChildFragmentManager();
        FragmentTransaction trans = fm.beginTransaction();
        AbstractDFragment frag;
        Bundle args;
        switch (curIx) {
            case ENCODE:
                args = new Bundle();
                frag = new BrailleCFragment();
                if (getCurrFragment().saveData(args))
                    frag.setArguments(args);
                trans.replace(R.id.content, frag, "C");
                trans.addToBackStack(null);
                trans.commit();
                break;
            case DECODE:
                frag = getCurrFragment();
                args = new Bundle();
                if (frag.getTag().equals("C"))
                    if (frag.saveData(args))
                        ((AbstractDFragment) fm.findFragmentByTag("D")).loadData(args);
                fm.popBackStack();
                break;
            case REFERENCE:
                frag = new BrailleRFragment();
                trans.replace(R.id.content, frag, "R");
                trans.addToBackStack(null);
                trans.commit();
                break;
        }
    }

    @Override
    protected boolean onBackHandled() {
        FragmentManager fm = getChildFragmentManager();
        if (fm.findFragmentByTag("C") != null || fm.findFragmentByTag("R") != null) {
            getBBar().goTo(DECODE);
            return true;
        }
        return false;
    }

    @Override
    protected int getPrefID() {
        return R.xml.pref_braille;
    }

    @Override
    protected boolean hasHistory() {
        return true;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpBraille;
    }

}