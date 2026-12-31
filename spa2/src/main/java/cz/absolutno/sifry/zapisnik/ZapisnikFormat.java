package cz.absolutno.sifry.zapisnik;

import android.content.Context;
import android.text.format.Formatter;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import cz.absolutno.sifry.R;

/** Texts of the logbook that are put together from numbers, dates and names. */
final class ZapisnikFormat {

    private ZapisnikFormat() {
    }

    static Locale locale() {
        return Locale.getDefault();
    }

    static TimeZone timeZone() {
        return TimeZone.getDefault();
    }

    /** A count in the right form of the language ("1 stanoviště", "2 stanoviště", "5 stanovišť"). */
    static String count(Context c, int plurals, int n) {
        return c.getResources().getQuantityString(plurals, n, n);
    }

    /** The sentence for the confirmation of a deletion about the files that go with it; null when there are none. */
    static String deletionNote(Context c, int files, boolean all) {
        if (files <= 0)
            return null;
        return c.getString(all ? R.string.tZDelFilesAll : R.string.tZDelFilesOne) + " (" + files + ")";
    }

    /** The date without the time ("10. 12. 2026"), by the language of the app. */
    static String mediumDate(long ms) {
        return DateFormat.getDateInstance(DateFormat.MEDIUM, locale()).format(new Date(ms));
    }

    /** The name of a checkpoint as the person sees it (an empty one is "(bez názvu)"). */
    static String displayName(Context c, Checkpoint cp) {
        return cp.nazev.trim().isEmpty() ? c.getString(R.string.tZNoName) : cp.nazev;
    }

    /** "5 stanovišť · 3 soubory" under a game in the archive. */
    static String gameSummary(Context c, ArchivedGame game, int files) {
        String text = count(c, R.plurals.tZArcStations, game.stations.size());
        if (files > 0)
            text += " · " + count(c, R.plurals.tZArcFiles, files);
        return text;
    }

    static String fileSize(Context c, long bytes) {
        return Formatter.formatShortFileSize(c, Math.max(0, bytes));
    }
}
