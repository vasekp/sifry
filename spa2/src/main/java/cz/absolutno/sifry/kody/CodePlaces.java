package cz.absolutno.sifry.kody;

import com.google.zxing.common.BitMatrix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Places in a picture where a matrix code may be: patches of dark and light close together, standing apart from the others.
 * The library looks for some kinds only in the middle of a picture, so each place is cut out and given to it.
 */
final class CodePlaces {

    private static final int MAX = 24, BORDER = 4;

    private CodePlaces() {
    }

    /** {left, top, width, height}, the largest first. */
    static List<int[]> find(BitMatrix matrix) {
        int side = Math.max(matrix.getWidth(), matrix.getHeight());
        List<int[]> places = new ArrayList<>();
        find(matrix, Math.max(side / 125, 4), places);
        find(matrix, Math.max(side / 45, 8), places); // the parts of a large code would be far from one another for the first one
        Collections.sort(places, new Comparator<int[]>() {
            public int compare(int[] a, int[] b) {
                return b[2] * b[3] - a[2] * a[3];
            }
        });
        return places.size() > MAX ? places.subList(0, MAX) : places;
    }

    private static void find(BitMatrix matrix, int size, List<int[]> places) {
        int columns = matrix.getWidth() / size, rows = matrix.getHeight() / size;
        boolean[] mixed = new boolean[columns * rows];
        for (int row = 0; row < rows; row++)
            for (int column = 0; column < columns; column++)
                mixed[row * columns + column] = isMixed(matrix, column * size, row * size, size);
        int[] queue = new int[mixed.length];
        for (int start = 0; start < mixed.length; start++) {
            if (!mixed[start])
                continue;
            int left = columns, top = rows, right = 0, bottom = 0, count = 0;
            queue[count++] = start;
            mixed[start] = false;
            for (int i = 0; i < count; i++) {
                int column = queue[i] % columns, row = queue[i] / columns;
                left = Math.min(left, column);
                top = Math.min(top, row);
                right = Math.max(right, column);
                bottom = Math.max(bottom, row);
                for (int r = Math.max(row - 1, 0); r <= Math.min(row + 1, rows - 1); r++)
                    for (int c = Math.max(column - 1, 0); c <= Math.min(column + 1, columns - 1); c++)
                        if (mixed[r * columns + c]) {
                            mixed[r * columns + c] = false;
                            queue[count++] = r * columns + c;
                        }
            }
            int w = right - left + 1, h = bottom - top + 1;
            if (Math.min(w, h) >= 2 && Math.max(w, h) >= 3 && Math.max(w, h) <= 5 * Math.min(w, h))
                places.add(new int[]{left * size, top * size, w * size, h * size});
        }
    }

    private static boolean isMixed(BitMatrix matrix, int left, int top, int size) {
        boolean first = matrix.get(left, top);
        for (int y = top; y < top + size; y++)
            for (int x = left; x < left + size; x++)
                if (matrix.get(x, y) != first)
                    return true;
        return false;
    }

    /** The place with a white border. */
    static BitMatrix cut(BitMatrix matrix, int[] place) {
        BitMatrix cut = new BitMatrix(place[2] + 2 * BORDER, place[3] + 2 * BORDER);
        for (int y = 0; y < place[3]; y++)
            for (int x = 0; x < place[2]; x++)
                if (matrix.get(place[0] + x, place[1] + y))
                    cut.set(BORDER + x, BORDER + y);
        return cut;
    }
}
