package cz.absolutno.sifry.vlajky;

import android.content.SharedPreferences;
import android.gesture.Gesture;
import android.gesture.GestureLibraries;
import android.gesture.GestureLibrary;
import android.gesture.GestureOverlayView;
import android.gesture.GestureStore;
import android.gesture.Prediction;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDecodeFragment;
import cz.absolutno.sifry.common.activity.ComponentFragment;
import cz.absolutno.sifry.common.history.DecodeHistory;
import cz.absolutno.sifry.common.widget.PlacedLayout;

public final class VlajkyDFragment extends AbstractDecodeFragment implements GestureOverlayView.OnGesturePerformedListener {

    private GestureLibrary gest;
    private TextView tvRes;
    private LinearLayout llOdhady;
    private VlajkySVGs svgs;
    private String reseni = "";

    @Override
    protected int getMenuCaps() {
        return HAS_COPY | HAS_CLEAR;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null)
            reseni = savedInstanceState.getString(App.RESENI);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.vlajkyd_layout, container, false);

        GestureOverlayView gestures = v.findViewById(R.id.gestVD);
        gestures.addOnGesturePerformedListener(this);
        gestures.setGestureStrokeWidth(getResources().getDimension(R.dimen.vlajkyOkraj));
        gest = GestureLibraries.fromRawResource(getActivity(), R.raw.vlajky);
        gest.setOrientationStyle(8);
        gest.setSequenceType(GestureStore.SEQUENCE_INVARIANT);
        if (!gest.load()) ((ComponentFragment) getParentFragment()).requestClose();

        svgs = VlajkySVGs.getInstance();
        llOdhady = v.findViewById(R.id.listVDOdhady);

        tvRes = v.findViewById(R.id.tvRes);
        tvRes.setOnClickListener(Utils.copyClickListener);

        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(placer);

        return v;
    }

    private final PlacedLayout.Placer placer = new PlacedLayout.Placer() {
        public int place(PlacedLayout l, int w, int h) {
            View solution = l.findViewById(R.id.llSolution), caption = l.findViewById(R.id.tvVDGest);
            View gestures = l.findViewById(R.id.gestVD), odhady = l.findViewById(R.id.llVDOdhady);
            View delete = l.findViewById(R.id.btDelete);
            float dp = l.dp(1000) / 1000f;
            int captionHeight = l.heightOf(caption, w), odhadyHeight = l.heightOf(odhady, w);
            VlajkyDecodeLayout d = new VlajkyDecodeLayout(w / dp, h / dp, captionHeight / dp, odhadyHeight / dp);
            int pad = l.dp(VlajkyDecodeLayout.PADDING), gap = l.dp(VlajkyDecodeLayout.SPACING);
            int bottom = h - l.dp(VlajkyDecodeLayout.BOTTOM);
            int gw = l.dp(d.gestureWidth), gh = l.dp(d.gestureHeight);
            int dw = l.dp(VlajkyDecodeLayout.DELETE_WIDTH), dh = l.dp(VlajkyDecodeLayout.DELETE_HEIGHT);
            if (d.side) {
                int top = l.dp(VlajkyDecodeLayout.SIDE_TOP), left = l.dp(d.leftWidth), width = left - 2 * pad;
                l.put(solution, pad, top, width, bottom - odhadyHeight - gap - top);
                l.put(odhady, pad, bottom - odhadyHeight, width, odhadyHeight);
                l.put(delete, w - pad - dw, bottom - dh, dw, dh);
                l.put(gestures, left, bottom - dh - gh, gw, gh);
                l.put(caption, left, bottom - dh - gh - captionHeight, gw, captionHeight);
            } else {
                int column = l.dp(d.column), x = (w - column) / 2, width = column - 2 * pad;
                int y = bottom - dh;
                l.put(delete, x + column - pad - dw, y, dw, dh);
                y -= gap + odhadyHeight;
                l.put(odhady, x + pad, y, width, odhadyHeight);
                y -= gap + gh;
                l.put(gestures, x + (column - gw) / 2, y, gw, gh);
                y -= gap + captionHeight;
                l.put(caption, x + pad, y, width, captionHeight);
                l.put(solution, x + pad, pad, width, y - gap - pad);
            }
            return h;
        }
    };

    public void onGesturePerformed(GestureOverlayView overlay, Gesture gesture) {
        ArrayList<Prediction> predictions = gest.recognize(gesture);
        llOdhady.removeAllViews();

        if (predictions.size() > 0) {
            double ms = predictions.get(0).score;
            int c = 0;
            for (int i = 0; i < predictions.size() && c < 10; i++) {
                Prediction pr = predictions.get(i);
                if (pr.score > ms / 2) {
                    LayoutInflater inflater = LayoutInflater.from(getActivity());
                    A:
                    for (int j = 0; j < pr.name.length(); j++) {
                        Character chr = Character.toUpperCase(pr.name.charAt(j));
                        String schr = String.valueOf(chr);
                        for (int k = 0; k < c; k++)
                            if (((TextView) (llOdhady.getChildAt(k).findViewById(R.id.text))).getText().equals(schr))
                                continue A;
                        View v = inflater.inflate(R.layout.vlajkyd_item, llOdhady, false);
                        ((ImageView) v.findViewById(R.id.image)).setImageDrawable(svgs.getChar(chr).getDrawable());
                        ((TextView) v.findViewById(R.id.text)).setText(schr);
                        v.setTag(String.valueOf(chr));
                        v.setOnClickListener(listener);
                        llOdhady.addView(v);
                        c++;
                    }
                }
            }
        }
    }

    private final OnClickListener listener = new OnClickListener() {
        public void onClick(View v) {
            show(reseni + v.getTag());
            llOdhady.removeAllViews();
        }
    };

    private void show(String s) {
        reseni = s;
        tvRes.setText(s);
        List<Character> flags = new ArrayList<>();
        for (char c : s.toCharArray())
            flags.add(c);
        showInput(flags);
    }

    @Override
    protected String pictureName() {
        return getString(R.string.cptVlajky);
    }

    @Override
    protected View createSymbol(LayoutInflater inflater, ViewGroup parent, Object symbol) {
        FlagImageView v = (FlagImageView) inflater.inflate(R.layout.vlajkyc_item, parent, false);
        v.setFlag((Character) symbol);
        return v;
    }

    /** First the guesses of the last sketch, then the last letter. */
    @Override
    protected void backspace() {
        if (llOdhady.getChildCount() > 0) {
            llOdhady.removeAllViews();
            return;
        }
        if (reseni.length() == 0) return;
        show(reseni.substring(0, reseni.length() - 1));
    }

    @Override
    protected boolean hasDecodeInput() {
        return reseni.length() > 0 || llOdhady.getChildCount() > 0;
    }

    @Override
    protected List<DecodeHistory.Line> getSolutionLines() {
        return oneLine(reseni);
    }

    public boolean saveData(Bundle data) {
        if (reseni.length() == 0)
            return false;
        data.putString(App.VSTUP, reseni);
        return true;
    }

    @Override
    public void loadData(Bundle data) {
        reseni = data.getString(App.VSTUP);
    }

    @Override
    protected String onCopy() {
        return reseni;
    }

    @Override
    protected void clearDecode() {
        show("");
        llOdhady.removeAllViews();
    }

    @SuppressWarnings("ConstantConditions")
    @Override
    public void onResume() {
        super.onResume();
        setInputRow(VlajkyDecodeLayout.FLAG_ROW);
        show(reseni);
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(getActivity());
        if (sp != null)
            ((GestureOverlayView) getView().findViewById(R.id.gestVD)).setFadeOffset(sp.getInt("pref_vlajky_delay", getResources().getInteger(R.integer.pref_vlajky_delay_default)));
    }

    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(App.RESENI, reseni);
    }

}
