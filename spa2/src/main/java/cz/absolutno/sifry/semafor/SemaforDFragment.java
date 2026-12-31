package cz.absolutno.sifry.semafor;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDecodeFragment;
import cz.absolutno.sifry.common.decoder.StatefulDecoder;
import cz.absolutno.sifry.common.decoder.StatefulDecoder.OnStateChangedListener;
import cz.absolutno.sifry.common.history.DecodeHistory;
import cz.absolutno.sifry.common.widget.PlacedLayout;

public final class SemaforDFragment extends AbstractDecodeFragment {

    private TextView reseni;
    private ArrayList<Integer> raw = new ArrayList<>();
    private SemaforView sv;
    private LinearLayout llOdhady;
    private TextView tvState;
    private StatefulDecoder sd;
    private int vstup;

    @Override
    protected int getMenuCaps() {
        return HAS_COPY | HAS_CLEAR;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            raw = savedInstanceState.getIntegerArrayList(App.DATA);
            vstup = savedInstanceState.getInt(App.VSTUP);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.semaford_layout, container, false);

        sv = v.findViewById(R.id.svSmDVstup);
        sv.setOnInputListener(inputListener);

        reseni = v.findViewById(R.id.tvRes);
        reseni.setOnClickListener(Utils.copyClickListener);
        llOdhady = v.findViewById(R.id.llSmDNavrhy);
        tvState = v.findViewById(R.id.tvStav);
        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(placer);

        return v;
    }

    private final PlacedLayout.Placer placer = new PlacedLayout.Placer() {
        public int place(PlacedLayout l, int w, int h) {
            View solution = l.findViewById(R.id.llSolution), suggestions = l.findViewById(R.id.llSmDSuggestions);
            View delete = l.findViewById(R.id.btDelete);
            int pad = l.dp(12), top = l.dp(8), bottom = l.dp(8);
            int deleteWidth = l.dp(60), deleteHeight = l.dp(44);
            int left, width, y, wheel, wheelLeft, wheelTop;
            if (l.isCompact(w, h)) {
                // The wheel takes the whole height, the delete key has its own column to the right of it.
                wheel = Math.min(Math.max(h - l.dp(8), l.dp(120)), l.dp(520));
                wheelLeft = w - 2 * pad - deleteWidth - wheel;
                wheelTop = h - l.dp(4) - wheel;
                left = pad;
                width = wheelLeft - 2 * pad;
                y = h - bottom;
                l.put(delete, w - pad - deleteWidth, h - bottom - deleteHeight, deleteWidth, deleteHeight);
            } else {
                // The biggest wheel that leaves room for the solution and the suggestions; its circles are far from
                // the corner, where the delete key is.
                int column = Math.min(w, l.dp(640)), x = (w - column) / 2;
                wheel = Math.min(Math.min(column, Math.max(h - l.dp(200), l.dp(200))), l.dp(520));
                wheelLeft = (w - wheel) / 2;
                wheelTop = h - wheel;
                left = x + pad;
                width = column - 2 * pad;
                y = wheelTop - l.dp(4);
                l.put(delete, x + column - pad - deleteWidth, h - bottom - deleteHeight, deleteWidth, deleteHeight);
            }
            l.put(sv, wheelLeft, wheelTop, wheel, wheel);
            int stateWidth = l.widthOf(tvState, wheel), stateHeight = l.heightOf(tvState, stateWidth);
            l.put(tvState, wheelLeft + l.dp(8), wheelTop + wheel - l.dp(8) - stateHeight, stateWidth, stateHeight);
            int height = l.heightOf(suggestions, width);
            l.put(suggestions, left, y - height, width, height);
            l.put(solution, left, top, width, y - height - l.dp(6) - top);
            return h;
        }
    };

    private final SemaforView.OnInputListener inputListener = new SemaforView.OnInputListener() {
        public void onInput(int x, int c) {
            llOdhady.removeAllViews();
            if (sd == null)
                return;
            vstup = x;
            switch (c) {
                case 0:
                    break;
                case 1:
                    LayoutInflater inflater = LayoutInflater.from(getActivity());
                    int x2;
                    for (int sx = 0; sx < 8; sx++) {
                        x2 = x | (1 << sx);
                        String s = sd.getDesc(x2);
                        if (!s.equals("?")) {
                            View v = inflater.inflate(R.layout.semaford_item, llOdhady, false);
                            ((SemaforTView) v.findViewById(R.id.image)).setIn(x2);
                            ((TextView) v.findViewById(R.id.text)).setText(s);
                            v.setTag(x2);
                            v.setOnClickListener(clickListener);
                            llOdhady.addView(v);
                        }
                    }
                    break;
                case 2:
                    reseni.append(sd.decode(x));
                    raw.add(x);
                    break;
            }
        }
    };

    private final OnClickListener clickListener = new OnClickListener() {
        public void onClick(View v) {
            int x = (Integer) v.getTag();
            reseni.append(sd.decode(x));
            raw.add(x);
            sv.clear();
            llOdhady.removeAllViews();
        }
    };

    /** First the arm that is already chosen, then the last letter. */
    @Override
    protected void backspace() {
        if (sv.isActive()) {
            sv.clear();
            llOdhady.removeAllViews();
            return;
        }
        int sz = raw.size();
        if (sz == 0) return;
        raw.remove(sz - 1);
        reseni.setText(sd.decode(raw));
    }

    @Override
    protected boolean hasDecodeInput() {
        return raw.size() > 0 || sv.isActive();
    }

    @Override
    protected List<DecodeHistory.Line> getSolutionLines() {
        return oneLine(reseni.getText().toString());
    }

    private final OnStateChangedListener stateListener = new OnStateChangedListener() {
        public void onStateChanged(String state) {
            tvState.setVisibility(state.length() > 0 ? View.VISIBLE : View.INVISIBLE);
            tvState.setText(state);
        }
    };

    @Override
    protected void clearDecode() {
        sv.clear();
        reseni.setText("");
        raw.clear();
        sd.clearState();
        llOdhady.removeAllViews();
    }

    @Override
    protected String onCopy() {
        return reseni.getText().toString();
    }

    @Override
    public boolean saveData(Bundle data) {
        if (raw.size() == 0)
            return false;
        data.putString(App.VSTUP, reseni.getText().toString());
        data.putIntegerArrayList(App.DATA, raw);
        return true;
    }

    @Override
    public void loadData(Bundle data) {
        raw = data.getIntegerArrayList(App.DATA);
    }

    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putIntegerArrayList(App.DATA, raw);
        state.putInt(App.VSTUP, vstup);
    }

    @Override
    public void onResume() {
        super.onResume();

        sd = new StatefulDecoder(R.xml.semafor_decoder);
        sd.setOnStateChangedListener(stateListener);
        reseni.setText(sd.decode(raw));
        sv.setVal(vstup);
    }

}
