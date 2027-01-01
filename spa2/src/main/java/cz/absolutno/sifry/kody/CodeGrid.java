package cz.absolutno.sifry.kody;

import com.google.zxing.common.BitMatrix;

import java.util.ArrayList;
import java.util.List;

/**
 * Straightening of a code that lies obliquely or is small: the library is not good at reading an Aztec or a Data Matrix code
 * then. The smallest rectangle around the dark places is found, and the modules are read from it for the sizes that fit best.
 */
final class CodeGrid {

    private static final int[] AZTEC = {15, 19, 23, 27, 31, 37, 41, 45, 49, 53, 57, 61, 67, 71, 75, 79, 83, 87, 91, 95, 101};
    /** {columns, rows} */
    private static final int[][] DATA_MATRIX = {
            {10, 10}, {12, 12}, {14, 14}, {16, 16}, {18, 18}, {20, 20}, {22, 22}, {24, 24}, {26, 26}, {32, 32}, {36, 36}, {40, 40}, {44, 44},
            {48, 48}, {52, 52}, {64, 64}, {72, 72}, {80, 80}, {88, 88}, {96, 96}, {104, 104}, {120, 120}, {132, 132}, {144, 144},
            {18, 8}, {32, 8}, {26, 12}, {36, 12}, {36, 16}, {48, 16},
    };
    /** How many of the sizes that fit best are tried, how many lines tell how well a size fits, the least pixels of a module. */
    private static final int BEST = 3, LINES = 8;
    private static final double MIN_MODULE = 1.8;

    private final BitMatrix image;
    /** The corner of the rectangle, and its sides as vectors. */
    private double x0, y0, ax, ay, bx, by;
    private double width, height;
    private boolean oblique;

    private CodeGrid(BitMatrix image) {
        this.image = image;
    }

    /** Null when there is nothing dark, or when it cannot be a code by its shape. */
    static CodeGrid of(BitMatrix image) {
        CodeGrid grid = new CodeGrid(image);
        return grid.findRectangle() ? grid : null;
    }

    private boolean findRectangle() {
        int h = image.getHeight(), w = image.getWidth(), count = 0;
        int[] xs = new int[4 * h], ys = new int[4 * h];
        for (int y = 0; y < h; y++) {
            int first = 0, last = w - 1;
            while (first < w && !image.get(first, y))
                first++;
            if (first == w)
                continue;
            while (!image.get(last, y))
                last--;
            for (int k = 0; k < 4; k++) { // the corners of the pixels, not their middles
                xs[count] = k < 2 ? first : last + 1;
                ys[count++] = y + k % 2;
            }
        }
        if (count == 0)
            return false;
        double best = Double.MAX_VALUE, angle = 0;
        double[] e = new double[4];
        for (int degrees = 0; degrees < 90; degrees++) {
            extent(xs, ys, count, Math.toRadians(degrees), e);
            double area = (e[1] - e[0]) * (e[3] - e[2]);
            if (area < best) {
                best = area;
                angle = degrees;
            }
        }
        for (double step = 0.5; step > 0.1; step /= 2)
            for (int sign = -1; sign <= 1; sign += 2) {
                extent(xs, ys, count, Math.toRadians(angle + sign * step), e);
                double area = (e[1] - e[0]) * (e[3] - e[2]);
                if (area < best) {
                    best = area;
                    angle += sign * step;
                }
            }
        oblique = angle > 3 && angle < 87;
        double a = Math.toRadians(angle), cos = Math.cos(a), sin = Math.sin(a);
        extent(xs, ys, count, a, e);
        width = e[1] - e[0];
        height = e[3] - e[2];
        x0 = cos * e[0] - sin * e[2];
        y0 = sin * e[0] + cos * e[2];
        ax = cos * width;
        ay = sin * width;
        bx = -sin * height;
        by = cos * height;
        return Math.min(width, height) >= 8 * MIN_MODULE && Math.max(width, height) <= 5 * Math.min(width, height);
    }

    /** {from, to along the direction, from, to across it} */
    private static void extent(int[] xs, int[] ys, int count, double angle, double[] out) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        out[0] = out[2] = Double.MAX_VALUE;
        out[1] = out[3] = -Double.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            double u = cos * xs[i] + sin * ys[i], v = cos * ys[i] - sin * xs[i];
            out[0] = Math.min(out[0], u);
            out[1] = Math.max(out[1], u);
            out[2] = Math.min(out[2], v);
            out[3] = Math.max(out[3], v);
        }
    }

    /** The place in the rectangle, from 0 to 1 along both sides. */
    private boolean isDark(double u, double v) {
        int x = (int) (x0 + ax * u + bx * v), y = (int) (y0 + ay * u + by * v);
        return x >= 0 && y >= 0 && x < image.getWidth() && y < image.getHeight() && image.get(x, y);
    }

    /** For which part of the modules in some of the lines the whole module has the same colour. */
    private double fit(int columns, int rows) {
        int same = 0, all = 0;
        for (int i = 0; i < 2 * LINES; i++) {
            boolean across = i % 2 == 0;
            int along = across ? columns : rows, lines = across ? rows : columns;
            double line = ((i / 2 * lines) / LINES + 0.5) / lines;
            for (int k = 0; k < along; k++) {
                int dark = 0;
                for (int part = 0; part < 3; part++) {
                    double at = (k + 0.2 + 0.3 * part) / along;
                    if (across ? isDark(at, line) : isDark(line, at))
                        dark++;
                }
                if (dark % 3 == 0)
                    same++;
                all++;
            }
        }
        return same / (double) all;
    }

    private BitMatrix read(int columns, int rows) {
        BitMatrix out = new BitMatrix(columns, rows);
        for (int row = 0; row < rows; row++)
            for (int column = 0; column < columns; column++) {
                int dark = 0;
                for (int k = 0; k < 5; k++) // the middle and four places around it
                    if (isDark((column + 0.5 + (k == 1 ? 0.2 : k == 2 ? -0.2 : 0)) / columns, (row + 0.5 + (k == 3 ? 0.2 : k == 4 ? -0.2 : 0)) / rows))
                        dark++;
                if (dark > 2)
                    out.set(column, row);
            }
        return out;
    }

    private List<int[]> bestSizes(List<int[]> sizes) {
        List<int[]> best = new ArrayList<>();
        List<Double> fits = new ArrayList<>();
        for (int[] size : sizes) {
            if (width < size[0] * MIN_MODULE || height < size[1] * MIN_MODULE || Math.abs(width * size[1] / (height * size[0]) - 1) > 0.15)
                continue;
            double fit = fit(size[0], size[1]);
            int at = 0;
            while (at < best.size() && fits.get(at) >= fit)
                at++;
            best.add(at, size);
            fits.add(at, fit);
        }
        return best.size() > BEST ? best.subList(0, BEST) : best;
    }

    /** What may be a Data Matrix, turned to have the solid sides on the left and at the bottom. */
    List<BitMatrix> dataMatrix() {
        List<int[]> sizes = new ArrayList<>();
        for (int[] size : DATA_MATRIX) {
            sizes.add(size);
            if (size[0] != size[1])
                sizes.add(new int[]{size[1], size[0]});
        }
        List<BitMatrix> found = new ArrayList<>();
        for (int[] size : bestSizes(sizes)) {
            BitMatrix grid = read(size[0], size[1]);
            for (int turn = 0; turn < 4; turn++) {
                if (hasSolidSides(grid))
                    found.add(grid);
                grid = turned(grid);
            }
        }
        return found;
    }

    private static boolean hasSolidSides(BitMatrix grid) {
        int w = grid.getWidth(), h = grid.getHeight(), light = 0;
        for (int y = 0; y < h; y++)
            if (!grid.get(0, y))
                light++;
        for (int x = 0; x < w; x++)
            if (!grid.get(x, h - 1))
                light++;
        return light * 8 <= w + h;
    }

    /** The whole of it as a straight picture with a border, for the codes with bars; null when it lies straight already. */
    GreyImage straight() {
        if (!oblique)
            return null;
        int w = (int) Math.round(width), h = (int) Math.round(height), border = Math.max(w, h) / 7;
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                pixels[y * w + x] = isDark((x + 0.5) / w, (y + 0.5) / h) ? 0xFF000000 : 0xFFFFFFFF;
        return GreyImage.ofColors(pixels, w, h).framed(border);
    }

    private static BitMatrix turned(BitMatrix grid) {
        BitMatrix out = new BitMatrix(grid.getHeight(), grid.getWidth());
        for (int y = 0; y < grid.getHeight(); y++)
            for (int x = 0; x < grid.getWidth(); x++)
                if (grid.get(x, y))
                    out.set(y, grid.getWidth() - 1 - x);
        return out;
    }

    /** What may be an Aztec code, as clean pictures for the library. */
    List<BitMatrix> aztec() {
        List<int[]> sizes = new ArrayList<>();
        for (int size : AZTEC)
            sizes.add(new int[]{size, size});
        List<BitMatrix> found = new ArrayList<>();
        for (int[] size : bestSizes(sizes)) {
            BitMatrix grid = read(size[0], size[1]);
            if (hasRings(grid))
                found.add(enlarged(grid));
        }
        return found;
    }

    private static boolean hasRings(BitMatrix grid) {
        int middle = grid.getWidth() / 2, wrong = 0;
        for (int y = -4; y <= 4; y++)
            for (int x = -4; x <= 4; x++)
                if (grid.get(middle + x, middle + y) != (Math.max(Math.abs(x), Math.abs(y)) % 2 == 0))
                    wrong++;
        return wrong <= 6;
    }

    private static BitMatrix enlarged(BitMatrix grid) {
        final int times = 4, border = 4;
        BitMatrix out = new BitMatrix((grid.getWidth() + 2 * border) * times);
        for (int y = 0; y < grid.getHeight(); y++)
            for (int x = 0; x < grid.getWidth(); x++)
                if (grid.get(x, y))
                    out.setRegion((x + border) * times, (y + border) * times, times, times);
        return out;
    }
}
