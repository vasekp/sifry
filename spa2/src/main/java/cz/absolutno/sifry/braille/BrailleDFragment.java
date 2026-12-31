package cz.absolutno.sifry.braille;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.graphics.Outline;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnTouchListener;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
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
import cz.absolutno.sifry.common.widget.FixedGridLayout;
import cz.absolutno.sifry.common.widget.PlacedLayout;

public final class BrailleDFragment extends AbstractDecodeFragment {

    private TextView reseni;
    private TextView pism;
    private TextView stav;
    private BrailleView bvVstup;
    private BrailleTView bt;
    /** The green button and what is in it: the cell that is being entered and its meaning. */
    private View transfer, thumb;
    private FixedGridLayout fglVstup;
    private StatefulDecoder bd;

    private boolean space = false;
    private boolean tah = false;
    /** The size of a letter in the green button (pixels); a longer description is smaller. */
    private float letterSize;

    private ArrayList<Integer> raw = new ArrayList<>();

    @Override
    protected int getMenuCaps() {
        return HAS_COPY | HAS_CLEAR;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null)
            raw = savedInstanceState.getIntegerArrayList(App.DATA);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.brailled_layout, container, false);

        bvVstup = v.findViewById(R.id.bvBDVstup);
        reseni = v.findViewById(R.id.tvRes);
        reseni.setOnClickListener(Utils.copyClickListener);
        pism = v.findViewById(R.id.tvBDPism);
        stav = v.findViewById(R.id.tvStav);
        bt = v.findViewById(R.id.btBDVstup);
        bt.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Utils.dpToPix(5));
            }
        });
        bt.setClipToOutline(true);
        thumb = v.findViewById(R.id.llBDThumb);
        transfer = v.findViewById(R.id.flBDThumb);
        fglVstup = v.findViewById(R.id.fglBDVstup);
        letterSize = Utils.dpToPix(24);

        bvVstup.setOnChangeListener(brailleListener);
        transfer.setOnClickListener(thumbListener);
        transfer.setOnTouchListener(thumbTouchListener);
        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(placer);

        return v;
    }

    private final PlacedLayout.Placer placer = new PlacedLayout.Placer() {
        public int place(PlacedLayout l, int w, int h) {
            View display = l.findViewById(R.id.svBDDisplay), delete = l.findViewById(R.id.btDelete);
            boolean compact = l.isCompact(w, h);
            int pad = l.dp(12), gap = l.dp(10), space = l.dp(12);

            int dots = compact ? clamp(h - l.dp(16), l.dp(140), l.dp(320)) : clamp(Math.round(0.42f * h), l.dp(200), l.dp(320));
            int buttons = compact ? clamp(Math.round(0.17f * w), l.dp(110), l.dp(150)) : clamp(Math.round(0.3f * w), l.dp(100), l.dp(170));
            int entry = compact ? Math.round(0.6f * dots) + space + buttons : Math.min(w - 2 * pad, l.dp(600));
            int left = compact ? w - pad - entry : (w - entry) / 2;
            int top = h - l.dp(8) - dots;
            int dotsWidth = entry - space - buttons;
            l.put(bvVstup, left, top, dotsWidth, dots);

            // The two buttons are as high as the dots themselves, without the free strips above and below them.
            int inset = dots / 12;
            int height = dots - 2 * inset;
            int green = Math.round((height - gap) * 0.7f);
            int x = left + dotsWidth + space;
            l.put(transfer, x, top + inset, buttons, green);
            l.put(delete, x, top + inset + green + gap, buttons, height - gap - green);
            int glyph = Math.round(Math.min(green * 0.46f, (buttons - l.dp(28)) * 1.5f));
            ViewGroup.LayoutParams p = bt.getLayoutParams();
            if (p.height != glyph) {
                p.height = glyph;
                p.width = glyph * 2 / 3;
                bt.setLayoutParams(p);
            }
            float letter = Math.min(l.dp(36), green * 0.24f);
            if (letter != letterSize) {
                letterSize = letter;
                showLetter();
            }

            int stavWidth = l.widthOf(stav, dotsWidth), stavHeight = l.heightOf(stav, stavWidth);
            l.put(stav, left + dotsWidth - stavWidth, top + dots + l.dp(4) - stavHeight, stavWidth, stavHeight);

            if (compact)
                l.put(display, 0, 0, left - pad, h);
            else
                l.put(display, 0, 0, w, top);
            return h;
        }
    };

    private static int clamp(int x, int min, int max) {
        return Math.min(Math.max(x, min), max);
    }

    private final OnStateChangedListener stateListener = new OnStateChangedListener() {
        public void onStateChanged(String state) {
            stav.setVisibility(state.length() > 0 ? View.VISIBLE : View.INVISIBLE);
            stav.setText(state);
        }
    };

    private final BrailleView.OnChangeListener brailleListener = new BrailleView.OnChangeListener() {
        public void onChange(int x, boolean down) {
            bt.setIn(x);
            if (bd == null) return;
            String desc = bd.getDesc(x);
            boolean active = space || (down && x != 0);
            showThumb(active, active ? (desc != null ? desc : "?") : "");
            if (tah) if (!down && x != 0) submit();
        }
    };

    /** The green button with the cell that is being entered; faint when there is none. */
    private void showThumb(boolean active, String text) {
        transfer.setEnabled(active);
        thumb.setVisibility(active ? View.VISIBLE : View.INVISIBLE);
        getSendIcon().setAlpha(active ? 0.8f : 0.5f);
        pism.setText(text);
        transfer.setContentDescription(getString(R.string.tGo) + (active ? ": " + text : ""));
        showLetter();
    }

    private void showLetter() {
        boolean brief = pism.length() <= 2;
        pism.setMaxLines(brief ? 1 : 3);
        pism.setTextSize(TypedValue.COMPLEX_UNIT_PX, brief ? letterSize : Utils.dpToPix(15));
    }

    private View getSendIcon() {
        return transfer.findViewById(R.id.ivGo);
    }

    private final OnClickListener thumbListener = new OnClickListener() {
        public void onClick(View v) {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            submit();
        }
    };

    /**
     * The cell is taken as soon as the finger touches the button, as with the other keys: with quick typing the next dot
     * may come before the button is released, and it would change the cell.
     */
    private final OnTouchListener thumbTouchListener = new OnTouchListener() {
        @SuppressLint("ClickableViewAccessibility") // a click without a touch goes to thumbListener
        public boolean onTouch(View v, MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN && v.isEnabled()) {
                v.setPressed(true);
                v.performClick();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                v.setPressed(false);
            return true;
        }
    };

    private void submit() {
        int x = bvVstup.getVal();
        if (x == 0 && !space) return;
        addCell(x);
        raw.add(x);
        reseni.append(bd.decode(x));
        bvVstup.clear();
    }

    private void addCell(int x) {
        BrailleTView v = (BrailleTView) LayoutInflater.from(fglVstup.getContext()).inflate(R.layout.braillec_item, fglVstup, false);
        v.setIn(x);
        fglVstup.addView(v);
    }

    /** First the cell that is being entered, then the last one of the input. */
    @Override
    protected void backspace() {
        if (!tah)
            if (bvVstup.getVal() != 0) {
                bvVstup.clear();
                return;
            }
        if (raw.size() == 0) return;
        raw.remove(raw.size() - 1);
        fglVstup.removeViewAt(fglVstup.getChildCount() - 1);
        reseni.setText(bd.decode(raw));
    }

    @Override
    protected boolean hasDecodeInput() {
        return raw.size() > 0 || (!tah && bvVstup.getVal() != 0);
    }

    @Override
    public void loadData(Bundle data) {
        raw = data.getIntegerArrayList(App.DATA);
    }

    @Override
    public boolean saveData(Bundle data) {
        if (raw.size() == 0)
            return false;
        data.putString(App.VSTUP, reseni.getText().toString());
        return true;
    }

    @Override
    protected String onCopy() {
        return reseni.getText().toString();
    }

    @Override
    protected List<DecodeHistory.Line> getSolutionLines() {
        return oneLine(reseni.getText().toString());
    }

    @Override
    protected void clearDecode() {
        if (bd != null) bd.clearState();
        bvVstup.clear();
        reseni.setText("");
        fglVstup.removeAllViews();
        raw.clear();
    }

    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putIntegerArrayList(App.DATA, raw);
    }

    @Override
    public void onResume() {
        super.onResume();

        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(requireContext());

        bd = new StatefulDecoder(R.xml.braille_decoder);
        bd.setOnStateChangedListener(stateListener);
        reseni.setText(bd.decode(raw));

        tah = (sp != null && sp.getBoolean("pref_brl_tah", false));
        space = (sp != null && sp.getBoolean("pref_brl_spc", false));
        // With the confirming there is no button to press: the letter goes to the input when the finger goes up.
        getSendIcon().setVisibility(tah ? View.INVISIBLE : View.VISIBLE);
        bvVstup.setTah(tah);
        brailleListener.onChange(bvVstup.getVal(), true);

        fglVstup.removeAllViews();
        for (int i = 0; i < raw.size(); i++)
            addCell(raw.get(i));
    }

    @Override
    public void onPause() {
        super.onPause();
        bd = null;
    }

}
