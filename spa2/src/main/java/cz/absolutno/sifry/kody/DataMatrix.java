package cz.absolutno.sifry.kody;

import java.util.Arrays;

/** Data Matrix (ECC 200, a square one). The library writes only the characters of western Europe into it. */
final class DataMatrix {

    /** {the side with the frames, the words of the data, of the correction, the parts of a side, the blocks of the correction} */
    private static final int[][] SIZES = {
            {10, 3, 5, 1, 1}, {12, 5, 7, 1, 1}, {14, 8, 10, 1, 1}, {16, 12, 12, 1, 1}, {18, 18, 14, 1, 1}, {20, 22, 18, 1, 1},
            {22, 30, 20, 1, 1}, {24, 36, 24, 1, 1}, {26, 44, 28, 1, 1}, {32, 62, 36, 2, 1}, {36, 86, 42, 2, 1}, {40, 114, 48, 2, 1},
            {44, 144, 56, 2, 1}, {48, 174, 68, 2, 1}, {52, 204, 84, 2, 2}, {64, 280, 112, 4, 2}, {72, 368, 144, 4, 4},
            {80, 456, 192, 4, 4}, {88, 576, 224, 4, 4}, {96, 696, 272, 4, 4}, {104, 816, 336, 4, 6}, {120, 1050, 408, 6, 6},
            {132, 1304, 496, 6, 8},
    };

    private DataMatrix() {
    }

    static CodeDrawing encode(String text) throws CodeException {
        int[] given = codewords(text), size = null;
        for (int[] s : SIZES)
            if (size == null && s[1] >= given.length)
                size = s;
        if (size == null)
            throw CodeException.tooLong();
        int data = size[1], correction = size[2], blocks = size[4], inner = size[0] / size[3] - 2;
        int[] words = Arrays.copyOf(given, data + correction);
        for (int i = given.length; i < data; i++) {
            int mixed = 129 + (149 * (i + 1)) % 253 + 1;
            words[i] = i == given.length ? 129 : mixed > 254 ? mixed - 254 : mixed;
        }
        for (int block = 0; block < blocks; block++) {
            int[] part = new int[(data - block + blocks - 1) / blocks];
            for (int i = 0; i < part.length; i++)
                part[i] = words[block + i * blocks];
            int[] checks = reedSolomon(part, correction / blocks);
            for (int i = 0; i < checks.length; i++)
                words[data + block + i * blocks] = checks[i];
        }
        return draw(new Placement(words, inner * size[3]).cells(), size[0], inner, text);
    }

    // ---------------------------------------------------------------- the text as words

    /** ASCII by characters, a pair of digits as one word. Anything else is written whole as the bytes of UTF-8. */
    static int[] codewords(String text) {
        byte[] bytes = text.getBytes(CodeEncoder.UTF_8);
        for (byte b : bytes)
            if (b < 0)
                return binary(bytes);
        int[] words = new int[bytes.length];
        int count = 0;
        for (int i = 0; i < bytes.length; i++) {
            if (isDigit(bytes, i) && isDigit(bytes, i + 1)) {
                words[count++] = 130 + (bytes[i] - '0') * 10 + bytes[i + 1] - '0';
                i++;
            } else {
                words[count++] = bytes[i] + 1;
            }
        }
        return Arrays.copyOf(words, count);
    }

    private static boolean isDigit(byte[] bytes, int i) {
        return i < bytes.length && bytes[i] >= '0' && bytes[i] <= '9';
    }

    private static int[] binary(byte[] bytes) {
        int lengths = bytes.length < 250 ? 1 : 2;
        int[] words = new int[1 + lengths + bytes.length];
        words[0] = 231;
        if (lengths == 1) {
            words[1] = bytes.length;
        } else {
            words[1] = Math.min(249 + bytes.length / 250, 255); // more does not fit any size anyway
            words[2] = bytes.length % 250;
        }
        for (int i = 0; i < bytes.length; i++)
            words[1 + lengths + i] = bytes[i] & 0xFF;
        // The standard mixes the bytes by their places, so that equal ones do not make stripes in the code.
        for (int i = 1; i < words.length; i++)
            words[i] = (words[i] + (149 * (i + 1)) % 255 + 1) % 256;
        return words;
    }

    // ---------------------------------------------------------------- the correction (Reed-Solomon over GF(256), polynomial 0x12D)

    private static final int[] EXP = new int[255], LOG = new int[256];

    static {
        for (int i = 0, value = 1; i < 255; i++) {
            EXP[i] = value;
            LOG[value] = i;
            value <<= 1;
            if (value > 255)
                value ^= 0x12D;
        }
    }

    private static int multiply(int a, int b) {
        return a == 0 || b == 0 ? 0 : EXP[(LOG[a] + LOG[b]) % 255];
    }

    static int[] reedSolomon(int[] data, int count) {
        int[] generator = {1}; // from the highest power
        for (int i = 1; i <= count; i++) {
            int[] next = Arrays.copyOf(generator, generator.length + 1);
            for (int j = 0; j < generator.length; j++)
                next[j + 1] ^= multiply(generator[j], EXP[i % 255]);
            generator = next;
        }
        int[] rest = new int[count];
        for (int word : data) {
            int factor = word ^ rest[0];
            System.arraycopy(rest, 1, rest, 0, count - 1);
            rest[count - 1] = 0;
            for (int j = 0; j < count; j++)
                rest[j] ^= multiply(factor, generator[j + 1]);
        }
        return rest;
    }

    // ---------------------------------------------------------------- the places

    /** The words go diagonally, eight modules of each in the shape of an L; what sticks out goes on at the opposite side. */
    private static final class Placement {
        private final int[] words;
        private final int n;
        private final boolean[] dark, taken;
        private int index;

        Placement(int[] words, int side) {
            this.words = words;
            n = side;
            dark = new boolean[side * side];
            taken = new boolean[side * side];
        }

        private void put(int... positions) {
            for (int bit = 0; bit < 8; bit++) {
                int r = positions[2 * bit], c = positions[2 * bit + 1];
                if (r < 0) {
                    r += n;
                    c += 4 - (n + 4) % 8;
                }
                if (c < 0) {
                    c += n;
                    r += 4 - (n + 4) % 8;
                }
                taken[r * n + c] = true;
                dark[r * n + c] = (words[index] >> (7 - bit) & 1) == 1;
            }
            index++;
        }

        private void shape(int r, int c) {
            put(r - 2, c - 2, r - 2, c - 1, r - 1, c - 2, r - 1, c - 1, r - 1, c, r, c - 2, r, c - 1, r, c);
        }

        boolean[] cells() {
            int row = 4, column = 0;
            do {
                // Four special shapes for a word that would fall into a corner.
                if (row == n && column == 0)
                    put(n - 1, 0, n - 1, 1, n - 1, 2, 0, n - 2, 0, n - 1, 1, n - 1, 2, n - 1, 3, n - 1);
                if (row == n - 2 && column == 0 && n % 4 != 0)
                    put(n - 3, 0, n - 2, 0, n - 1, 0, 0, n - 4, 0, n - 3, 0, n - 2, 0, n - 1, 1, n - 1);
                if (row == n - 2 && column == 0 && n % 8 == 4)
                    put(n - 3, 0, n - 2, 0, n - 1, 0, 0, n - 2, 0, n - 1, 1, n - 1, 2, n - 1, 3, n - 1);
                if (row == n + 4 && column == 2 && n % 8 == 0)
                    put(n - 1, 0, n - 1, n - 1, 0, n - 3, 0, n - 2, 0, n - 1, 1, n - 3, 1, n - 2, 1, n - 1);
                do {
                    if (row < n && column >= 0 && !taken[row * n + column])
                        shape(row, column);
                    row -= 2;
                    column += 2;
                } while (row >= 0 && column < n);
                row += 1;
                column += 3;
                do {
                    if (row >= 0 && column < n && !taken[row * n + column])
                        shape(row, column);
                    row += 2;
                    column -= 2;
                } while (row < n && column >= 0);
                row += 3;
                column += 1;
            } while (row < n || column < n);
            if (!taken[n * n - 1]) {
                // The corner at the bottom right that the words do not reach has a fixed pattern.
                dark[n * n - 1] = true;
                dark[(n - 2) * n + n - 2] = true;
            }
            return dark;
        }
    }

    /** Around each part there is a frame: solid on the left and at the bottom, dashed at the top and on the right. */
    private static CodeDrawing draw(boolean[] cells, int side, int inner, String text) {
        int step = inner + 2, area = side / step * inner;
        boolean[] dark = new boolean[side * side];
        for (int row = 0; row < side; row++)
            for (int column = 0; column < side; column++) {
                int r = row % step, c = column % step;
                boolean value;
                if (c == 0 || r == step - 1)
                    value = true;
                else if (r == 0)
                    value = c % 2 == 0;
                else if (c == step - 1)
                    value = r % 2 == 1;
                else
                    value = cells[(row / step * inner + r - 1) * area + column / step * inner + c - 1];
                dark[row * side + column] = value;
            }
        return new CodeDrawing(side, side, dark, 1, 2, text);
    }
}
