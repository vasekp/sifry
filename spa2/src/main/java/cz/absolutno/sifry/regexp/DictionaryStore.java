package cz.absolutno.sifry.regexp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * Files of the downloaded dictionaries on the device: a folder inside the app's no-backup storage (it never goes to
 * a backup, because a dictionary can always be downloaded again). The class has no state but the path, so tests can
 * point it into a temporary folder.
 */
public final class DictionaryStore {

    private static final String PART_PREFIX = "dictionary-";
    private static final String PART_SUFFIX = ".part";

    private final File directory;

    public DictionaryStore(File directory) {
        this.directory = directory;
    }

    public File directory() {
        return directory;
    }

    /** Where a downloaded dictionary lies (the file may not exist yet). */
    public File file(DownloadableDictionary dictionary) {
        return new File(directory, dictionary.fileName());
    }

    /**
     * The finished dictionary, or {@code null}. The file only ever appears by moving it into place after it has been
     * verified, so it is enough that it exists and has the right size.
     */
    public File installedFile(DownloadableDictionary dictionary) {
        File file = file(dictionary);
        return file.isFile() && file.length() == dictionary.size ? file : null;
    }

    /** A new empty file for an unfinished download, in the same folder, so that moving it into place is atomic. */
    public File newPartFile() throws IOException {
        ensureDirectory();
        return File.createTempFile(PART_PREFIX, PART_SUFFIX, directory);
    }

    /**
     * Verifies a downloaded file (size and SHA-256) and moves it into place; otherwise throws
     * {@link DictionaryFailure.Kind#CORRUPTED}. Reads the whole file, so it must not run on the main thread.
     */
    public void install(File downloaded, DownloadableDictionary dictionary) throws DictionaryFailure {
        try {
            if (downloaded.length() != dictionary.size || !sha256(downloaded).equals(dictionary.sha256))
                throw DictionaryFailure.corrupted();
            ensureDirectory();
            File target = file(dictionary);
            if (target.exists() && !target.delete())
                throw DictionaryFailure.other("Cannot replace " + target.getName());
            if (!downloaded.renameTo(target)) {
                // Different file systems (unusual): copy instead.
                copy(downloaded, target);
                //noinspection ResultOfMethodCallIgnored
                downloaded.delete();
            }
        } catch (IOException e) {
            throw DictionaryFailure.from(e);
        }
    }

    /** Deletes a downloaded dictionary (nothing happens if it is not there). */
    public void remove(DownloadableDictionary dictionary) {
        File file = file(dictionary);
        if (file.exists())
            //noinspection ResultOfMethodCallIgnored
            file.delete();
    }

    /**
     * Deletes older versions of the dictionaries (files of the same dictionary with another checksum in the name) and
     * leftovers of interrupted downloads. Foreign files are left alone.
     */
    public void cleanUp(List<DownloadableDictionary> keeping) {
        String[] names = directory.list();
        if (names == null)
            return;
        for (String name : names) {
            boolean stale = name.startsWith(PART_PREFIX) && name.endsWith(PART_SUFFIX);
            for (DownloadableDictionary d : keeping)
                if (name.startsWith(d.name + "-") && !name.equals(d.fileName()))
                    stale = true;
            if (stale)
                //noinspection ResultOfMethodCallIgnored
                new File(directory, name).delete();
        }
    }

    private void ensureDirectory() throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory())
            throw new IOException("Cannot create " + directory);
    }

    private static void copy(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[1 << 16];
            int n;
            while ((n = in.read(buffer)) > 0)
                out.write(buffer, 0, n);
        }
    }

    /** SHA-256 of a file in blocks (it is not read into memory whole), lower-case hexadecimal. */
    public static String sha256(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[1 << 20];
            int n;
            while ((n = in.read(buffer)) > 0)
                digest.update(buffer, 0, n);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest.digest())
            hex.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
        return hex.toString();
    }

}
