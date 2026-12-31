package cz.absolutno.sifry.kody;

/** Why a code cannot be made of a text. */
final class CodeException extends Exception {

    enum Reason {
        /** Characters this kind of a code cannot hold ({@link #characters}). */
        CHARACTERS,
        /** The code has a fixed number of digits and there is another number of them. */
        LENGTH,
        /** The last digit is not the one that follows from the others ({@link #expected}). */
        CHECK_DIGIT,
        TOO_LONG
    }

    final Reason reason;
    final String characters;
    final int expected;

    private CodeException(Reason reason, String characters, int expected) {
        super(reason + " " + characters + " " + expected);
        this.reason = reason;
        this.characters = characters;
        this.expected = expected;
    }

    static CodeException characters(String wrong) {
        return new CodeException(Reason.CHARACTERS, wrong, 0);
    }

    static CodeException length() {
        return new CodeException(Reason.LENGTH, "", 0);
    }

    static CodeException checkDigit(int expected) {
        return new CodeException(Reason.CHECK_DIGIT, "", expected);
    }

    static CodeException tooLong() {
        return new CodeException(Reason.TOO_LONG, "", 0);
    }
}
