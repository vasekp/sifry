package cz.absolutno.sifry.semafor;

import cz.absolutno.sifry.common.vector.VectorGlyph;

import static cz.absolutno.sifry.common.vector.VectorGlyph.line;
import static cz.absolutno.sifry.common.vector.VectorGlyph.number;

/** The figure of {@link SemaforTView} (black on white) for SVG. */
public final class SemaforGlyph {

    private static final double W = 50, U = W / 7, THICK = W / 10, THIN = 3;

    private SemaforGlyph() {
    }

    public static VectorGlyph vector(SemaforPose pose) {
        if (!pose.valid)
            return new VectorGlyph(W, W, 5, "", "");
        return new VectorGlyph(W, W, 5, "", stick(line(W / 2, W / 2, W / 2, W / 2 + 2 * U - THICK / 2), THICK)
                + VectorGlyph.circle(W / 2, W / 2 - U, THICK / 2, "")
                + arm("translate(" + number(W / 2 - U / 2) + " " + number(W / 2) + ")", pose.s1)
                + arm("translate(" + number(W / 2 + U / 2) + " " + number(W / 2) + ") scale(-1 1)", 8 - pose.s2));
    }

    private static String stick(String path, double width) {
        return "<path d=\"" + path + "\" stroke=\"#000\" stroke-width=\"" + number(width) + "\" stroke-linecap=\"round\"/>";
    }

    /** A flag on a stick; the thin outline is there for the yellow half to be seen on white. */
    private static String arm(String transform, int s) {
        String x = number(s <= 4 ? U : -U);
        return "<g transform=\"" + transform + " rotate(" + 45 * s + ")\">" + stick(line(0, 0, 0, 3 * U - THIN / 2), THIN)
                + "<g stroke=\"#000\" stroke-opacity=\"0.45\" stroke-width=\"" + number(U / 20) + "\">"
                + "<path fill=\"#f00\" d=\"M0 " + number(2 * U) + "L" + x + " " + number(3 * U) + "H0z\"/>"
                + "<path fill=\"#ff0\" d=\"M0 " + number(2 * U) + "L" + x + " " + number(3 * U) + "V" + number(2 * U) + "z\"/></g></g>";
    }

}
