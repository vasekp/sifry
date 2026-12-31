package cz.absolutno.sifry.zapisnik;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.widget.SwipeCallback;

/**
 * What the list of the logbook and the page of a team game have in common: the rows of the checkpoints of a game that is on.
 * A tap opens the detail; a swipe to the right writes the departure, a swipe to the left deletes (the same by a long press).
 */
abstract class ZapisnikStationsFragment extends ZapisnikScreen implements SwipeCallback.Actions, ZapisnikTeams.Listener {

    static final String PREF_AUTO = "pref_zap_auto";
    static final String PREF_GPS = "pref_zap_gps";

    private static final String KEY_DELETE = "delete";
    private static final String KEY_MENU = "menu";
    private static final String EXTRA_ID = "id";
    private static final int CMD_CHECKOUT = 1;
    private static final int CMD_DELETE = 2;

    /** The checkpoint in the row; null for a row of another kind. */
    @Nullable
    abstract Checkpoint stationAt(int position);

    /** Checkpoints are being chosen: the rows cannot be swiped or held. */
    boolean isSelecting() {
        return false;
    }

    void onRowTapped(Checkpoint cp) {
        open(ZapisnikDetailFragment.create(cp.id, false, false));
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getChildFragmentManager().setFragmentResultListener(KEY_DELETE, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikDialog.RESULT_EXTRA);
            if (extra != null)
                model.remove(extra.getString(EXTRA_ID));
        });
        getChildFragmentManager().setFragmentResultListener(KEY_MENU, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikDialog.RESULT_EXTRA);
            Checkpoint cp = extra == null ? null : model.station(extra.getString(EXTRA_ID));
            if (cp == null)
                return;
            int choice = result.getInt(ZapisnikDialog.RESULT_CHOICE);
            if (choice == CMD_CHECKOUT)
                model.checkOut(cp.id, System.currentTimeMillis(), ZapisnikFormat.timeZone());
            else if (choice == CMD_DELETE)
                confirmDelete(cp);
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        ZapisnikTeams.shared().addListener(this);
        if (getView() != null)
            onTeamsChanged();
    }

    @Override
    public void onStop() {
        ZapisnikTeams.shared().removeListener(this);
        super.onStop();
    }

    final SwipeCallback setUpList(RecyclerView list, RecyclerView.Adapter<?> adapter) {
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.addItemDecoration(new DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL));
        list.setAdapter(adapter);
        SwipeCallback swipe = new SwipeCallback(requireContext(), this, getString(R.string.tZOdchod), SwipeCallback.ORANGE,
                getString(R.string.tZSmaz), SwipeCallback.RED);
        new ItemTouchHelper(swipe).attachToRecyclerView(list);
        return swipe;
    }

    @NonNull
    final CheckpointRowHolder createRow(@NonNull ViewGroup parent) {
        final CheckpointRowHolder h = new CheckpointRowHolder(
                LayoutInflater.from(parent.getContext()).inflate(R.layout.zapisnik_row, parent, false));
        h.itemView.setOnClickListener(x -> {
            Checkpoint cp = stationAt(h.getAdapterPosition());
            if (cp != null)
                onRowTapped(cp);
        });
        h.itemView.setOnLongClickListener(x -> {
            Checkpoint cp = stationAt(h.getAdapterPosition());
            if (cp == null)
                return false;
            onRowHeld(cp);
            return true;
        });
        return h;
    }

    // ---------------------------------------------------------------- commands

    /** Creates a checkpoint in the list ({@code game} null) or in the team game and opens it. */
    final void createCheckpoint(@Nullable String game) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(requireContext());
        boolean auto = sp.getBoolean(PREF_AUTO, true);
        boolean locate = sp.getBoolean(PREF_GPS, false);
        String id = model.addNew(game, System.currentTimeMillis(), ZapisnikFormat.timeZone(), auto,
                getString(R.string.patZDDefault), null);
        open(ZapisnikDetailFragment.create(id, true, locate));
    }

    private void confirmDelete(Checkpoint cp) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_ID, cp.id);
        ZapisnikDialog.confirm(this, KEY_DELETE, getString(R.string.tZDelQ),
                ZapisnikFormat.deletionNote(requireContext(), model.fileCount(cp.id), false),
                getString(R.string.tZSmaz), extra);
    }

    private void onRowHeld(Checkpoint cp) {
        if (isSelecting())
            return;
        List<CharSequence> items = new ArrayList<>();
        List<Integer> codes = new ArrayList<>();
        if (cp.odchod == null) {
            items.add(getString(R.string.tZOdchod));
            codes.add(CMD_CHECKOUT);
        }
        items.add(getString(R.string.tZSmaz));
        codes.add(CMD_DELETE);
        int[] ids = new int[codes.size()];
        for (int i = 0; i < ids.length; i++)
            ids[i] = codes.get(i);
        Bundle extra = new Bundle();
        extra.putString(EXTRA_ID, cp.id);
        ZapisnikDialog.choose(this, KEY_MENU, ZapisnikFormat.displayName(requireContext(), cp),
                items.toArray(new CharSequence[0]), ids, extra);
    }

    // ---------------------------------------------------------------- swiping

    @Override
    public final boolean canSwipe(int position, int direction) {
        Checkpoint cp = stationAt(position);
        if (cp == null || isSelecting())
            return false;
        return direction == ItemTouchHelper.LEFT || cp.odchod == null;
    }

    @Override
    public final void onSwiped(int position, int direction) {
        Checkpoint cp = stationAt(position);
        if (cp == null)
            return;
        if (direction == ItemTouchHelper.RIGHT)
            model.checkOut(cp.id, System.currentTimeMillis(), ZapisnikFormat.timeZone());
        else
            confirmDelete(cp);
    }
}
