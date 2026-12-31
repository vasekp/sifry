package cz.absolutno.sifry.braille;

import cz.absolutno.sifry.common.vector.VectorGlyph;

/** The cell of {@link BrailleTView} for SVG. */
public final class BrailleGlyph {

    private BrailleGlyph() {
    }

    public static VectorGlyph vector(int value) {
        final double w = 20, h = 30;
        StringBuilder dots = new StringBuilder();
        for (int ix = 0; ix < 6; ix++)
            dots.append(VectorGlyph.circle(((ix / 3) * 2 - 1) * h / 6 + w / 2, (ix % 3) * h / 3 + h / 6, h / 10,
                    (value & (1 << ix)) != 0 ? "fill=\"#000\"" : ""));
        return new VectorGlyph(w, h, 5, "fill=\"none\" stroke=\"#000\" stroke-width=\"0.7\"", dots.toString());
    }

}
