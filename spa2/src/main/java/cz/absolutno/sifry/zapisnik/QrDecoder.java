package cz.absolutno.sifry.zapisnik;

import com.google.zxing.Binarizer;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.util.Collections;
import java.util.Map;

/** Finds a QR code in a picture of the camera. */
final class QrDecoder {

    /** A code of a link has 40 to 50 modules on a side: enough for it, and a picture is still read in a while. */
    static final int WANTED_PIXELS = 1280 * 720;
    private static final Map<DecodeHintType, ?> HINTS = Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE);

    private QrDecoder() {
    }

    /**
     * The text of the code, whichever way it is turned; null when there is none. The brightness comes first in {@code data}.
     * There are two ways of telling black from white: one copes with an uneven light, the other with the noise of a dark
     * place. In a picture of half the size the noise, and the patterns a camera sees on a display, get lost. All four are
     * quick, so they are tried one after another.
     */
    static String decode(byte[] data, int width, int height) {
        if (data.length < width * height)
            return null;
        String text = find(data, width, height);
        return text != null ? text : find(half(data, width, height), width / 2, height / 2);
    }

    private static String find(byte[] data, int width, int height) {
        PlanarYUVLuminanceSource picture = new PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false);
        String text = find(new HybridBinarizer(picture));
        return text != null ? text : find(new GlobalHistogramBinarizer(picture));
    }

    private static String find(Binarizer picture) {
        try {
            return new QRCodeReader().decode(new BinaryBitmap(picture), HINTS).getText();
        } catch (ReaderException e) {
            return null;
        } catch (RuntimeException e) {
            return null; // the library fails on some damaged codes in other ways too
        }
    }

    private static byte[] half(byte[] data, int width, int height) {
        int w = width / 2, h = height / 2;
        byte[] small = new byte[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = 2 * y * width + 2 * x;
                small[y * w + x] = (byte) (((data[i] & 0xff) + (data[i + 1] & 0xff) + (data[i + width] & 0xff) + (data[i + width + 1] & 0xff)) / 4);
            }
        return small;
    }
}
