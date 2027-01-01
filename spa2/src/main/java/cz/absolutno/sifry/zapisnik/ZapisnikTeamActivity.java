package cz.absolutno.sifry.zapisnik;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.FragmentActivity;

import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.scan.CameraPermission;

/**
 * The team games: starting one and joining one by its link, or a game the device is in: its state, the players, the invitation
 * (a QR code and the link), the end for everybody and leaving. It opens by the icon in the bar of the logbook (over the list
 * for a new game, over the page of a game for that game) and by a link to a game. After the entry it stays with the game, so
 * that the others can be invited at once.
 */
public final class ZapisnikTeamActivity extends FragmentActivity implements ZapisnikTeams.Listener {

    private static final String EXTRA_LINK = "link";
    private static final String EXTRA_GAME = "game";
    private static final String KEY_RENAME = "rename";
    private static final String KEY_PLAYER = "player";
    private static final String KEY_NEW_ENDS = "newEnds";
    private static final String KEY_CHANGE_ENDS = "changeEnds";
    private static final int QR_BORDER = 4;
    private static final int QR_SCALE = 8;

    /** The screen of the given game, or of starting and joining one (null). */
    static Intent intent(Context c, String gameId) {
        return new Intent(c, ZapisnikTeamActivity.class).putExtra(EXTRA_GAME, gameId);
    }

    // ---------------------------------------------------------------- the link the app was opened by

    /** A link from another app that nobody has seen yet. It holds the secret of the game: it stays in the memory. */
    private static String waitingLink;

    static void setWaitingLink(String text) {
        waitingLink = text;
    }

    public static boolean isLink(String text) {
        return TeamLink.parse(text) != null;
    }

    /** Opens the screen of the team games with the question whether to join. */
    public static void join(Activity screen, String link) {
        setWaitingLink(link);
        openWaitingLink(screen);
    }

    /** Called when a screen of the app comes to the front: a link that waits opens the screen of the team games over it. */
    public static void openWaitingLink(Activity screen) {
        if (waitingLink == null)
            return;
        String text = waitingLink;
        waitingLink = null;
        if (screen instanceof ZapisnikTeamActivity)
            ((ZapisnikTeamActivity) screen).showLink(text);
        else
            screen.startActivity(new Intent(screen, ZapisnikTeamActivity.class).putExtra(EXTRA_LINK, text));
    }

    // ---------------------------------------------------------------- the screen

    /** What waits for the answer about the checkpoints that are in the list; {@code adding} are those that move into the game. */
    private interface Entry {
        ZapisnikTeam enter(Set<String> adding) throws IOException;
    }

    private ZapisnikTeams teams;
    private ZapisnikModel model;
    /** The game that is shown; null for the form for starting and joining one. */
    private String gameId;
    /** The link the screen was opened by, and what the server said about it. */
    private TeamLink link;
    private ZapisnikTeams.Preview preview;
    private long ends;
    private boolean busy;
    private AlertDialog dialog;
    /** The dialog says that a game has ended: the next news waits until it is closed. */
    private boolean showsFinished;
    /** The link the QR code on the screen was made of. */
    private TeamLink shownQr;

    private final ActivityResultLauncher<Intent> scanner = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                String text = result.getData() == null ? null : result.getData().getStringExtra(TeamScanActivity.EXTRA_TEXT);
                if (result.getResultCode() != RESULT_OK || text == null)
                    return;
                getIntent().putExtra(EXTRA_LINK, text); // the question stays when the screen is made again
                showLink(text);
                findViewById(R.id.ztScroll).scrollTo(0, 0);
            });

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        App.updateLocale();
        setTitle(R.string.tZTeamTitle);
        if (getActionBar() != null)
            getActionBar().setDisplayHomeAsUpEnabled(true);
        setContentView(R.layout.zapisnik_team);
        teams = ZapisnikTeams.shared();
        model = ZapisnikModel.shared();
        ends = state != null ? state.getLong(KEY_NEW_ENDS) : TeamTexts.defaultEnds(System.currentTimeMillis(), ZapisnikFormat.timeZone());

        if (state == null)
            ((EditText) findViewById(R.id.ztPlayer)).setText(teams.playerName());
        onClick(R.id.ztLinkJoin, () -> join(link));
        onClick(R.id.ztEnds, () -> ZapisnikTimeDialog.show(getSupportFragmentManager(), KEY_NEW_ENDS, getString(R.string.tZTeamEnds), ends, null));
        onClick(R.id.ztCreateDo, this::create);
        onClick(R.id.ztScan, () -> scanner.launch(new Intent(this, TeamScanActivity.class)));
        visible(R.id.ztScan, CameraPermission.hasCamera(this));
        onClick(R.id.ztPaste, this::paste);
        onClick(R.id.ztJoinDo, this::joinTyped);
        onGame(R.id.ztSync, ZapisnikTeam::syncNow);
        onGame(R.id.ztRename, team -> ZapisnikNameDialog.edit(getSupportFragmentManager(), KEY_RENAME, getString(R.string.tZArcRenameTitle),
                getString(R.string.tZArcNameCaption), team.name(), null, false));
        onGame(R.id.ztShare, this::share);
        onGame(R.id.ztCopy, this::copy);
        onGame(R.id.ztChangeEnds, team -> ZapisnikTimeDialog.show(getSupportFragmentManager(), KEY_CHANGE_ENDS,
                getString(R.string.tZTeamChangeEnds), Math.max(team.ends(), System.currentTimeMillis() + 3_600_000), null));
        onGame(R.id.ztEnd, team -> confirm(R.string.tZTeamEndQ, R.string.tZTeamEndMsg, R.string.tZTeamEndDo, () -> endGame(team)));
        onGame(R.id.ztLeave, team -> confirm(R.string.tZTeamLeaveQ, R.string.tZTeamLeaveMsg, R.string.tZTeamLeave, () -> leave(team)));
        getSupportFragmentManager().setFragmentResultListener(KEY_NEW_ENDS, this, (key, result) -> {
            ends = result.getLong(ZapisnikTimeDialog.RESULT_MS);
            refresh();
        });
        getSupportFragmentManager().setFragmentResultListener(KEY_CHANGE_ENDS, this, (key, result) ->
                changeEnds(result.getLong(ZapisnikTimeDialog.RESULT_MS)));
        getSupportFragmentManager().setFragmentResultListener(KEY_RENAME, this, (key, result) -> {
            if (team() != null)
                team().rename(result.getString(ZapisnikNameDialog.RESULT_NAME, ""));
        });
        getSupportFragmentManager().setFragmentResultListener(KEY_PLAYER, this, (key, result) ->
                teams.setPlayerName(result.getString(ZapisnikNameDialog.RESULT_NAME, "")));

        gameId = state != null ? state.getString(EXTRA_GAME) : getIntent().getStringExtra(EXTRA_GAME);
        String text = getIntent().getStringExtra(EXTRA_LINK);
        if (gameId == null && text != null)
            showLink(text);
        refresh();
    }

    /** The game that is shown; null for the form, and when the game is over. */
    private ZapisnikTeam team() {
        return teams.team(gameId);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong(KEY_NEW_ENDS, ends);
        out.putString(EXTRA_GAME, gameId);
    }

    @Override
    protected void onStart() {
        super.onStart();
        teams.addListener(this);
        onTeamsChanged();
    }

    @Override
    protected void onStop() {
        teams.removeListener(this);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) {
            dialog.setOnDismissListener(null);
            dialog.dismiss();
        }
        super.onDestroy();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void onClick(int id, final Runnable action) {
        findViewById(id).setOnClickListener(v -> {
            if (!busy)
                action.run();
        });
    }

    private interface GameAction {
        void run(ZapisnikTeam team);
    }

    private void onGame(int id, final GameAction action) {
        onClick(id, () -> {
            if (team() != null)
                action.run(team());
        });
    }

    /** The link of a game the device is in shows that game. */
    private void showLink(String text) {
        link = TeamLink.parse(text);
        preview = null;
        ZapisnikTeam known = link == null ? null : teams.team(link);
        gameId = known == null ? null : known.id;
        refresh();
        final TeamLink asked = link;
        if (asked == null || known != null || !ZapisnikTeams.accepts(asked.server))
            return;
        // The name and the end of the game before the person decides; without the connection the button stays usable.
        teams.run(() -> teams.preview(asked), (value, error) -> {
            if (isDestroyed() || link != asked)
                return;
            if (error instanceof TeamRelayException && ((TeamRelayException) error).kind == TeamRelayException.Kind.ROOM_GONE) {
                value = new ZapisnikTeams.Preview();
                value.closed = true;
            }
            preview = value;
            refresh();
        });
    }

    @Override
    public void onTeamsChanged() {
        if (isFinishing() || isDestroyed())
            return; // the screen below tells the news
        if (busy || showsFinished) {
            refresh();
            return;
        }
        ZapisnikTeams.Finished finished = teams.takeFinished();
        if (finished != null) {
            show(finishedDialog(this, finished));
            showsFinished = true;
            dialog.setOnDismissListener(d -> {
                showsFinished = false;
                onTeamsChanged();
            });
        } else if (gameId != null && team() == null) {
            finish();
            return;
        }
        refresh();
    }

    /** Somebody else ended the game: its page disappeared, so the person must learn where the checkpoints are. */
    static AlertDialog.Builder finishedDialog(Context c, ZapisnikTeams.Finished finished) {
        // The name of the game may be long and the title of a dialog cuts it off: the whole message goes below it.
        String message = c.getString(R.string.tZTeamFinishedTitle, finished.name) + ".";
        if (finished.archived)
            message += "\n\n" + c.getString(R.string.tZTeamFinishedMsg);
        return new AlertDialog.Builder(c)
                .setTitle(R.string.tZTeamTitle)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null);
    }

    private void refresh() {
        ZapisnikTeam team = team();
        boolean form = gameId == null;
        visible(R.id.ztIntro, form);
        visible(R.id.ztLink, form && link != null);
        visible(R.id.ztCreate, form);
        visible(R.id.ztJoin, form && link == null);
        visible(R.id.ztJoined, team != null);
        visible(R.id.ztPlayers, team != null && team.isOpen());
        visible(R.id.ztInvite, team != null && team.isOpen());
        visible(R.id.ztManage, team != null && !team.isClosing());
        visible(R.id.ztLeaveBox, team != null);
        visible(R.id.ztBusy, busy);
        findViewById(R.id.ztContent).setAlpha(busy ? 0.4f : 1f);
        if (form)
            refreshForm();
        else if (team != null)
            refreshGame(team);
    }

    private void refreshForm() {
        text(R.id.ztEnds, TeamTexts.time(ends));
        ((EditText) findViewById(R.id.ztName)).setHint(ZapisnikFormat.mediumDate(System.currentTimeMillis()));
        if (link == null)
            return;
        boolean accepted = ZapisnikTeams.accepts(link.server);
        boolean closed = preview != null && preview.closed;
        boolean named = preview != null && !preview.name.isEmpty();
        text(R.id.ztLinkName, named ? preview.name : "");
        visible(R.id.ztLinkName, named);
        String info = "";
        if (!accepted)
            info = getString(R.string.tZTeamOtherServer);
        else if (closed)
            info = getString(R.string.tZTeamErrGone);
        else if (preview != null && preview.ends != null)
            info = getString(R.string.tZTeamEnds) + ": " + TeamTexts.time(preview.ends);
        text(R.id.ztLinkInfo, info);
        visible(R.id.ztLinkInfo, !info.isEmpty());
        visible(R.id.ztLinkJoin, accepted && !closed);
    }

    private void refreshGame(ZapisnikTeam team) {
        boolean gone = team.status() == ZapisnikTeam.Status.GONE;
        String name = team.name();
        text(R.id.ztGame, name.isEmpty() ? getString(R.string.tZTeamLoading) : name);
        visible(R.id.ztRename, team.isOpen());
        List<String> lines = TeamTexts.status(this, team);
        lines.add(0, getString(R.string.tZTeamEnds) + ": " + TeamTexts.time(team.ends()));
        text(R.id.ztState, TeamTexts.join(lines, "\n"));
        visible(R.id.ztSync, !gone);
        visible(R.id.ztChangeEnds, !gone);
        text(R.id.ztEndHint, getString(R.string.tZTeamEndHint, name.isEmpty() ? ZapisnikFormat.mediumDate(System.currentTimeMillis()) : name));
        refreshPlayers(team.players());
        if (!team.link().equals(shownQr)) {
            shownQr = team.link();
            ((ImageView) findViewById(R.id.ztQr)).setImageBitmap(picture(QrCode.of(shownQr.toString())));
        }
    }

    /** The rows stay when they can: the list is refreshed with every change of the game. */
    private void refreshPlayers(List<ZapisnikTeam.Player> players) {
        LinearLayout box = findViewById(R.id.ztPlayerList);
        while (box.getChildCount() > players.size())
            box.removeViewAt(box.getChildCount() - 1);
        while (box.getChildCount() < players.size())
            getLayoutInflater().inflate(R.layout.zapisnik_player_row, box, true);
        long now = System.currentTimeMillis();
        for (int i = 0; i < players.size(); i++) {
            ZapisnikTeam.Player p = players.get(i);
            View row = box.getChildAt(i);
            ((ImageView) row.findViewById(R.id.ztpIcon)).setImageResource(TeamTexts.deviceIcon(p.device));
            ((TextView) row.findViewById(R.id.ztpName)).setText(TeamTexts.playerName(p));
            ((TextView) row.findViewById(R.id.ztpNote)).setText(TeamTexts.playerNote(this, p, now));
            View edit = row.findViewById(R.id.ztpEdit);
            edit.setVisibility(p.me ? View.VISIBLE : View.GONE);
            edit.setOnClickListener(!p.me ? null : v -> ZapisnikNameDialog.edit(getSupportFragmentManager(), KEY_PLAYER,
                    getString(R.string.tZTeamPlayerChange), getString(R.string.tZTeamPlayer), teams.playerName(),
                    getString(R.string.tZTeamPlayerHint), true));
        }
    }

    /** The code in black on white with the white border it needs, whatever the colours of the app. */
    private static Bitmap picture(QrCode code) {
        int side = (code.size + 2 * QR_BORDER) * QR_SCALE;
        int[] pixels = new int[side * side];
        for (int y = 0; y < side; y++)
            for (int x = 0; x < side; x++) {
                int mx = x / QR_SCALE - QR_BORDER, my = y / QR_SCALE - QR_BORDER;
                boolean inside = mx >= 0 && my >= 0 && mx < code.size && my < code.size;
                pixels[y * side + x] = inside && code.isDark(mx, my) ? Color.BLACK : Color.WHITE;
            }
        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888);
    }

    private void visible(int id, boolean visible) {
        findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void text(int id, CharSequence value) {
        TextView v = findViewById(id);
        if (!v.getText().toString().contentEquals(value))
            v.setText(value);
    }

    // ---------------------------------------------------------------- dialogs

    private void show(AlertDialog.Builder b) {
        if (isFinishing())
            return;
        if (dialog != null) {
            dialog.setOnDismissListener(null);
            dialog.dismiss();
        }
        showsFinished = false;
        dialog = b.show();
    }

    private void complain(String message) {
        show(new AlertDialog.Builder(this).setMessage(message).setPositiveButton(android.R.string.ok, null));
    }

    private void confirm(int title, int message, int button, Runnable action) {
        show(new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton(button, (d, which) -> action.run())
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void setBusy(boolean value) {
        busy = value;
        if (value) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null)
                imm.hideSoftInputFromWindow(findViewById(R.id.ztContent).getWindowToken(), 0);
        }
        if (value)
            refresh();
        else
            onTeamsChanged(); // what happened meanwhile
    }

    // ---------------------------------------------------------------- entering a game

    private void create() {
        if (ends <= System.currentTimeMillis()) {
            complain(getString(R.string.tZTeamErrEnds));
            return;
        }
        String typed = ((EditText) findViewById(R.id.ztName)).getText().toString().trim();
        final String name = typed.isEmpty() ? ZapisnikFormat.mediumDate(System.currentTimeMillis()) : typed;
        final long until = ends;
        ask(ownStations(Collections.<String>emptySet()), adding -> teams.create(ZapisnikTeams.server(), name, until, adding));
    }

    private void paste() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(this);
        if (text == null || text.length() == 0) {
            Utils.toast(R.string.tErrPaste);
            return;
        }
        EditText field = findViewById(R.id.ztLinkText);
        field.setText(text.toString().trim());
        field.setSelection(field.length());
    }

    private void joinTyped() {
        String text = ((EditText) findViewById(R.id.ztLinkText)).getText().toString();
        TeamLink typed = TeamLink.parse(text);
        if (typed == null)
            complain(getString(R.string.tZTeamBadLink));
        else if (!ZapisnikTeams.accepts(typed.server))
            complain(getString(R.string.tZTeamOtherServer));
        else
            join(typed);
    }

    /** The checkpoints the team has already are not asked about. A game the device is in is only shown. */
    private void join(final TeamLink to) {
        if (teams.team(to) != null) {
            showGame(teams.team(to));
            return;
        }
        setBusy(true);
        teams.run(() -> teams.preview(to), (value, error) -> {
            setBusy(false);
            if (isDestroyed())
                return;
            if (error != null)
                complain(TeamTexts.error(this, error));
            else if (value.closed)
                complain(getString(R.string.tZTeamErrGone));
            else
                ask(ownStations(value.stations), adding -> teams.join(to, value.name, adding));
        });
    }

    private Set<String> ownStations(Set<String> known) {
        Set<String> own = new HashSet<>();
        for (Checkpoint c : model.items())
            if (!known.contains(c.id))
                own.add(c.id);
        return own;
    }

    /** The checkpoints of the list either stay there, or move into the game. */
    private void ask(final Set<String> own, final Entry entry) {
        // Before the question: the name holds even when the person changes their mind about the game.
        teams.setPlayerName(((EditText) findViewById(R.id.ztPlayer)).getText().toString());
        if (own.isEmpty()) {
            enter(entry, own);
            return;
        }
        View view = getLayoutInflater().inflate(R.layout.zapisnik_team_own, (ViewGroup) null);
        // The question is too long for the title of a dialog, which cuts it off.
        ((TextView) view.findViewById(R.id.ztOwnQuestion)).setText(getString(R.string.tZTeamOwnQ, String.valueOf(own.size())));
        show(new AlertDialog.Builder(this)
                .setTitle(R.string.tZTeamTitle)
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null));
        final AlertDialog asked = dialog;
        view.findViewById(R.id.ztOwnKeep).setOnClickListener(v -> {
            asked.dismiss();
            enter(entry, Collections.<String>emptySet());
        });
        view.findViewById(R.id.ztOwnShare).setOnClickListener(v -> {
            asked.dismiss();
            enter(entry, own);
        });
    }

    private void enter(final Entry entry, final Set<String> adding) {
        setBusy(true);
        teams.run(() -> entry.enter(adding), (value, error) -> {
            setBusy(false);
            if (isDestroyed())
                return;
            if (error != null)
                complain(TeamTexts.error(this, error));
            else
                showGame(value);
        });
    }

    private void showGame(ZapisnikTeam team) {
        gameId = team.id;
        link = null;
        refresh();
        findViewById(R.id.ztScroll).scrollTo(0, 0);
    }

    // ---------------------------------------------------------------- during a game

    private void share(ZapisnikTeam team) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, team.link().toString());
        try {
            startActivity(Intent.createChooser(send, getString(R.string.tZTeamShareLink)));
        } catch (ActivityNotFoundException e) {
            copy(team);
        }
    }

    private void copy(ZapisnikTeam team) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null)
            return;
        ClipData clip = ClipData.newPlainText(getString(R.string.tZTeamTitle), team.link().toString());
        if (Build.VERSION.SDK_INT >= 33) {
            // The preview of the system must not show the secret of the game.
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(extras);
        }
        clipboard.setPrimaryClip(clip);
        if (Build.VERSION.SDK_INT < 33) // newer systems say it themselves
            Utils.toast(R.string.tZTeamCopied);
    }

    private void changeEnds(final long until) {
        final ZapisnikTeam team = team();
        if (team == null)
            return;
        if (until <= System.currentTimeMillis()) {
            complain(getString(R.string.tZTeamErrEnds));
            return;
        }
        setBusy(true);
        teams.run(() -> {
            team.setEnds(until);
            return null;
        }, (value, error) -> {
            setBusy(false);
            if (error != null && !isDestroyed())
                complain(TeamTexts.error(this, error));
        });
    }

    /** The screen closes after it, and the page of the game with it: a short message says where the game is. */
    private void leave(ZapisnikTeam team) {
        ZapisnikTeams.Finished finished = team.leave();
        if (finished != null)
            tell(finished);
        finish();
    }

    private void tell(ZapisnikTeams.Finished finished) {
        if (finished.archived)
            Utils.toast(getString(R.string.tZArcDone, finished.name));
    }

    /** The same as after leaving. */
    private void endGame(final ZapisnikTeam team) {
        setBusy(true);
        teams.run(() -> team.endGame(System.currentTimeMillis()), (value, error) -> {
            setBusy(false);
            if (error != null) {
                if (!isDestroyed())
                    complain(TeamTexts.error(this, error));
                return;
            }
            if (value != null)
                tell(value);
            finish();
        });
    }
}
