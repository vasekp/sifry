package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One team game the device is in: its checkpoints are synchronized between the members of the team through a server of ours
 * (the relay, see {@code absolutno-relay}). Whoever has the link (the QR code) is in the team; the content is encrypted by a
 * key from the link and the server cannot read it. The merging is done by {@link LogbookSync}, the games are started, joined
 * and kept by {@link ZapisnikTeams}. It follows the iOS version and understands it: phones of both kinds can be in one team.
 *
 * <p>It synchronizes only while the app is open: changes are sent at once and those of the others come continuously (the
 * server holds the question open until there is something new). Neither leaving the game nor its end deletes anything.
 *
 * <p>Ending ({@link #endGame}) holds for the whole team: the game is marked as ended in the room and every device, as soon as
 * it learns that, moves the game into the archive (as the same one everywhere) and leaves. Leaving ({@link #leave}) concerns
 * only this device.
 *
 * <p>The state belongs to the main thread. The methods that talk to the server block and belong to a background one (see
 * {@link ZapisnikTeams#run}); they return to the main thread for every access to the state or to the logbook.
 */
final class ZapisnikTeam {

    /** How long after the end of the game the server keeps the room (whoever had no signal can still catch up). */
    static final long GRACE_AFTER_END = 3 * 86_400_000L;
    /** How often an open app lets the team know that the player is still in the game. */
    static final long MEMBER_INTERVAL = 5 * 60_000L;
    /** How long after a player was last heard of they are most probably still there. */
    static final long RECENTLY = MEMBER_INTERVAL + 2 * 60_000L;
    /** When the app leaves the front, the time of the player is sent again unless it is as fresh as this. */
    private static final long MEMBER_FRESH = 30_000L;
    private static final int WAIT_SECONDS = 25;
    /** Writing into a field saves after every letter: it is sent when the person stops for a while. */
    private static final long SEND_DELAY = 1500;
    private static final int MAX_BATCH = 200;
    private static final int MAX_BATCH_BYTES = 4_000_000;

    enum Status {
        OFF, CONNECTING, CONNECTED, OFFLINE,
        /** The server does not have the room any more (the game ended). */
        GONE,
        /** The server refused the link. */
        UNAUTHORIZED,
        /** The server is full. */
        QUOTA
    }

    /** A player as the list of the team shows them. */
    static final class Player {
        /** Empty when the person did not fill it in. */
        final String name;
        final String device;
        final long seen;
        final boolean me;

        Player(TeamMember m, boolean me) {
            name = m.name;
            device = m.device;
            seen = m.seen;
            this.me = me;
        }
    }

    // ---------------------------------------------------------------- the state

    /** Work on the synchronization of the game: the loop, or a single action. */
    private static final class Run {
        final TeamRelay relay;
        /** It is to end as soon as possible (belongs to the main thread, like {@link #finishing}). */
        boolean cancelled;
        /** The app left the front: what waits is sent once more and the loop ends. */
        boolean finishing;
        boolean lastRound;
        Thread thread;
        private boolean awake;

        Run(TeamRelay relay) {
            this.relay = relay;
        }

        void cancel() {
            cancelled = true;
            relay.abort();
            wakeUp();
        }

        synchronized void wakeUp() {
            awake = true;
            notifyAll();
        }

        /** Waits, at most until {@link #wakeUp}. */
        synchronized void sleep(long ms) {
            long until = System.nanoTime() + ms * 1_000_000;
            while (!awake) {
                long left = (until - System.nanoTime()) / 1_000_000;
                if (left <= 0)
                    break;
                try {
                    wait(left);
                } catch (InterruptedException e) {
                    break;
                }
            }
            awake = false;
        }
    }

    /** The game was left, or the work was stopped, while it was being done. */
    private static final class Stopped extends IOException {
    }

    private static final class BlobId {
        final long modified;
        final long size;
        final String id;

        BlobId(long modified, long size, String id) {
            this.modified = modified;
            this.size = size;
            this.id = id;
        }
    }

    /** The game of the logbook to which the checkpoints belong: the same on all the devices of the team. */
    final String id;
    final LogbookSync sync;
    private final ZapisnikTeams teams;
    private final ZapisnikModel model;
    private final TeamState state;
    private final TeamKeys keys;
    private final File stateFile;
    private TeamRelay.Health health;

    /** The device is in the game. When it ended or the device left, this object does nothing more. */
    private boolean joined = true;
    private Status status;
    /** Files too big for a team game (they are not sent). */
    private final Set<SyncId> tooLarge = new HashSet<>();
    private Run loop;
    /** Something is to be sent: the loop must not wait for changes from the server. */
    private boolean wake;
    /** The game is being ended: the loop must not start meanwhile. */
    private boolean ending;
    /** The message for the team that the player left, while it is being sent. */
    Thread leaving;
    private final Map<String, BlobId> blobIds = new ConcurrentHashMap<>();
    private final Runnable kick = new Runnable() {
        public void run() {
            if (joined && hasSomethingToSend())
                kickNow();
        }
    };

    ZapisnikTeam(ZapisnikTeams teams, TeamState state, File stateFile, TeamRelay.Health health) {
        this.teams = teams;
        this.model = teams.model;
        this.state = state;
        this.stateFile = stateFile;
        this.health = health;
        keys = new TeamKeys(state.link.secret);
        id = keys.gameId;
        sync = new LogbookSync(model, id);
        status = state.gone ? Status.GONE : Status.CONNECTING;
        model.setPendingObserver(id, new Runnable() {
            public void run() {
                pendingChanged();
            }
        });
    }

    private void setStatus(Status s) {
        if (status != s) {
            status = s;
            teams.changed();
        }
    }

    boolean isJoined() {
        return joined;
    }

    Status status() {
        return status;
    }

    /** The name of the game; empty before it comes from the server. */
    String name() {
        return state.meta.name.value;
    }

    /** The planned end of the game (ms). */
    long ends() {
        return state.meta.endsMs();
    }

    /** The planned end has passed (the game goes on until somebody ends it). */
    boolean hasEnded() {
        return ends() <= System.currentTimeMillis();
    }

    /** Somebody ended the game and the device has not left it yet (it waits for the connection). */
    boolean isClosing() {
        return state.meta.isClosed();
    }

    /** The game goes on: others can be invited, it can be renamed and so on. */
    boolean isOpen() {
        return joined && status != Status.GONE && !isClosing();
    }

    /** How many changes have not got to the server yet. */
    int pendingCount() {
        return sync.pendingCount();
    }

    Long lastSync() {
        return state.lastSync;
    }

    TeamLink link() {
        return state.link;
    }

    /** The names of the files that are too big for a team game. */
    List<String> tooLargeNames() {
        List<String> names = new ArrayList<>();
        for (SyncId id : tooLarge) {
            FileRecord r = id.kind == SyncId.Kind.FILE ? model.document.files.get(id.key) : null;
            if (r != null && !r.isDeleted())
                names.add(r.name);
        }
        Collections.sort(names);
        return names;
    }

    /** On the main thread, and only while the work still has a sense. */
    private <T> T onMain(final Run run, final Callable<T> work) throws IOException {
        return teams.onMain(new Callable<T>() {
            public T call() throws Exception {
                if (run.cancelled || !joined)
                    throw new Stopped();
                return work.call();
            }
        });
    }

    private TeamRelay newRelay() {
        return new TeamRelay(state.link.server, keys);
    }

    // ---------------------------------------------------------------- the players

    /** The mark of this device among the players (the same as in the stamps of the changes). */
    private String node() {
        return model.document.clock.node;
    }

    private String memberRecordId() {
        return keys.recordId(TeamMember.RECORD_PREFIX + node());
    }

    /**
     * Who is in the game: this device first, then the others by their names, those without one at the end. The older versions
     * of the app do not tell about themselves.
     */
    List<Player> players() {
        final java.text.Collator collator = java.text.Collator.getInstance(ZapisnikFormat.locale());
        final Map<Player, String> ids = new HashMap<>();
        for (Map.Entry<String, TeamMember> e : state.members.entrySet())
            if (!e.getValue().left)
                ids.put(new Player(e.getValue(), e.getKey().equals(node())), e.getKey());
        List<Player> list = new ArrayList<>(ids.keySet());
        Collections.sort(list, new Comparator<Player>() {
            public int compare(Player a, Player b) {
                if (a.me != b.me)
                    return a.me ? -1 : 1;
                if (a.name.isEmpty() != b.name.isEmpty())
                    return a.name.isEmpty() ? 1 : -1;
                int c = collator.compare(a.name, b.name);
                if (c == 0)
                    c = a.device.compareTo(b.device);
                return c != 0 ? c : ids.get(a).compareTo(ids.get(b));
            }
        });
        return list;
    }

    /**
     * Brings the data about this player up to date: at once when the name changed, otherwise only the time, when it is older
     * than {@code interval}. They are sent with the nearest sending.
     */
    void refreshPlayer(long interval) {
        if (!isOpen())
            return;
        TeamMember mine = new TeamMember(teams.playerName(), TeamMember.THIS_DEVICE, teams.now(), false);
        TeamMember old = state.members.get(node());
        if (old != null && old.name.equals(mine.name) && old.device.equals(mine.device) && !old.left
                && Math.abs(mine.seen - old.seen) < interval)
            return;
        state.members.put(node(), mine);
        state.memberPending = true;
        saveState();
    }

    /** The player has another name. */
    void playerChanged() {
        refreshPlayer(MEMBER_INTERVAL);
        if (state.memberPending)
            kickNow();
    }

    /**
     * Tells the team that the player left, so that they vanish from the list. Nobody waits for the answer; without the
     * connection it does not succeed and the others go on seeing the player, only with an old time.
     */
    private void announceLeaving() {
        TeamMember mine = state.members.get(node());
        final String sid = memberRecordId();
        final Long known = state.known.get(sid);
        if (!isOpen() || mine == null || known == null)
            return;
        final byte[] data = keys.sealRecord(TeamEnvelope.of(node(), new TeamMember(mine.name, mine.device, teams.now(), true)), sid);
        final TeamRelay relay = newRelay();
        leaving = new Thread("team-leave") {
            @Override
            public void run() {
                try {
                    long base = known;
                    for (int i = 0; i < 3; i++) {
                        TeamRelay.PostResult result = relay.post(Collections.singletonList(new TeamRelay.Item(sid, base, data)));
                        if (result.conflicts.isEmpty())
                            return;
                        base = result.conflicts.get(0).seq;
                    }
                } catch (IOException e) {
                    // see above
                }
            }
        };
        leaving.start();
    }

    // ---------------------------------------------------------------- changing and leaving

    /**
     * Leaves the team game. The checkpoints with their files stay on the device (the game moves to the archive), only they
     * are not synchronized with the team any more. Null when the device is not in the game any more.
     */
    ZapisnikTeams.Finished leave() {
        if (!joined)
            return null;
        announceLeaving();
        return finishLocally(false);
    }

    /**
     * Renames the game for the whole team. It is possible without the connection too (the name is sent when it is back);
     * when somebody else renames it at the same time, the later name holds. An empty name is refused (returns false).
     */
    boolean rename(String name) {
        String title = name.trim();
        if (!isOpen() || title.isEmpty())
            return false;
        if (title.equals(name()))
            return true;
        TeamMeta m = state.meta;
        state.meta = new TeamMeta(new Stamped<>(title, model.newStamp()), m.ends, m.closed);
        state.metaPending = true;
        saveState();
        sync.rename(title);
        teams.changed();
        kickNow();
        return true;
    }

    /** Changes the end of the game (for the whole team), and with it the time when the server deletes the room. Blocks. */
    void setEnds(final long ends) throws IOException {
        final long expires = newRelay().putRoom(ends + GRACE_AFTER_END);
        teams.onMain(new Callable<Void>() {
            public Void call() {
                if (!joined)
                    return null;
                TeamMeta m = state.meta;
                state.meta = new TeamMeta(m.name, new Stamped<>(Wire.secondsOf(ends), model.newStamp()), m.closed);
                state.metaPending = true;
                state.expires = expires;
                saveState();
                teams.changed();
                kickNow();
                return null;
            }
        });
    }

    /**
     * Ends the game for the whole team: takes what the others wrote meanwhile, marks the game as ended, sends that, moves the
     * game into the archive and leaves. The others do the same as soon as they learn about the end ({@link #finishClosing});
     * the server keeps the room for {@link #GRACE_AFTER_END} more, so that those who have no signal just now can do it too.
     * Blocks.
     *
     * <p>Without the connection nothing changes and an exception is thrown. When the connection is lost after the game was
     * marked, the leaving is finished by itself once it is back (null is returned then).
     */
    ZapisnikTeams.Finished endGame(final long now) throws IOException {
        final Run[] running = {null};
        final Run run = teams.onMain(new Callable<Run>() {
            public Run call() {
                if (!joined || ending)
                    return null;
                ending = true;
                running[0] = loop;
                stopLoop();
                return new Run(newRelay());
            }
        });
        if (run == null)
            return null;
        try {
            // Two synchronizations must not run at the same time: the loop finishes what it has begun first.
            if (running[0] != null) {
                try {
                    running[0].thread.join();
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
            }
            try {
                push(run);
                pull(run, false);
                boolean closed = onMain(run, new Callable<Boolean>() {
                    public Boolean call() {
                        return isClosing();
                    }
                });
                if (!closed) {
                    final long expires = run.relay.putRoom(now + GRACE_AFTER_END);
                    onMain(run, new Callable<Void>() {
                        public Void call() {
                            SyncStamp at = model.newStamp();
                            state.meta = new TeamMeta(state.meta.name, new Stamped<>(Wire.secondsOf(now), at), new Stamped<>(true, at));
                            state.metaPending = true;
                            state.expires = expires;
                            saveState();
                            teams.changed();
                            return null;
                        }
                    });
                }
            } catch (TeamRelayException e) {
                if (e.kind != TeamRelayException.Kind.ROOM_GONE)
                    throw e;
                return onMain(run, new Callable<ZapisnikTeams.Finished>() {
                    public ZapisnikTeams.Finished call() {
                        return finishLocally(false);
                    }
                });
            }
            try {
                return finishClosing(run, false);
            } catch (Stopped e) {
                throw e;
            } catch (IOException e) {
                onMain(run, new Callable<Void>() {
                    public Void call() {
                        setStatus(Status.OFFLINE);
                        return null;
                    }
                });
                return null;
            }
        } finally {
            teams.onMain(new Callable<Void>() {
                public Void call() {
                    ending = false;
                    start();
                    return null;
                }
            });
        }
    }

    /**
     * The game is ended: unsent changes are sent, the game moves into the archive and the device leaves. Returns how the game
     * ended, or null when not everything is sent yet. {@code tell}: the person did not end it here and must learn about it.
     */
    private ZapisnikTeams.Finished finishClosing(final Run run, final boolean tell) throws IOException {
        push(run);
        return onMain(run, new Callable<ZapisnikTeams.Finished>() {
            public ZapisnikTeams.Finished call() {
                return sync.pendingCount() > 0 || state.metaPending ? null : finishLocally(tell);
            }
        });
    }

    /** The end of the game on this device: it moves into the archive and the synchronization stops. */
    private ZapisnikTeams.Finished finishLocally(boolean tell) {
        stopLoop();
        joined = false;
        status = Status.OFF;
        model.setPendingObserver(id, null);
        tooLarge.clear();
        blobIds.clear();
        // The state goes first: a game without it is archived at the next start of the app if this one does not get further.
        //noinspection ResultOfMethodCallIgnored
        stateFile.delete();
        boolean archived = sync.finish(System.currentTimeMillis());
        ZapisnikTeams.Finished result = new ZapisnikTeams.Finished(id, archived ? model.game(id).name : name(), archived);
        teams.left(this, tell ? result : null);
        return result;
    }

    /**
     * The server does not have the room. After the end of the game that is all right (the game ends here too); otherwise it is
     * only shown: the server may have lost it, and the game is not to move into the archive by itself.
     */
    void roomIsGone() {
        if (hasEnded() || isClosing()) {
            finishLocally(true);
        } else {
            state.gone = true;
            saveState();
            loop = null;
            setStatus(Status.GONE);
        }
    }

    // ---------------------------------------------------------------- the loop

    /** The app is in the front: the synchronization starts. */
    void resume() {
        if (!joined)
            return;
        if (state.gone && (hasEnded() || isClosing()))
            finishLocally(true);
        else
            syncNow();
    }

    /** The app left the front: the waiting for changes ends, and what is to be sent is tried once more. */
    void pause() {
        if (loop == null)
            return;
        refreshPlayer(MEMBER_FRESH);
        loop.finishing = true;
        loop.relay.abortWaiting();
        loop.wakeUp();
    }

    /** Synchronizes at once (the button, the return to the app). */
    void syncNow() {
        if (loop == null)
            start();
        else
            kickNow();
    }

    void start() {
        if (!teams.continuous || !teams.isVisible() || ending || !joined || state.gone)
            return;
        if (loop != null) {
            loop.finishing = false;
            return;
        }
        final Run run = new Run(newRelay());
        loop = run;
        if (status != Status.CONNECTED)
            setStatus(Status.CONNECTING);
        run.thread = new Thread("team-sync") {
            @Override
            public void run() {
                try {
                    runLoop(run);
                } catch (IOException e) {
                    // Stopped: the game was left, or the loop was asked to end.
                }
            }
        };
        run.thread.start();
    }

    private void stopLoop() {
        teams.main.cancel(kick);
        if (loop != null)
            loop.cancel();
        loop = null;
    }

    private void pendingChanged() {
        teams.main.cancel(kick);
        teams.main.postDelayed(kick, SEND_DELAY);
        teams.changed();
    }

    /** Interrupts the waiting for changes from the server (or the pause after an error), so that what waits is sent at once. */
    private void kickNow() {
        wake = true;
        if (loop != null) {
            loop.finishing = false;
            loop.relay.abortWaiting();
            loop.wakeUp();
        }
    }

    private void runLoop(final Run run) throws IOException {
        int delay = 1;
        while (goesOn(run)) {
            try {
                push(run);
                onMain(run, new Callable<Void>() {
                    public Void call() {
                        if (status != Status.QUOTA)
                            setStatus(Status.CONNECTED);
                        return null;
                    }
                });
                pull(run, true);
                boolean closing = onMain(run, new Callable<Boolean>() {
                    public Boolean call() {
                        return isClosing();
                    }
                });
                if (closing && finishClosing(run, true) != null)
                    return;
                delay = 1;
            } catch (Stopped e) {
                throw e;
            } catch (IOException e) {
                final TeamRelayException.Kind kind = e instanceof TeamRelayException ? ((TeamRelayException) e).kind : null;
                boolean end = onMain(run, new Callable<Boolean>() {
                    public Boolean call() {
                        if (kind == TeamRelayException.Kind.ROOM_GONE) {
                            roomIsGone();
                            return true;
                        }
                        if (kind == TeamRelayException.Kind.UNAUTHORIZED) {
                            loop = null;
                            setStatus(Status.UNAUTHORIZED);
                            return true;
                        }
                        wake = false;
                        setStatus(Status.OFFLINE);
                        return false;
                    }
                });
                if (end)
                    return;
                run.sleep(delay * 1000L);
                delay = Math.min(delay * 2, 60);
            }
        }
    }

    /** Is there to be another round of the loop? After the app left the front only one, and only when something is to be sent. */
    private boolean goesOn(final Run run) throws IOException {
        return onMain(run, new Callable<Boolean>() {
            public Boolean call() {
                if (!run.finishing) {
                    run.lastRound = false;
                    return true;
                }
                if (run.lastRound || !hasSomethingToSend()) {
                    loop = null;
                    return false;
                }
                run.lastRound = true;
                return true;
            }
        });
    }

    private boolean hasSomethingToSend() {
        return sync.pendingCount() > 0 || state.metaPending || state.memberPending && !isClosing();
    }

    /** One round without waiting: send, take, and send what the merging brought (for the tests). */
    void syncOnce() throws IOException {
        if (!joined)
            return;
        Run run = new Run(newRelay());
        push(run);
        pull(run, false);
        if (isClosing() && finishClosing(run, true) != null)
            return;
        push(run);
    }

    // ---------------------------------------------------------------- sending

    /** A record prepared on the main thread for sending. */
    private static final class Candidate {
        final String sid;
        final long base;
        final SyncRecord record;

        Candidate(String sid, long base, SyncRecord record) {
            this.sid = sid;
            this.base = base;
            this.record = record;
        }
    }

    private final class KnownToTeam implements LogbookSync.Known {
        public boolean contains(SyncId id) {
            return state.known.containsKey(keys.recordId(id.toString()));
        }
    }

    private TeamRelay.Health health(final Run run) throws IOException {
        TeamRelay.Health h = onMain(run, new Callable<TeamRelay.Health>() {
            public TeamRelay.Health call() {
                return health;
            }
        });
        if (h != null)
            return h;
        final TeamRelay.Health fresh = run.relay.health();
        return onMain(run, new Callable<TeamRelay.Health>() {
            public TeamRelay.Health call() {
                health = fresh;
                return fresh;
            }
        });
    }

    private void push(final Run run) throws IOException {
        final TeamRelay.Health health = health(run);
        final String metaId = keys.recordId(TeamEnvelope.META);
        final String memberId = memberRecordId();
        for (int round = 0; round < 8; round++) {
            final List<Candidate> candidates = new ArrayList<>();
            final TeamMeta[] meta = {null};
            final TeamMember[] member = {null};
            final long[] bases = {0, 0};
            boolean again = onMain(run, new Callable<Boolean>() {
                public Boolean call() {
                    if (state.metaPending) {
                        meta[0] = state.meta;
                        bases[0] = base(metaId);
                    }
                    refreshPlayer(MEMBER_INTERVAL);
                    if (state.memberPending && !isClosing()) {
                        member[0] = state.members.get(node());
                        bases[1] = base(memberId);
                    }
                    return collect(candidates);
                }
            });
            List<TeamRelay.Item> outgoing = new ArrayList<>();
            final Map<String, SyncRecord> sent = new LinkedHashMap<>();
            final List<SyncId> large = new ArrayList<>();
            int size = 0;
            if (meta[0] != null)
                outgoing.add(new TeamRelay.Item(metaId, bases[0], keys.sealRecord(TeamEnvelope.of(meta[0]), metaId)));
            if (member[0] != null)
                outgoing.add(new TeamRelay.Item(memberId, bases[1], keys.sealRecord(TeamEnvelope.of(node(), member[0]), memberId)));
            for (Candidate c : candidates) {
                if (outgoing.size() >= MAX_BATCH || size > MAX_BATCH_BYTES)
                    break;
                String blob = null;
                if (c.record.asset != null) {
                    blob = uploadBlob(run, c.record.asset, health);
                    if (blob == null) {
                        large.add(c.record.id());
                        continue;
                    }
                }
                byte[] data = keys.sealRecord(TeamEnvelope.of(c.record.forTeam(), blob), c.sid);
                if (data.length > health.maxRecord) {
                    large.add(c.record.id());
                    continue;
                }
                outgoing.add(new TeamRelay.Item(c.sid, c.base, data));
                sent.put(c.sid, c.record);
                size += data.length;
            }
            if (!large.isEmpty()) {
                onMain(run, new Callable<Void>() {
                    public Void call() {
                        tooLarge.addAll(large);
                        sync.dropPending(large);
                        teams.changed();
                        return null;
                    }
                });
            }
            if (outgoing.isEmpty()) {
                if (!again && large.isEmpty())
                    return;
                continue;
            }
            final TeamRelay.PostResult result = run.relay.post(outgoing);
            onMain(run, new Callable<Void>() {
                public Void call() {
                    saved(sent, result);
                    for (TeamRelay.Item item : result.saved) {
                        if (item.id.equals(metaId) && state.meta.equals(meta[0]))
                            state.metaPending = false;
                        else if (item.id.equals(memberId) && member[0].equals(state.members.get(node())))
                            state.memberPending = false;
                    }
                    if (result.rejected.contains(metaId))
                        state.metaPending = false;
                    if (result.rejected.contains(memberId))
                        state.memberPending = false;
                    return null;
                }
            });
            // Somebody else changed the record meanwhile: it is merged with the version of the server, and what is left is sent again.
            if (!result.conflicts.isEmpty())
                receive(run, result.conflicts);
            onMain(run, new Callable<Void>() {
                public Void call() {
                    saveState();
                    teams.changed();
                    return null;
                }
            });
        }
    }

    private long base(String sid) {
        Long seq = state.known.get(sid);
        return seq == null ? 0 : seq;
    }

    /**
     * Chooses what is to be sent now. Records that do not belong to the team stop waiting; a checkpoint the team does not have
     * takes its photos and files with it. Returns whether such records were added.
     */
    private boolean collect(List<Candidate> into) {
        KnownToTeam known = new KnownToTeam();
        List<SyncId> pending = sync.pending();
        Set<SyncId> waiting = new HashSet<>(pending);
        List<SyncId> drop = new ArrayList<>();
        List<SyncId> extra = new ArrayList<>();
        for (SyncId id : pending) {
            if (into.size() >= MAX_BATCH)
                break;
            String sid = keys.recordId(id.toString());
            SyncRecord record = state.blocked.contains(sid) || !sync.inScope(id, known) ? null : sync.record(id);
            if (record == null) {
                drop.add(id);
                continue;
            }
            if (id.kind == SyncId.Kind.STATION && !state.known.containsKey(sid))
                for (SyncId a : sync.attachments(id.key))
                    if (!waiting.contains(a) && !known.contains(a))
                        extra.add(a);
            into.add(new Candidate(sid, base(sid), record));
        }
        sync.dropPending(drop);
        sync.addPending(extra);
        return !extra.isEmpty();
    }

    private void saved(final Map<String, SyncRecord> sent, final TeamRelay.PostResult result) {
        for (TeamRelay.Item item : result.saved)
            state.known.put(item.id, item.seq);
        model.batch(new Runnable() {
            public void run() {
                for (TeamRelay.Item item : result.saved)
                    if (sent.containsKey(item.id))
                        sync.didSave(sent.get(item.id));
            }
        });
        if (result.rejected.isEmpty())
            return;
        Collection<SyncId> rejected = new ArrayList<>();
        for (String id : result.rejected)
            if (sent.containsKey(id))
                rejected.add(sent.get(id).id());
        sync.dropPending(rejected);
        setStatus(Status.QUOTA);
    }

    /**
     * Uploads a photo or a file (only once: the same content has the same name) and returns its name, or null when it is too
     * big for a team game. A file that vanished meanwhile (deleted by the person) stops the round; the next one knows.
     */
    private String uploadBlob(final Run run, File file, TeamRelay.Health health) throws IOException {
        long size = file.length();
        long modified = file.lastModified();
        if (size + TeamKeys.OVERHEAD > health.maxBlob)
            return null;
        try {
            byte[] content = null;
            BlobId cached = blobIds.get(file.getPath());
            if (cached == null || cached.size != size || cached.modified != modified) {
                content = read(file);
                cached = new BlobId(modified, size, keys.blobId(content));
                blobIds.put(file.getPath(), cached);
            }
            final String id = cached.id;
            boolean there = onMain(run, new Callable<Boolean>() {
                public Boolean call() {
                    return state.blobs.contains(id);
                }
            });
            if (there)
                return id;
            if (!run.relay.hasBlob(id)) {
                byte[] sealed = keys.sealBlob(content != null ? content : read(file), id);
                content = null;
                run.relay.putBlob(id, sealed);
            }
            onMain(run, new Callable<Void>() {
                public Void call() {
                    state.blobs.add(id);
                    return null;
                }
            });
            return id;
        } catch (OutOfMemoryError e) {
            return null; // too big for this phone
        } catch (TeamRelayException e) {
            if (e.kind == TeamRelayException.Kind.TOO_LARGE)
                return null;
            throw e;
        }
    }

    private static byte[] read(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        try (InputStream in = new FileInputStream(file)) {
            int at = 0;
            while (at < data.length) {
                int n = in.read(data, at, data.length - at);
                if (n < 0)
                    return Arrays.copyOf(data, at);
                at += n;
            }
        }
        return data;
    }

    // ---------------------------------------------------------------- receiving

    /** Takes the changes from the server; {@code wait}: when there is nothing to send, the server holds the question until there is something new. */
    private void pull(final Run run, final boolean wait) throws IOException {
        boolean waits = wait;
        while (true) {
            final boolean mayWait = waits;
            final long[] since = {0};
            boolean waiting = onMain(run, new Callable<Boolean>() {
                public Boolean call() {
                    since[0] = state.since;
                    boolean idle = mayWait && !wake && !run.finishing && !hasSomethingToSend() && !isClosing();
                    wake = false;
                    if (idle)
                        run.relay.expectWaiting();
                    return idle;
                }
            });
            final TeamRelay.Changes changes;
            try {
                changes = run.relay.changes(since[0], waiting ? WAIT_SECONDS : 0);
            } catch (TeamRelay.Aborted e) {
                return; // there is something to send, or the loop is to end; not an error
            }
            receive(run, changes.records);
            onMain(run, new Callable<Void>() {
                public Void call() {
                    state.since = Math.max(state.since, changes.seq);
                    if (changes.expires != null)
                        state.expires = changes.expires;
                    state.lastSync = System.currentTimeMillis();
                    saveState();
                    teams.changed();
                    return null;
                }
            });
            if (!changes.more)
                return;
            waits = false;
        }
    }

    /** Decrypts records from the server, downloads the photos and files that the device does not have, and has them merged. */
    private void receive(final Run run, List<TeamRelay.Item> items) throws IOException {
        if (items.isEmpty())
            return;
        final Map<String, Long> known = onMain(run, new Callable<Map<String, Long>>() {
            public Map<String, Long> call() {
                return new HashMap<>(state.known);
            }
        });
        final Map<String, Long> seen = new LinkedHashMap<>();
        final List<String> blocked = new ArrayList<>();
        final List<TeamMeta> metas = new ArrayList<>();
        final Map<String, TeamMember> members = new HashMap<>();
        final List<SyncRecord> incoming = new ArrayList<>();
        final List<String> blobs = new ArrayList<>();
        List<File> temporaries = new ArrayList<>();
        try {
            for (TeamRelay.Item item : items) {
                // Our own change on its way back: the device knows it.
                if (item.seq > 0 && Long.valueOf(item.seq).equals(known.get(item.id)))
                    continue;
                seen.put(item.id, item.seq);
                if (item.data == null)
                    continue;
                final TeamEnvelope e = TeamEnvelope.open(item, keys);
                if (e == null) {
                    // Unreadable, or a newer format: it is not overwritten and the synchronization goes on.
                    blocked.add(item.id);
                    continue;
                }
                if (e.meta != null) {
                    metas.add(e.meta);
                    continue;
                }
                if (e.member != null) {
                    members.put(e.memberDevice, e.member);
                    continue;
                }
                // The game in the archive is created by every device itself; only the older versions send it.
                if (e.record.record instanceof GameRecord)
                    continue;
                SyncRecord record = e.record.fromTeam(id);
                if (e.blob != null && onMain(run, new Callable<Boolean>() {
                    public Boolean call() {
                        return sync.needsAsset(e.record.record);
                    }
                })) {
                    File file = downloadBlob(run, e.blob);
                    if (file != null) {
                        temporaries.add(file);
                        blobs.add(e.blob);
                        record = record.withAsset(file);
                    }
                }
                incoming.add(record);
            }
            onMain(run, new Callable<Void>() {
                public Void call() {
                    state.blocked.addAll(blocked);
                    state.blobs.addAll(blobs);
                    for (TeamMeta meta : metas) {
                        state.meta = state.meta.merged(meta);
                        if (!state.meta.equals(meta))
                            state.metaPending = true;
                        sync.rename(state.meta.name.value);
                    }
                    for (Map.Entry<String, TeamMember> e : members.entrySet()) {
                        if (!e.getKey().equals(node()))
                            state.members.put(e.getKey(), e.getValue());
                        else if (e.getValue().left)
                            state.memberPending = true; // the news of an earlier leaving: the device is in the game again
                    }
                    if (!incoming.isEmpty())
                        sync.apply(incoming);
                    // The number 0 has a record that is not on the server (a conflict over one that the server lost): it is sent as new.
                    for (Map.Entry<String, Long> e : seen.entrySet()) {
                        if (e.getValue() > 0)
                            state.known.put(e.getKey(), e.getValue());
                        else
                            state.known.remove(e.getKey());
                    }
                    return null;
                }
            });
        } finally {
            for (File f : temporaries)
                //noinspection ResultOfMethodCallIgnored
                f.delete();
        }
    }

    /** A photo or a file from the server in a temporary file; null when the server does not have it or it cannot be read. */
    private File downloadBlob(Run run, String id) throws IOException {
        byte[] content;
        try {
            byte[] sealed = run.relay.blob(id);
            if (sealed == null)
                return null;
            try {
                content = keys.openBlob(sealed, id);
            } catch (IOException e) {
                return null;
            }
        } catch (OutOfMemoryError e) {
            return null;
        }
        //noinspection ResultOfMethodCallIgnored
        teams.temporary.mkdirs();
        File file = File.createTempFile("team-", null, teams.temporary);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content);
        }
        return file;
    }

    void saveState() {
        if (joined)
            state.save(stateFile);
    }
}
