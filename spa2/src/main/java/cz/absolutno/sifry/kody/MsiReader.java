package cz.absolutno.sifry.kody;

import com.google.zxing.DecodeHintType;
import com.google.zxing.NotFoundException;
import com.google.zxing.Result;
import com.google.zxing.ResultPoint;
import com.google.zxing.common.BitArray;
import com.google.zxing.oned.OneDReader;

import java.util.Map;

/**
 * MSI Plessey, which the library does not know. Every bit is a bar and a space of three widths together (a narrow bar and a
 * wide space = 0, the other way round = 1); it starts with a one and ends with a zero and a narrow bar. There is nothing in it
 * that would reveal a mistake, so both ends have to be clean and all the widths alike.
 */
final class MsiReader extends OneDReader {

    /** Shorter numbers would be found where there are none. */
    private static final int MIN_DIGITS = 4;
    private static final int QUIET = 5;

    @Override
    public Result decodeRow(int number, BitArray row, Map<DecodeHintType, ?> hints) throws NotFoundException {
        int size = row.getSize();
        int[] ends = new int[size + 1]; // where each run of one colour ends; the even ones are white
        int runs = 0;
        for (int at = 0; at < size; runs++)
            ends[runs] = at = runs % 2 == 0 ? row.getNextSet(at) : row.getNextUnset(at);
        for (int first = 1; first + 2 * 4 * MIN_DIGITS < runs; first += 2) {
            String digits = decode(ends, runs, first);
            if (digits != null) {
                int last = first + 2 * (4 * digits.length() + 2);
                return new Result(digits, null, new ResultPoint[]{new ResultPoint(ends[first - 1], number), new ResultPoint(ends[last], number)}, null);
            }
        }
        throw NotFoundException.getNotFoundInstance();
    }

    private static int width(int[] ends, int run) {
        return ends[run] - (run == 0 ? 0 : ends[run - 1]);
    }

    /** The number that starts with the bar {@code first}, or null. */
    private static String decode(int[] ends, int runs, int first) {
        float pair = width(ends, first) + width(ends, first + 1), unit = pair / 3;
        if (bit(ends, first, pair) != 1 || first > 1 && width(ends, first - 1) < QUIET * unit)
            return null;
        StringBuilder digits = new StringBuilder();
        int run = first + 2;
        while (true) {
            // The end: a narrow bar, a wide space, a narrow bar and nothing after it.
            if (run + 2 < runs && bit(ends, run, pair) == 0 && isNarrow(width(ends, run + 2), unit)
                    && (run + 3 >= runs || width(ends, run + 3) >= QUIET * unit))
                return digits.length() >= MIN_DIGITS ? digits.toString() : null;
            int digit = 0;
            for (int i = 0; i < 4; i++, run += 2) {
                int bit = run + 1 < runs ? bit(ends, run, pair) : -1;
                if (bit < 0)
                    return null;
                digit = 2 * digit + bit;
            }
            if (digit > 9)
                return null;
            digits.append(digit);
        }
    }

    private static boolean isNarrow(int width, float unit) {
        return width > unit * 0.5f && width < unit * 1.5f;
    }

    /** -1 when the bar and the space after it are no bit. */
    private static int bit(int[] ends, int run, float pair) {
        float bar = width(ends, run), both = bar + width(ends, run + 1);
        if (Math.abs(both - pair) > pair * 0.25f)
            return -1;
        float part = bar / both;
        return part > 0.2f && part < 0.45f ? 0 : part > 0.55f && part < 0.8f ? 1 : -1;
    }
}
