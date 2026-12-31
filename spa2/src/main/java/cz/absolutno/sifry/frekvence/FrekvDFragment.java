package cz.absolutno.sifry.frekvence;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ExpandableListView;
import android.widget.TextView;
import android.widget.TextView.OnEditorActionListener;
import android.widget.ToggleButton;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.widget.InputPlacer;
import cz.absolutno.sifry.common.widget.PlacedLayout;

public final class FrekvDFragment extends AbstractDFragment {

    private FrekvExpListAdapter adapter;
    private EditText vstup;

    @Override
    protected int getMenuCaps() {
        return HAS_COPY | HAS_PASTE | HAS_CLEAR;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.frekvd_layout, container, false);

        vstup = v.findViewById(R.id.etFDVstup);
        vstup.setOnEditorActionListener(new OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                submit();
                return true;
            }
        });

        v.findViewById(R.id.ivGo).setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                submit();
            }
        });

        v.findViewById(R.id.tgFDAuto).setOnClickListener(autoListener);

        adapter = new FrekvExpListAdapter();
        ((ExpandableListView) v.findViewById(R.id.elFDFrekv)).setAdapter(adapter);

        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(new InputPlacer(true, false));
        hideKeyboardOnDrag(v.findViewById(R.id.elFDFrekv));
        return v;
    }

    @Override
    public void onViewStateRestored(Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        setAuto(((ToggleButton) requireView().findViewById(R.id.tgFDAuto)).isChecked());
    }

    @Override
    protected View getFocusField() {
        return vstup;
    }

    /** Who comes back to the pane with a text already analysed came to look at the results, not to write. */
    @Override
    protected void onPaneShown() {
        if (vstup != null && vstup.length() == 0)
            super.onPaneShown();
    }

    /** Takes the keyboard away, so that all the results can be seen. */
    private void submit() {
        hideKeyboard();
        zpracuj();
    }

    /** Common words: the keyboard corrects them and starts sentences with a capital letter; otherwise it only writes. */
    private void setAuto(boolean auto) {
        submitByEnter(vstup, auto ? InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                : InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null)
            imm.restartInput(vstup);
    }

    private void zpracuj() {
        adapter.go(vstup.getText().toString());
    }

    @Override
    public boolean saveData(Bundle data) {
        if (vstup.length() == 0)
            return false;
        data.putString(App.VSTUP, vstup.getText().toString());
        return true;
    }

    private final OnClickListener autoListener = new OnClickListener() {
        public void onClick(View v) {
            setAuto(((ToggleButton) v).isChecked());
        }
    };

    @Override
    protected String onCopy() {
        return vstup.getText().toString();
    }

    @Override
    protected void onPaste(String s) {
        vstup.setText(s);
        zpracuj();
    }

    @Override
    protected void onClear() {
        vstup.setText("");
        zpracuj();
    }

    @Override
    public void onResume() {
        super.onResume();
        adapter.reloadPref();
        zpracuj();
    }

}
