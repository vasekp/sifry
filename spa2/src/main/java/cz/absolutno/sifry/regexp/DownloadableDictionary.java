package cz.absolutno.sifry.regexp;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * A dictionary the app does not carry in its package but downloads on request: where from, how large it is and how
 * to tell that it arrived complete.
 * <p>
 * The Czech dictionary ({@code cs.canon.gz}) is derived from ispell, which is licensed under the GNU GPL version 2
 * only (no "or later"), so it must not be shipped inside the package. The app downloads it once, with the user's
 * consent, and keeps it on the device ({@link DictionaryStore}). The English dictionary (SCOWL) has a permissive
 * licence and stays bundled.
 */
public final class DownloadableDictionary {

    /** Name as used by the {@code pref_re_dictionary} setting (for example {@code cs.canon}). */
    public final String name;
    /** Where to download it from. */
    public final String url;
    /** Exact size of the file in bytes. */
    public final long size;
    /** SHA-256 of the file (lower-case hexadecimal). A downloaded file that does not match is never used. */
    public final String sha256;

    public DownloadableDictionary(String name, String url, long size, String sha256) {
        this.name = name;
        this.url = url;
        this.size = size;
        this.sha256 = sha256;
    }

    /**
     * Name of the file on the device. The start of the checksum tells versions of a dictionary apart: a different
     * version is a different file, so old content is never used under new expectations.
     */
    public String fileName() {
        return name + "-" + sha256.substring(0, 8) + ".gz";
    }

    /**
     * The Czech dictionary: the file from the original repository (vasekp/sifry) at the fixed revision 4bf9678, so it
     * cannot change under our hands. If the hosting ever changes, only the address needs rewriting; the checksum
     * guards that the file is still the same one.
     */
    public static final DownloadableDictionary CZECH = new DownloadableDictionary(
            "cs.canon",
            "https://raw.githubusercontent.com/vasekp/sifry/4bf96787a08c1249b396c80a1af75c51efd3b80a/spa2/src/main/assets/raw/cs.canon.gz",
            16_963_039L,
            "26c8f61d2482f5b80cdfb53ae8ba809ebd66b604ce0f35f8b03c3fd34a5d9cd0");

    /** All dictionaries that are downloaded. */
    public static final List<DownloadableDictionary> ALL = Collections.singletonList(CZECH);

    /** The downloadable dictionary of this name ({@code cs.canon}), or {@code null} (bundled dictionaries). */
    public static DownloadableDictionary named(String name) {
        for (DownloadableDictionary d : ALL)
            if (d.name.equals(name))
                return d;
        return null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DownloadableDictionary)) return false;
        DownloadableDictionary d = (DownloadableDictionary) o;
        return name.equals(d.name) && url.equals(d.url) && size == d.size && sha256.equals(d.sha256);
    }

    @Override
    public int hashCode() {
        return name.hashCode() * 31 + sha256.hashCode();
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s (%d B)", name, size);
    }

}
