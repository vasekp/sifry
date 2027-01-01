package cz.absolutno.sifry.kody;

import com.google.zxing.LuminanceSource;

import java.util.Arrays;

/** A picture in shades of grey, as the reader of codes needs it. */
final class GreyImage {

    final int width, height;
    private final byte[] pixels;

    GreyImage(int width, int height, byte[] pixels) {
        if (pixels.length != width * height)
            throw new IllegalArgumentException(pixels.length + " pixels");
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    /** Transparent places are white. */
    static GreyImage ofColors(int[] argb, int width, int height) {
        byte[] out = new byte[width * height];
        convert(argb, out.length, out, 0);
        return new GreyImage(width, height, out);
    }

    /** The first {@code count} colours into {@code out} from the place {@code at}. */
    static void convert(int[] argb, int count, byte[] out, int at) {
        for (int i = 0; i < count; i++) {
            int c = argb[i], alpha = c >>> 24;
            int light = ((c >> 16 & 0xFF) * 77 + (c >> 8 & 0xFF) * 150 + (c & 0xFF) * 29) >> 8;
            out[at + i] = (byte) (alpha == 255 ? light : (light * alpha + 255 * (255 - alpha)) / 255);
        }
    }

    /**
     * A part of a frame of the camera (the brightness comes first in {@code data}), turned to the right by {@code turn}
     * degrees, so that it is as the person sees it. The part is around the middle, at most {@code side} pixels each way.
     */
    static GreyImage ofFrame(byte[] data, int width, int height, int side, int turn) {
        int w = Math.min(side, width), h = Math.min(side, height), left = (width - w) / 2, top = (height - h) / 2;
        byte[] out = new byte[w * h];
        for (int y = 0; y < h; y++)
            System.arraycopy(data, (top + y) * width + left, out, y * w, w);
        GreyImage picture = new GreyImage(w, h, out);
        for (int left90 = (360 - turn) % 360; left90 > 0; left90 -= 90)
            picture = picture.turnedLeft();
        return picture;
    }

    GreyImage inverted() {
        byte[] out = new byte[pixels.length];
        for (int i = 0; i < out.length; i++)
            out[i] = (byte) ~pixels[i];
        return new GreyImage(width, height, out);
    }

    GreyImage mirrored() {
        byte[] out = new byte[pixels.length];
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                out[y * width + x] = pixels[y * width + width - 1 - x];
        return new GreyImage(width, height, out);
    }

    GreyImage turnedLeft() {
        byte[] out = new byte[pixels.length];
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                out[(width - 1 - x) * height + y] = pixels[y * width + x];
        return new GreyImage(height, width, out);
    }

    /** Half the size, each pixel from four. */
    GreyImage half() {
        int w = width / 2, h = height / 2;
        byte[] out = new byte[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = 2 * y * width + 2 * x;
                out[y * w + x] = (byte) (((pixels[i] & 0xFF) + (pixels[i + 1] & 0xFF) + (pixels[i + width] & 0xFF) + (pixels[i + width + 1] & 0xFF)) / 4);
            }
        return new GreyImage(w, h, out);
    }

    /** Each pixel as a square of {@code times} × {@code times}. */
    GreyImage enlarged(int times) {
        byte[] out = new byte[pixels.length * times * times];
        for (int y = 0; y < height * times; y++)
            for (int x = 0; x < width * times; x++)
                out[y * width * times + x] = pixels[y / times * width + x / times];
        return new GreyImage(width * times, height * times, out);
    }

    /** With a white border around. */
    GreyImage framed(int border) {
        int w = width + 2 * border;
        byte[] out = new byte[w * (height + 2 * border)];
        Arrays.fill(out, (byte) 0xFF);
        for (int y = 0; y < height; y++)
            System.arraycopy(pixels, y * width, out, (y + border) * w + border, width);
        return new GreyImage(w, height + 2 * border, out);
    }

    GreyImage part(int left, int top, int w, int h) {
        byte[] out = new byte[w * h];
        for (int y = 0; y < h; y++)
            System.arraycopy(pixels, (top + y) * width + left, out, y * w, w);
        return new GreyImage(w, h, out);
    }

    /** For the library; unlike its own sources it can be both cropped and turned. */
    LuminanceSource source() {
        return new Source(this);
    }

    private static final class Source extends LuminanceSource {
        private final GreyImage image;

        Source(GreyImage image) {
            super(image.width, image.height);
            this.image = image;
        }

        @Override
        public byte[] getRow(int y, byte[] row) {
            byte[] out = row == null || row.length < image.width ? new byte[image.width] : row;
            System.arraycopy(image.pixels, y * image.width, out, 0, image.width);
            return out;
        }

        @Override
        public byte[] getMatrix() {
            return image.pixels;
        }

        @Override
        public boolean isCropSupported() {
            return true;
        }

        @Override
        public LuminanceSource crop(int left, int top, int width, int height) {
            return new Source(image.part(left, top, width, height));
        }

        @Override
        public boolean isRotateSupported() {
            return true;
        }

        @Override
        public LuminanceSource rotateCounterClockwise() {
            return new Source(image.turnedLeft());
        }
    }
}
