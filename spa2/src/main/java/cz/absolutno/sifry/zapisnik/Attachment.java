package cz.absolutno.sifry.zapisnik;

import java.util.Locale;

/**
 * One file of a checkpoint (a photo, a PDF, a recording, a video, anything). It lies in a folder of its own named by
 * the time of adding and keeps its original name, so that it is shown and shared under that name. A photo is just a
 * file for the person (the list shows a preview of it), so photos and other files are counted together.
 */
public final class Attachment {

    /** The end of the name of the folder of a photo. */
    public static final String PHOTO_SUFFIX = "p";

    /** The {@link Checkpoint#id} of the checkpoint the file belongs to. */
    public final String stationId;
    /**
     * The name of the folder of the file: the time of adding in milliseconds, unique within the checkpoint; it sorts the
     * files by adding. A photo has {@link #PHOTO_SUFFIX} behind the number: the synchronization keeps photos apart from
     * other files, and a photo and a file of another device may have been added in the same millisecond.
     */
    public final String folder;
    /** The name of the file with the extension (cleaned of the characters that make trouble, see {@link AttachmentStore#cleanFileName}). */
    public final String name;
    /** The size in bytes; -1 when it is not known. */
    public final long size;

    public Attachment(String stationId, String folder, String name, long size) {
        this.stationId = stationId;
        this.folder = folder;
        this.name = name;
        this.size = size;
    }

    public String extension() {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    public String baseName() {
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? name : name.substring(0, dot);
    }

    /** Whether the file is a photo for the synchronization (see {@link #folder}). */
    public boolean isPhoto() {
        return folder.endsWith(PHOTO_SUFFIX);
    }

    /** The time of adding as a text: the folder without the mark of a photo. */
    public String stampName() {
        return isPhoto() ? folder.substring(0, folder.length() - PHOTO_SUFFIX.length()) : folder;
    }

    /** The time when the file was added (milliseconds since 1970). */
    public long addedAt() {
        try {
            return Long.parseLong(stampName());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The extension in capital letters ("PDF"); empty for a file without an extension. */
    public String kindLabel() {
        return extension().toUpperCase(Locale.ROOT);
    }

    /** Whether the file is a picture the app can show as a preview (decided by the extension). */
    public boolean isImage() {
        return AttachmentStore.isImageName(name);
    }

    /** The key of the file in the memory of the previews (the content may be replaced by a newer one from another device). */
    public String key() {
        return stationId + "/" + folder + "/" + size;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Attachment))
            return false;
        Attachment a = (Attachment) o;
        return stationId.equals(a.stationId) && folder.equals(a.folder);
    }

    @Override
    public int hashCode() {
        return stationId.hashCode() * 31 + folder.hashCode();
    }
}
