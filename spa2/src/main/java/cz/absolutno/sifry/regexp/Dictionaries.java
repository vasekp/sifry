package cz.absolutno.sifry.regexp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.net.URL;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;

/** Android side of the dictionaries: the one shared {@link DictionaryLibrary} and the choice of the dictionary. */
public final class Dictionaries {

    private static DictionaryLibrary library;
    private static String debugSourceUrl;

    private Dictionaries() {
    }

    /** The state of the downloaded dictionaries, shared by the whole app (main thread only). */
    public static synchronized DictionaryLibrary library() {
        if (library == null) {
            Context context = App.getContext();
            final Handler handler = new Handler(Looper.getMainLooper());
            Executor main = new Executor() {
                @Override
                public void execute(Runnable command) {
                    handler.post(command);
                }
            };
            Executor background = Executors.newSingleThreadExecutor(r -> {
                Thread thread = new Thread(r, "dictionary-verify");
                thread.setDaemon(true);
                return thread;
            });
            // noBackupFilesDir: the dictionary can always be downloaded again, so it stays out of backups.
            DictionaryStore store = new DictionaryStore(new File(context.getNoBackupFilesDir(), "dictionaries"));
            library = new DictionaryLibrary(store, DownloadableDictionary.ALL, main, background,
                    d -> new URL(debugSourceUrl != null ? debugSourceUrl : d.url));
        }
        return library;
    }

    /**
     * Debug builds only (the caller checks): downloads the dictionary from another address, for trying the download
     * against a local server.
     */
    public static synchronized void setDebugSourceUrl(String url) {
        debugSourceUrl = url;
    }

    /** Name of the dictionary chosen in the settings ({@code cs.canon}), or the default for the language. */
    public static String selectedName(Context context) {
        String name = "";
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        if (sp != null)
            name = sp.getString("pref_re_dictionary", name);
        if (name.length() == 0)
            name = context.getString(R.string.pref_re_dictionary_default);
        return name;
    }

    /**
     * What the native searching code opens: {@code raw/en.canon} for a dictionary bundled as an asset, the absolute
     * path of the file for a downloaded one, or an empty string when the dictionary has still to be downloaded.
     */
    public static String sourceFor(String name) {
        DownloadableDictionary d = DownloadableDictionary.named(name);
        if (d == null)
            return "raw/" + name;
        File file = library().installedFile(d);
        return file != null ? file.getAbsolutePath() : "";
    }

}
