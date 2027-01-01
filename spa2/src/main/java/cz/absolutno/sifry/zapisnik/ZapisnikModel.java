package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cz.absolutno.sifry.App;

/**
 * The logbook of checkpoints: a list of records, an archive of games with the checkpoints put aside, and the files of the
 * checkpoints ({@link AttachmentStore}). It follows the iOS version.
 *
 * <p>Everything is kept in one file ({@code zapisnik.json}) as records with the stamps of their changes
 * ({@link LogbookDocument}), so that the logbooks of the members of a team game can be merged ({@link LogbookSync});
 * the list and the games that the screens show are views of the records. Everything is saved at once after each change;
 * nothing is confirmed. The model is meant for the main thread. The checkpoints in the lists must not be changed
 * directly: they are changed by {@link #modify}, so that the change gets its stamp and the screens learn about it
 * ({@link Listener}).
 *
 * <p>The version before the synchronization kept the list and the archive in two files without stamps; they are taken over
 * at the first start. The oldest versions saved the list by Java serialization into the file {@code zapisnik}; when there
 * is no JSON yet, that file is read (once) and put aside as {@code zapisnik.legacy}.
 */
public final class ZapisnikModel {

    public static final String ITEMS_FILE = "zapisnik.json";
    /** The archive of the older format (a part of {@link #ITEMS_FILE} now). */
    public static final String ARCHIVE_FILE = "zapisnik-archiv.json";
    public static final String LEGACY_FILE = "zapisnik";
    public static final String LEGACY_ASIDE = "zapisnik.legacy";
    public static final String FILES_FOLDER = "ZapisnikFiles";

    /** The screens are told after each change. */
    public interface Listener {
        void onLogbookChanged();
    }

    /** A change of a checkpoint (the Java 8 functional interfaces need Android 7). */
    public interface Change {
        void apply(Checkpoint c);
    }

    /** The state of a search for the position of a checkpoint that is running or has just failed. */
    public enum GpsLookup {
        LOCATING,
        /** The app is not allowed to use the location. */
        DENIED,
        /** The position could not be found. */
        FAILED
    }

    private static ZapisnikModel shared;

    /** The logbook of the app (loaded at the first use). */
    public static synchronized ZapisnikModel shared() {
        if (shared == null)
            shared = new ZapisnikModel(App.getContext().getFilesDir());
        return shared;
    }

    private final File dir;
    final LogbookDocument document;
    private final List<Checkpoint> items = new ArrayList<>();
    private final List<ArchivedGame> games = new ArrayList<>();
    private final List<ArchivedGame> teamGames = new ArrayList<>();
    private final AttachmentStore files;
    private final List<Listener> listeners = new ArrayList<>();
    private final Map<String, GpsLookup> lookups = new HashMap<>();
    /** The searches for the position that are running, by the id of the checkpoint (one at most per checkpoint). */
    private final Map<String, RunningSearch> searches = new HashMap<>();
    /** Changes made inside {@link #batch} are saved and announced together at its end. */
    private int batchDepth;
    private boolean batchDirty;
    private boolean batchPending;
    /** They learn that there is something new to send to the team game (by the id of the game). */
    private final Map<String, Runnable> pendingObservers = new HashMap<>();

    public ZapisnikModel(File dir) {
        this.dir = dir;
        files = new AttachmentStore(new File(dir, FILES_FOLDER));
        boolean firstStart = !itemsFile().isFile();
        Object content = readJson(itemsFile());
        LogbookDocument saved = readDocument(content);
        boolean migrated = false;
        boolean legacy = false;
        if (saved == null) {
            List<Checkpoint> list = firstStart ? readLegacyList() : readOlderList(content);
            List<ArchivedGame> archived = readOlderArchive();
            legacy = firstStart && list != null;
            migrated = list != null || archived != null;
            if (migrated)
                saved = LogbookDocument.migrated(list != null ? list : new ArrayList<Checkpoint>(),
                        archived != null ? archived : new ArrayList<ArchivedGame>(), new SyncClock(), System.currentTimeMillis());
        }
        document = saved != null ? saved : new LogbookDocument(new SyncClock());
        if (migrated)
            for (StationRecord s : document.liveStations())
                files.markPhotos(s.id);
        boolean stamped = recordUnstampedFiles();
        files.setObserver(new FileObserver());
        document.views(items, games, teamGames);
        if ((migrated || stamped) && save() && migrated) {
            // The files of the older versions go away only when everything is safely in the new one.
            //noinspection ResultOfMethodCallIgnored
            archiveFile().delete();
            if (legacy)
                //noinspection ResultOfMethodCallIgnored
                legacyFile().renameTo(new File(dir, LEGACY_ASIDE));
        }
    }

    public AttachmentStore files() {
        return files;
    }

    public void addListener(Listener l) {
        if (!listeners.contains(l))
            listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    private void changed() {
        for (Listener l : new ArrayList<>(listeners))
            l.onLogbookChanged();
    }

    // ---------------------------------------------------------------- loading

    private File itemsFile() {
        return new File(dir, ITEMS_FILE);
    }

    private File archiveFile() {
        return new File(dir, ARCHIVE_FILE);
    }

    private File legacyFile() {
        return new File(dir, LEGACY_FILE);
    }

    /**
     * Reads a saved file. A file that exists but cannot be read must not be overwritten with an empty content at the
     * next saving (everything the person wrote in the game would vanish): it is put aside under another name
     * ({@code zapisnik-damaged-<date>.json}) so that the data can be rescued. A missing file gives null.
     */
    private Object readJson(File file) {
        if (!file.isFile())
            return null;
        try {
            return Json.parse(Json.readText(file));
        } catch (IOException e) {
            putDamagedAside(file);
            return null;
        }
    }

    private void putDamagedAside(File file) {
        SimpleDateFormat stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT);
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String base = (dot < 0 ? name : name.substring(0, dot)) + "-damaged-" + stamp.format(new Date());
        String extension = dot < 0 ? "" : name.substring(dot);
        File aside = new File(dir, base + extension);
        for (int n = 2; aside.exists(); n++)
            aside = new File(dir, base + "-" + n + extension);
        //noinspection ResultOfMethodCallIgnored
        file.renameTo(aside);
    }

    /** The saved records; null when there are none (the file is of an older format, or cannot be understood). */
    private LogbookDocument readDocument(Object content) {
        if (!LogbookDocument.isDocument(content))
            return null;
        try {
            LogbookDocument doc = LogbookDocument.fromJson((Map<?, ?>) content);
            // An archive of the older format is a leftover here: the records were saved with everything in it.
            //noinspection ResultOfMethodCallIgnored
            archiveFile().delete();
            return doc;
        } catch (IOException e) {
            putDamagedAside(itemsFile());
            return null;
        }
    }

    /** The list of the older format: the checkpoints in an object, or a bare list (the iOS version wrote it so). */
    private static List<Checkpoint> readOlderList(Object content) {
        List<?> raw = content instanceof List ? (List<?>) content
                : content instanceof Map && !LogbookDocument.isDocument(content) ? Json.list((Map<?, ?>) content, "items") : null;
        if (raw == null)
            return null;
        List<Checkpoint> list = new ArrayList<>();
        for (Object item : raw)
            if (item instanceof Map)
                list.add(Checkpoint.fromJson((Map<?, ?>) item));
        return list;
    }

    /** The list of the oldest format. Unreadable old data stay where they are and the logbook starts empty. */
    private List<Checkpoint> readLegacyList() {
        try {
            return legacyFile().isFile() ? LegacyLogbook.read(legacyFile()) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private List<ArchivedGame> readOlderArchive() {
        Object content = readJson(archiveFile());
        if (!(content instanceof Map))
            return null;
        List<ArchivedGame> list = new ArrayList<>();
        for (Object g : Json.list((Map<?, ?>) content, "games"))
            if (g instanceof Map)
                list.add(ArchivedGame.fromJson((Map<?, ?>) g, System.currentTimeMillis()));
        return list;
    }

    /**
     * Files that have no stamp get one: those added by a version without the synchronization, and one whose addition was
     * not saved because the app ended. Returns whether there were any.
     */
    private boolean recordUnstampedFiles() {
        List<SyncId> added = new ArrayList<>();
        for (StationRecord s : document.liveStations())
            for (Attachment a : files.files(s.id))
                if (recordOf(a) == null)
                    added.add(recordAdded(a, newStamp()));
        document.addPending(added);
        return !added.isEmpty();
    }

    // ---------------------------------------------------------------- stamps and saving

    /** The stamp of a change that is just being made. */
    SyncStamp newStamp() {
        return document.clock.tick(System.currentTimeMillis());
    }

    /** Null: the observer of the game is not needed any more. */
    void setPendingObserver(String game, Runnable observer) {
        if (observer == null)
            pendingObservers.remove(game);
        else
            pendingObservers.put(game, observer);
    }

    /** Makes several changes at once: they are saved and announced together. */
    void batch(Runnable changes) {
        batchDepth++;
        try {
            changes.run();
        } finally {
            batchDepth--;
        }
        if (batchDepth == 0 && batchDirty)
            flush();
    }

    /** Ends a change of the given records: those of a team game wait for its team and all is saved. */
    private void commit(Collection<SyncId> records) {
        commitMarked(document.addPending(records));
    }

    private void commit(SyncId record) {
        commit(Collections.singletonList(record));
    }

    /** Ends a change whose records were marked for the team already; {@code pending}: there is something new to send. */
    void commitMarked(boolean pending) {
        batchDirty = true;
        batchPending |= pending;
        if (batchDepth == 0)
            flush();
    }

    private void flush() {
        boolean pending = batchPending;
        batchDirty = false;
        batchPending = false;
        document.views(items, games, teamGames);
        save();
        if (pending)
            for (Map.Entry<String, Runnable> e : new ArrayList<>(pendingObservers.entrySet()))
                if (document.teams.containsKey(e.getKey()) && !document.teams.get(e.getKey()).isEmpty())
                    e.getValue().run();
        changed();
    }

    private boolean save() {
        return Json.writeFile(itemsFile(), document.toJson());
    }

    // ---------------------------------------------------------------- reading the lists

    /** The checkpoints of the list (do not change them, see {@link #modify}). */
    public List<Checkpoint> items() {
        return Collections.unmodifiableList(items);
    }

    /** The games of the archive in the order they were created. */
    public List<ArchivedGame> games() {
        return Collections.unmodifiableList(games);
    }

    /**
     * The games of the archive, the newest first (by when something was last archived into them; of two games with the
     * same time the later created is first).
     */
    public List<ArchivedGame> gamesNewestFirst() {
        final Map<ArchivedGame, Integer> order = new HashMap<>();
        for (int i = 0; i < games.size(); i++)
            order.put(games.get(i), i);
        List<ArchivedGame> sorted = new ArrayList<>(games);
        Collections.sort(sorted, new Comparator<ArchivedGame>() {
            public int compare(ArchivedGame a, ArchivedGame b) {
                if (a.archivedAt != b.archivedAt)
                    return a.archivedAt > b.archivedAt ? -1 : 1;
                return order.get(b) - order.get(a);
            }
        });
        return sorted;
    }

    /** The team games that are on, the newest first. */
    public List<ArchivedGame> teamGames() {
        return Collections.unmodifiableList(teamGames);
    }

    /** The game of the archive by its id, or null. */
    public ArchivedGame game(String id) {
        return find(games, id);
    }

    /** The team game that is on by its id, or null. */
    public ArchivedGame teamGame(String id) {
        return find(teamGames, id);
    }

    private static ArchivedGame find(List<ArchivedGame> list, String id) {
        for (ArchivedGame g : list)
            if (g.id.equals(id))
                return g;
        return null;
    }

    /** The game of the archive of the given name (blanks around and the case do not matter), or null. */
    public ArchivedGame gameNamed(String name) {
        for (ArchivedGame g : games)
            if (sameGameName(g.name, name))
                return g;
        return null;
    }

    /** The checkpoint by its id, whether it is in the list or in a game (do not change it); null when there is none. */
    public Checkpoint station(String id) {
        Checkpoint c = find(id, items);
        for (int i = 0; c == null && i < teamGames.size(); i++)
            c = find(id, teamGames.get(i).stations);
        for (int i = 0; c == null && i < games.size(); i++)
            c = find(id, games.get(i).stations);
        return c;
    }

    private static Checkpoint find(String id, List<Checkpoint> list) {
        for (Checkpoint c : list)
            if (c.id.equals(id))
                return c;
        return null;
    }

    /** The checkpoints of the list ({@code game} null), or of a game. */
    private List<Checkpoint> stationsOf(String game) {
        if (game == null)
            return items;
        ArchivedGame g = teamGame(game) != null ? teamGame(game) : game(game);
        return g == null ? Collections.<Checkpoint>emptyList() : g.stations;
    }

    /** The same name of a game? Blanks around and the case are not compared. */
    public static boolean sameGameName(String a, String b) {
        return a.trim().equalsIgnoreCase(b.trim());
    }

    // ---------------------------------------------------------------- changing the list

    /** Adds a checkpoint to the end of the list. */
    public void add(Checkpoint c) {
        add(c, null);
    }

    /** Adds a checkpoint to the end of the list ({@code game} null), or of a team game. */
    public void add(Checkpoint c, String game) {
        SyncStamp at = newStamp();
        StationRecord known = document.stations.get(c.id);
        if (known != null) {
            StationRecord record = known.copy();
            record.update(c, at);
            record.move(game, at);
            document.stations.put(c.id, record);
        } else {
            document.stations.put(c.id, new StationRecord(c, game, at));
        }
        commit(SyncId.station(c.id));
    }

    /** The record of a checkpoint that is not deleted, or null. */
    private StationRecord liveRecord(String id) {
        StationRecord r = document.stations.get(id);
        return r == null || r.isDeleted() ? null : r;
    }

    /**
     * Changes the checkpoint with the given id (in the list or in the archive) and saves it. The fields are changed
     * directly in the detail: every change is saved at once, nothing is confirmed. Returns whether the checkpoint
     * changed; an unknown id and a value the checkpoint already has are ignored (nothing is rewritten for nothing).
     */
    public boolean modify(String id, Change change) {
        StationRecord known = liveRecord(id);
        if (known == null)
            return false;
        Checkpoint original = known.station();
        Checkpoint edited = original.copy();
        change.apply(edited);
        if (edited.equals(original))
            return false;
        StationRecord record = known.copy();
        record.update(edited, newStamp());
        document.stations.put(id, record);
        commit(SyncId.station(id));
        return true;
    }

    /** Writes a text on a new line of the note of a checkpoint; false when there is no such checkpoint. */
    public boolean appendNote(String id, final String text) {
        return modify(id, new Change() {
            public void apply(Checkpoint c) {
                c.pozn += (c.pozn.isEmpty() ? "" : "\n") + text;
            }
        });
    }

    /** Puts the stamp of the deletion on a checkpoint; the caller commits. */
    private boolean markDeleted(String id) {
        StationRecord known = liveRecord(id);
        if (known == null)
            return false;
        StationRecord record = known.copy();
        record.deleted = newStamp();
        document.stations.put(id, record);
        return true;
    }

    private void markGameDeleted(String id) {
        GameRecord record = document.games.get(id).copy();
        record.deleted = newStamp();
        document.games.put(id, record);
    }

    /**
     * Deletes a checkpoint (from the list, or from the archive) and its files (only its own: the files of the others
     * stay).
     */
    public void remove(String id) {
        cancelLookup(id);
        if (!markDeleted(id))
            return;
        commit(SyncId.station(id));
        // The files go after the list is saved: should the app end meanwhile, at worst an unneeded folder stays, never a
        // record that lost its files without the person knowing.
        releaseFiles(Collections.singletonList(id));
    }

    /** Deletes the files of the given checkpoints unless a checkpoint of the id is still somewhere. */
    void releaseFiles(Collection<String> ids) {
        List<String> released = new ArrayList<>();
        for (String id : ids)
            if (liveRecord(id) == null)
                released.add(id);
        files.removeAll(released);
    }

    /**
     * Creates a new checkpoint in the list ({@code game} null) or in a team game, with the default name and the time of
     * arrival "now" (the time of departure is off, it is turned on at leaving), and returns its id; the detail then offers it for editing. With {@code provider} the
     * position is looked up at once and written into the field when it is found, even if the detail was closed
     * meanwhile (the model keeps the search).
     */
    public String addNew(String game, long now, TimeZone tz, boolean autoNumber, String pattern, LocationProvider provider) {
        Checkpoint c = new Checkpoint();
        c.nazev = nextName(game, autoNumber, pattern);
        c.prichod = Checkpoint.minute(now, tz);
        add(c, game);
        if (provider != null)
            lookupGps(c.id, true, provider);
        return c.id;
    }

    /**
     * Writes the time of departure (the current time without seconds) into a record without bothering to open anything.
     * A record that has the departure is not changed (returns false), so a repeated tap does not overwrite the real time.
     */
    public boolean checkOut(String id, long now, TimeZone tz) {
        Checkpoint c = station(id);
        return c != null && c.odchod == null && modify(id, new DepartureChange(Checkpoint.minute(now, tz)));
    }

    private static final class DepartureChange implements Change {
        private final long time;

        DepartureChange(long time) {
            this.time = time;
        }

        public void apply(Checkpoint c) {
            c.odchod = time;
        }
    }

    /** Fills in the coordinates of a record (in the list or in the archive) that does not have them yet; a filled field is never overwritten. */
    public boolean setGPSIfEmpty(String id, String text) {
        Checkpoint c = station(id);
        if (c == null || !c.gps.trim().isEmpty())
            return false;
        return modify(id, new GpsChange(text));
    }

    private static final class GpsChange implements Change {
        private final String text;

        GpsChange(String text) {
            this.text = text;
        }

        public void apply(Checkpoint c) {
            c.gps = text;
        }
    }

    /** Deletes all the records of the list and their files. The archive and the files of its checkpoints stay. */
    public void clear() {
        List<String> ids = ids(items);
        List<SyncId> deleted = new ArrayList<>();
        for (String id : ids) {
            cancelLookup(id);
            if (markDeleted(id))
                deleted.add(SyncId.station(id));
        }
        commit(deleted);
        releaseFiles(ids);
    }

    // ---------------------------------------------------------------- the position

    /** The search for the position of a checkpoint that is running or has just failed; null otherwise. */
    public GpsLookup lookup(String id) {
        return lookups.get(id);
    }

    private static final class RunningSearch {
        LocationProvider.Search search;
    }

    /**
     * Looks for the current position and writes it into the GPS field of the checkpoint (in the list or in the
     * archive: the search may end only after the checkpoint was archived). {@code onlyIfEmpty}: what the person has
     * written into the field in the meantime is not overwritten (the automatic search of a new checkpoint); otherwise
     * the position replaces the text (the person asked for it). A failure leaves the field alone and is remembered
     * ({@link #lookup}) until the text of the field is edited ({@link #clearGpsFailure}). A new search for the
     * checkpoint replaces the running one, and removing the checkpoint stops its search.
     */
    public void lookupGps(final String id, final boolean onlyIfEmpty, LocationProvider provider) {
        cancelLookup(id);
        final RunningSearch running = new RunningSearch();
        searches.put(id, running);
        lookups.put(id, GpsLookup.LOCATING);
        changed();
        LocationProvider.Search started = provider.locate(new LocationProvider.Callback() {
            public void onLocation(GPSCoordinate coordinate) {
                if (searches.get(id) != running)
                    return; // replaced, cancelled or the checkpoint is gone
                searches.remove(id);
                lookups.remove(id);
                Checkpoint c = station(id);
                if (c != null && (!onlyIfEmpty || c.gps.trim().isEmpty()))
                    modify(id, new GpsChange(coordinate.formatted()));
                else
                    changed();
            }

            public void onFailure(LocationProvider.Failure failure) {
                if (searches.get(id) != running)
                    return;
                searches.remove(id);
                if (station(id) == null) {
                    lookups.remove(id);
                } else {
                    lookups.put(id, failure == LocationProvider.Failure.DENIED ? GpsLookup.DENIED : GpsLookup.FAILED);
                }
                changed();
            }
        });
        // The provider may have called back before it returned (a position known at once).
        if (searches.get(id) == running)
            running.search = started;
    }

    /** Stops the search for the position of the checkpoint and forgets what it reported. */
    void cancelLookup(String id) {
        RunningSearch running = searches.remove(id);
        if (running != null && running.search != null)
            running.search.cancel();
        lookups.remove(id);
    }

    /** A message about a failed search applies only to the text of the field so far: editing it cancels the message (a running search is not touched). */
    public void clearGpsFailure(String id) {
        GpsLookup state = lookups.get(id);
        if (state != null && state != GpsLookup.LOCATING) {
            lookups.remove(id);
            changed();
        }
    }

    // ---------------------------------------------------------------- files

    /** The number of the files of a checkpoint. */
    public int fileCount(String id) {
        return files.count(id);
    }

    /** The number of the files of the checkpoints of the list together (before everything is deleted). */
    public int totalFileCount() {
        return files.totalCount(ids(items));
    }

    public int fileCount(Collection<String> ids) {
        return files.totalCount(ids);
    }

    /** The number of the files of all the checkpoints of a game. */
    public int fileCount(ArchivedGame game) {
        return files.totalCount(ids(game.stations));
    }

    private static List<String> ids(List<Checkpoint> list) {
        List<String> ids = new ArrayList<>();
        for (Checkpoint c : list)
            ids.add(c.id);
        return ids;
    }

    /** Tells the screens to show the files again (the progress of an addition changed; the files themselves tell about their changes). */
    public void filesChanged() {
        changed();
    }

    private LogbookRecord recordOf(Attachment a) {
        return a.isPhoto() ? document.photos.get(photoKey(a)) : document.files.get(FileRecord.key(a.stationId, a.folder));
    }

    private static String photoKey(Attachment a) {
        return PhotoRecord.key(a.stationId, photoFileName(a));
    }

    /** The name of a photo on the other devices. */
    private static String photoFileName(Attachment a) {
        String extension = a.extension();
        return a.stampName() + "." + (extension.isEmpty() ? "jpg" : extension);
    }

    /** The stamp of a new file (of a photo, or of another file); the caller commits. */
    private SyncId recordAdded(Attachment a, SyncStamp at) {
        if (a.isPhoto()) {
            PhotoRecord r = new PhotoRecord(a.stationId, photoFileName(a), at);
            document.photos.put(r.key(), r);
            return r.syncId();
        }
        FileRecord r = new FileRecord(a.stationId, a.folder, a.name, at);
        document.files.put(r.key(), r);
        return r.syncId();
    }

    /** The changes of the files that a person made get their stamps. */
    private final class FileObserver implements AttachmentStore.Observer {
        public void added(Attachment a) {
            SyncStamp at = newStamp();
            List<SyncId> records = new ArrayList<>();
            records.add(recordAdded(a, at));
            // The addition is a change of the checkpoint too: it saves it from a deletion made elsewhere at the same time.
            StationRecord known = liveRecord(a.stationId);
            if (known != null) {
                StationRecord station = known.copy();
                station.touched = at;
                document.stations.put(station.id, station);
                records.add(station.syncId());
            }
            commit(records);
        }

        public void removed(Attachment a) {
            LogbookRecord known = recordOf(a);
            if (known != null && !known.isDeleted())
                commit(markFileDeleted(known));
        }

        public void removedAll(Collection<String> stations) {
            Set<String> ids = new HashSet<>(stations);
            List<LogbookRecord> found = new ArrayList<>();
            for (PhotoRecord r : document.photos.values())
                if (ids.contains(r.stationId) && !r.isDeleted())
                    found.add(r);
            for (FileRecord r : document.files.values())
                if (ids.contains(r.stationId) && !r.isDeleted())
                    found.add(r);
            List<SyncId> records = new ArrayList<>();
            for (LogbookRecord r : found)
                records.add(markFileDeleted(r));
            if (!records.isEmpty())
                commit(records);
        }
    }

    private SyncId markFileDeleted(LogbookRecord known) {
        if (known instanceof PhotoRecord) {
            PhotoRecord r = ((PhotoRecord) known).copy();
            r.deleted = newStamp();
            document.photos.put(r.key(), r);
        } else {
            FileRecord r = ((FileRecord) known).copy();
            r.deleted = newStamp();
            document.files.put(r.key(), r);
        }
        return known.syncId();
    }

    // ---------------------------------------------------------------- the archive

    /**
     * The date of the first arrival of the archived checkpoints (else of the departure; else today): offered as the
     * name of the game when the person does not fill it in. {@code ids == null} are all the checkpoints of the list.
     */
    public long suggestedGameDate(Set<String> ids, long now) {
        Long first = null;
        for (Checkpoint c : items) {
            if (ids != null && !ids.contains(c.id))
                continue;
            Long t = c.prichod != null ? c.prichod : c.odchod;
            if (t != null && (first == null || t < first))
                first = t;
        }
        return first != null ? first : now;
    }

    /**
     * Moves checkpoints from the list into a game of the archive and returns its id: {@code ids} are the chosen
     * checkpoints, null all. A game of a name that is already in the archive (the case does not matter) is added to,
     * otherwise a new one is created. An empty name, or nothing to move, does nothing (returns null). The files stay
     * where they are (in the folders named by the id of the checkpoint).
     */
    public String archive(Set<String> ids, String name, long now) {
        String title = name.trim();
        List<String> moved = new ArrayList<>();
        for (Checkpoint c : items)
            if (ids == null || ids.contains(c.id))
                moved.add(c.id);
        if (title.isEmpty() || moved.isEmpty())
            return null;
        ArchivedGame existing = gameNamed(title);
        String target = existing != null ? existing.id : Wire.newId();
        SyncStamp at = newStamp();
        GameRecord known = document.games.get(target);
        if (known == null) {
            document.games.put(target, new GameRecord(target, title, now, at));
        } else {
            GameRecord record = known.copy();
            record.setArchivedAt(now, at);
            document.games.put(target, record);
        }
        List<SyncId> records = new ArrayList<>();
        records.add(SyncId.game(target));
        for (String id : moved)
            records.add(moveStation(id, target));
        commit(records);
        return target;
    }

    /** Puts a checkpoint at the end of a game, or of the list (null); the caller commits. */
    SyncId moveStation(String id, String game) {
        StationRecord record = document.stations.get(id).copy();
        record.move(game, newStamp());
        document.stations.put(id, record);
        return record.syncId();
    }

    /**
     * Renames a game. An empty name and the name of another game (the case does not matter) are refused (returns
     * false): games are not merged by renaming.
     */
    public boolean renameGame(String id, String name) {
        String title = name.trim();
        if (title.isEmpty() || game(id) == null)
            return false;
        for (ArchivedGame g : games)
            if (!g.id.equals(id) && sameGameName(g.name, title))
                return false;
        GameRecord record = document.games.get(id).copy();
        if (!record.name.value.equals(title)) {
            record.name = record.name.with(title, newStamp());
            document.games.put(id, record);
            commit(SyncId.game(id));
        }
        return true;
    }

    /** Deletes a game, all its checkpoints and their files. */
    public void removeGame(String id) {
        ArchivedGame game = game(id);
        if (game == null)
            return;
        List<String> ids = ids(game.stations);
        List<SyncId> records = new ArrayList<>();
        markGameDeleted(id);
        records.add(SyncId.game(id));
        for (String s : ids) {
            cancelLookup(s);
            if (markDeleted(s))
                records.add(SyncId.station(s));
        }
        commit(records);
        releaseFiles(ids);
    }

    /** Returns all the checkpoints of a game to the end of the list; the game vanishes from the archive. */
    public void restoreGame(String id) {
        ArchivedGame game = game(id);
        if (game == null)
            return;
        List<SyncId> records = new ArrayList<>();
        for (String s : ids(game.stations))
            records.add(moveStation(s, null));
        markGameDeleted(id);
        records.add(SyncId.game(id));
        commit(records);
    }

    /** Returns one checkpoint from the archive to the end of the list. The game stays even when it stays empty. */
    public void restore(String stationId) {
        for (ArchivedGame g : games) {
            if (ids(g.stations).contains(stationId)) {
                commit(moveStation(stationId, null));
                return;
            }
        }
    }

    // ---------------------------------------------------------------- the name of the next checkpoint

    /**
     * The default name of a new checkpoint: empty without the automatic numbering; a pattern without {@code %d} is used
     * as it is; otherwise the greatest number used so far in the names of the list ({@code game} null) or of the team game,
     * plus one, is put into the pattern (the pattern is taken literally, only {@code %d} stands for a number).
     */
    public String nextName(String game, boolean auto, String pattern) {
        if (!auto)
            return "";
        if (!pattern.contains("%d"))
            return pattern;
        StringBuilder regex = new StringBuilder();
        int from = 0;
        while (true) {
            int at = pattern.indexOf("%d", from);
            if (at < 0) {
                if (from < pattern.length())
                    regex.append(Pattern.quote(pattern.substring(from)));
                break;
            }
            if (at > from)
                regex.append(Pattern.quote(pattern.substring(from, at)));
            regex.append("([0-9]+)");
            from = at + 2;
        }
        Pattern p = Pattern.compile(regex.toString());
        long max = 0;
        for (Checkpoint c : stationsOf(game)) {
            Matcher m = p.matcher(c.nazev);
            if (m.matches()) {
                try {
                    max = Math.max(max, Long.parseLong(m.group(1)));
                } catch (NumberFormatException e) {
                    // too big a number: not ours
                }
            }
        }
        return pattern.replace("%d", String.valueOf(max + 1));
    }
}
