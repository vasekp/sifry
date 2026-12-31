package cz.absolutno.sifry.vlajky;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cz.absolutno.sifry.common.vector.VectorGlyph;

/** The SVG file of a flag as text, for the export of a row of flags. */
public final class FlagSource {

    private static final Pattern ROOT = Pattern.compile("<svg[^>]*>");
    private static final Pattern SIZE = Pattern.compile("\\s(width|height)=\"([0-9.]+)\"");

    private final double w, h;
    /** What is in the {@code <svg>} element, without ids: the same flag may be in the row more than once. */
    private final String shapes;

    public FlagSource(String svg) {
        Matcher root = ROOT.matcher(svg);
        if (!root.find())
            throw new IllegalArgumentException("not an SVG");
        double w = 0, h = 0;
        for (Matcher m = SIZE.matcher(root.group()); m.find(); )
            if (m.group(1).equals("width"))
                w = Double.parseDouble(m.group(2));
            else
                h = Double.parseDouble(m.group(2));
        if (w <= 0 || h <= 0)
            throw new IllegalArgumentException("no size");
        this.w = w;
        this.h = h;
        shapes = svg.substring(root.end(), svg.lastIndexOf("</svg>")).trim().replaceAll(">\\s+<", "><").replaceAll(" id=\"[^\"]*\"", "");
    }

    /**
     * The flag as large as on the screen. No shape reaches over its edge, so nothing has to be clipped (programs do not
     * agree on how to do that).
     */
    public VectorGlyph vector() {
        double s = Math.min(50 / w, 34 / h);
        return new VectorGlyph(w * s, h * s, 5, "", "<g transform=\"scale(" + VectorGlyph.number(s, 1000000) + ")\">" + shapes + "</g>"
                + VectorGlyph.rect(0.25, 0.25, w * s - 0.5, h * s - 0.5,
                "fill=\"none\" stroke=\"#8e8e93\" stroke-opacity=\"0.55\" stroke-width=\"0.5\""));
    }

}
