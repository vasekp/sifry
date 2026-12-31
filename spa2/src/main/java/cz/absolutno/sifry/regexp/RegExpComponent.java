package cz.absolutno.sifry.regexp;

import android.os.Bundle;
import androidx.fragment.app.FragmentTransaction;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.ComponentFragment;

public final class RegExpComponent extends ComponentFragment {

    @Override
    protected void onSetUp(Bundle savedInstanceState) {

        if (savedInstanceState == null) {
            getBBar().setEntries(null, 0);

            // The screen comes first: the dictionary (ReferenceFragment) hands over to it as soon as it is resumed.
            FragmentTransaction trans = getChildFragmentManager().beginTransaction();
            trans.replace(R.id.content, new RegExpDFragment(), "D");
            trans.add(new ReferenceFragment(), "ref");
            trans.commit();
        }
    }

    @Override
    protected int getPrefID() {
        return R.xml.pref_regexp;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpRegExp;
    }

    @Override
    protected void onBottomBarChange(int curIx, int lastIx) {
    }

    public void loadRE(RegExpNative re) {
        RegExpDFragment frag = (RegExpDFragment) getChildFragmentManager().findFragmentByTag("D");
        if (frag != null && frag.getView() != null)
            frag.loadRE(re);
    }

    /** Tells the searching code where the chosen dictionary lies (it may have been downloaded or deleted). */
    void updateDictionarySource() {
        ReferenceFragment frag = (ReferenceFragment) getChildFragmentManager().findFragmentByTag("ref");
        if (frag != null)
            frag.updateSource();
    }

    @Override
    protected void onPreferencesChanged() {
        super.onPreferencesChanged();
        // Another dictionary may have been chosen: show the search, or the card with the download.
        RegExpDFragment frag = (RegExpDFragment) getChildFragmentManager().findFragmentByTag("D");
        if (frag != null)
            frag.refreshDictionary();
        else
            updateDictionarySource();
    }

}