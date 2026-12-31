package cz.absolutno.sifry.regexp;

import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

/**
 * State of the downloaded dictionaries across the whole app: whether they are on the device, how far the download
 * has got and why it failed. A download goes on even when the user closes the settings or the component; the
 * screens only watch this state ({@link Listener}). A file gets into the dictionary folder only after its size and
 * SHA-256 have been verified ({@link DictionaryStore#install}), so an unfinished or damaged dictionary is never used.
 * <p>
 * All methods are to be called from one thread (the main one) and the listeners are called there too: every change
 * of state is carried out by the {@code main} executor, which the background threads use to report back.
 */
public final class DictionaryLibrary {

    public enum Kind {NOT_INSTALLED, DOWNLOADING, VERIFYING, INSTALLED, FAILED}

    /** State of one dictionary. */
    public static final class State {
        public final Kind kind;
        /** Bytes received so far (for {@link Kind#DOWNLOADING}). */
        public final long received;
        /** Expected size (for {@link Kind#DOWNLOADING}). */
        public final long expected;
        /** Why it failed (for {@link Kind#FAILED}). */
        public final DictionaryFailure failure;

        State(Kind kind, long received, long expected, DictionaryFailure failure) {
            this.kind = kind;
            this.received = received;
            this.expected = expected;
            this.failure = failure;
        }

        static final State NOT_INSTALLED = new State(Kind.NOT_INSTALLED, 0, 0, null);
        static final State VERIFYING = new State(Kind.VERIFYING, 0, 0, null);
        static final State INSTALLED = new State(Kind.INSTALLED, 0, 0, null);

        static State downloading(long received, long expected) {
            return new State(Kind.DOWNLOADING, received, expected, null);
        }

        static State failed(DictionaryFailure failure) {
            return new State(Kind.FAILED, 0, 0, failure);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof State)) return false;
            State s = (State) o;
            return kind == s.kind && received == s.received && expected == s.expected
                    && (failure == null ? s.failure == null : failure.equals(s.failure));
        }

        @Override
        public int hashCode() {
            return kind.hashCode() * 31 + (int) received;
        }

        @Override
        public String toString() {
            return kind + (kind == Kind.DOWNLOADING ? " " + received + "/" + expected : "")
                    + (failure != null ? " " + failure : "");
        }
    }

    public interface Listener {
        void onDictionaryStateChanged(DownloadableDictionary dictionary, State state);
    }

    /** Where a dictionary is downloaded from (tests and the debug build can redirect it). */
    public interface UrlSource {
        URL urlFor(DownloadableDictionary dictionary) throws MalformedURLException;
    }

    private final DictionaryStore store;
    private final List<DownloadableDictionary> dictionaries;
    private final Executor main;
    private final Executor background;
    private final UrlSource urls;
    private final Map<String, State> states = new HashMap<>();
    private final Map<String, FileDownload> transfers = new HashMap<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    /**
     * @param store      where the dictionaries are kept
     * @param main       runs the changes of state (the main thread of the app)
     * @param background runs the checking of a downloaded file
     * @param urls       where from the dictionaries are downloaded
     */
    public DictionaryLibrary(DictionaryStore store, List<DownloadableDictionary> dictionaries, Executor main,
                             Executor background, UrlSource urls) {
        this.store = store;
        this.dictionaries = dictionaries;
        this.main = main;
        this.background = background;
        this.urls = urls;
        store.cleanUp(dictionaries);
        for (DownloadableDictionary d : dictionaries)
            states.put(d.name, store.installedFile(d) == null ? State.NOT_INSTALLED : State.INSTALLED);
    }

    // Queries

    public State state(DownloadableDictionary dictionary) {
        State s = states.get(dictionary.name);
        return s != null ? s : State.NOT_INSTALLED;
    }

    /** The finished dictionary file, or {@code null} when it is not on the device (yet). */
    public File installedFile(DownloadableDictionary dictionary) {
        return state(dictionary).kind == Kind.INSTALLED ? store.installedFile(dictionary) : null;
    }

    /**
     * The dictionary of this name ({@code cs.canon}) that has to be downloaded first, because it is not in the
     * package and not yet on the device. Otherwise {@code null}.
     */
    public DownloadableDictionary pendingDownload(String name) {
        for (DownloadableDictionary d : dictionaries)
            if (d.name.equals(name))
                return state(d).kind != Kind.INSTALLED ? d : null;
        return null;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    // Control

    /** Starts the download (from rest or after a failure); nothing happens when it is running or done. */
    public void start(final DownloadableDictionary dictionary) {
        switch (state(dictionary).kind) {
            case DOWNLOADING:
            case VERIFYING:
            case INSTALLED:
                return;
            default:
                break;
        }
        final File part;
        final URL url;
        try {
            url = urls.urlFor(dictionary);
            part = store.newPartFile();
        } catch (IOException e) { // includes MalformedURLException
            set(dictionary, State.failed(DictionaryFailure.from(e)));
            return;
        }
        set(dictionary, State.downloading(0, dictionary.size));
        FileDownload transfer = new FileDownload(url, part, new FileDownload.Listener() {
            @Override
            public void onProgress(final long received, final long expected) {
                main.execute(() -> update(dictionary, received, expected));
            }

            @Override
            public void onFinished(final File file, final DictionaryFailure failure) {
                main.execute(() -> downloaded(dictionary, file, failure));
            }
        });
        transfers.put(dictionary.name, transfer);
        transfer.start();
    }

    /** Interrupts a running download; once the downloaded file is being checked it cannot be interrupted. */
    public void cancel(DownloadableDictionary dictionary) {
        if (state(dictionary).kind != Kind.DOWNLOADING)
            return;
        FileDownload transfer = transfers.remove(dictionary.name);
        if (transfer != null)
            transfer.cancel();
        set(dictionary, State.NOT_INSTALLED);
    }

    /** Deletes a downloaded dictionary from the device. */
    public void remove(DownloadableDictionary dictionary) {
        if (state(dictionary).kind != Kind.INSTALLED)
            return;
        store.remove(dictionary);
        set(dictionary, State.NOT_INSTALLED);
    }

    // Progress of the download

    private void update(DownloadableDictionary dictionary, long received, long expected) {
        // A report may arrive after the download has finished or been cancelled; that changes nothing.
        if (state(dictionary).kind != Kind.DOWNLOADING)
            return;
        set(dictionary, State.downloading(received, expected > 0 ? expected : dictionary.size));
    }

    private void downloaded(final DownloadableDictionary dictionary, final File file, DictionaryFailure failure) {
        transfers.remove(dictionary.name);
        if (state(dictionary).kind != Kind.DOWNLOADING) {
            if (file != null)
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            return;
        }
        if (failure != null) {
            set(dictionary, State.failed(failure));
            return;
        }
        set(dictionary, State.VERIFYING);
        background.execute(() -> {
            DictionaryFailure problem = null;
            try {
                store.install(file, dictionary);
            } catch (DictionaryFailure e) {
                problem = e;
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            } catch (RuntimeException e) {
                problem = DictionaryFailure.from(e);
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            final DictionaryFailure result = problem;
            main.execute(() -> set(dictionary, result == null ? State.INSTALLED : State.failed(result)));
        });
    }

    private void set(DownloadableDictionary dictionary, State state) {
        states.put(dictionary.name, state);
        for (Listener l : listeners)
            l.onDictionaryStateChanged(dictionary, state);
    }

}
