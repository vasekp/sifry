package cz.absolutno.sifry.kody;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.ComponentFragment;

/** QR codes and barcodes: to create them from a text, to read them by the camera or from a picture, and what kinds there are. */
public final class KodyComponent extends ComponentFragment {

    private static final int ENCODE = 0;
    private static final int DECODE = 1;
    private static final int REFERENCE = 2;

    private KodyModel model;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        model = new ViewModelProvider(this).get(KodyModel.class);
        model.restore(state);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        model.save(out);
    }

    @Override
    protected void onSetUp(Bundle state) {
        if (state == null) {
            getBBar().setEntries(new String[]{getString(R.string.tKodyEncode), getString(R.string.tKodyDecode), getString(R.string.tRef)}, DECODE);
            getChildFragmentManager().beginTransaction().replace(R.id.content, new KodyDFragment(), "D").commit();
        }
    }

    @Override
    protected void onBottomBarChange(int curIx, int lastIx) {
        switch (curIx) {
            case ENCODE:
                open(new KodyCFragment(), "C");
                break;
            case REFERENCE:
                open(new KodyRFragment(), "R");
                break;
            default:
                getChildFragmentManager().popBackStack();
                break;
        }
    }

    private void open(Fragment tab, String tag) {
        getChildFragmentManager().beginTransaction().replace(R.id.content, tab, tag).addToBackStack(null).commit();
    }

    /** A kind of a code was tapped in the Reference. */
    void tryOut(CodeSample sample) {
        model.tryOut(sample);
        getBBar().goTo(ENCODE);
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
        return 0;
    }

    @Override
    protected int getHelpID() {
        return R.string.tHelpKody;
    }

}
