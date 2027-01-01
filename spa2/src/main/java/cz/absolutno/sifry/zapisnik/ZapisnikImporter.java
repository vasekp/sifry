package cz.absolutno.sifry.zapisnik;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

/**
 * Puts the files that the person chose (from the camera, the gallery or the documents) into the store of the
 * checkpoint. The copying takes a while (a video), so it runs in the background and does not depend on the screen:
 * the person may leave the detail meanwhile. The state of the store is touched only on the main thread
 * ({@link AttachmentStore#prepare} before the copy, {@link AttachmentStore#commit} after it); the screens learn about
 * the progress as about every other change, through {@link ZapisnikModel#filesChanged()}, and ask
 * {@link #isBusy(String)}.
 */
final class ZapisnikImporter {

    /** Where the camera writes the photo until it is taken over (outside the store, which cleans its leftovers). */
    static final String CAMERA_FOLDER = "ZapisnikCamera";

    private static ZapisnikImporter shared;

    static synchronized ZapisnikImporter shared() {
        if (shared == null)
            shared = new ZapisnikImporter();
        return shared;
    }

    /** One file to take over. */
    private abstract static class Source {
        /** The name of the file for the store (may be empty: then the fallback is used). */
        abstract String name() throws IOException;

        abstract InputStream open() throws IOException;

        /** Called when the copy is over (a temporary file is deleted). */
        void finished() {
        }
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    /** The numbers of the files being taken over, by the id of the checkpoint (read and written on the main thread). */
    private final Map<String, Integer> running = new HashMap<>();

    private ZapisnikImporter() {
    }

    /** Whether files are being copied into the checkpoint. */
    boolean isBusy(String stationId) {
        Integer n = running.get(stationId);
        return n != null && n > 0;
    }

    /** The file where the camera is to write a photo (the folder is created). */
    static File cameraFile(Context context) throws IOException {
        File dir = new File(context.getFilesDir(), CAMERA_FOLDER);
        if (!dir.isDirectory() && !dir.mkdirs())
            throw new IOException("Cannot create " + dir);
        return new File(dir, java.util.UUID.randomUUID() + ".jpg");
    }

    /** Takes over the photo that the camera has written into {@code file}. */
    void importCameraPhoto(final File file, String stationId) {
        final String name = AttachmentStore.photoName(System.currentTimeMillis(), "jpg");
        enqueue(stationId, new Source() {
            String name() {
                return name;
            }

            InputStream open() throws IOException {
                return new FileInputStream(file);
            }

            @Override
            void finished() {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        });
    }

    /** Takes over the files chosen in the gallery or among the documents. */
    void importUris(final Context context, String stationId, List<Uri> uris) {
        final ContentResolver resolver = context.getApplicationContext().getContentResolver();
        for (final Uri uri : uris) {
            enqueue(stationId, new Source() {
                String name() {
                    return displayName(resolver, uri);
                }

                InputStream open() throws IOException {
                    InputStream in = resolver.openInputStream(uri);
                    if (in == null)
                        throw new IOException("No data: " + uri);
                    return in;
                }
            });
        }
    }

    // ---------------------------------------------------------------- the work

    private void enqueue(final String stationId, final Source source) {
        running.put(stationId, (running.containsKey(stationId) ? running.get(stationId) : 0) + 1);
        executor.execute(new Runnable() {
            public void run() {
                boolean ok = false;
                try {
                    ok = importOne(stationId, source);
                } catch (Exception e) {
                    ok = false;
                } finally {
                    source.finished();
                    final boolean success = ok;
                    main.post(new Runnable() {
                        public void run() {
                            int left = running.get(stationId) - 1;
                            if (left > 0)
                                running.put(stationId, left);
                            else
                                running.remove(stationId);
                            if (!success)
                                Utils.toast(R.string.tZFileAddFailed);
                            ZapisnikModel.shared().filesChanged();
                        }
                    });
                }
            }
        });
    }

    /** The whole work on one file; false when it did not succeed. */
    private boolean importOne(final String stationId, Source source) throws Exception {
        final ZapisnikModel model = ZapisnikModel.shared();
        final AttachmentStore store = model.files();
        final String fallback = cz.absolutno.sifry.App.getContext().getString(R.string.tZFileDefaultName);
        String name;
        try {
            name = source.name();
        } catch (IOException e) {
            name = "";
        }
        final String chosen = name == null ? "" : name;
        final AttachmentStore.Pending pending = onMain(new Callable<AttachmentStore.Pending>() {
            public AttachmentStore.Pending call() {
                if (model.station(stationId) == null)
                    return null; // the checkpoint was deleted meanwhile
                return store.prepare(stationId, chosen, fallback, System.currentTimeMillis());
            }
        });
        if (pending == null)
            return true;
        try (InputStream in = source.open()) {
            AttachmentStore.copy(in, pending);
        } catch (Exception e) {
            onMain(new Callable<Void>() {
                public Void call() {
                    store.discard(pending);
                    return null;
                }
            });
            return false;
        }
        return onMain(new Callable<Boolean>() {
            public Boolean call() {
                if (model.station(stationId) == null) {
                    store.discard(pending); // deleted during the copying
                    return true;
                }
                try {
                    store.commit(pending);
                    return true;
                } catch (IOException e) {
                    return false;
                }
            }
        });
    }

    /** Runs something on the main thread and waits for the result (from a background thread). */
    private <T> T onMain(Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        main.post(task);
        return task.get();
    }

    // ---------------------------------------------------------------- names

    /** The name of the file as the provider gives it, with the extension completed from the type when it is missing. */
    static String displayName(ContentResolver resolver, Uri uri) {
        String name = null;
        Cursor cursor = null;
        try {
            cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0))
                name = cursor.getString(0);
        } catch (RuntimeException e) {
            // the provider does not tell
        } finally {
            if (cursor != null)
                cursor.close();
        }
        if (name == null || name.trim().isEmpty())
            name = uri.getLastPathSegment();
        if (name == null)
            name = "";
        if (name.lastIndexOf('.') <= 0) {
            String type = resolver.getType(uri);
            String extension = type == null ? null : MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
            if (extension != null && !name.isEmpty())
                name = name + "." + extension;
        }
        return name;
    }
}
