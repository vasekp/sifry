package cz.absolutno.sifry.tabulky;

import android.os.Bundle;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.activity.ComponentFragment;
import cz.absolutno.sifry.tabulky.ctverec.CtverecVFragment;
import cz.absolutno.sifry.tabulky.malypolsky.MalyPolskyVFragment;
import cz.absolutno.sifry.tabulky.polsky.PolskyVFragment;

public final class TabulkyComponent extends ComponentFragment {

    private static final int ENCODE = 0;
    private static final int DECODE = 1;
    private static final int VARIANTS = 2;

    @Override
    protected void onSetUp(Bundle state) {

        getBBar().setEntries(new String[]{getString(R.string.tEncode), getString(R.string.tDecode), getString(R.string.tVar)}, DECODE);

        if (state == null) {
            AbstractDFragment frag = new TabulkyDFragment();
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
        boolean res;
        switch (curIx) {
            case ENCODE:
                args = new Bundle();
                frag = new TabulkyCFragment();
                getCurrFragment().saveData(args);
                frag.setArguments(args);
                trans.replace(R.id.content, frag, "C");
                trans.addToBackStack(null);
                trans.commit();
                break;
            case DECODE:
                frag = getCurrFragment();
                args = new Bundle();
                res = frag.getTag().equals("C") && frag.saveData(args);
                fm.popBackStackImmediate();
                if (res)
                    getCurrFragment().loadData(args);
                break;
            case VARIANTS:
                args = new Bundle();
                res = getCurrFragment().saveData(args);
                int selLayout = args.getInt(App.VSTUP1);
                if (selLayout == R.id.idTDMobil) {
                    Utils.toast(R.string.tTDErrMobilVar);
                    getBBar().goTo(DECODE);
                    break;
                }
                if (res) {
                    Class<? extends AbstractDFragment> c;
                    if (selLayout == R.id.idTDVPolsky)
                        c = PolskyVFragment.class;
                    else if (selLayout == R.id.idTDMPolsky)
                        c = MalyPolskyVFragment.class;
                    else if (selLayout == R.id.idTDCtverec)
                        c = CtverecVFragment.class;
                    else
                        return;

                    try {
                        frag = c.newInstance();
                        frag.setArguments(args);
                        trans.replace(R.id.content, frag, "V");
                        trans.addToBackStack(null);
                        trans.commit();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                } else {
                    Utils.toast(R.string.tErrVar);
                    getBBar().goTo(DECODE);
                }
                break;
        }
    }

    @Override
    protected boolean onBackHandled() {
        FragmentManager fm = getChildFragmentManager();
        if (fm.findFragmentByTag("C") != null || fm.findFragmentByTag("V") != null) {
            getBBar().goTo(DECODE);
            return true;
        }
        return false;
    }

    @Override
    protected int getPrefID() {
        return R.xml.pref_tabulky;
    }

    @Override
    protected boolean hasHistory() {
        return true;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpTabulky;
    }

}
