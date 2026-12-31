package cz.absolutno.sifry.zapisnik;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import cz.absolutno.sifry.App;

/**
 * The team games the device is in (there may be more of them at the same time, each with a connection of its own): starting
 * one, joining one by its link, and loading them when the app starts. The checkpoints of the games are kept by the logbook
 * ({@link ZapisnikModel#teamGames}); here is only what belongs to the synchronization with the teams.
 *
 * <p>The state of every game (with the secret of the link) is in a file of its own. The older version had a single game in
 * the file {@link #OLDER_STATE_FILE} and the whole list of the logbook belonged to its team; it is taken over here.
 *
 * <p>The state belongs to the main thread. The methods that talk to the server block and belong to a background one (see
 * {@link #run}).
 */
public final class ZapisnikTeams {

    static final String OLDER_STATE_FILE = "zapisnik-tym.json";
    /** The folder with the states of the games, by their ids. */
    static final String STATES = "zapisnik-tymy";
    /** The folder for what is being downloaded. Not the cache: the files move from it to the logbook and stay there. */
    static final String TEMPORARY = "zapisnik-tym-tmp";
    private static final String PREF_PLAYER = "pref_team_player";
    /** The server of the team games. The person does not enter it. */
    private static final String SERVER = "https://team.domofmuz.cz";

    /** The screens are told when the state of any of the games changes. */
    interface Listener {
        void onTeamsChanged();
    }

    /** How a game ended on this device. */
    static final class Finished {
        /** The id of the game. */
        final String id;
        final String name;
        /** The game is in the archive (false when there were no checkpoints in it). */
        final boolean archived;

        Finished(String id, String name, boolean archived) {
            this.id = id;
            this.name = name;
            this.archived = archived;
        }
    }

    /** What is in the game the person is about to join. */
    static final class Preview {
        String name = "";
        Long ends;
        /** Somebody ended the game already: it cannot be joined. */
        boolean closed;
        /** The checkpoints of the game, so that the person is asked only about those the team does not have. */
        final Set<String> stations = new HashSet<>();
    }

    /** The way to the main thread (the tests on the computer have a single one). */
    interface MainThread {
        <T> T call(Callable<T> work) throws Exception;

        void postDelayed(Runnable work, long delay);

        void cancel(Runnable work);
    }

    /** Where the name of the player is remembered. */
    interface PlayerStore {
        String load();

        void save(String name);
    }

    // ---------------------------------------------------------------- the one of the app

    private static ZapisnikTeams shared;
    /** The app is on the screen now. */
    private static boolean appVisible;
    /** Another server for the debug builds (a relay on the development machine). */
    private static String debugServer;

    static synchronized ZapisnikTeams shared() {
        if (shared == null) {
            shared = new ZapisnikTeams(ZapisnikModel.shared(), App.getContext().getNoBackupFilesDir(), new Preferences(),
                    new AndroidMainThread(), true);
            if (appVisible)
                shared.resume();
        }
        return shared;
    }

    /** The app came to the front, or left it. Outside a game nothing is even loaded. */
    public static void onAppVisible(boolean visible) {
        appVisible = visible;
        if (shared == null && !hasGames(App.getContext().getNoBackupFilesDir()))
            return;
        if (visible)
            shared().resume();
        else
            shared().pause();
    }

    private static boolean hasGames(File folder) {
        String[] states = new File(folder, STATES).list();
        return states != null && states.length > 0 || new File(folder, OLDER_STATE_FILE).isFile();
    }

    /** For debug builds only: the address of a relay used instead of the real server. */
    public static void setDebugServer(String address) {
        debugServer = address;
    }

    static String server() {
        return debugServer != null ? debugServer : SERVER;
    }

    /** Only links to the server of the app are accepted, so that nobody can direct the app elsewhere by a link. */
    static boolean accepts(String server) {
        return TeamLink.sameServer(server, server());
    }

    private static final class Preferences implements PlayerStore {
        private static SharedPreferences preferences() {
            return PreferenceManager.getDefaultSharedPreferences(App.getContext());
        }

        public String load() {
            return preferences().getString(PREF_PLAYER, "");
        }

        public void save(String name) {
            preferences().edit().putString(PREF_PLAYER, name).apply();
        }
    }

    private static final class AndroidMainThread implements MainThread {
        private final Handler handler = new Handler(Looper.getMainLooper());

        public <T> T call(Callable<T> work) throws Exception {
            if (Looper.myLooper() == Looper.getMainLooper())
                return work.call();
            FutureTask<T> task = new FutureTask<>(work);
            handler.post(task);
            try {
                return task.get();
            } catch (ExecutionException e) {
                if (e.getCause() instanceof Exception)
                    throw (Exception) e.getCause();
                throw e;
            }
        }

        public void postDelayed(Runnable work, long delay) {
            handler.postDelayed(work, delay);
        }

        public void cancel(Runnable work) {
            handler.removeCallbacks(work);
        }
    }

    // ---------------------------------------------------------------- the games

    final ZapisnikModel model;
    final File temporary;
    final MainThread main;
    /** Synchronize continuously (the tests call {@link ZapisnikTeam#syncOnce} instead). */
    final boolean continuous;
    private final File states;
    private final PlayerStore playerStore;
    private final List<Listener> listeners = new ArrayList<>();
    /** By the ids of the games: the same as in the logbook and on all the devices of the team. */
    private final Map<String, ZapisnikTeam> joined = new LinkedHashMap<>();
    private final List<Finished> finished = new ArrayList<>();
    private String playerName;
    private boolean visible;
    long clockShift;

    /** {@code folder} is where the states of the games and the temporary files are. */
    ZapisnikTeams(ZapisnikModel model, File folder, PlayerStore playerStore, MainThread main, boolean continuous) {
        this.model = model;
        this.playerStore = playerStore;
        this.main = main;
        this.continuous = continuous;
        states = new File(folder, STATES);
        temporary = new File(folder, TEMPORARY);
        File[] leftovers = temporary.listFiles(); // of a download that was cut off when the app was closed
        if (leftovers != null)
            for (File f : leftovers)
                //noinspection ResultOfMethodCallIgnored
                f.delete();
        playerName = TeamMember.clean(playerStore.load());
        load(new File(folder, OLDER_STATE_FILE));
    }

    private File stateFile(String game) {
        return new File(states, game + ".json");
    }

    private void load(File older) {
        adoptOlder(older);
        File[] files = states.listFiles();
        if (files != null) {
            for (File f : files) {
                TeamState state = f.getName().endsWith(".json") ? TeamState.load(f) : null;
                if (state == null)
                    continue;
                ZapisnikTeam team = new ZapisnikTeam(this, state, f, null);
                // What waits is not noted when the app ended in the middle of the entry: everything is compared with the server.
                if (!team.sync.isActive())
                    team.sync.start(team.name(), new HashSet<String>());
                joined.put(team.id, team);
            }
        }
        // A game without its state (it is not a part of the backup of the phone) cannot be synchronized any more: it is archived.
        for (ArchivedGame g : new ArrayList<>(model.teamGames()))
            if (!joined.containsKey(g.id))
                new LogbookSync(model, g.id).finish(System.currentTimeMillis());
    }

    /**
     * The only game of the older version. The order is such that nothing is lost when it is interrupted: the new file with the
     * state first, then the checkpoints move into the game (the logbook is saved once), and the old file goes at the end.
     */
    private void adoptOlder(File older) {
        TeamState state = TeamState.load(older);
        if (state == null) {
            model.document.olderTeam = null; // the logbook came from a backup of the phone, the game did not
            return;
        }
        String game = new TeamKeys(state.link.secret).gameId;
        if (!stateFile(game).isFile() && !state.save(stateFile(game)))
            return;
        new LogbookSync(model, game).adoptOlder(state.meta.name.value);
        //noinspection ResultOfMethodCallIgnored
        older.delete();
    }

    void addListener(Listener l) {
        if (!listeners.contains(l))
            listeners.add(l);
    }

    void removeListener(Listener l) {
        listeners.remove(l);
    }

    void changed() {
        for (Listener l : new ArrayList<>(listeners))
            l.onTeamsChanged();
    }

    /** The game with the given id; null when the device is not in it. */
    ZapisnikTeam team(String id) {
        return id == null ? null : joined.get(id);
    }

    /** The game of the link; null when the device is not in it. */
    ZapisnikTeam team(TeamLink link) {
        return team(new TeamKeys(link.secret).gameId);
    }

    /** The device left the game; {@code how}: the person did not do it here, so the logbook must tell them where the game went. */
    void left(ZapisnikTeam team, Finished how) {
        joined.remove(team.id);
        if (how != null)
            finished.add(how);
        changed();
    }

    /** A game that somebody else of the team ended (or the server after its end) and that the device has left by itself; null when there is none. Each is returned once. */
    Finished takeFinished() {
        return finished.isEmpty() ? null : finished.remove(0);
    }

    // ---------------------------------------------------------------- the player

    /** The name under which the others in the teams see this device; empty when it is not filled in. It is the same in all the games. */
    String playerName() {
        return playerName;
    }

    void setPlayerName(String name) {
        String clean = TeamMember.clean(name);
        if (clean.equals(playerName))
            return;
        playerName = clean;
        playerStore.save(clean);
        for (ZapisnikTeam t : new ArrayList<>(joined.values()))
            t.playerChanged();
        changed();
    }

    // ---------------------------------------------------------------- the visibility

    /** The app is in the front: the synchronization of the games starts. */
    void resume() {
        visible = true;
        for (ZapisnikTeam t : new ArrayList<>(joined.values()))
            t.resume();
    }

    /** The app left the front: the waiting for changes ends, and what is to be sent is tried once more. */
    void pause() {
        visible = false;
        for (ZapisnikTeam t : new ArrayList<>(joined.values()))
            t.pause();
    }

    boolean isVisible() {
        return visible;
    }

    /** The time of the players' messages (the tests move it). */
    long now() {
        return System.currentTimeMillis() + clockShift;
    }

    // ---------------------------------------------------------------- the two threads

    /** Work that talks to the server. */
    interface Work<T> {
        T run() throws IOException;
    }

    interface Result<T> {
        /** On the main thread; {@code error} is null when it succeeded. */
        void done(T value, IOException error);
    }

    /** Does the work on a background thread and reports on the main one. */
    <T> void run(final Work<T> work, final Result<T> result) {
        new Thread("team-action") {
            @Override
            public void run() {
                T value = null;
                IOException error = null;
                try {
                    value = work.run();
                } catch (IOException e) {
                    error = e;
                }
                final T v = value;
                final IOException e = error;
                main.postDelayed(new Runnable() {
                    public void run() {
                        result.done(v, e);
                    }
                }, 0);
            }
        }.start();
    }

    <T> T onMain(Callable<T> work) throws IOException {
        try {
            return main.call(work);
        } catch (IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    // ---------------------------------------------------------------- starting and joining

    /**
     * Creates a new team game on the server and enters it. {@code adding} are the checkpoints of the list that move into it;
     * the others stay where they are. Blocks.
     */
    ZapisnikTeam create(String server, final String name, final long ends, final Collection<String> adding) throws IOException {
        final TeamLink link = new TeamLink(server, TeamKeys.newSecret());
        TeamRelay relay = new TeamRelay(server, new TeamKeys(link.secret));
        final TeamRelay.Health health = relay.health();
        final long expires = relay.putRoom(ends + ZapisnikTeam.GRACE_AFTER_END);
        return onMain(new Callable<ZapisnikTeam>() {
            public ZapisnikTeam call() {
                SyncStamp at = model.newStamp();
                TeamState state = new TeamState(link, new TeamMeta(new Stamped<>(name, at), new Stamped<>(Wire.secondsOf(ends), at), null), true);
                return enter(state, expires, health, adding);
            }
        });
    }

    /**
     * Joins the team game of the link (or only returns it when the device is in it already). Its name and end come with the
     * records; {@code name} is the one from the {@link #preview}, shown until then. Blocks.
     */
    ZapisnikTeam join(final TeamLink link, final String name, final Collection<String> adding) throws IOException {
        checkServer(link);
        TeamRelay relay = new TeamRelay(link.server, new TeamKeys(link.secret));
        final TeamRelay.Health health = relay.health();
        final long expires = relay.roomExpires();
        return onMain(new Callable<ZapisnikTeam>() {
            public ZapisnikTeam call() {
                ZapisnikTeam known = team(link);
                if (known != null)
                    return known;
                TeamState state = new TeamState(link, new TeamMeta(new Stamped<>(name, SyncStamp.ZERO),
                        new Stamped<>(Wire.secondsOf(expires - ZapisnikTeam.GRACE_AFTER_END), SyncStamp.ZERO), null), false);
                return enter(state, expires, health, adding);
            }
        });
    }

    private static void checkServer(TeamLink link) throws IOException {
        if (!accepts(link.server))
            throw new TeamRelayException(TeamRelayException.Kind.UNAUTHORIZED, 0);
    }

    private ZapisnikTeam enter(TeamState state, long expires, TeamRelay.Health health, Collection<String> adding) {
        state.expires = expires;
        ZapisnikTeam team = new ZapisnikTeam(this, state, stateFile(new TeamKeys(state.link.secret).gameId), health);
        team.saveState();
        joined.put(team.id, team);
        team.sync.start(team.name(), adding);
        changed();
        team.start();
        return team;
    }

    /** What is in the game of the link. Blocks. */
    Preview preview(TeamLink link) throws IOException {
        checkServer(link);
        TeamKeys keys = new TeamKeys(link.secret);
        TeamRelay relay = new TeamRelay(link.server, keys);
        Preview preview = new Preview();
        long since = 0;
        while (true) {
            TeamRelay.Changes changes = relay.changes(since, 0);
            for (TeamRelay.Item item : changes.records) {
                TeamEnvelope e = TeamEnvelope.open(item, keys);
                if (e == null)
                    continue;
                if (e.meta != null) {
                    preview.name = e.meta.name.value;
                    preview.ends = e.meta.endsMs();
                    preview.closed = e.meta.isClosed();
                } else if (e.record != null && e.record.record instanceof StationRecord) {
                    preview.stations.add(((StationRecord) e.record.record).id);
                }
            }
            since = changes.seq;
            if (!changes.more)
                return preview;
        }
    }
}
