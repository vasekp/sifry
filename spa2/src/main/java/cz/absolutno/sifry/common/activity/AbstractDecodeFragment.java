package cz.absolutno.sifry.common.activity;

import android.content.SharedPreferences;
import android.content.SharedPreferences.OnSharedPreferenceChangeListener;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.lifecycle.ViewModelProvider;

import java.util.Collections;
import java.util.List;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.history.DecodeHistory;
import cz.absolutno.sifry.common.history.DecodeHistoryModel;
import cz.absolutno.sifry.common.history.DecodeHistoryView;
import cz.absolutno.sifry.common.widget.EntryDeleteButton;
import cz.absolutno.sifry.common.widget.SolutionScrollView;

/**
 * The tab "Dešifrovat" of a component where symbols are entered by keys: the solution is on top and the keys at the
 * bottom. Components with graphic symbols show what was entered as pictures above it. The round cross at the solution
 * ({@code R.id.ivClear}) deletes everything at once and keeps the solution in the history; the red key
 * ({@code R.id.btDelete}) deletes one symbol after another.
 */
public abstract class AbstractDecodeFragment extends AbstractDFragment implements OnSharedPreferenceChangeListener {

    private DecodeHistoryView historyView;
    /** The entered symbols as pictures ({@code R.id.fglInput}); null in components that have none. */
    private ViewGroup inputRow;
    private SolutionScrollView solutionView;
    private SharedPreferences prefs;

    /** The current solution for the history. */
    protected abstract List<DecodeHistory.Line> getSolutionLines();

    /** Deletes what was entered and the solution, without the history. */
    protected abstract void clearDecode();

    /** Deletes the last symbol (or the one that is just being entered). */
    protected abstract void backspace();

    /** There is something for {@link #backspace} to delete. */
    protected abstract boolean hasDecodeInput();

    protected static List<DecodeHistory.Line> oneLine(String solution) {
        return Collections.singletonList(new DecodeHistory.Line(null, solution));
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        historyView = view.findViewById(R.id.dhvHistory);
        solutionView = view.findViewById(R.id.svSolution);
        inputRow = view.findViewById(R.id.fglInput);
        View input = view.findViewById(R.id.flInput);
        if (input != null) {
            input.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    PictureRow.offer(requireActivity(), inputRow, pictureName());
                }
            });
            input.setClickable(false);
        }
        View clear = view.findViewById(R.id.ivClear);
        if (clear != null)
            clear.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    onClear();
                }
            });
        EntryDeleteButton delete = view.findViewById(R.id.btDelete);
        if (delete != null)
            delete.setOnDeleteListener(new EntryDeleteButton.OnDeleteListener() {
                public void onDelete() {
                    backspace();
                }

                public boolean hasContent() {
                    return hasDecodeInput();
                }
            });
    }

    @Override
    public void onDestroyView() {
        historyView = null;
        solutionView = null;
        inputRow = null;
        super.onDestroyView();
    }

    @Override
    public void onStart() {
        super.onStart();
        prefs.registerOnSharedPreferenceChangeListener(this);
        historyChanged(); // the user may be coming back from the settings
    }

    @Override
    public void onStop() {
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }

    // ---------------------------------------------------------------- the entered symbols

    /** The name of the shared file with the entered symbols. */
    protected String pictureName() {
        return null;
    }

    /** The picture of one symbol given to {@link #showInput}. */
    protected View createSymbol(LayoutInflater inflater, ViewGroup parent, Object symbol) {
        throw new UnsupportedOperationException();
    }

    /** Shows the row of the entered symbols; it is {@code height} dp high even without them. Zero hides it. */
    protected final void setInputRow(int height) {
        View view = getView();
        if (view == null || inputRow == null)
            return;
        view.findViewById(R.id.llInput).setVisibility(height > 0 ? View.VISIBLE : View.GONE);
        inputRow.setMinimumHeight(Utils.dpToPix(height));
    }

    /**
     * Shows the entered symbols, which are told apart by {@code equals}; only those that changed are created again. A tap
     * on them offers the same as in the tab "Zašifrovat": to copy, share or save the picture.
     */
    protected final void showInput(List<?> symbols) {
        if (inputRow == null)
            return;
        int same = 0;
        while (same < Math.min(symbols.size(), inputRow.getChildCount())
                && symbols.get(same).equals(inputRow.getChildAt(same).getTag()))
            same++;
        inputRow.removeViews(same, inputRow.getChildCount() - same);
        LayoutInflater inflater = LayoutInflater.from(inputRow.getContext());
        for (Object symbol : symbols.subList(same, symbols.size())) {
            View v = createSymbol(inflater, inputRow, symbol);
            v.setTag(symbol);
            inputRow.addView(v);
        }
        ((View) inputRow.getParent()).setClickable(!symbols.isEmpty());
        if (solutionView != null)
            solutionView.showEnd();
    }

    // ---------------------------------------------------------------- history

    private DecodeHistory history() {
        return new ViewModelProvider(requireParentFragment()).get(DecodeHistoryModel.class).history;
    }

    private boolean isHistoryOn() {
        return prefs != null && prefs.getBoolean(DecodeHistory.PREF_KEY, false);
    }

    /** The entries to show below the solution; null when the history is off. */
    private List<DecodeHistory.Entry> getShownHistory() {
        return isHistoryOn() ? history().entries() : null;
    }

    /** Shows the history (null: it is off); Morse code has it in the list of its variants. */
    protected void showHistory(List<DecodeHistory.Entry> entries) {
        if (historyView != null)
            historyView.setEntries(entries);
    }

    /** The switch is in the settings; they may be closed (or opened from the other pane) while this one is shown. */
    public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        if (DecodeHistory.PREF_KEY.equals(key) || key == null)
            historyChanged();
    }

    private void historyChanged() {
        showHistory(getShownHistory());
        invalidateMenu();
    }

    /** The round cross and "Smazat vše": the solution goes to the history (if it is on) and is deleted. */
    @Override
    protected final void onClear() {
        if (isHistoryOn())
            history().record(getSolutionLines());
        clearDecode();
        historyChanged();
    }

    @Override
    protected CharSequence[] getExtraCommands() {
        if (!isAdded())
            return null;
        return isHistoryOn() && !history().isEmpty() ? new CharSequence[]{getString(R.string.tHistoryClear)} : null;
    }

    @Override
    protected void onExtraCommand(int index) {
        history().clear();
        historyChanged();
    }

}
