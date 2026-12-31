package cz.absolutno.sifry.zapisnik;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.widget.SwipeCallback;
import cz.absolutno.sifry.Utils;

/**
 * The list of the checkpoints: the first screen of the logbook. When games are archived, a row at the top opens the archive;
 * below it every team game that is on has a row that opens its page ({@link ZapisnikTeamGameFragment}): its checkpoints are
 * not in this list. "Vybrat stanoviště" in the menu turns on the selection of checkpoints to archive.
 */
public final class ZapisnikListFragment extends ZapisnikStationsFragment {

    private static final String KEY_CLEAR = "clear";
    private static final String KEY_ARCHIVE = "archive";
    private static final String EXTRA_IDS = "ids";
    private static final String STATE_SELECTING = "selecting";
    private static final String STATE_SELECTED = "selected";

    private Adapter adapter;
    private SwipeCallback swipe;
    private View newButton;
    private View selectionBar;
    private Button selectAll;
    private Button selectArchive;

    private boolean selecting;
    private final Set<String> selected = new LinkedHashSet<>();
    private int shownCaps = -1;
    private int shownExtras = -1;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            selecting = state.getBoolean(STATE_SELECTING);
            String[] ids = state.getStringArray(STATE_SELECTED);
            if (ids != null)
                selected.addAll(Arrays.asList(ids));
        }
        getChildFragmentManager().setFragmentResultListener(KEY_CLEAR, this, (key, result) -> {
            model.clear();
            exitSelection();
        });
        getChildFragmentManager().setFragmentResultListener(KEY_ARCHIVE, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikNameDialog.RESULT_EXTRA);
            String[] ids = extra == null ? null : extra.getStringArray(EXTRA_IDS);
            Set<String> chosen = ids == null ? null : new HashSet<>(Arrays.asList(ids));
            String gameId = model.archive(chosen, result.getString(ZapisnikNameDialog.RESULT_NAME, ""), System.currentTimeMillis());
            if (gameId != null) {
                ArchivedGame game = model.game(gameId);
                if (game != null)
                    Utils.toast(getString(R.string.tZArcDone, game.name));
                exitSelection();
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        View root = inflater.inflate(R.layout.zapisnik_list, container, false);
        newButton = root.findViewById(R.id.zNew);
        selectionBar = root.findViewById(R.id.zSelBar);
        selectAll = root.findViewById(R.id.zSelAll);
        selectArchive = root.findViewById(R.id.zSelArchive);

        adapter = new Adapter();
        swipe = setUpList(root.findViewById(R.id.zList), adapter);

        newButton.setOnClickListener(v -> createCheckpoint(null));
        selectAll.setOnClickListener(v -> toggleSelectAll());
        selectArchive.setOnClickListener(v -> {
            if (!selected.isEmpty())
                startArchive(new LinkedHashSet<>(selected));
        });
        adapter.refresh();
        refreshBottom();
        return root;
    }

    @Override
    public void onTeamsChanged() {
        if (adapter != null)
            adapter.refreshTeams();
    }

    @Override
    public void onDestroyView() {
        adapter = null;
        swipe = null;
        newButton = null;
        selectionBar = null;
        selectAll = null;
        selectArchive = null;
        super.onDestroyView();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_SELECTING, selecting);
        out.putStringArray(STATE_SELECTED, selected.toArray(new String[0]));
    }

    // ---------------------------------------------------------------- the menu of the bar

    @Override
    protected int getMenuCaps() {
        return !selecting && !model.items().isEmpty() ? HAS_CLEAR : 0;
    }

    @Override
    protected CharSequence[] getExtraCommands() {
        if (selecting)
            return new CharSequence[]{getString(R.string.tZArcSelectEnd)};
        if (model.items().isEmpty())
            return null;
        return new CharSequence[]{getString(R.string.tZArcAction), getString(R.string.tZArcSelect)};
    }

    @Override
    protected void onExtraCommand(int index) {
        if (selecting) {
            exitSelection();
        } else if (index == 0) {
            startArchive(null);
        } else if (index == 1) {
            selecting = true;
            selected.clear();
            refreshAll();
        }
    }

    @Override
    protected void onClear() {
        ZapisnikDialog.confirm(this, KEY_CLEAR, getString(R.string.tZClearQ),
                ZapisnikFormat.deletionNote(requireContext(), model.totalFileCount(), true),
                getString(R.string.tZSmaz), null);
    }

    @Override
    protected boolean onBack() {
        if (selecting) {
            exitSelection();
            return true;
        }
        return false;
    }

    @Override
    protected int getTeamIcon() {
        return selecting ? 0 : R.drawable.ic_team_off;
    }

    @Override
    protected void onTeamIcon() {
        startActivity(ZapisnikTeamActivity.intent(requireContext(), null));
    }

    // ---------------------------------------------------------------- the model changed

    @Override
    public void onLogbookChanged() {
        if (adapter == null)
            return;
        // What is not in the list any more (deleted, archived) cannot stay selected.
        Set<String> present = new HashSet<>();
        for (Checkpoint c : model.items())
            present.add(c.id);
        selected.retainAll(present);
        if (selecting && model.items().isEmpty())
            selecting = false;
        refreshAll();
    }

    private void refreshAll() {
        if (adapter == null)
            return;
        adapter.refresh();
        refreshBottom();
        swipe.setEnabled(!selecting);
        int caps = getMenuCaps();
        int extras = selecting ? 1 : (model.items().isEmpty() ? 0 : 2);
        if (caps != shownCaps || extras != shownExtras) {
            shownCaps = caps;
            shownExtras = extras;
            invalidateMenu();
        }
    }

    private void refreshBottom() {
        newButton.setVisibility(selecting ? View.GONE : View.VISIBLE);
        selectionBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        boolean all = !model.items().isEmpty() && selected.size() == model.items().size();
        selectAll.setText(all ? R.string.tZArcSelectNone : R.string.tZArcSelectAll);
        selectArchive.setText(getString(R.string.tZArcArchiveN, selected.size()));
        selectArchive.setEnabled(!selected.isEmpty());
    }

    // ---------------------------------------------------------------- commands

    private void startArchive(@Nullable Set<String> ids) {
        long now = System.currentTimeMillis();
        int count = ids == null ? model.items().size() : ids.size();
        if (count == 0)
            return;
        Bundle extra = new Bundle();
        if (ids != null)
            extra.putStringArray(EXTRA_IDS, ids.toArray(new String[0]));
        ZapisnikNameDialog.show(this, KEY_ARCHIVE, getString(R.string.tZArcSheetTitle), false, "",
                ZapisnikFormat.mediumDate(model.suggestedGameDate(ids, now)),
                ZapisnikFormat.count(requireContext(), R.plurals.tZArcStations, count), null, extra);
    }

    private void toggleSelectAll() {
        boolean all = selected.size() == model.items().size();
        selected.clear();
        if (!all)
            for (Checkpoint c : model.items())
                selected.add(c.id);
        refreshAll();
    }

    private void exitSelection() {
        selecting = false;
        selected.clear();
        refreshAll();
    }

    @Override
    boolean isSelecting() {
        return selecting;
    }

    @Nullable
    @Override
    Checkpoint stationAt(int position) {
        return adapter == null ? null : adapter.itemAt(position);
    }

    @Override
    void onRowTapped(Checkpoint cp) {
        if (selecting) {
            if (!selected.remove(cp.id))
                selected.add(cp.id);
            refreshAll();
        } else {
            super.onRowTapped(cp);
        }
    }

    // ---------------------------------------------------------------- the rows

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int TYPE_ARCHIVE = 0;
        private static final int TYPE_ITEM = 1;
        private static final int TYPE_TEAM = 2;

        private List<Checkpoint> items = Collections.emptyList();
        private List<ArchivedGame> teamGames = Collections.emptyList();
        private int games;

        void refresh() {
            items = new ArrayList<>(model.items());
            games = model.games().size();
            // Only the checkpoints of the list are chosen: nothing else is in the way then.
            teamGames = selecting ? Collections.<ArchivedGame>emptyList() : new ArrayList<>(model.teamGames());
            notifyDataSetChanged();
        }

        /** Only the states of the team games changed. */
        void refreshTeams() {
            notifyItemRangeChanged(headers() - teamGames.size(), teamGames.size());
        }

        private int headers() {
            return (hasArchiveRow() ? 1 : 0) + teamGames.size();
        }

        /** The game of a {@link #TYPE_TEAM} row. */
        private ArchivedGame gameAt(int position) {
            int index = position - (hasArchiveRow() ? 1 : 0);
            return index >= 0 && index < teamGames.size() ? teamGames.get(index) : null;
        }

        private boolean hasArchiveRow() {
            return games > 0 && !selecting;
        }

        @Nullable
        Checkpoint itemAt(int position) {
            int index = position - headers();
            return index >= 0 && index < items.size() ? items.get(index) : null;
        }

        @Override
        public int getItemCount() {
            return items.size() + headers();
        }

        @Override
        public int getItemViewType(int position) {
            if (position >= headers())
                return TYPE_ITEM;
            return hasArchiveRow() && position == 0 ? TYPE_ARCHIVE : TYPE_TEAM;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (type == TYPE_ARCHIVE) {
                View v = inflater.inflate(R.layout.zapisnik_archive_row, parent, false);
                v.setOnClickListener(x -> open(new ZapisnikArchiveFragment()));
                return new ArchiveHolder(v);
            }
            if (type == TYPE_TEAM) {
                final TeamHolder t = new TeamHolder(inflater.inflate(R.layout.zapisnik_team_row, parent, false));
                t.itemView.setOnClickListener(x -> {
                    ArchivedGame game = gameAt(t.getAdapterPosition());
                    if (game != null)
                        open(ZapisnikTeamGameFragment.create(game.id));
                });
                t.itemView.setOnLongClickListener(x -> {
                    ArchivedGame game = gameAt(t.getAdapterPosition());
                    if (game != null)
                        startActivity(ZapisnikTeamActivity.intent(requireContext(), game.id));
                    return game != null;
                });
                return t;
            }
            return createRow(parent);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder instanceof ArchiveHolder) {
                ((ArchiveHolder) holder).count.setText(ZapisnikFormat.count(requireContext(), R.plurals.tZArcGames, games));
                return;
            }
            if (holder instanceof TeamHolder) {
                ((TeamHolder) holder).bind(gameAt(position));
                return;
            }
            Checkpoint cp = itemAt(position);
            if (cp != null)
                ((CheckpointRowHolder) holder).bind(model, cp, selecting, selected.contains(cp.id));
        }
    }

    private static final class ArchiveHolder extends RecyclerView.ViewHolder {
        final TextView count;

        ArchiveHolder(View v) {
            super(v);
            count = v.findViewById(R.id.zaCount);
        }
    }

    private static final class TeamHolder extends RecyclerView.ViewHolder {
        private final TextView name;
        private final TextView summary;
        private final ImageView state;

        TeamHolder(View v) {
            super(v);
            name = v.findViewById(R.id.ztrName);
            summary = v.findViewById(R.id.ztrSummary);
            state = v.findViewById(R.id.ztrState);
        }

        void bind(ArchivedGame game) {
            Context c = itemView.getContext();
            ZapisnikTeam team = ZapisnikTeams.shared().team(game.id);
            name.setText(game.name.isEmpty() ? c.getString(R.string.tZTeamLoading) : game.name);
            summary.setText(c.getString(R.string.tZTeamTitle) + " · "
                    + ZapisnikFormat.count(c, R.plurals.tZArcStations, game.stations.size()));
            state.setVisibility(team == null ? View.INVISIBLE : View.VISIBLE);
            if (team != null) {
                state.setImageResource(TeamTexts.stateIcon(team));
                state.setContentDescription(TeamTexts.shortStatus(c, team));
            }
        }
    }
}
