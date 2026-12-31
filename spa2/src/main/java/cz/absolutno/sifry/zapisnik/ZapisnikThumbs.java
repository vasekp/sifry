package cz.absolutno.sifry.zapisnik;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import cz.absolutno.sifry.common.PictureFiles;

/**
 * The small pictures of the photos in the list of files. They are decoded in the background at a reduced size (the
 * photos are of many megapixels) and turned by the orientation the camera wrote down; the decoded ones are kept in a
 * small cache.
 */
final class ZapisnikThumbs {

    private static final int CACHE_BYTES = 4 * 1024 * 1024;

    private static ZapisnikThumbs shared;

    static synchronized ZapisnikThumbs shared() {
        if (shared == null)
            shared = new ZapisnikThumbs();
        return shared;
    }

    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());

    private ZapisnikThumbs() {
    }

    /**
     * Puts the picture of {@code file} into the view as soon as it is ready (the view is cleared meanwhile). The key
     * belongs to the file; the view is tagged with it so that a view that was reused for another file is not given a
     * picture that came late.
     */
    void load(final ImageView view, final String key, final File file, final int sizePx) {
        view.setTag(key);
        Bitmap cached = cache.get(key);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageDrawable(null);
        executor.execute(new Runnable() {
            public void run() {
                final Bitmap bitmap = decode(file, sizePx);
                if (bitmap == null)
                    return;
                cache.put(key, bitmap);
                main.post(new Runnable() {
                    public void run() {
                        if (key.equals(view.getTag()))
                            view.setImageBitmap(bitmap);
                    }
                });
            }
        });
    }

    static Bitmap decode(File file, int sizePx) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0)
            return null;
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx)
            sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(), options);
        if (bitmap == null)
            return null;
        return PictureFiles.turned(bitmap, PictureFiles.orientation(file));
    }
}
