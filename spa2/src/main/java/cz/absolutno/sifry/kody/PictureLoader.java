package cz.absolutno.sifry.kody;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

import cz.absolutno.sifry.common.PictureFiles;

/** Reads the codes from a picture chosen by the person. Not for the main thread. */
final class PictureLoader {

    /** The largest picture that is still searched for small codes: a larger one would take too much memory. */
    private static final int MAX_DETAILS = 4096;
    private static final int STRIP = 64;

    private PictureLoader() {
    }

    /** Null when it is not a picture, or when it cannot be opened. */
    static List<ReadCode> read(Context context, Uri uri) {
        File copy = null;
        try {
            // A copy: it is gone through more than once, and an old system reads the orientation only from a file.
            copy = File.createTempFile("code", null, context.getCacheDir());
            if (!copy(context.getContentResolver(), uri, copy))
                return null;
            return read(copy);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (copy != null)
                //noinspection ResultOfMethodCallIgnored
                copy.delete();
        }
    }

    private static boolean copy(ContentResolver resolver, Uri uri, File to) throws IOException {
        try (InputStream in = resolver.openInputStream(uri); OutputStream out = new FileOutputStream(to)) {
            if (in == null)
                return false;
            byte[] buffer = new byte[64 * 1024];
            for (int n = in.read(buffer); n > 0; n = in.read(buffer))
                out.write(buffer, 0, n);
            return true;
        }
    }

    private static List<ReadCode> read(File file) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        int side = Math.max(options.outWidth, options.outHeight);
        if (side <= 0)
            return null;
        GreyImage picture = load(file, side, CodeReader.MAX_SIDE);
        if (picture == null)
            return null;
        List<ReadCode> found = CodeReader.read(picture);
        if (!found.isEmpty() || side < CodeReader.MAX_SIDE * 5 / 4)
            return found;
        try {
            GreyImage large = load(file, side, MAX_DETAILS);
            return large == null ? found : CodeReader.readDetails(large);
        } catch (OutOfMemoryError e) {
            return found;
        }
    }

    private static GreyImage load(File file, int side, int max) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (side / (2 * options.inSampleSize) >= max)
            options.inSampleSize *= 2;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(), options);
        if (bitmap == null)
            return null;
        int now = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (now > max) {
            Bitmap smaller = Bitmap.createScaledBitmap(bitmap, Math.max(bitmap.getWidth() * max / now, 1), Math.max(bitmap.getHeight() * max / now, 1), true);
            if (smaller != bitmap)
                bitmap.recycle();
            bitmap = smaller;
        }
        GreyImage grey = grey(bitmap);
        bitmap.recycle();
        // Only for the codes to be listed from the top: they are read whichever way they are turned.
        for (int left = (360 - PictureFiles.orientation(file)) % 360; left > 0; left -= 90)
            grey = grey.turnedLeft();
        return grey;
    }

    private static GreyImage grey(Bitmap bitmap) {
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        byte[] out = new byte[w * h];
        int[] strip = new int[w * STRIP];
        for (int y = 0; y < h; y += STRIP) {
            int rows = Math.min(STRIP, h - y);
            bitmap.getPixels(strip, 0, w, 0, y, w, rows);
            GreyImage.convert(strip, w * rows, out, y * w);
        }
        return new GreyImage(w, h, out);
    }
}
