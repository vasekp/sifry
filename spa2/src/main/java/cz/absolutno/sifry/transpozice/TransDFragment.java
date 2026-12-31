package cz.absolutno.sifry.transpozice;

import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnLongClickListener;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemSelectedListener;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TextView.OnEditorActionListener;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.widget.ColorChunkTextView;
import cz.absolutno.sifry.common.widget.PlacedLayout;
import cz.absolutno.sifry.transpozice.TransView.OnInputListener;

public final class TransDFragment extends AbstractDFragment {

    private TransView vstup;
    private EditText text;
    private TextView tvRes;
    private String reseni;
    private int selItem = -1;
    private int[] tvarIDs;

    @Override
    protected int getMenuCaps() {
        return HAS_COPY | HAS_PASTE | HAS_CLEAR;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.transd_layout, container, false);

        tvarIDs = Utils.getIdArray(R.array.iaTTvary);

        text = v.findViewById(R.id.etTVstup);
        text.setOnEditorActionListener(new OnEditorActionListener() {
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

        tvRes = v.findViewById(R.id.tvRes);
        tvRes.setOnClickListener(Utils.copyClickListener);
        reseni = "";

        ((LineTransView) v.findViewById(R.id.trvTVstupLine)).setChunkTextView((ColorChunkTextView) v.findViewById(R.id.ctvTLine));

        ((Spinner) v.findViewById(R.id.spTTvar)).setOnItemSelectedListener(new OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parentView, View childView, int position, long id) {
                setVstup(tvarIDs[position]);
            }

            public void onNothingSelected(AdapterView<?> arg0) {
            }
        });

        v.findViewById(R.id.tvTButRevX).setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                vstup.onRevX();
            }
        });
        v.findViewById(R.id.tvTButRevY).setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                vstup.onRevY();
            }
        });
        v.findViewById(R.id.tvTButRevDiag).setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                vstup.onRevDiag();
            }
        });
        v.findViewById(R.id.ivTButClearTrf).setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                vstup.clearTrf();
            }
        });
        v.findViewById(R.id.ivTClearSol).setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                String removed = vstup.backspace();
                if (removed == null || !reseni.endsWith(removed))
                    return;
                reseni = reseni.substring(0, reseni.length() - removed.length());
                tvRes.setText(reseni);
            }
        });
        v.findViewById(R.id.ivTClearSol).setOnLongClickListener(new OnLongClickListener() {
            public boolean onLongClick(View v) {
                reseni = "";
                tvRes.setText("");
                vstup.clearMarks();
                return true;
            }
        });

        submitByEnter(text, InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(placer);

        if (savedInstanceState != null) {
            reseni = savedInstanceState.getString(App.RESENI);
            selItem = savedInstanceState.getInt(App.VAR);
        }

        return v;
    }

    @Override
    protected View getFocusField() {
        return text;
    }

    /** Takes the keyboard away, so that the whole working area can be seen. */
    @SuppressWarnings("ConstantConditions")
    private void submit() {
        hideKeyboard();
        zpracuj();
        getView().findViewById(R.id.flTFocus).requestFocus();
    }

    private final PlacedLayout.Placer placer = new PlacedLayout.Placer() {
        public int place(PlacedLayout l, int w, int h) {
            View output = l.findViewById(R.id.llOutput), options = l.findViewById(R.id.llOptions);
            View caption = l.findViewById(R.id.tvTTab), work = l.findViewById(R.id.flTFocus), input = l.findViewById(R.id.llInput);
            int pad = l.dp(12), gap = l.dp(6), bottom = h - l.dp(8);
            boolean side = l.isCompact(w, h);
            int width = side ? Math.min((w - 3 * pad) / 2, l.dp(320)) : w - 2 * pad;
            int outputHeight = l.heightOf(output, width), optionsHeight = l.heightOf(options, width);
            int inputHeight = l.heightOf(input, width), captionHeight = l.heightOf(caption, width);
            int inputTop = bottom - inputHeight;
            // On its side with the keyboard there may be room for the field only: the rest goes up under the bar.
            int top = side ? Math.min(gap, inputTop - gap - optionsHeight - gap - outputHeight) : pad;
            l.put(input, pad, inputTop, width, inputHeight);
            l.put(output, pad, top, width, outputHeight);
            int y = top + outputHeight + gap;
            l.put(options, pad, y, width, optionsHeight);
            int x = side ? pad + width + pad : pad, workWidth = side ? w - pad - x : width;
            y = side ? gap : y + optionsHeight + gap;
            l.put(caption, x, y, workWidth, captionHeight);
            y += captionHeight + gap;
            l.put(work, x, y, workWidth, (side ? bottom : inputTop - gap) - y);
            return h;
        }
    };

    @SuppressWarnings("ConstantConditions")
    private void setVstup(int id) {
        getView().findViewById(R.id.ctvTLine).setVisibility(id == R.id.idTNic ? View.VISIBLE : View.GONE);
        getView().findViewById(R.id.trvTVstupObdelnik).setVisibility(id == R.id.idTObdelnik ? View.VISIBLE : View.GONE);
        getView().findViewById(R.id.trvTVstupTrojuhelnik).setVisibility(id == R.id.idTTrojuhelnik ? View.VISIBLE : View.GONE);
        getView().findViewById(R.id.trvTVstupRTrojuhelnik).setVisibility(id == R.id.idTRTrojuhelnik ? View.VISIBLE : View.GONE);

        getView().findViewById(R.id.llTRev).setVisibility(id == R.id.idTNic ? View.GONE : View.VISIBLE);

        if (id == R.id.idTNic)
            vstup = getView().findViewById(R.id.trvTVstupLine);
        else if (id == R.id.idTObdelnik)
            vstup = getView().findViewById(R.id.trvTVstupObdelnik);
        else if (id == R.id.idTTrojuhelnik)
            vstup = getView().findViewById(R.id.trvTVstupTrojuhelnik);
        else if (id == R.id.idTRTrojuhelnik)
            vstup = getView().findViewById(R.id.trvTVstupRTrojuhelnik);

        vstup.setOnInputListener(new OnInputListener() {
            public void onInput(String in) {
                reseni += in;
                tvRes.setText(reseni);
            }
        });
        // After a turn of the screen it is the same shape: the letters already picked stay marked.
        if (id != selItem) {
            vstup.reloadPreferences();
            zpracuj();
        }
        selItem = id;
    }

    private void zpracuj() {
        reseni = "";
        tvRes.setText("");
        vstup.setText(text.getText().toString());
    }

    @Override
    protected String onCopy() {
        return text.getText().toString();
    }

    @Override
    protected void onPaste(String s) {
        text.setText(s);
        zpracuj();
    }

    @Override
    protected void onClear() {
        reseni = "";
        text.setText("");
        vstup.setText("");
        tvRes.setText("");
        vstup.clearMarks();
        vstup.clearTrf();
    }

    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(App.RESENI, reseni);
        state.putInt(App.VAR, selItem);
    }

    @Override
    public void onResume() {
        super.onResume();
        tvRes.setText(reseni);
    }


    @Override
    protected void onPreferencesChanged() {
        super.onPreferencesChanged();
        if (vstup != null) {
            reseni = "";
            tvRes.setText("");
            vstup.reloadPreferences();
        }
    }

}
