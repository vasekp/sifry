package cz.absolutno.sifry.tabulky;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemSelectedListener;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDecodeFragment;
import cz.absolutno.sifry.common.history.DecodeHistory;
import cz.absolutno.sifry.common.widget.ButtonView;
import cz.absolutno.sifry.common.widget.PlacedLayout;
import cz.absolutno.sifry.tabulky.ctverec.CtverecTView;
import cz.absolutno.sifry.tabulky.ctverec.CtverecView;
import cz.absolutno.sifry.tabulky.malypolsky.MalyPolskyKrizDecoder;
import cz.absolutno.sifry.tabulky.malypolsky.MalyPolskyTView;
import cz.absolutno.sifry.tabulky.malypolsky.MalyPolskyView;
import cz.absolutno.sifry.tabulky.mobil.MobilView;
import cz.absolutno.sifry.tabulky.polsky.PolskyKlasView;
import cz.absolutno.sifry.tabulky.polsky.PolskyTView;
import cz.absolutno.sifry.tabulky.polsky.PolskyTransView;
import cz.absolutno.sifry.tabulky.polsky.PolskyView;

public final class TabulkyDFragment extends AbstractDecodeFragment {

    private ArrayList<Integer> raw = new ArrayList<>();
    private TextView tvRes;
    private TextView tvSour;
    private String reseni, sour;
    private int selLayout = 0;

    private PolskyView polsky;
    private MalyPolskyView maly;
    private MobilView mobil;
    private CtverecView ctverec;

    private Spinner spVar, spVPVar, spMPVar, spCtvVar;

    private int[] tabulkyID, vpVarID, mpVarID;
    private String[] vpVarABC, mpVarABC, ctvVarABC;
    private final Handler h = new Handler();

    @Override
    protected int getMenuCaps() {
        return HAS_COPY | HAS_CLEAR;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.tabulkyd_layout, container, false);

        tabulkyID = Utils.getIdArray(R.array.iaTDTabulky);
        vpVarID = Utils.getIdArray(R.array.iaTDVPVar);
        mpVarID = Utils.getIdArray(R.array.iaTDMPVar);
        vpVarABC = getResources().getStringArray(R.array.saTDVPABCVar);
        mpVarABC = getResources().getStringArray(R.array.saTDMPABCVar);
        ctvVarABC = getResources().getStringArray(R.array.saTDCtvABCVar);

        spVar = v.findViewById(R.id.spTDTab);
        spVar.setOnItemSelectedListener(varListener);

        polsky = (PolskyKlasView) v.findViewById(R.id.avTDPolskyKlas);
        polsky.setOnInputListener(inputListener);
        polsky = (PolskyTransView) v.findViewById(R.id.avTDPolskyTrans);
        polsky.setOnInputListener(inputListener);
        spVPVar = v.findViewById(R.id.spTDVPVar);
        spVPVar.setOnItemSelectedListener(varListener);

        maly = v.findViewById(R.id.avTDMaly);
        maly.setOnInputListener(inputListener);
        spMPVar = v.findViewById(R.id.spTDMPVar);
        spMPVar.setOnItemSelectedListener(varListener);

        mobil = v.findViewById(R.id.avTDMobil);
        mobil.setOnInputListener(inputListener);

        ctverec = v.findViewById(R.id.avTDCtverec);
        ctverec.setOnInputListener(inputListener);
        spCtvVar = v.findViewById(R.id.spTDCtvAbeceda);
        spCtvVar.setOnItemSelectedListener(varListener);

        tvRes = v.findViewById(R.id.tvRes);
        tvRes.setOnClickListener(Utils.copyClickListener);
        reseni = "";

        tvSour = v.findViewById(R.id.tvTDSour);
        ((ButtonView) v.findViewById(R.id.bvTDSour)).setOnInputListener(digitListener);
        tvSour.setOnClickListener(digitViewListener);
        sour = "";

        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(placer);

        if (savedInstanceState != null) {
            raw = savedInstanceState.getIntegerArrayList(App.DATA);
            selLayout = savedInstanceState.getInt(App.VAR);
            reseni = savedInstanceState.getString(App.VSTUP);
            sour = savedInstanceState.getString(App.VSTUP1);
        }

        return v;
    }

    /** The board of the chosen table; null before the first choice. */
    private View board() {
        if (selLayout == R.id.idTDVPolsky)
            return polsky;
        else if (selLayout == R.id.idTDMPolsky)
            return maly;
        else if (selLayout == R.id.idTDMobil)
            return mobil;
        else if (selLayout == R.id.idTDCtverec)
            return ctverec;
        else
            return null;
    }

    private boolean hasDigits() {
        return selLayout == R.id.idTDVPolsky || selLayout == R.id.idTDCtverec;
    }

    /** The keypad of a mobile phone has no graphic symbols. */
    private boolean hasPictures() {
        return selLayout != 0 && selLayout != R.id.idTDMobil;
    }

    private final PlacedLayout.Placer placer = new PlacedLayout.Placer() {
        public int place(PlacedLayout l, int w, int h) {
            View selectors = l.findViewById(R.id.llOptions), solution = l.findViewById(R.id.llSolution);
            View caption = l.findViewById(R.id.tvTDVstup), digitsCaption = l.findViewById(R.id.tvTDSourCaption);
            ButtonView digits = l.findViewById(R.id.bvTDSour);
            View delete = l.findViewById(R.id.btDelete), board = board();

            // The ratio of the sides of the board and its smallest height.
            float relWidth = 1, relHeight = 1, minHeight = 200;
            if (board instanceof PolskyKlasView) {
                relWidth = 3;
                minHeight = 0;
            } else if (board instanceof PolskyTransView) {
                relWidth = 5;
                relHeight = 2;
                minHeight = 140;
            } else if (board instanceof MobilView) {
                relWidth = 5;
                relHeight = 2;
                minHeight = 0;
            }
            float dp = l.dp(1000) / 1000f;
            int pad = l.dp(TabulkyDecodeLayout.PADDING), gap = l.dp(TabulkyDecodeLayout.SPACING);
            int captionHeight = l.heightOf(caption, w);
            int selectorsHeight = l.heightOf(selectors, w > h ? Math.round(w * TabulkyDecodeLayout.LEFT_SHARE) - 2 * pad : w - 2 * pad);
            TabulkyDecodeLayout d = new TabulkyDecodeLayout(w / dp, h / dp, l.isCompact(w, h), relWidth, relHeight, minHeight,
                    hasDigits(), hasPictures(), selectorsHeight / dp, captionHeight / dp);
            // On a phone on its side the digits are below the solution; with the captions the symbols would not fit there.
            for (int id : new int[]{R.id.tvInputCaption, R.id.tvResCaption, R.id.tvClearCaption}) {
                View v = solution.findViewById(id);
                int visibility = d.digitsAside ? View.GONE : View.VISIBLE;
                if (v.getVisibility() != visibility)
                    v.setVisibility(visibility);
            }
            int height = Math.max(l.dp(d.contentHeight), h), bottom = height - l.dp(TabulkyDecodeLayout.BOTTOM);
            int bw = l.dp(d.boardWidth), bh = l.dp(d.boardHeight), entry = l.dp(d.entryWidth);
            int dw = l.dp(TabulkyDecodeLayout.DELETE_WIDTH), dh = l.dp(TabulkyDecodeLayout.DELETE_HEIGHT);
            int margin = l.dp(TabulkyDecodeLayout.DIGITS_MARGIN), digitsHeight = l.dp(TabulkyDecodeLayout.DIGITS);
            int digitsWidth = digits.getColumns() * l.dp(51);

            int left = (w - l.dp(d.column)) / 2 + pad, leftWidth = l.dp(d.leftWidth) - 2 * pad;
            int entryLeft = d.side ? l.dp(d.leftWidth) + pad : left;
            int solutionBottom;
            int y; // the bottom of the board and the digits below it
            if (d.side) {
                l.put(delete, w - pad - dw, bottom - dh, dw, dh);
                y = d.deleteBeside ? bottom : bottom - dh - gap;
                solutionBottom = bottom;
            } else {
                l.put(delete, left + leftWidth - dw, bottom - dh, dw, dh);
                l.put(tvSour, left, bottom - dh, leftWidth - dw - gap, dh);
                y = bottom - dh - gap;
                solutionBottom = 0;
            }
            if (hasDigits()) {
                int x = d.digitsAside ? left : entryLeft, width = d.digitsAside ? leftWidth : entry;
                int yd = (d.digitsAside ? bottom : y) - margin - digitsHeight;
                int typed = d.side ? l.dp(64) : 0;
                int buttons = Math.min(digitsWidth, Math.max(width - typed, 0));
                l.put(digits, x, yd, buttons, digitsHeight);
                l.put(digitsCaption, x, yd - margin - captionHeight, width, captionHeight);
                if (d.side)
                    l.put(tvSour, x + buttons, yd, width - buttons, digitsHeight);
                if (d.digitsAside)
                    solutionBottom = yd - margin - captionHeight - gap;
                else
                    y = yd - margin - captionHeight - gap;
            }
            l.put(board, entryLeft + (entry - bw) / 2, y - bh, bw, bh);
            l.put(caption, entryLeft, y - bh - gap - captionHeight, entry, captionHeight);
            if (!d.side)
                solutionBottom = y - bh - gap - captionHeight - gap;
            l.put(selectors, left, pad, leftWidth, selectorsHeight);
            int top = pad + selectorsHeight + gap;
            l.put(solution, left, top, leftWidth, solutionBottom - top);
            return height;
        }
    };

    private final OnItemSelectedListener varListener = new OnItemSelectedListener() {
        public void onItemSelected(AdapterView<?> parentView, View childView, int position, long id) {
            updateLayout();
            if (selLayout == R.id.idTDVPolsky)
                polsky.setVar(vpVarABC[spVPVar.getSelectedItemPosition()]);
            else if (selLayout == R.id.idTDMPolsky)
                maly.setVar(mpVarID[spMPVar.getSelectedItemPosition()], mpVarABC[spMPVar.getSelectedItemPosition()]);
            else if (selLayout == R.id.idTDCtverec)
                ctverec.setVar(ctvVarABC[spCtvVar.getSelectedItemPosition()]);
            updateReseni();
        }

        public void onNothingSelected(AdapterView<?> parentView) {
        }
    };

    private void updateLayout() {
        View view = getView();
        if (view == null)
            return;
        if (tabulkyID[spVar.getSelectedItemPosition()] != selLayout) {
            // Another table deletes the solution; the user may not expect it, so it stays in the history (if it is on).
            onClear();
            selLayout = tabulkyID[spVar.getSelectedItemPosition()];
        }

        spVPVar.setVisibility(selLayout == R.id.idTDVPolsky ? View.VISIBLE : View.GONE);
        spMPVar.setVisibility(selLayout == R.id.idTDMPolsky ? View.VISIBLE : View.GONE);
        spCtvVar.setVisibility(selLayout == R.id.idTDCtverec ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.llTDVar).setVisibility(selLayout != R.id.idTDMobil ? View.VISIBLE : View.INVISIBLE);

        if (selLayout == R.id.idTDVPolsky) {
            int selVar = vpVarID[spVPVar.getSelectedItemPosition()];
            polsky = view.findViewById(selVar == R.id.idTDVPKlas ? R.id.avTDPolskyKlas : R.id.avTDPolskyTrans);
        }
        int[] boards = {R.id.avTDPolskyKlas, R.id.avTDPolskyTrans, R.id.avTDMobil, R.id.avTDMaly, R.id.avTDCtverec};
        View board = board();
        setInputRow(!hasPictures() ? 0 : selLayout == R.id.idTDCtverec ? 46 : 36);
        for (int id : boards) {
            View v = view.findViewById(id);
            v.setVisibility(v == board ? View.VISIBLE : View.GONE);
        }

        ButtonView digits = view.findViewById(R.id.bvTDSour);
        if (hasDigits())
            digits.setSize(1, selLayout == R.id.idTDVPolsky ? 3 : 5, selLayout == R.id.idTDVPolsky ? 3 : 5);
        int visibility = hasDigits() ? View.VISIBLE : View.GONE;
        digits.setVisibility(visibility);
        tvSour.setVisibility(visibility);
        view.findViewById(R.id.tvTDSourCaption).setVisibility(visibility);
        view.findViewById(R.id.plMain).requestLayout();
    }

    private final AidView.OnInputListener inputListener = new AidView.OnInputListener() {
        public void onInput(int x, String s) {
            reseni += s;
            sour = "";
            tvRes.setText(reseni);
            tvSour.setText("");
            raw.add(x);
            showInput();
        }
    };

    private final Runnable polskySourRunnable = new Runnable() {
        public void run() {
            if (sour.length() != 3)
                return;
            int x = (sour.charAt(0) - '1') * 9 + (sour.charAt(1) - '1') * 3 + (sour.charAt(2) - '1');
            reseni += polsky.chr(x);
            sour = "";
            tvRes.setText(reseni);
            tvSour.setText("");
            raw.add(x);
            showInput();
        }
    };

    private final Runnable ctverecSourRunnable = new Runnable() {
        public void run() {
            if (sour.length() != 2)
                return;
            int x = (sour.charAt(0) - '1') * 5 + (sour.charAt(1) - '1');
            reseni += ctverec.chr(x);
            sour = "";
            tvRes.setText(reseni);
            tvSour.setText("");
            raw.add(x);
            showInput();
        }
    };

    private final OnClickListener digitViewListener = new OnClickListener() {
        public void onClick(View v) {
            if (selLayout == R.id.idTDVPolsky) {
                polskySourRunnable.run();
                h.removeCallbacks(polskySourRunnable);
            } else if (selLayout == R.id.idTDCtverec) {
                ctverecSourRunnable.run();
                h.removeCallbacks(ctverecSourRunnable);
            }
        }
    };

    private final ButtonView.OnInputListener digitListener = new ButtonView.OnInputListener() {
        public void onInput(int tag, String text) {
            if(selLayout == R.id.idTDVPolsky) {
                if (sour.length() == 3) {
                    polskySourRunnable.run();
                    h.removeCallbacks(polskySourRunnable);
                }
                sour += text;
                tvSour.setText(sour);
                if (sour.length() == 3)
                    h.postDelayed(polskySourRunnable, 1000);
            } else if(selLayout == R.id.idTDCtverec) {
                if (sour.length() == 2) {
                    ctverecSourRunnable.run();
                    h.removeCallbacks(ctverecSourRunnable);
                }
                sour += text;
                tvSour.setText(sour);
                if (sour.length() == 2)
                    h.postDelayed(ctverecSourRunnable, 1000);
            }
        }
    };

    /** First the letter of the mobile keyboard that is not finished yet or the last digit, then the last letter. */
    @Override
    protected void backspace() {
        if (selLayout == R.id.idTDMobil && mobil.cancelInput())
            return;
        if (sour.length() != 0) {
            h.removeCallbacks(polskySourRunnable);
            h.removeCallbacks(ctverecSourRunnable);
            sour = sour.substring(0, sour.length() - 1);
            tvSour.setText(sour);
            return;
        }
        if (raw.size() == 0) return;
        raw.remove(raw.size() - 1);
        if (selLayout == R.id.idTDVPolsky) { /* Zvlášť, protože může obsahovat CH */
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < raw.size(); i++)
                sb.append(polsky.chr(raw.get(i)));
            reseni = sb.toString();
            tvRes.setText(reseni);
        } else {
            reseni = reseni.substring(0, reseni.length() - 1);
            tvRes.setText(reseni);
        }
        showInput();
    }

    @Override
    protected boolean hasDecodeInput() {
        return raw.size() > 0 || sour.length() > 0 || (selLayout == R.id.idTDMobil && mobil.hasInput());
    }

    @Override
    protected List<DecodeHistory.Line> getSolutionLines() {
        return oneLine(reseni);
    }

    private void updateReseni() {
        if (selLayout == R.id.idTDMobil)
            return;
        final int sz = raw.size();
        StringBuilder sb = new StringBuilder();
        if (selLayout == R.id.idTDVPolsky) {
            for (int i = 0; i < sz; i++)
                sb.append(polsky.chr(raw.get(i)));
        } else if (selLayout == R.id.idTDMPolsky) {
            for (int i = 0; i < sz; i++)
                sb.append(maly.chr(raw.get(i)));
        } else if (selLayout == R.id.idTDCtverec) {
            for (int i = 0; i < sz; i++)
                sb.append(ctverec.chr(raw.get(i)));
        }
        reseni = sb.toString();
        tvRes.setText(reseni);
        showInput();
    }

    /** The entered symbols; each is told by its kind and its code, so that another table or variant draws them again. */
    private void showInput() {
        List<List<Integer>> symbols = new ArrayList<>();
        if (hasPictures())
            for (Integer x : raw)
                symbols.add(Arrays.asList(selLayout, polsky instanceof PolskyTransView ? 1 : 0, x));
        showInput(symbols);
    }

    /** The selected table. */
    @Override
    protected String pictureName() {
        return String.valueOf(spVar.getSelectedItem());
    }

    /** The same picture as in the tab "Zašifrovat". */
    @Override
    protected View createSymbol(LayoutInflater inflater, ViewGroup parent, Object symbol) {
        List<?> key = (List<?>) symbol;
        int table = (Integer) key.get(0), x = (Integer) key.get(2);
        if (table == R.id.idTDVPolsky) {
            PolskyTView v = (PolskyTView) inflater.inflate(R.layout.polskyc_item, parent, false);
            v.setCode(x, (Integer) key.get(1) == 1);
            return v;
        } else if (table == R.id.idTDMPolsky) {
            MalyPolskyTView v = (MalyPolskyTView) inflater.inflate(R.layout.mpolskyc_item, parent, false);
            v.setIn(MalyPolskyKrizDecoder.parseInt(x));
            return v;
        } else {
            CtverecTView v = (CtverecTView) inflater.inflate(R.layout.ctverecc_item, parent, false);
            v.setIn(x % 5, x / 5, false);
            return v;
        }
    }

    @Override
    public boolean saveData(Bundle data) {
        data.putString(App.VSTUP, reseni);
        data.putInt(App.VSTUP1, selLayout);
        data.putIntegerArrayList(App.DATA, raw);
        Spinner s;
        if (selLayout == R.id.idTDVPolsky)
            s = spVPVar;
        else if (selLayout == R.id.idTDMPolsky)
            s = spMPVar;
        else if (selLayout == R.id.idTDCtverec)
            s = spCtvVar;
        else
            return true;
        data.putInt(App.VSTUP2, s.getSelectedItemPosition());
        return (raw.size() > 0);
    }

    @Override
    public void loadData(Bundle data) {
        selLayout = data.getInt(App.VSTUP1, 0);
        int var2 = data.getInt(App.VSTUP2, 0);
        spVar.setSelection(find(tabulkyID, selLayout));
        if (selLayout == R.id.idTDVPolsky)
            spVPVar.setSelection(var2);
        else if (selLayout == R.id.idTDMPolsky)
            spMPVar.setSelection(var2);
        else if (selLayout == R.id.idTDCtverec)
            spCtvVar.setSelection(var2);
        else if (selLayout == R.id.idTDMobil)
            reseni = data.getString(App.VSTUP);
        tvRes.setText(reseni);
        raw = data.getIntegerArrayList(App.DATA);
    }

    private int find(int[] arr, int item) {
        for (int i = 0; i < arr.length; i++)
            if (arr[i] == item)
                return i;
        return -1;
    }

    @Override
    protected String onCopy() {
        return reseni;
    }

    @Override
    protected void clearDecode() {
        mobil.cancelInput();
        reseni = "";
        sour = "";
        tvRes.setText("");
        tvSour.setText("");
        raw.clear();
        showInput();
    }

    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(App.VSTUP, reseni);
        state.putIntegerArrayList(App.DATA, raw);
        state.putString(App.VSTUP1, sour);
        state.putInt(App.VAR, selLayout);
    }

    @Override
    public void onResume() {
        super.onResume();
        tvRes.setText(reseni);
        tvSour.setText(sour);
        showInput();
        polsky.updateActiveFlag();
        maly.updateActiveFlag();
        mobil.updateActiveFlag();
        ctverec.updateActiveFlag();
    }

}
