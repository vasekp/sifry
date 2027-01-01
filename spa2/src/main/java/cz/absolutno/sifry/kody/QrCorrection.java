package cz.absolutno.sifry.kody;

/** How much of a QR code can be missing for it to be still readable. */
enum QrCorrection {

    L(7), M(15), Q(25), H(30);

    private final int percent;

    QrCorrection(int percent) {
        this.percent = percent;
    }

    String title() {
        return name() + " (" + percent + " %)";
    }

    /** Null for an unknown name. */
    static QrCorrection of(String name) {
        for (QrCorrection c : values())
            if (c.name().equals(name))
                return c;
        return null;
    }
}
