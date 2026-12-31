package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One record on the way between devices: the record, the annotations of a photo, and the photo or file itself (the one in
 * the store when it is being sent, a temporary copy when it came). In JSON the content is an object with a single key by the
 * kind ({@code {"station": {…}}}).
 */
final class SyncRecord {

    final LogbookRecord record;
    /** The annotations of a photo; null for the other kinds. */
    final Map<String, Object> annotations;
    final File asset;

    SyncRecord(LogbookRecord record, Map<String, Object> annotations, File asset) {
        this.record = record;
        this.annotations = annotations;
        this.asset = asset;
    }

    SyncRecord withAsset(File file) {
        return new SyncRecord(record, annotations, file);
    }

    SyncId id() {
        return record.syncId();
    }

    /**
     * The form for the server of a team game: all that is in the room belongs to the game, so a checkpoint is sent without
     * its game (no value with the same stamp). The older versions, whose whole list belonged to the team, then show it in
     * the list.
     */
    SyncRecord forTeam() {
        return record instanceof StationRecord ? new SyncRecord(((StationRecord) record).inGame(null), annotations, asset) : this;
    }

    /** The way back: a checkpoint that came from the room belongs to the game, whatever is written in it. */
    SyncRecord fromTeam(String game) {
        return record instanceof StationRecord ? new SyncRecord(((StationRecord) record).inGame(game), annotations, asset) : this;
    }

    /** The content for the other devices. */
    Map<String, Object> payload() {
        Map<String, Object> content = record.toJson();
        if (record instanceof PhotoRecord) {
            Map<String, Object> photo = new LinkedHashMap<>();
            photo.put("record", content);
            photo.put("annotations", annotations);
            content = photo;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(id().kind.text, content);
        return m;
    }

    /**
     * Reads the content that came from another device. The ids become names of folders on the disk, so only UUIDs are
     * accepted.
     */
    static SyncRecord fromPayload(Object payload) throws IOException {
        Map<?, ?> m = Wire.object(payload);
        if (m.containsKey(SyncId.Kind.GAME.text)) {
            GameRecord r = GameRecord.fromJson(Wire.object(m.get(SyncId.Kind.GAME.text)));
            requireUuid(r.id);
            return new SyncRecord(r, null, null);
        }
        if (m.containsKey(SyncId.Kind.STATION.text)) {
            StationRecord r = StationRecord.fromJson(Wire.object(m.get(SyncId.Kind.STATION.text)));
            requireUuid(r.id);
            return new SyncRecord(r, null, null);
        }
        if (m.containsKey(SyncId.Kind.PHOTO.text)) {
            Map<?, ?> photo = Wire.object(m.get(SyncId.Kind.PHOTO.text));
            PhotoRecord r = PhotoRecord.fromJson(Wire.object(photo.get("record")));
            requireUuid(r.stationId);
            return new SyncRecord(r, PhotoRecord.readAnnotations(photo.get("annotations")), null);
        }
        if (m.containsKey(SyncId.Kind.FILE.text)) {
            FileRecord r = FileRecord.fromJson(Wire.object(m.get(SyncId.Kind.FILE.text)));
            requireUuid(r.stationId);
            return new SyncRecord(r, null, null);
        }
        throw new IOException("Unknown kind of a record");
    }

    private static void requireUuid(String id) throws IOException {
        if (!Wire.isUuid(id))
            throw new IOException("Bad id");
    }
}
