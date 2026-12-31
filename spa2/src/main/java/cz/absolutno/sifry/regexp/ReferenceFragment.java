package cz.absolutno.sifry.regexp;

import android.os.Bundle;
import androidx.fragment.app.Fragment;

public final class ReferenceFragment extends Fragment {

    private RegExpNative re = null;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRetainInstance(true);
        re = new RegExpNative(getSource());
    }

    /** Re-reads the chosen dictionary (after the settings were changed or a dictionary was downloaded or deleted). */
    public void updateSource() {
        re.switchSource(getSource());
    }

    private String getSource() {
        return Dictionaries.sourceFor(Dictionaries.selectedName(getActivity()));
    }

    @Override
    public void onResume() {
        super.onResume();
        ((RegExpComponent) getParentFragment()).loadRE(re);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (re != null)
            re.free();
    }

    @SuppressWarnings("unused")
    public RegExpNative getRE() {
        return re;
    }

}
