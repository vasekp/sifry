package cz.absolutno.sifry.zapisnik;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cz.absolutno.sifry.R;

/**
 * The page of a team game that is on: its checkpoints, which the whole team sees, apart from the list of the person. They are
 * worked with as in the list. The state of the synchronization stands above them; the icon in the bar opens the invitation,
 * the end of the game and leaving ({@link ZapisnikTeamActivity}). After the end the page goes back to the list.
 */
public final class ZapisnikTeamGameFragment extends ZapisnikStationsFragment {

    private static final String ARG_ID = "id";
    private static final String KEY_RENAME = "rename";

    static ZapisnikTeamGameFragment create(String gameId) {
        Bundle args = new Bundle();
        args.putString(ARG_ID, gameId);
        ZapisnikTeamGameFragment f = new ZapisnikTeamGameFragment();
        f.setArguments(args);
        return f;
    }

    private String gameId;
    private Adapter adapter;
    private RecyclerView list;
    private TextView name;
    private ImageView stateIcon;
    private TextView stateText;
    private View empty;
    /** The menu offers renaming (it does not when the game is ending). */
    private boolean shownOpen;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        gameId = requireArguments().getString(ARG_ID);
        getChildFragmentManager().setFragmentResultListener(KEY_RENAME, this, (key, result) -> {
            ZapisnikTeam team = team();
            if (team != null)
                team.rename(result.getString(ZapisnikNameDialog.RESULT_NAME, ""));
        });
    }

    private ZapisnikTeam team() {
        return ZapisnikTeams.shared().team(gameId);
    }

    private boolean isOpen() {
        ZapisnikTeam team = team();
        return team != null && team.isOpen();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        View root = inflater.inflate(R.layout.zapisnik_team_game, container, false);
        name = root.findViewById(R.id.zgName);
        stateIcon = root.findViewById(R.id.zgStateIcon);
        stateText = root.findViewById(R.id.zgState);
        empty = root.findViewById(R.id.zEmpty);
        list = root.findViewById(R.id.zList);
        adapter = new Adapter();
        setUpList(list, adapter);
        root.findViewById(R.id.zNew).setOnClickListener(v -> {
            if (model.teamGame(gameId) != null)
                createCheckpoint(gameId);
        });
        refresh();
        return root;
    }

    @Override
    public void onDestroyView() {
        adapter = null;
        list = null;
        name = null;
        stateIcon = null;
        stateText = null;
        empty = null;
        super.onDestroyView();
    }

    // ---------------------------------------------------------------- the menu of the bar

    @Override
    protected int getMenuCaps() {
        return 0;
    }

    @Override
    protected CharSequence[] getExtraCommands() {
        return isOpen() ? new CharSequence[]{getString(R.string.tZArcRenameTitle)} : null;
    }

    @Override
    protected void onExtraCommand(int index) {
        if (isOpen())
            ZapisnikNameDialog.edit(getChildFragmentManager(), KEY_RENAME, getString(R.string.tZArcRenameTitle),
                    getString(R.string.tZArcNameCaption), team().name(), null, false);
    }

    @Override
    protected int getTeamIcon() {
        return R.drawable.ic_team_on;
    }

    @Override
    protected void onTeamIcon() {
        if (team() != null)
            startActivity(ZapisnikTeamActivity.intent(requireContext(), gameId));
    }

    // ---------------------------------------------------------------- the state

    @Override
    public void onLogbookChanged() {
        if (adapter == null)
            return;
        // The game is over. A detail or the screen of the game above this page stays; the page goes when they are closed.
        if (model.teamGame(gameId) == null) {
            leave();
            return;
        }
        refresh();
    }

    private void refresh() {
        adapter.refresh();
        onTeamsChanged();
    }

    @Override
    public void onTeamsChanged() {
        if (adapter == null)
            return;
        ArchivedGame game = model.teamGame(gameId);
        ZapisnikTeam team = team();
        if (game == null || team == null)
            return;
        name.setText(game.name.isEmpty() ? getString(R.string.tZTeamLoading) : game.name);
        stateIcon.setImageResource(TeamTexts.stateIcon(team));
        stateText.setText(TeamTexts.shortStatus(requireContext(), team));
        if (shownOpen != isOpen()) {
            shownOpen = isOpen();
            invalidateMenu();
        }
    }

    @Nullable
    @Override
    Checkpoint stationAt(int position) {
        return adapter != null && position >= 0 && position < adapter.items.size() ? adapter.items.get(position) : null;
    }

    private final class Adapter extends RecyclerView.Adapter<CheckpointRowHolder> {

        private List<Checkpoint> items = Collections.emptyList();

        void refresh() {
            ArchivedGame game = model.teamGame(gameId);
            items = game == null ? Collections.<Checkpoint>emptyList() : new ArrayList<>(game.stations);
            notifyDataSetChanged();
            empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            list.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @NonNull
        @Override
        public CheckpointRowHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return createRow(parent);
        }

        @Override
        public void onBindViewHolder(@NonNull CheckpointRowHolder h, int position) {
            h.bind(model, items.get(position), false, false);
        }
    }
}
