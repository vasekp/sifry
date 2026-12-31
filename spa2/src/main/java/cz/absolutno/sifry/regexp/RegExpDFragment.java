package cz.absolutno.sifry.regexp;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ExpandableListView;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.TextView.OnEditorActionListener;
import android.widget.ToggleButton;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDFragment;
import cz.absolutno.sifry.common.widget.PlacedLayout;
import cz.absolutno.sifry.regexp.RegExpNative.Progress;

public final class RegExpDFragment extends AbstractDFragment {

    private static final int progressDelay = 30;
    private static final int matchesDelay = 100;

    private RegExpNative re;
    private TextView tvProgress;
    private ProgressBar pbProgress;
    private RegExpExpListAdapter adapter;
    /** The search itself, and the card with the download of a dictionary that is not on the device yet. */
    private View searchView;
    private View cardView;
    private DictionaryCard card;
    /** The soft input mode of the window as the screen had it (-1 until the card needs to change it). */
    private int softInputMode = -1;

    @Override
    protected int getMenuCaps() {
        return HAS_CLEAR;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        FrameLayout root = new FrameLayout(inflater.getContext());
        View v = inflater.inflate(R.layout.regexp_layout, root, false);
        tvProgress = v.findViewById(R.id.tvRDPocet);
        pbProgress = v.findViewById(R.id.pbRDProgress);
        ((ExpandableListView) v.findViewById(R.id.elRDResults)).setOnChildClickListener(Utils.copyChildClickListener);
        v.findViewById(R.id.btRDGo).setOnClickListener(goListener);
        ((EditText) v.findViewById(R.id.etRDFiltr3)).setOnEditorActionListener(new OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                hideKeyboard();
                if (re != null && !re.isRunning())
                    go();
                return true;
            }
        });
        hideKeyboardOnDrag(v.findViewById(R.id.elRDResults));
        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(placer);
        searchView = v;
        cardView = inflater.inflate(R.layout.regexp_dictionary_card, root, false);
        card = new DictionaryCard(cardView);
        root.addView(searchView);
        root.addView(cardView);
        return root;
    }

    private final PlacedLayout.Placer placer = new PlacedLayout.Placer() {
        public int place(PlacedLayout l, int w, int h) {
            View filters = l.findViewById(R.id.llInput), results = l.findViewById(R.id.llOutput);
            int pad = l.dp(12), top = l.dp(8);
            boolean side = l.isCompact(w, h);
            int width = (side ? w / 2 : w) - 2 * pad, height = l.heightOf(filters, width);
            l.put(filters, pad, top, width, height);
            int y = side ? top : top + height + top;
            l.put(results, side ? w / 2 + pad : pad, y, width, h - y);
            return h;
        }
    };

    private final DictionaryLibrary.Listener libraryListener = new DictionaryLibrary.Listener() {
        @Override
        public void onDictionaryStateChanged(DownloadableDictionary dictionary, DictionaryLibrary.State state) {
            if (state.kind == DictionaryLibrary.Kind.DOWNLOADING && cardView.getVisibility() == View.VISIBLE)
                card.bind(dictionary, state); // progress: only the card changes
            else
                refreshDictionary();
        }
    };

    @Override
    public void onStart() {
        super.onStart();
        Dictionaries.library().addListener(libraryListener);
        refreshDictionary();
    }

    @Override
    public void onStop() {
        super.onStop();
        Dictionaries.library().removeListener(libraryListener);
        if (softInputMode >= 0 && getActivity() != null)
            getActivity().getWindow().setSoftInputMode(softInputMode);
    }

    /**
     * The dictionary chosen in the settings is not in the package and not on the device yet (the Czech one): the
     * card with the download takes the place of the search until it is downloaded. Also tells the searching code
     * where the dictionary lies now (it may have just been downloaded or deleted).
     */
    public void refreshDictionary() {
        if (getView() == null || getActivity() == null)
            return;
        DictionaryLibrary library = Dictionaries.library();
        DownloadableDictionary pending = library.pendingDownload(Dictionaries.selectedName(getActivity()));
        searchView.setVisibility(pending == null ? View.VISIBLE : View.GONE);
        cardView.setVisibility(pending != null ? View.VISIBLE : View.GONE);
        if (pending != null)
            card.bind(pending, library.state(pending));
        keyboardAwayFromCard(pending != null);
        ((RegExpComponent) getParentFragment()).updateDictionarySource();
    }

    /**
     * The search field (first in the search layout) would raise the keyboard over the card, although it is hidden
     * under it. While the card is shown, the window does not ask for the keyboard; the original setting is back
     * as soon as the card goes (or the screen stops).
     */
    private void keyboardAwayFromCard(boolean cardShown) {
        Window window = getActivity().getWindow();
        if (softInputMode < 0)
            softInputMode = window.getAttributes().softInputMode;
        if (!cardShown) {
            window.setSoftInputMode(softInputMode);
            return;
        }
        int adjust = softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST;
        window.setSoftInputMode(adjust | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        InputMethodManager imm = (InputMethodManager) getActivity().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null)
            imm.hideSoftInputFromWindow(getView().getWindowToken(), 0);
    }

    @SuppressWarnings("ConstantConditions")
    public void loadRE(RegExpNative re) {
        this.re = re;
        adapter = new RegExpExpListAdapter(re);
        ((ExpandableListView) getView().findViewById(R.id.elRDResults)).setAdapter(adapter);
        getView().findViewById(R.id.btRDGo).setEnabled(re != null);
        if (re != null && re.isRunning())
            launchRefresh();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        tvProgress = null;
        pbProgress = null;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (re == null)
            return;
        final int[] progress = re.getProgress();
        if (progress[Progress.MATCHES] > 0) {
            int matches = (progress[Progress.MATCHES] <= 10000) ? progress[Progress.MATCHES] : 10000;
            tvProgress.setText(String.valueOf(progress[1]));
            adapter.update(matches);
        }
    }

    private final OnClickListener goListener = new OnClickListener() {
        public void onClick(View v) {
            hideKeyboard();
            if (re.isRunning()) {
                re.stopThread();
                updateGoButton();
                return;
            }
            go();
        }
    };

    @SuppressWarnings("ConstantConditions")
    private void go() {
        String[] zad = new String[3];
        for (int i = 0; i < 3; i++) {
            zad[i] = (((ToggleButton) getView().findViewById(idCB[i])).isChecked() ? "" : "!") +
                    ((EditText) getView().findViewById(idET[i])).getText().toString();
        }
        adapter.clear();
        re.startThread(zad);
        launchRefresh();
    }

    @SuppressWarnings("ConstantConditions")
    private void updateGoButton() {
        ((Button) getView().findViewById(R.id.btRDGo)).setText(re.isRunning() ? R.string.tRDStop : R.string.tRDHledej);
    }

    private void launchRefresh() {
        final Handler h = new Handler();
        Runnable rMain = new Runnable() {
            public void run() {
                if (!isVisible()) {
                    h.postDelayed(this, matchesDelay);
                    return;
                }
                final int[] progress = re.getProgress();
                if (progress[Progress.ERR] != 0) {
                    Utils.toast(re.getError());
                    tvProgress.setText("");
                    re.stopThread();
                    updateGoButton();
                    return;
                }
                int matches = (progress[Progress.MATCHES] <= 10000) ? progress[Progress.MATCHES] : 10000;
                if (progress[Progress.RUN] != 0 || matches > 0 || tvProgress.length() > 0)
                    tvProgress.setText(String.valueOf(progress[Progress.MATCHES]));
                if (progress[Progress.RUN] != 0)
                    h.postDelayed(this, matchesDelay);
                adapter.update(matches);
                updateGoButton();
            }
        };
        Runnable rProgress = new Runnable() {
            public void run() {
                if (!isVisible()) {
                    h.postDelayed(this, matchesDelay);
                    return;
                }
                final int[] progress = re.getProgress();
                pbProgress.setProgress((int) ((float) progress[Progress.POS] / progress[Progress.SIZE] * 1000));
                if (progress[Progress.RUN] != 0)
                    h.postDelayed(this, progressDelay);
                else
                    pbProgress.setVisibility(View.GONE);
            }
        };
        h.postDelayed(rMain, matchesDelay);
        h.post(rProgress);
        pbProgress.setProgress(0);
        pbProgress.setVisibility(View.VISIBLE);
    }

    @SuppressWarnings("ConstantConditions")
    @Override
    protected void onClear() {
        if (re != null)
            re.free();
        adapter.clear();
        for (int i = 0; i < 3; i++) {
            ((EditText) getView().findViewById(idET[i])).setText("");
            ((ToggleButton) getView().findViewById(idCB[i])).setChecked(true);
        }
        tvProgress.setText("");
        updateGoButton();
    }

    private final int[] idET = {R.id.etRDFiltr1, R.id.etRDFiltr2, R.id.etRDFiltr3};
    private final int[] idCB = {R.id.cbRDFiltr1, R.id.cbRDFiltr2, R.id.cbRDFiltr3};
}
