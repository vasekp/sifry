package cz.absolutno.sifry.common.vector;

import java.util.List;

/**
 * A graphic character as a piece of SVG; its coordinates and size are the ones in which it is drawn on the screen (dp).
 */
public final class VectorGlyph {

    /** The border around the whole row. */
    private static final double MARGIN = 4;
    /** How many times larger the row is shown at first. */
    private static final double SCALE = 3;

    private final double width, height;
    /** The gap on both sides of the character. */
    private final double side;
    /** The attributes shared by all shapes of the character. */
    private final String style;
    private final String shapes;

    public VectorGlyph(double width, double height, double side, String style, String shapes) {
        this.width = width;
        this.height = height;
        this.side = side;
        this.style = style;
        this.shapes = shapes;
    }

    /** The characters side by side on white. Each has a group of its own, so that it can be moved in a graphics editor. */
    public static String row(List<VectorGlyph> glyphs) {
        double tallest = 0;
        for (VectorGlyph glyph : glyphs)
            tallest = Math.max(tallest, glyph.height);
        double x = MARGIN;
        StringBuilder groups = new StringBuilder();
        for (VectorGlyph glyph : glyphs) {
            double y = MARGIN + (tallest - glyph.height) / 2;
            groups.append("<g transform=\"translate(").append(number(x + glyph.side)).append(' ').append(number(y)).append(")\"");
            if (!glyph.style.isEmpty())
                groups.append(' ').append(glyph.style);
            groups.append('>').append(glyph.shapes).append("</g>\n");
            x += glyph.width + 2 * glyph.side;
        }
        double w = x + MARGIN, h = tallest + 2 * MARGIN;
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + number(w * SCALE) + "\" height=\"" + number(h * SCALE)
                + "\" viewBox=\"0 0 " + number(w) + " " + number(h) + "\">\n"
                + "<path fill=\"#fff\" d=\"M0 0h" + number(w) + "v" + number(h) + "h-" + number(w) + "z\"/>\n"
                + groups + "</svg>\n";
    }

    /** The number with three decimal places at most, always with a point. */
    public static String number(double value) {
        return number(value, 1000);
    }

    /** The number rounded to parts of one ({@code unit} is a power of ten). */
    public static String number(double value, int unit) {
        long parts = Math.round(Math.abs(value) * unit);
        StringBuilder text = new StringBuilder().append(parts / unit);
        if (parts % unit != 0) {
            text.append('.').append(String.valueOf(unit + parts % unit).substring(1));
            while (text.charAt(text.length() - 1) == '0')
                text.setLength(text.length() - 1);
        }
        return value < 0 && parts != 0 ? "-" + text : text.toString();
    }

    public static String circle(double x, double y, double r, String attributes) {
        return "<circle cx=\"" + number(x) + "\" cy=\"" + number(y) + "\" r=\"" + number(r) + "\"" + more(attributes) + "/>";
    }

    public static String rect(double x, double y, double w, double h, String attributes) {
        return "<rect x=\"" + number(x) + "\" y=\"" + number(y) + "\" width=\"" + number(w) + "\" height=\"" + number(h) + "\""
                + more(attributes) + "/>";
    }

    /** A line as a part of a path. */
    public static String line(double x1, double y1, double x2, double y2) {
        return "M" + number(x1) + " " + number(y1) + "L" + number(x2) + " " + number(y2);
    }

    private static String more(String attributes) {
        return attributes.isEmpty() ? "" : " " + attributes;
    }

}
