package cz.absolutno.sifry.zapisnik;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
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

/**
 * The files of the checkpoints, kept in the private folder of the app, each checkpoint in a subfolder named by its id
 * and each file in a subfolder of its own:
 *
 * <pre>files/ZapisnikFiles/&lt;checkpoint id&gt;/&lt;time of adding in ms&gt;[p]/&lt;original name&gt;</pre>
 *
 * The folder of a photo ends with a {@code p}. The store is separate from the list of the checkpoints
 * ({@code zapisnik.json} knows only the stamps of the files), so archiving a checkpoint moves only its record and the
 * files go on being found by the same id. A file is copied unchanged; the original that the person picked is never
 * changed or deleted. What people drew over a photo in the iOS version lies next to it in {@code .annotations.json}.
 *
 * <p>A file is first copied into a folder {@code <time>.part} and, once complete, put in place by renaming the folder
 * ({@link #prepare}, {@link #copy}, {@link #commit}), so an interrupted copy never leaves a half-copied file in the
 * list; the leftovers are cleaned when the checkpoint is first read. The class is used from the main thread, except
 * for {@link #copy}, which may run in the background.
 */
public final class AttachmentStore {

    /** The suffix of the folder in which a file is still being copied. */
    public static final String PART_SUFFIX = ".part";

    /** An addition in progress: the file is being written into {@link #file}. */
    public static final class Pending {
        public final String stationId;
        public final String folder;
        public final String name;
        final File partDirectory;
        final File finalDirectory;

        Pending(String stationId, String folder, String name, File partDirectory, File finalDirectory) {
            this.stationId = stationId;
            this.folder = folder;
            this.name = name;
            this.partDirectory = partDirectory;
            this.finalDirectory = finalDirectory;
        }

        /** Where the file is to be written (the folder is created by {@link #makeDirectory}). */
        public File file() {
            return new File(partDirectory, name);
        }

        /** Creates the folder for {@link #file}; false when it cannot be created. */
        public boolean makeDirectory() {
            return partDirectory.isDirectory() || partDirectory.mkdirs();
        }
    }

    /** Learns about every change that a person made (not about those that came from another device, see {@link #quietly}). */
    interface Observer {
        void added(Attachment a);

        void removed(Attachment a);

        void removedAll(Collection<String> stations);
    }

    /** The annotations of a photo: a hidden file in its folder, so it goes away with the photo. */
    private static final String ANNOTATIONS_FILE = ".annotations.json";

    private final File root;
    private final Map<String, List<Attachment>> cache = new HashMap<>();
    private final Set<String> checked = new HashSet<>();
    private long lastStamp;
    private Observer observer;
    private int quiet;

    /** The folder {@code root} is created with the first file. */
    public AttachmentStore(File root) {
        this.root = root;
    }

    void setObserver(Observer observer) {
        this.observer = observer;
    }

    /** Makes the changes without telling the observer (they came from another device). */
    void quietly(Runnable changes) {
        quiet++;
        try {
            changes.run();
        } finally {
            quiet--;
        }
    }

    private boolean isObserved() {
        return observer != null && quiet == 0;
    }

    // ---------------------------------------------------------------- reading

    /** The files of a checkpoint in the order they were added. */
    public List<Attachment> files(String station) {
        List<Attachment> cached = cache.get(station);
        if (cached != null)
            return cached;
        List<Attachment> list = scan(station);
        cache.put(station, list);
        return list;
    }

    public int count(String station) {
        return files(station).size();
    }

    /** The number of the files of all the given checkpoints together. */
    public int totalCount(Collection<String> stations) {
        int total = 0;
        for (String s : stations)
            total += count(s);
        return total;
    }

    public File file(Attachment a) {
        return new File(new File(directory(a.stationId), a.folder), a.name);
    }

    /** The file of a checkpoint in the given folder, or null. */
    Attachment find(String station, String folder) {
        for (Attachment a : files(station))
            if (a.folder.equals(folder))
                return a;
        return null;
    }

    // ---------------------------------------------------------------- adding

    /**
     * The first step of adding: chooses the name of the folder (always greater than those of all the files of the
     * checkpoint so far, even when the clock was put back) and the cleaned name of the file. The files of the
     * checkpoint are read first, so the leftovers of interrupted copies that are cleaned never belong to the
     * addition in progress.
     */
    public Pending prepare(String station, String name, String fallbackName, long now) {
        File dir = directory(station);
        String clean = cleanFileName(name, fallbackName);
        String folder = nextFolderName(files(station), now);
        if (isImageName(clean)) {
            // The extension is a part of the name of the photo on the other devices: always in small letters.
            int dot = clean.lastIndexOf('.');
            clean = clean.substring(0, dot) + clean.substring(dot).toLowerCase(Locale.ROOT);
            folder += Attachment.PHOTO_SUFFIX;
        }
        return new Pending(station, folder, clean, new File(dir, folder + PART_SUFFIX), new File(dir, folder));
    }

    /**
     * The second step: copies the source into the folder of the addition in progress. It does not touch the state of
     * the store, so it may run in the background.
     */
    public static void copy(InputStream in, Pending pending) throws IOException {
        if (!pending.makeDirectory())
            throw new IOException("Cannot create " + pending.partDirectory);
        boolean ok = false;
        try (OutputStream out = new FileOutputStream(pending.file())) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0)
                out.write(buffer, 0, n);
            ok = true;
        } finally {
            if (!ok)
                deleteRecursively(pending.partDirectory);
        }
    }

    /** The third step: puts the finished folder in place (renames it) and adds the file to the list of the checkpoint. */
    public Attachment commit(Pending pending) throws IOException {
        File written = pending.file();
        if (!written.isFile() || !pending.partDirectory.renameTo(pending.finalDirectory)) {
            discard(pending);
            throw new IOException("Cannot put " + pending.name + " in place");
        }
        Attachment a = new Attachment(pending.stationId, pending.folder, pending.name,
                new File(pending.finalDirectory, pending.name).length());
        List<Attachment> list = new ArrayList<>(files(pending.stationId));
        list.add(a);
        sort(list);
        cache.put(pending.stationId, list);
        if (isObserved())
            observer.added(a);
        return a;
    }

    /** Drops an addition in progress (it failed, or the checkpoint vanished meanwhile), and the empty folder it would leave. */
    public void discard(Pending pending) {
        deleteRecursively(pending.partDirectory);
        removeIfEmpty(directory(pending.stationId));
    }

    // ---------------------------------------------------------------- files from other devices

    /**
     * Puts a file that came from another device into the given folder (it is the same on all the devices). The source is
     * moved. An existing file is not overwritten. The observer is not told.
     */
    Attachment insert(final String station, String folder, String name, File source) throws IOException {
        if (!isFolderName(folder))
            throw new IOException("Bad folder");
        Attachment existing = find(station, folder);
        if (existing != null)
            return existing;
        File dir = directory(station);
        final Pending pending = new Pending(station, folder, cleanFileName(name, "soubor"),
                new File(dir, folder + PART_SUFFIX), new File(dir, folder));
        deleteRecursively(pending.partDirectory);
        if (!pending.makeDirectory())
            throw new IOException("Cannot create " + pending.partDirectory);
        moveOrCopy(source, pending.file());
        final IOException[] failure = {null};
        final Attachment[] result = {null};
        quietly(new Runnable() {
            public void run() {
                try {
                    result[0] = commit(pending);
                } catch (IOException e) {
                    failure[0] = e;
                }
            }
        });
        if (failure[0] != null)
            throw failure[0];
        return result[0];
    }

    /** Replaces the content of a file by a newer one from another device; the file keeps its place and name. */
    void replaceContents(Attachment a, File source) throws IOException {
        File target = file(a);
        File staging = new File(target.getParentFile(), ".sync-" + System.nanoTime());
        try {
            moveOrCopy(source, staging);
            if (!staging.renameTo(target))
                throw new IOException("Cannot replace " + a.name);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            staging.delete();
        }
        List<Attachment> list = new ArrayList<>();
        for (Attachment x : files(a.stationId))
            list.add(x.equals(a) ? new Attachment(a.stationId, a.folder, a.name, target.length()) : x);
        cache.put(a.stationId, list);
    }

    private static void moveOrCopy(File source, File target) throws IOException {
        if (source.renameTo(target))
            return;
        try (InputStream in = new FileInputStream(source); OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0)
                out.write(buffer, 0, n);
        }
    }

    private File annotationsFile(Attachment photo) {
        return new File(new File(directory(photo.stationId), photo.folder), ANNOTATIONS_FILE);
    }

    /** What was drawn over the photo in the iOS version (see {@link PhotoRecord}). */
    Map<String, Object> annotations(Attachment photo) {
        File f = annotationsFile(photo);
        try {
            return f.isFile() ? PhotoRecord.readAnnotations(Json.parse(Json.readText(f))) : PhotoRecord.noAnnotations();
        } catch (IOException e) {
            return PhotoRecord.noAnnotations();
        }
    }

    void setAnnotations(Attachment photo, Map<String, Object> annotations) {
        File f = annotationsFile(photo);
        if (PhotoRecord.isEmpty(annotations))
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        else
            Json.writeFile(f, annotations);
    }

    /**
     * Photos added before photos were told apart by the name of their folder get the mark of a photo. Used once, when the
     * logbook of the older format is taken over; an interrupted run is finished by the next one.
     */
    void markPhotos(String station) {
        for (Attachment a : files(station)) {
            if (a.isPhoto() || !a.isImage())
                continue;
            File dir = directory(station);
            int dot = a.name.lastIndexOf('.');
            String lower = a.name.substring(0, dot) + a.name.substring(dot).toLowerCase(Locale.ROOT);
            File folder = new File(dir, a.folder);
            if (!lower.equals(a.name))
                //noinspection ResultOfMethodCallIgnored
                new File(folder, a.name).renameTo(new File(folder, lower));
            //noinspection ResultOfMethodCallIgnored
            folder.renameTo(new File(dir, a.folder + Attachment.PHOTO_SUFFIX));
        }
        cache.remove(station);
    }

    // ---------------------------------------------------------------- deleting

    public void remove(Attachment a) {
        File dir = directory(a.stationId);
        deleteRecursively(new File(dir, a.folder));
        List<Attachment> list = new ArrayList<>(files(a.stationId));
        list.remove(a);
        cache.put(a.stationId, list);
        if (list.isEmpty())
            removeIfEmpty(dir);
        if (isObserved())
            observer.removed(a);
    }

    /** Deletes all the files of the given checkpoints; the files of the others stay. */
    public void removeAll(Collection<String> stations) {
        for (String s : stations) {
            deleteRecursively(directory(s));
            cache.put(s, new ArrayList<Attachment>());
        }
        if (!stations.isEmpty() && isObserved())
            observer.removedAll(stations);
    }

    public void removeAll(String station) {
        removeAll(Collections.singletonList(station));
    }

    // ---------------------------------------------------------------- names

    /**
     * The name of a file for the store: the characters that make trouble in file systems are replaced by a hyphen, the
     * edges of the name are rid of blanks and dots, a too long name is shortened, and the extension stays. An empty
     * name becomes {@code fallback}.
     */
    public static String cleanFileName(String name, String fallback) {
        String n = name == null ? "" : name;
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        if (slash >= 0)
            n = n.substring(slash + 1);
        int dot = n.lastIndexOf('.');
        String base = dot < 0 ? n : n.substring(0, dot);
        StringBuilder ext = new StringBuilder();
        if (dot >= 0) {
            for (char c : n.substring(dot + 1).toCharArray())
                if (Character.isLetterOrDigit(c))
                    ext.append(c);
        }
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            boolean bad = c < 0x20 || c == 0x7f || "/\\:*?\"<>|".indexOf(c) >= 0;
            clean.append(bad ? '-' : c);
        }
        String b = trimEdges(clean.toString());
        if (b.length() > 80)
            b = trimEdges(b.substring(0, 80));
        if (b.isEmpty())
            b = fallback;
        if (ext.length() > 16)
            ext.setLength(16);
        return ext.length() == 0 ? b : b + "." + ext;
    }

    private static String trimEdges(String s) {
        int start = 0, end = s.length();
        while (start < end && (Character.isWhitespace(s.charAt(start)) || s.charAt(start) == '.'))
            start++;
        while (end > start && (Character.isWhitespace(s.charAt(end - 1)) || s.charAt(end - 1) == '.'))
            end--;
        return s.substring(start, end);
    }

    /** The name of a photo that has none of its own (from the camera, or from another device). */
    static String photoName(long takenAt, String extension) {
        return "Foto " + new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(new Date(takenAt)) + "." + extension;
    }

    private static final List<String> IMAGE_EXTENSIONS = Arrays.asList(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif");

    /** A picture by its extension. */
    public static boolean isImageName(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 && IMAGE_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    // ---------------------------------------------------------------- internals

    /**
     * The folder of a checkpoint. The first versions wrote the ids in small letters; since the synchronization they are in
     * capital letters as on iOS, and an older folder is renamed when it is first needed.
     */
    private File directory(String station) {
        File dir = new File(root, station);
        if (checked.add(station) && !dir.exists()) {
            File old = new File(root, station.toLowerCase(Locale.ROOT));
            if (old.isDirectory())
                //noinspection ResultOfMethodCallIgnored
                old.renameTo(dir);
        }
        return dir;
    }

    /** Reads the files of a checkpoint from the disk; the leftovers of interrupted copies ({@code *.part}) are deleted. */
    private List<Attachment> scan(String station) {
        List<Attachment> found = new ArrayList<>();
        File dir = directory(station);
        String[] entries = dir.list();
        if (entries == null)
            return found;
        for (String entry : entries) {
            File folder = new File(dir, entry);
            if (entry.endsWith(PART_SUFFIX)) {
                deleteRecursively(folder);
                continue;
            }
            if (!isFolderName(entry) || !folder.isDirectory())
                continue;
            String[] names = folder.list();
            if (names == null)
                continue;
            Arrays.sort(names);
            for (String name : names) {
                if (name.startsWith("."))
                    continue;
                found.add(new Attachment(station, entry, name, new File(folder, name).length()));
                break;
            }
        }
        sort(found);
        return found;
    }

    private static void sort(List<Attachment> list) {
        Collections.sort(list, new Comparator<Attachment>() {
            public int compare(Attachment a, Attachment b) {
                int c = Long.compare(a.addedAt(), b.addedAt());
                return c != 0 ? c : a.folder.compareTo(b.folder);
            }
        });
    }

    /** The folder of a file: the time of adding and perhaps the mark of a photo; the folders of the work in progress and hidden files of the system are not. */
    static boolean isFolderName(String name) {
        return isStampName(name.endsWith(Attachment.PHOTO_SUFFIX)
                ? name.substring(0, name.length() - Attachment.PHOTO_SUFFIX.length()) : name);
    }

    /** The time of adding: digits only. */
    static boolean isStampName(String name) {
        if (name.isEmpty() || name.length() > 18)
            return false;
        for (int i = 0; i < name.length(); i++)
            if (name.charAt(i) < '0' || name.charAt(i) > '9')
                return false;
        return true;
    }

    /** The name of the folder of a new file: the time in milliseconds, always greater than those of all the files so far and than the previous one prepared in this run (even when not in place yet). */
    private String nextFolderName(List<Attachment> existing, long now) {
        long newest = 0;
        for (Attachment a : existing)
            newest = Math.max(newest, a.addedAt());
        long stamp = Math.max(now, Math.max(lastStamp + 1, newest + 1));
        lastStamp = stamp;
        return String.valueOf(stamp);
    }

    /** Deletes the folder only when it is empty (another addition in progress must not vanish). */
    private static void removeIfEmpty(File dir) {
        String[] entries = dir.list();
        if (entries != null && entries.length == 0)
            //noinspection ResultOfMethodCallIgnored
            dir.delete();
    }

    static void deleteRecursively(File f) {
        File[] children = f.listFiles();
        if (children != null)
            for (File c : children)
                deleteRecursively(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
