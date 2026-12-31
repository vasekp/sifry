package cz.absolutno.sifry.zapisnik;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.widget.SwipeCallback;
import cz.absolutno.sifry.Utils;

/**
 * The checkpoints of one game of the archive. They are edited exactly as in the logbook (the same detail); a swipe to
 * the right returns a checkpoint to the logbook, a swipe to the left deletes it. The menu of the bar renames the game,
 * returns all of it to the logbook or deletes it.
 */
public final class ZapisnikGameFragment extends ZapisnikScreen implements SwipeCallback.Actions {

    private static final String ARG_ID = "id";
    private static final String KEY_MENU = "menu";
    private static final String KEY_DELETE = "delete";
    private static final String KEY_DELETE_GAME = "deleteGame";
    private static final String KEY_RENAME = "rename";
    private static final String EXTRA_ID = "id";
    private static final int CMD_RESTORE = 1;
    private static final int CMD_DELETE = 2;

    static ZapisnikGameFragment create(String gameId) {
        Bundle args = new Bundle();
        args.putString(ARG_ID, gameId);
        ZapisnikGameFragment f = new ZapisnikGameFragment();
        f.setArguments(args);
        return f;
    }

    private String gameId;
    private RecyclerView list;
    private TextView empty;
    private TextView header;
    private Adapter adapter;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        gameId = requireArguments().getString(ARG_ID);
        getChildFragmentManager().setFragmentResultListener(KEY_MENU, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikDialog.RESULT_EXTRA);
            Checkpoint cp = extra == null ? null : model.station(extra.getString(EXTRA_ID));
            if (cp == null)
                return;
            int choice = result.getInt(ZapisnikDialog.RESULT_CHOICE);
            if (choice == CMD_RESTORE)
                restore(cp);
            else if (choice == CMD_DELETE)
                confirmDelete(cp);
        });
        getChildFragmentManager().setFragmentResultListener(KEY_DELETE, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikDialog.RESULT_EXTRA);
            if (extra != null)
                model.remove(extra.getString(EXTRA_ID));
        });
        getChildFragmentManager().setFragmentResultListener(KEY_DELETE_GAME, this, (key, result) -> model.removeGame(gameId));
        getChildFragmentManager().setFragmentResultListener(KEY_RENAME, this, (key, result) ->
                model.renameGame(gameId, result.getString(ZapisnikNameDialog.RESULT_NAME, "")));
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        View root = inflater.inflate(R.layout.zapisnik_simple_list, container, false);
        list = root.findViewById(R.id.zList);
        empty = root.findViewById(R.id.zEmpty);
        header = root.findViewById(R.id.zHeader);
        empty.setText(R.string.tZArcGameEmpty);
        adapter = new Adapter();
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.addItemDecoration(new DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL));
        list.setAdapter(adapter);
        SwipeCallback swipe = new SwipeCallback(requireContext(), this, getString(R.string.tZArcRestore), SwipeCallback.BLUE,
                getString(R.string.tZSmaz), SwipeCallback.RED);
        new ItemTouchHelper(swipe).attachToRecyclerView(list);
        adapter.refresh();
        return root;
    }

    @Override
    public void onDestroyView() {
        list = null;
        empty = null;
        header = null;
        adapter = null;
        super.onDestroyView();
    }

    @Override
    protected int getMenuCaps() {
        return 0;
    }

    @Override
    protected CharSequence[] getExtraCommands() {
        return new CharSequence[]{
                getString(R.string.tZArcRename),
                getString(R.string.tZArcRestoreAll),
                getString(R.string.tZArcDelGame)};
    }

    @Override
    protected void onExtraCommand(int index) {
        ArchivedGame game = model.game(gameId);
        if (game == null)
            return;
        if (index == 0) {
            ZapisnikNameDialog.show(this, KEY_RENAME, getString(R.string.tZArcRenameTitle), true, game.name, "", null, game.id, null);
        } else if (index == 1) {
            model.restoreGame(gameId);
            Utils.toast(R.string.tZArcRestored);
        } else if (index == 2) {
            ZapisnikDialog.confirm(this, KEY_DELETE_GAME, getString(R.string.tZArcDelGameQ),
                    ZapisnikFormat.deletionNote(requireContext(), model.fileCount(game), true),
                    getString(R.string.tZSmaz), null);
        }
    }

    @Override
    public void onLogbookChanged() {
        if (adapter == null)
            return;
        if (model.game(gameId) == null) {
            leave();
            return;
        }
        adapter.refresh();
    }

    // ---------------------------------------------------------------- commands

    private void restore(Checkpoint cp) {
        model.restore(cp.id);
        Utils.toast(R.string.tZArcRestored);
    }

    private void confirmDelete(Checkpoint cp) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_ID, cp.id);
        ZapisnikDialog.confirm(this, KEY_DELETE, getString(R.string.tZDelQ),
                ZapisnikFormat.deletionNote(requireContext(), model.fileCount(cp.id), false),
                getString(R.string.tZSmaz), extra);
    }

    private void showMenu(Checkpoint cp) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_ID, cp.id);
        ZapisnikDialog.choose(this, KEY_MENU, ZapisnikFormat.displayName(requireContext(), cp),
                new CharSequence[]{getString(R.string.tZArcRestore), getString(R.string.tZSmaz)},
                new int[]{CMD_RESTORE, CMD_DELETE}, extra);
    }

    @Override
    public boolean canSwipe(int position, int direction) {
        return adapter != null && adapter.itemAt(position) != null;
    }

    @Override
    public void onSwiped(int position, int direction) {
        Checkpoint cp = adapter == null ? null : adapter.itemAt(position);
        if (cp == null)
            return;
        if (direction == ItemTouchHelper.RIGHT)
            restore(cp);
        else
            confirmDelete(cp);
    }

    // ---------------------------------------------------------------- the rows

    private final class Adapter extends RecyclerView.Adapter<CheckpointRowHolder> {

        private List<Checkpoint> items = Collections.emptyList();

        void refresh() {
            ArchivedGame game = model.game(gameId);
            items = game == null ? Collections.<Checkpoint>emptyList() : new ArrayList<>(game.stations);
            header.setText(game == null ? "" : game.name);
            header.setVisibility(game == null ? View.GONE : View.VISIBLE);
            notifyDataSetChanged();
            empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            list.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        }

        @Nullable
        Checkpoint itemAt(int position) {
            return position >= 0 && position < items.size() ? items.get(position) : null;
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @NonNull
        @Override
        public CheckpointRowHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            final CheckpointRowHolder h = new CheckpointRowHolder(
                    LayoutInflater.from(parent.getContext()).inflate(R.layout.zapisnik_row, parent, false));
            h.itemView.setOnClickListener(v -> {
                Checkpoint cp = itemAt(h.getAdapterPosition());
                if (cp != null)
                    open(ZapisnikDetailFragment.create(cp.id, false, false));
            });
            h.itemView.setOnLongClickListener(v -> {
                Checkpoint cp = itemAt(h.getAdapterPosition());
                if (cp == null)
                    return false;
                showMenu(cp);
                return true;
            });
            return h;
        }

        @Override
        public void onBindViewHolder(@NonNull CheckpointRowHolder h, int position) {
            Checkpoint cp = itemAt(position);
            if (cp != null)
                h.bind(model, cp, false, false);
        }
    }
}
