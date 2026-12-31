package cz.absolutno.sifry.kody;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A kind of a QR code or a barcode, in the order of the menu. */
enum CodeType {

    // The names are international, the same in both languages.
    QR("QR", true),
    MICRO_QR("Micro QR", true),
    AZTEC("Aztec", true),
    DATA_MATRIX("Data Matrix", true),
    PDF417("PDF417", true),
    CODE_128("Code 128", false),
    CODE_39("Code 39", false),
    CODE_93("Code 93", false),
    EAN_13("EAN-13", false),
    EAN_8("EAN-8", false),
    UPC_A("UPC-A", false),
    UPC_E("UPC-E", false),
    ITF("ITF (2/5)", false),
    CODABAR("Codabar", false),
    DATA_BAR("GS1 DataBar", false),
    DATA_BAR_EXPANDED("GS1 DataBar Expanded", false),
    MSI("MSI Plessey", false);

    /** The kinds the app can create. */
    static final List<CodeType> CREATABLE = Collections.unmodifiableList(Arrays.asList(
            QR, AZTEC, DATA_MATRIX, PDF417, CODE_128, CODE_39, CODE_93, EAN_13, EAN_8, UPC_A, UPC_E, ITF, CODABAR));

    final String title;
    /** Not a barcode: it corrects its errors itself, so it is never read wrong. */
    final boolean matrix;

    CodeType(String title, boolean matrix) {
        this.title = title;
        this.matrix = matrix;
    }

    boolean isCreatable() {
        return CREATABLE.contains(this);
    }

    /** The app can read it (the library knows no Micro QR). */
    boolean isReadable() {
        return this != MICRO_QR;
    }

    /** It holds digits only: a keyboard with digits will do. */
    boolean isNumeric() {
        return this == EAN_13 || this == EAN_8 || this == UPC_A || this == UPC_E || this == ITF;
    }
}
