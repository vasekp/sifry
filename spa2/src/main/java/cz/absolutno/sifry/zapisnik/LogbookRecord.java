package cz.absolutno.sifry.zapisnik;

import java.util.Map;

/**
 * One record of the logbook as it is saved and as it is merged with the versions of other devices: a checkpoint, a game of
 * the archive, or the data about a photo or a file.
 *
 * <p>Every field carries the stamp of its last change, so two versions of a record are merged field by field: a remark
 * changed on one device and a code on another both stay; when the same field was changed on both, the newer change
 * holds. A deletion is the stamp {@code deleted} (a tombstone), not a missing record: a device that does not know about
 * it yet would bring the record back. The deletion holds only when it is newer than every other change of the record.
 * Merging does not depend on the order or on repeating: all the devices come to the same result.
 */
interface LogbookRecord {

    SyncId syncId();

    /** The newest stamp in the record: another version of the same record has another one. */
    SyncStamp version();

    boolean isDeleted();

    /** The record in the form shared by the saved file and all the devices (see {@link Wire}). */
    Map<String, Object> toJson();
}
