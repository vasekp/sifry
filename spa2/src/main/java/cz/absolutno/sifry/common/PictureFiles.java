package cz.absolutno.sifry.common;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.ExifInterface;

import java.io.File;
import java.io.IOException;

/** Photos are often stored on their side, with a note how to turn them. */
public final class PictureFiles {

    private PictureFiles() {
    }

    /** By how many degrees the picture has to be turned to the right. */
    public static int orientation(File file) {
        try {
            ExifInterface exif = new ExifInterface(file.getPath());
            switch (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** The original is let go when it is not the result. */
    public static Bitmap turned(Bitmap bitmap, int degrees) {
        if (degrees == 0)
            return bitmap;
        Matrix m = new Matrix();
        m.postRotate(degrees);
        Bitmap turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
        if (turned != bitmap)
            bitmap.recycle();
        return turned;
    }
}
