package cz.absolutno.sifry.kody;

import java.util.Arrays;

/**
 * A finished code as modules without a border: {@code true} = dark. A barcode has a single row, which is stretched when it
 * is drawn.
 */
final class CodeDrawing {

    final int columns, rows;
    private final boolean[] dark;
    /** The height of a row in the widths of a module. */
    final int rowHeight;
    /** The light border without which a reader does not find the code. */
    final int quiet;
    /** What is really written in the code (with the added check digit and so on). */
    final String content;

    CodeDrawing(int columns, int rows, boolean[] dark, int rowHeight, int quiet, String content) {
        if (dark.length != columns * rows)
            throw new IllegalArgumentException(dark.length + " modules");
        this.columns = columns;
        this.rows = rows;
        this.dark = dark;
        this.rowHeight = rowHeight;
        this.quiet = quiet;
        this.content = content;
    }

    /** A barcode; its height follows its length, so that a short one is not low and a long one is not huge. */
    static CodeDrawing bars(boolean[] bars, int quiet, String content) {
        return new CodeDrawing(bars.length, 1, bars, Math.min(Math.max(bars.length / 2, 30), 70), quiet, content);
    }

    boolean isDark(int column, int row) {
        return dark[row * columns + column];
    }

    /** The size with the border, in modules. */
    int width() {
        return columns + 2 * quiet;
    }

    int height() {
        return rows * rowHeight + 2 * quiet;
    }

    /** How many pixels a module takes for the longer side to have about {@code side} of them: always a whole number. */
    int scale(int side) {
        return Math.max(side / Math.max(width(), height()), 1);
    }

    /** The picture of {@code width() * scale} × {@code height() * scale} pixels, in rows. */
    int[] pixels(int scale, int darkColor, int lightColor) {
        int w = width() * scale, h = height() * scale;
        int[] out = new int[w * h];
        Arrays.fill(out, lightColor);
        for (int row = 0; row < rows; row++) {
            int top = (quiet + row * rowHeight) * scale, first = top * w;
            for (int column = 0; column < columns; column++)
                if (isDark(column, row)) {
                    int x = first + (quiet + column) * scale;
                    Arrays.fill(out, x, x + scale, darkColor);
                }
            for (int y = top + 1; y < top + rowHeight * scale; y++)
                System.arraycopy(out, first, out, y * w, w);
        }
        return out;
    }

    /**
     * The picture as a vector: its unit is a module, {@code scale} only tells how large it is shown at first. Dark modules
     * next to each other are one rectangle and all of them are in one path, so that no gaps are seen when it is enlarged.
     */
    String svg(int scale) {
        int w = width(), h = height();
        StringBuilder path = new StringBuilder();
        for (int row = 0; row < rows; row++)
            for (int column = 0; column < columns; column++) {
                if (!isDark(column, row))
                    continue;
                int start = column;
                while (column < columns && isDark(column, row))
                    column++;
                path.append('M').append(quiet + start).append(' ').append(quiet + row * rowHeight)
                        .append('h').append(column - start).append('v').append(rowHeight).append("h-").append(column - start).append('z');
            }
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + w * scale + "\" height=\"" + h * scale
                + "\" viewBox=\"0 0 " + w + " " + h + "\" shape-rendering=\"crispEdges\">\n"
                + "<path fill=\"#fff\" d=\"M0 0h" + w + "v" + h + "h-" + w + "z\"/>\n"
                + "<path fill=\"#000\" d=\"" + path + "\"/>\n</svg>\n";
    }

    /** The same code with another border. */
    CodeDrawing framed(int border) {
        return new CodeDrawing(columns, rows, dark, rowHeight, border, content);
    }

    /** A barcode where the given columns {from, to (excluded)} are longer than the others. */
    CodeDrawing lengthened(int[][] longer) {
        final int extra = 6, unit = 2;
        int main = rowHeight / unit, all = main + extra / unit;
        boolean[] cells = new boolean[columns * all];
        for (int row = 0; row < all; row++)
            for (int column = 0; column < columns; column++) {
                boolean on = dark[column];
                if (on && row >= main) {
                    on = false;
                    for (int[] range : longer)
                        on |= column >= range[0] && column < range[1];
                }
                cells[row * columns + column] = on;
            }
        return new CodeDrawing(columns, all, cells, unit, 4, content);
    }
}
