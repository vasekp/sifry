package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The data about a file of a checkpoint that is not a photo. The content travels whole; {@code revision} is the stamp of its
 * last change (the iOS version lets people write into a PDF in place; this one never changes a file).
 */
final class FileRecord implements LogbookRecord {

    final String stationId;
    /** The folder of the file: the time of adding in milliseconds, the same on all the devices. */
    final String folder;
    final String name;
    SyncStamp added;
    SyncStamp revision;
    SyncStamp deleted;

    private FileRecord(String stationId, String folder, String name) {
        this.stationId = stationId;
        this.folder = folder;
        this.name = name;
    }

    FileRecord(String stationId, String folder, String name, SyncStamp added) {
        this(stationId, folder, name);
        this.added = added;
        revision = added;
    }

    FileRecord copy() {
        FileRecord r = new FileRecord(stationId, folder, name);
        r.added = added;
        r.revision = revision;
        r.deleted = deleted;
        return r;
    }

    static String key(String stationId, String folder) {
        return stationId + "/" + folder;
    }

    String key() {
        return key(stationId, folder);
    }

    @Override
    public SyncId syncId() {
        return SyncId.file(key());
    }

    @Override
    public SyncStamp version() {
        return SyncStamp.max(SyncStamp.max(added, revision), deleted);
    }

    @Override
    public boolean isDeleted() {
        return deleted != null && deleted.isAfter(SyncStamp.max(added, revision));
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof FileRecord))
            return false;
        FileRecord o = (FileRecord) other;
        return key().equals(o.key()) && name.equals(o.name) && added.equals(o.added) && revision.equals(o.revision)
                && Objects.equals(deleted, o.deleted);
    }

    @Override
    public int hashCode() {
        return key().hashCode();
    }

    @Override
    public Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stationID", stationId);
        m.put("folder", folder);
        m.put("name", name);
        m.put("added", added.toString());
        m.put("revision", revision.toString());
        if (deleted != null)
            m.put("deleted", deleted.toString());
        return m;
    }

    /** The folder becomes a path on the disk, so anything but digits is refused. */
    static FileRecord fromJson(Map<?, ?> m) throws IOException {
        FileRecord r = new FileRecord(Wire.id(m, "stationID"), Wire.text(m, "folder"), Wire.text(m, "name"));
        if (!AttachmentStore.isStampName(r.folder))
            throw new IOException("Bad folder");
        r.added = Wire.stamp(m, "added");
        r.revision = Wire.stamp(m, "revision");
        r.deleted = Wire.optionalStamp(m, "deleted");
        return r;
    }
}
