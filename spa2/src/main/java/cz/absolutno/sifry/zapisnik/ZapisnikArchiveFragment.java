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
 * The archive: the games with the checkpoints that were put away, the newest first. A tap opens a game; a swipe to the
 * right returns the game to the logbook, a swipe to the left deletes it (the same by a long press, with renaming).
 */
public final class ZapisnikArchiveFragment extends ZapisnikScreen implements SwipeCallback.Actions {

    private static final String KEY_MENU = "menu";
    private static final String KEY_DELETE = "delete";
    private static final String KEY_RENAME = "rename";
    private static final String EXTRA_ID = "id";
    private static final int CMD_RENAME = 1;
    private static final int CMD_RESTORE = 2;
    private static final int CMD_DELETE = 3;

    private RecyclerView list;
    private TextView empty;
    private Adapter adapter;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getChildFragmentManager().setFragmentResultListener(KEY_MENU, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikDialog.RESULT_EXTRA);
            ArchivedGame game = extra == null ? null : model.game(extra.getString(EXTRA_ID));
            if (game == null)
                return;
            switch (result.getInt(ZapisnikDialog.RESULT_CHOICE)) {
                case CMD_RENAME:
                    rename(game);
                    break;
                case CMD_RESTORE:
                    restore(game);
                    break;
                case CMD_DELETE:
                    confirmDelete(game);
                    break;
                default:
                    break;
            }
        });
        getChildFragmentManager().setFragmentResultListener(KEY_DELETE, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikDialog.RESULT_EXTRA);
            if (extra != null)
                model.removeGame(extra.getString(EXTRA_ID));
        });
        getChildFragmentManager().setFragmentResultListener(KEY_RENAME, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikNameDialog.RESULT_EXTRA);
            if (extra != null)
                model.renameGame(extra.getString(EXTRA_ID), result.getString(ZapisnikNameDialog.RESULT_NAME, ""));
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        View root = inflater.inflate(R.layout.zapisnik_simple_list, container, false);
        list = root.findViewById(R.id.zList);
        empty = root.findViewById(R.id.zEmpty);
        empty.setText(R.string.tZArcEmpty);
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
        adapter = null;
        super.onDestroyView();
    }

    @Override
    protected int getMenuCaps() {
        return 0;
    }

    @Override
    public void onLogbookChanged() {
        if (adapter != null)
            adapter.refresh();
    }

    // ---------------------------------------------------------------- commands

    private void restore(ArchivedGame game) {
        model.restoreGame(game.id);
        Utils.toast(R.string.tZArcRestored);
    }

    private void rename(ArchivedGame game) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_ID, game.id);
        ZapisnikNameDialog.show(this, KEY_RENAME, getString(R.string.tZArcRenameTitle), true, game.name, "", null, game.id, extra);
    }

    private void confirmDelete(ArchivedGame game) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_ID, game.id);
        ZapisnikDialog.confirm(this, KEY_DELETE, getString(R.string.tZArcDelGameQ),
                ZapisnikFormat.deletionNote(requireContext(), model.fileCount(game), true),
                getString(R.string.tZSmaz), extra);
    }

    private void showMenu(ArchivedGame game) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_ID, game.id);
        ZapisnikDialog.choose(this, KEY_MENU, game.name,
                new CharSequence[]{getString(R.string.tZArcRename), getString(R.string.tZArcRestore), getString(R.string.tZArcDelGame)},
                new int[]{CMD_RENAME, CMD_RESTORE, CMD_DELETE}, extra);
    }

    @Override
    public boolean canSwipe(int position, int direction) {
        return adapter != null && adapter.gameAt(position) != null;
    }

    @Override
    public void onSwiped(int position, int direction) {
        ArchivedGame game = adapter == null ? null : adapter.gameAt(position);
        if (game == null)
            return;
        if (direction == ItemTouchHelper.RIGHT)
            restore(game);
        else
            confirmDelete(game);
    }

    // ---------------------------------------------------------------- the rows

    private final class Adapter extends RecyclerView.Adapter<Adapter.Holder> {

        private List<ArchivedGame> games = Collections.emptyList();

        void refresh() {
            games = new ArrayList<>(model.gamesNewestFirst());
            notifyDataSetChanged();
            empty.setVisibility(games.isEmpty() ? View.VISIBLE : View.GONE);
            list.setVisibility(games.isEmpty() ? View.GONE : View.VISIBLE);
        }

        @Nullable
        ArchivedGame gameAt(int position) {
            return position >= 0 && position < games.size() ? games.get(position) : null;
        }

        @Override
        public int getItemCount() {
            return games.size();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            final Holder h = new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.zapisnik_game_row, parent, false));
            h.itemView.setOnClickListener(v -> {
                ArchivedGame game = gameAt(h.getAdapterPosition());
                if (game != null)
                    open(ZapisnikGameFragment.create(game.id));
            });
            h.itemView.setOnLongClickListener(v -> {
                ArchivedGame game = gameAt(h.getAdapterPosition());
                if (game == null)
                    return false;
                showMenu(game);
                return true;
            });
            return h;
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            ArchivedGame game = gameAt(position);
            if (game == null)
                return;
            h.name.setText(game.name);
            String date = ZapisnikFormat.mediumDate(game.startDate());
            boolean showDate = !date.equals(game.name);
            h.date.setText(date);
            h.date.setVisibility(showDate ? View.VISIBLE : View.GONE);
            h.summary.setText(ZapisnikFormat.gameSummary(requireContext(), game, model.fileCount(game)));
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView date;
            final TextView summary;

            Holder(View v) {
                super(v);
                name = v.findViewById(R.id.zgName);
                date = v.findViewById(R.id.zgDate);
                summary = v.findViewById(R.id.zgSummary);
            }
        }
    }
}
