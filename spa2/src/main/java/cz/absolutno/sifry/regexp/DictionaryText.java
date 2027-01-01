package cz.absolutno.sifry.regexp;

import android.content.Context;
import android.text.format.Formatter;

import cz.absolutno.sifry.R;

/** Texts around downloading a dictionary. */
final class DictionaryText {

    private DictionaryText() {
    }

    /** Size in bytes as "17 MB" (format by the system). */
    static String size(Context context, long bytes) {
        return Formatter.formatShortFileSize(context, bytes);
    }

    static String message(Context context, DictionaryFailure failure) {
        switch (failure.kind) {
            case OFFLINE:
                return context.getString(R.string.tDictErrOffline);
            case HTTP:
                return context.getString(R.string.tDictErrHttp, failure.code);
            case CORRUPTED:
                return context.getString(R.string.tDictErrCorrupt);
            case NO_SPACE:
                return context.getString(R.string.tDictErrSpace);
            default:
                return context.getString(R.string.tDictErrOther, failure.text);
        }
    }

    /** "Downloading… 3 MB of 17 MB" */
    static String progress(Context context, DictionaryLibrary.State state) {
        long expected = Math.max(state.expected, 1);
        return context.getString(R.string.tDictDownloading,
                size(context, Math.min(state.received, expected)), size(context, expected));
    }

}
