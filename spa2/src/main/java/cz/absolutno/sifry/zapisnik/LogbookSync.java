package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The synchronization of the logbook with one team game, whatever carries it: what is to be sent, what belongs to the team,
 * and how the records of the others are merged with those of this device. It follows the iOS version, where the same rules
 * serve the person's own devices too.
 *
 * <p>The principle: the synchronization never deletes anything that a person did not delete. Records from another device are
 * merged, and local data are never overwritten by empty ones.
 *
 * <p>A team game has its own checkpoints (they refer to it like those of the games of the archive) and the team gets only
 * those: the list of the person, the archive and the other team games are not sent anywhere.
 */
final class LogbookSync {

    /** Tells whether the server of the team game has the record already. */
    interface Known {
        boolean contains(SyncId id);
    }

    private final ZapisnikModel model;
    /** The id of the game: the same on all the devices of the team. */
    private final String game;

    LogbookSync(ZapisnikModel model, String game) {
        this.model = model;
        this.game = game;
    }

    private LogbookDocument doc() {
        return model.document;
    }

    // ---------------------------------------------------------------- entering and leaving

    /** Is the device in the game (the changes of its checkpoints are noted for the team)? */
    boolean isActive() {
        return doc().teams.containsKey(game);
    }

    /**
     * The device entered the game: the game shows among the team ones, the checkpoints {@code adding} move into it from the
     * list, and all that belongs to it is marked to be sent. An empty name (at joining, before the data about the game
     * come) does not change the one the game has already.
     */
    void start(final String name, final Collection<String> adding) {
        model.batch(new Runnable() {
            public void run() {
                SyncStamp at = model.newStamp();
                GameRecord known = doc().games.get(game);
                GameRecord record = known == null ? new GameRecord(game, name, System.currentTimeMillis(), at) : known.copy();
                if (!name.isEmpty())
                    record.name = record.name.with(name, at);
                record.team = new Stamped<>(true, at);
                doc().games.put(game, record);
                TreeSet<SyncId> queue = new TreeSet<>();
                doc().teams.put(game, queue);
                for (Checkpoint c : model.items())
                    if (adding.contains(c.id))
                        model.moveStation(c.id, game);
                for (StationRecord s : doc().liveStations()) {
                    if (game.equals(s.game.value)) {
                        queue.add(s.syncId());
                        queue.addAll(attachments(s.id));
                    }
                }
                model.commitMarked(!queue.isEmpty());
            }
        });
    }

    /** The game has another name in the team (it came from the team, or a person renamed it here). */
    void rename(String name) {
        GameRecord known = doc().games.get(game);
        if (name.isEmpty() || known == null || known.name.value.equals(name))
            return;
        GameRecord record = known.copy();
        record.name = record.name.with(name, model.newStamp());
        doc().games.put(game, record);
        model.commitMarked(false);
    }

    /**
     * The game is over on this device (it ended, or the device left): the changes are not noted for the team any more and
     * the game is in the archive. A game without checkpoints vanishes. Returns whether the game is in the archive.
     */
    boolean finish(long now) {
        doc().teams.remove(game);
        GameRecord known = doc().games.get(game);
        boolean archived = false;
        if (known != null && !known.isDeleted()) {
            for (StationRecord s : doc().liveStations())
                archived |= game.equals(s.game.value);
            GameRecord record = known.copy();
            SyncStamp at = model.newStamp();
            if (archived) {
                record.team = new Stamped<>(false, at);
                record.archivedAt = new Stamped<>(Wire.secondsOf(now), at);
                if (record.name.value.isEmpty())
                    record.name = new Stamped<>(ZapisnikFormat.mediumDate(now), at);
            } else {
                record.deleted = at;
            }
            doc().games.put(game, record);
        }
        model.commitMarked(false);
        return archived;
    }

    /**
     * Takes over the game of the older version, in which the whole list belonged to the team: its checkpoints move into the
     * game (nothing changes for the team, it has them all the time) together with what still waits to be sent.
     */
    void adoptOlder(final String name) {
        final TreeSet<SyncId> waiting = doc().olderTeam;
        if (isActive())
            return;
        model.batch(new Runnable() {
            public void run() {
                doc().olderTeam = null;
                Set<String> all = new HashSet<>();
                for (Checkpoint c : model.items())
                    all.add(c.id);
                start(name, all);
                if (waiting == null)
                    return;
                // The team has the photos and files; only the checkpoints are sent again (they belong elsewhere now).
                TreeSet<SyncId> queue = doc().teams.get(game);
                for (Iterator<SyncId> i = queue.iterator(); i.hasNext(); ) {
                    SyncId id = i.next();
                    if (id.kind != SyncId.Kind.STATION && !waiting.contains(id))
                        i.remove();
                }
                queue.addAll(waiting);
            }
        });
    }

    /** The photos and files of a checkpoint that are not deleted. */
    List<SyncId> attachments(String station) {
        List<SyncId> r = new ArrayList<>();
        for (PhotoRecord p : doc().photos.values())
            if (p.stationId.equals(station) && !p.isDeleted())
                r.add(p.syncId());
        for (FileRecord f : doc().files.values())
            if (f.stationId.equals(station) && !f.isDeleted())
                r.add(f.syncId());
        return r;
    }

    // ---------------------------------------------------------------- what is to be sent

    /**
     * Does the record belong to the team? A deleted one only when the server has it: the team must learn about the deletion,
     * but it needs not know about what it has never seen.
     */
    boolean inScope(SyncId id, Known known) {
        if (!game.equals(doc().gameOf(id)))
            return false;
        LogbookRecord record = id.kind == SyncId.Kind.STATION ? doc().stations.get(id.key)
                : id.kind == SyncId.Kind.PHOTO ? doc().photos.get(id.key) : doc().files.get(id.key);
        return record != null && (!record.isDeleted() || known.contains(id));
    }

    /** The records changed since they were last sent, in the order in which they are to be sent. */
    List<SyncId> pending() {
        TreeSet<SyncId> queue = doc().teams.get(game);
        return queue == null ? new ArrayList<SyncId>() : new ArrayList<>(queue);
    }

    int pendingCount() {
        TreeSet<SyncId> queue = doc().teams.get(game);
        return queue == null ? 0 : queue.size();
    }

    private void notePending(SyncId id, boolean waits) {
        TreeSet<SyncId> queue = doc().teams.get(game);
        if (queue == null)
            return;
        if (waits)
            queue.add(id);
        else
            queue.remove(id);
    }

    void addPending(Collection<SyncId> ids) {
        if (ids.isEmpty())
            return;
        for (SyncId id : ids)
            notePending(id, true);
        model.commitMarked(true);
    }

    /** Records that will not be sent (they do not belong to the game, or cannot be sent). */
    void dropPending(Collection<SyncId> ids) {
        if (ids.isEmpty())
            return;
        for (SyncId id : ids)
            notePending(id, false);
        model.commitMarked(false);
    }

    /** The photo in the store, or null. */
    private Attachment stored(PhotoRecord r) {
        Attachment a = model.files().find(r.stationId, r.stampName() + Attachment.PHOTO_SUFFIX);
        return a != null && a.extension().equalsIgnoreCase(r.extension()) ? a : null;
    }

    private Attachment stored(FileRecord r) {
        return model.files().find(r.stationId, r.folder);
    }

    /** The current content of a record for sending, or null when there is no such record. */
    SyncRecord record(SyncId id) {
        switch (id.kind) {
            case GAME:
                return null; // every device creates it by itself
            case STATION:
                StationRecord station = doc().stations.get(id.key);
                return station == null ? null : new SyncRecord(station, null, null);
            case PHOTO:
                PhotoRecord photo = doc().photos.get(id.key);
                if (photo == null)
                    return null;
                Attachment a = photo.isDeleted() ? null : stored(photo);
                return new SyncRecord(photo, a == null ? PhotoRecord.noAnnotations() : model.files().annotations(a),
                        a == null ? null : model.files().file(a));
            default:
                FileRecord file = doc().files.get(id.key);
                if (file == null)
                    return null;
                Attachment f = file.isDeleted() ? null : stored(file);
                return new SyncRecord(file, null, f == null ? null : model.files().file(f));
        }
    }

    /** The server has the record. It stops waiting only when it has not changed since the sent version was put together. */
    void didSave(SyncRecord sent) {
        SyncRecord now = record(sent.id());
        if (now != null && now.record.version().equals(sent.record.version()))
            notePending(sent.id(), false);
        model.commitMarked(false);
    }

    // ---------------------------------------------------------------- what came

    /** Does a record that came need the photo or the file itself? A photo that is here never changes; a file only when its content has another revision. */
    boolean needsAsset(LogbookRecord r) {
        if (r.isDeleted())
            return false;
        if (r instanceof PhotoRecord)
            return stored((PhotoRecord) r) == null;
        if (r instanceof FileRecord) {
            FileRecord remote = (FileRecord) r;
            FileRecord local = doc().files.get(remote.key());
            return stored(remote) == null || local == null || remote.revision.isAfter(local.revision);
        }
        return false;
    }

    /** Merges the records that came with those of this device; whatever this device has on top is marked to be sent back. */
    void apply(List<SyncRecord> records) {
        final List<SyncRecord> sorted = new ArrayList<>(records);
        Collections.sort(sorted, new Comparator<SyncRecord>() {
            public int compare(SyncRecord a, SyncRecord b) {
                return a.id().compareTo(b.id());
            }
        });
        model.batch(new Runnable() {
            public void run() {
                for (SyncRecord r : sorted) {
                    doc().clock.observe(r.record.version());
                    if (r.record instanceof StationRecord)
                        applyStation((StationRecord) r.record);
                    else if (r.record instanceof PhotoRecord)
                        applyPhoto((PhotoRecord) r.record, r.annotations, r.asset);
                    else if (r.record instanceof FileRecord)
                        applyFile((FileRecord) r.record, r.asset);
                }
            }
        });
    }

    /** The merged record is sent back only when it has something that the one that came has not (the server is up to date otherwise). */
    private void settle(SyncId id, boolean sameAsRemote) {
        notePending(id, !sameAsRemote);
        model.commitMarked(!sameAsRemote);
    }

    private boolean isInList(StationRecord s) {
        GameRecord g = s.game.value == null ? null : doc().games.get(s.game.value);
        return g == null || g.isDeleted();
    }

    private void applyStation(StationRecord remote) {
        StationRecord local = doc().stations.get(remote.id);
        StationRecord merged = local == null ? remote : local.merged(remote);
        // A checkpoint of the team that is in the list of the person here (returned from the archive) belongs to the game.
        if (!game.equals(merged.game.value) && isInList(merged)) {
            merged = merged.copy();
            merged.game = new Stamped<>(game, model.newStamp());
        }
        doc().stations.put(remote.id, merged);
        settle(remote.syncId(), merged.equals(remote));
        if (local != null && !local.isDeleted() && merged.isDeleted()) {
            model.cancelLookup(remote.id);
            model.releaseFiles(Collections.singletonList(remote.id));
        }
    }

    /** Is the checkpoint deleted (as far as this device knows)? A photo or a file of a deleted checkpoint is deleted too. */
    private boolean stationIsDeleted(String id) {
        StationRecord s = doc().stations.get(id);
        return s != null && s.isDeleted();
    }

    private void applyPhoto(PhotoRecord remote, Map<String, Object> remoteAnnotations, File asset) {
        PhotoRecord local = doc().photos.get(remote.key());
        Attachment photo = stored(remote);
        Map<String, Object> localAnnotations = photo == null ? PhotoRecord.noAnnotations() : model.files().annotations(photo);
        PhotoRecord.Drawn merged = new PhotoRecord.Drawn(remote, remoteAnnotations);
        if (local != null)
            merged = PhotoRecord.merge(new PhotoRecord.Drawn(local, localAnnotations), merged);
        PhotoRecord record = merged.record;
        Map<String, Object> annotations = merged.annotations;
        if (!record.isDeleted() && stationIsDeleted(record.stationId)) {
            record = record.copy();
            record.deleted = model.newStamp();
        }
        doc().photos.put(record.key(), record);
        if (record.isDeleted()) {
            removeQuietly(photo);
            annotations = PhotoRecord.noAnnotations();
        } else {
            if (photo == null && asset != null) {
                String name = AttachmentStore.photoName(Long.parseLong(record.stampName()), record.extension());
                insertQuietly(record.stationId, record.stampName() + Attachment.PHOTO_SUFFIX, name, asset);
                photo = stored(record);
            }
            if (photo != null && !annotations.equals(localAnnotations))
                model.files().setAnnotations(photo, annotations);
        }
        settle(record.syncId(), record.equals(remote) && annotations.equals(remoteAnnotations));
    }

    /**
     * A file: its data are merged like the others and of its content the newer revision holds. This version never changes a
     * file, so unlike on iOS there is never a local content that the others do not have and that should be kept aside.
     */
    private void applyFile(FileRecord remote, File asset) {
        FileRecord local = doc().files.get(remote.key());
        Attachment file = stored(remote);
        FileRecord merged = (local == null ? remote : local).copy();
        if (local != null) {
            merged.added = SyncStamp.min(local.added, remote.added);
            merged.deleted = SyncStamp.max(local.deleted, remote.deleted);
            merged.revision = SyncStamp.max(local.revision, remote.revision);
        }
        if (!merged.isDeleted() && stationIsDeleted(remote.stationId))
            merged.deleted = model.newStamp();
        doc().files.put(merged.key(), merged);
        if (merged.isDeleted()) {
            removeQuietly(file);
        } else if (file == null) {
            if (asset != null)
                insertQuietly(remote.stationId, remote.folder, remote.name, asset);
        } else if (asset != null && local != null && remote.revision.isAfter(local.revision)) {
            try {
                model.files().replaceContents(file, asset);
            } catch (IOException e) {
                // The older content stays; the newer one is taken from the server with the next change of the file.
            }
        }
        settle(merged.syncId(), merged.equals(remote));
    }

    private void removeQuietly(final Attachment a) {
        if (a == null)
            return;
        model.files().quietly(new Runnable() {
            public void run() {
                model.files().remove(a);
            }
        });
    }

    private void insertQuietly(String station, String folder, String name, File asset) {
        try {
            model.files().insert(station, folder, name, asset);
        } catch (IOException e) {
            // The record stays without its file, like when the server does not have the file.
        }
    }
}
