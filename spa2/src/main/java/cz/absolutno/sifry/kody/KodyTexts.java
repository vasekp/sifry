package cz.absolutno.sifry.kody;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import cz.absolutno.sifry.R;

/** What is said about codes. */
final class KodyTexts {

    /** {@link android.content.res.Resources#getString(int, Object...)} */
    interface Strings {
        String get(int id, Object... args);
    }

    /** A row of the details of a code. */
    static final class Fact {
        final int title;
        final String value;

        Fact(int title, String value) {
            this.title = title;
            this.value = value;
        }
    }

    private KodyTexts() {
    }

    /** Why there is no code of the text. */
    static String error(CodeException e, CodeType type, Strings strings) {
        switch (e.reason) {
            case CHARACTERS:
                return strings.get(R.string.tKodyErrChars, type.title, e.characters);
            case CHECK_DIGIT:
                return strings.get(R.string.tKodyErrCheck, e.expected);
            case TOO_LONG:
                return strings.get(R.string.tKodyErrLong);
            default:
                switch (type) {
                    case EAN_13:
                        return strings.get(R.string.tKodyErrDigits, type.title, 13, 12);
                    case EAN_8:
                        return strings.get(R.string.tKodyErrDigits, type.title, 8, 7);
                    case UPC_A:
                        return strings.get(R.string.tKodyErrDigits, type.title, 12, 11);
                    case ITF:
                        return strings.get(R.string.tKodyErrItf, type.title);
                    default:
                        return strings.get(R.string.tKodyErrUpce);
                }
        }
    }

    static List<Fact> facts(ReadCode code, Locale locale, Strings strings) {
        List<Fact> facts = new ArrayList<>();
        String text = code.text;
        if (text != null)
            facts.add(new Fact(R.string.tKodyCount, String.valueOf(text.codePointCount(0, text.length()))));
        if (code.version > 0)
            facts.add(new Fact(R.string.tKodyVersion, String.valueOf(code.version)));
        if (code.columns > 0)
            facts.add(new Fact(R.string.tKodySize, code.columns + " × " + code.rows));
        if (code.correction != null)
            facts.add(new Fact(R.string.tKodyCorrection, code.correction.title()));
        if (code.mask >= 0)
            facts.add(new Fact(R.string.tKodyMask, String.valueOf(code.mask)));
        if (text != null)
            switch (code.type) {
                case EAN_13:
                case EAN_8:
                case UPC_A:
                case UPC_E:
                    facts.add(new Fact(R.string.tKodyCheckDigit, text.substring(text.length() - 1)));
                    String prefix = prefix(code, locale, strings);
                    if (prefix != null)
                        facts.add(new Fact(R.string.tKodyPrefix, prefix));
                    break;
                default:
                    break;
            }
        if (code.supplement != null)
            facts.add(new Fact(R.string.tKodySupplement, code.supplement));
        if (code.inverted)
            facts.add(new Fact(R.string.tKodyColours, strings.get(R.string.tKodyInverted)));
        if (text != null)
            facts.add(new Fact(R.string.tKodyHex, ReadCode.hex(text.getBytes(CodeEncoder.UTF_8))));
        if (code.type.matrix && code.raw != null && code.raw.length > 0)
            facts.add(new Fact(R.string.tKodyRaw, ReadCode.hex(code.raw)));
        return facts;
    }

    private static String prefix(ReadCode code, Locale locale, Strings strings) {
        Gs1Prefix prefix;
        switch (code.type) {
            case EAN_13:
                prefix = Gs1Prefix.ofEan(code.text);
                break;
            case EAN_8:
                prefix = Gs1Prefix.of(Integer.parseInt(code.text.substring(0, 3)));
                break;
            case UPC_A:
                prefix = Gs1Prefix.ofEan("0" + code.text);
                break;
            default:
                return null;
        }
        if (prefix == null)
            return null;
        switch (prefix.kind) {
            case STORE:
                return strings.get(R.string.tKodyStore);
            case BOOK:
                return strings.get(R.string.tKodyBook);
            case MUSIC:
                return strings.get(R.string.tKodyMusic);
            case MAGAZINE:
                return strings.get(R.string.tKodyMagazine);
            case COUPON:
                return strings.get(R.string.tKodyCoupon);
            default:
                return prefix.countryNames(locale);
        }
    }
}
