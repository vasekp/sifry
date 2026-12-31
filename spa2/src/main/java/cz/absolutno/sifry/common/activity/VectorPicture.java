package cz.absolutno.sifry.common.activity;

/** A picture in the SVG format, which can be enlarged without blurring. */
public final class VectorPicture {

    /** The name of the shared file without the extension. */
    public final String name;
    public final String svg;

    public VectorPicture(String name, String svg) {
        this.name = name;
        this.svg = svg;
    }

}
