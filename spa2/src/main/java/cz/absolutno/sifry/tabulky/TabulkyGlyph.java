package cz.absolutno.sifry.tabulky;

import cz.absolutno.sifry.common.vector.VectorGlyph;

import static cz.absolutno.sifry.common.vector.VectorGlyph.circle;
import static cz.absolutno.sifry.common.vector.VectorGlyph.line;
import static cz.absolutno.sifry.common.vector.VectorGlyph.number;
import static cz.absolutno.sifry.common.vector.VectorGlyph.rect;

/** The graphic characters of the tables (black on white) for SVG. */
public final class TabulkyGlyph {

    private static final String STYLE = "fill=\"none\" stroke=\"#000\" stroke-linecap=\"round\"";
    private static final String SOLID = "fill=\"#000\" stroke=\"none\"";

    private TabulkyGlyph() {
    }

    /** The large cross: the walls by the column and the row; {@code z} is the place of the dot, or their count. */
    public static VectorGlyph large(int x, int y, int z, boolean alt) {
        final double w = 45, h = 30;
        StringBuilder dots = new StringBuilder();
        if (alt)
            for (int i = 0; i < z; i++)
                dots.append(circle(w / 2 + w / 4 * (i + (1 - z) / 2.), h / 2, w / 18, SOLID));
        else
            dots.append(circle(w / 2 + w / 6 * (z - 1), h / 2, w / 18, SOLID));
        return glyph(w, h, 0, walls(x >= 1, x <= 1, y >= 1, y <= 1, w, h, w / 6), dots.toString());
    }

    /** The small cross: a field of the 3×3 grid, or of the slanted one ({@code yq} = 1), with a dot if {@code xq} = 1. */
    public static VectorGlyph small(int x, int y, int xq, int yq) {
        final double w = 30, h = 30;
        if (yq != 1)
            return glyph(w, h, 0, walls(x >= 0, x <= 0, y >= 0, y <= 0, w, h, w / 4), xq == 1 ? circle(w / 2, h / 2, h / 16, SOLID) : "");
        int angle = x == -1 && y == 1 ? 90 : x == 1 && y == 1 ? 180 : x == 1 && y == -1 ? 270 : 0;
        return glyph(w, h, 0, "", "<g transform=\"rotate(" + angle + " " + number(w / 2) + " " + number(h / 2) + ")\"><path d=\""
                + line(w / 2, h * 3 / 4, w * 3 / 16, h / 4) + line(w / 2, h * 3 / 4, w * 13 / 16, h / 4) + "\"/>"
                + (xq == 1 ? circle(w / 2, h * 3 / 8, h / 16, SOLID) : "") + "</g>");
    }

    /** The square: the frame of the whole table, or of its middle 3×3, and the marked field. */
    public static VectorGlyph square(int x, int y, boolean alt) {
        final double w = 30, h = 30;
        return glyph(w, h, 5, "", (alt ? rect(w / 5, h / 5, w * 3 / 5, h * 3 / 5, "") : rect(0.5, 0.5, w - 1, h - 1, ""))
                + rect(w * x / 5, h * y / 5, w / 5, h / 5, SOLID));
    }

    private static String walls(boolean left, boolean right, boolean top, boolean bottom, double w, double h, double inset) {
        double end = w - inset;
        return (left ? line(inset, h / 4, inset, h * 3 / 4) : "") + (right ? line(end, h / 4, end, h * 3 / 4) : "")
                + (top ? line(inset, h / 4, end, h / 4) : "") + (bottom ? line(inset, h * 3 / 4, end, h * 3 / 4) : "");
    }

    private static VectorGlyph glyph(double w, double h, double side, String lines, String rest) {
        return new VectorGlyph(w, h, side, STYLE, (lines.isEmpty() ? "" : "<path d=\"" + lines + "\"/>") + rest);
    }

}
