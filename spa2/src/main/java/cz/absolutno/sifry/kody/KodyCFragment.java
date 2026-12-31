package cz.absolutno.sifry.kody;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.AbstractCFragment;
import cz.absolutno.sifry.common.activity.BitmapFragment;

/** The tab "Encode": the code is drawn while the text is being written. */
public final class KodyCFragment extends AbstractCFragment {

    private KodyModel model;
    private EditText input;
    private Spinner type, correction;
    private View correctionBox;
    private CodeView picture;
    private TextView content, error;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        model = KodyModel.of(this);
        View v = inflater.inflate(R.layout.kodyc_layout, container, false);
        input = v.findViewById(R.id.etCVstup);
        input.setText(model.text());
        input.setSelection(input.length());
        type = v.findViewById(R.id.spKCType);
        correction = v.findViewById(R.id.spKCCorrection);
        correctionBox = v.findViewById(R.id.llKCCorrection);
        picture = v.findViewById(R.id.cvKCPicture);
        content = v.findViewById(R.id.tvKCContent);
        error = v.findViewById(R.id.tvKCError);

        List<String> types = new ArrayList<>(), corrections = new ArrayList<>();
        for (CodeType t : CodeType.CREATABLE)
            types.add(t.title);
        for (QrCorrection c : QrCorrection.values())
            corrections.add(c.title());
        setUp(type, types, CodeType.CREATABLE.indexOf(model.type()));
        setUp(correction, corrections, model.correction().ordinal());
        picture.setOnClickListener(x -> BitmapFragment.show(requireActivity(), bitmap(), model.vector()));
        return v;
    }

    private void setUp(Spinner spinner, List<String> items, int selected) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(spinner.getContext(), android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                zpracuj();
            }

            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    @Override
    public void onViewCreated(View view, Bundle state) {
        super.onViewCreated(view, state);
        setKeyboard();
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            public void afterTextChanged(Editable s) {
                zpracuj();
            }
        });
        show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        input = null;
    }

    /** A code that is there already (such as an example from the Reference) is not covered by the keyboard. */
    @Override
    protected View getFocusField() {
        return model.text().isEmpty() ? super.getFocusField() : null;
    }

    private void setKeyboard() {
        int wanted = model.type().isNumeric() ? InputType.TYPE_CLASS_PHONE : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if (input.getInputType() == wanted)
            return;
        input.setRawInputType(wanted);
        InputMethodManager imm = (InputMethodManager) input.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null)
            imm.restartInput(input);
    }

    @Override
    protected boolean encode(String text) {
        if (input != null && model.set(text, CodeType.CREATABLE.get(type.getSelectedItemPosition()), QrCorrection.values()[correction.getSelectedItemPosition()])) {
            setKeyboard();
            show();
        }
        return false; // what cannot be written is explained instead of the code
    }

    @Override
    protected void packData(Bundle data) {
        // everything is in the model
    }

    private void show() {
        CodeDrawing drawing = model.drawing();
        correctionBox.setVisibility(model.type() == CodeType.QR ? View.VISIBLE : View.INVISIBLE);
        picture.setDrawing(drawing);
        picture.setVisibility(drawing != null ? View.VISIBLE : View.GONE);
        picture.setContentDescription(getString(R.string.tKodyImage, model.type().title));
        String different = model.differentContent();
        content.setText(different == null ? "" : getString(R.string.tKodyContent, different));
        content.setVisibility(different != null ? View.VISIBLE : View.GONE);
        CodeException e = model.error();
        error.setText(e == null ? "" : KodyTexts.error(e, model.type(), this::getString));
        error.setVisibility(e != null ? View.VISIBLE : View.GONE);
    }

    private Bitmap bitmap() {
        return CodeView.bitmap(model.drawing(), model.drawing().scale(KodyModel.PICTURE_SIDE));
    }

}
