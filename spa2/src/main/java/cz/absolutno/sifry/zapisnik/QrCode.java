package cz.absolutno.sifry.zapisnik;

import java.nio.charset.Charset;

/**
 * A QR code (ISO/IEC 18004) of a text: bytes, the error correction level M, the smallest version it fits into (up to 10,
 * i.e. 213 bytes, which is plenty for a link to a team game).
 */
final class QrCode {

    /** Level M, by the version: the codewords of the error correction in a block, and the number of the blocks. */
    private static final int[] EC_LENGTH = {0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26};
    private static final int[] BLOCKS = {0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5};
    private static final int MAX_VERSION = 10;

    final int version;
    /** The number of the modules on a side (without the white border). */
    final int size;
    /** Which of the eight masks was chosen. */
    final int mask;
    private final boolean[][] dark;
    /** The modules of the patterns and of the information about the code, where the data do not go. */
    private final boolean[][] fixed;

    /** Whether the module is black; {@code x} goes to the right, {@code y} down. */
    boolean isDark(int x, int y) {
        return dark[y][x];
    }

    boolean isFixed(int x, int y) {
        return fixed[y][x];
    }

    /** Throws an {@link IllegalArgumentException} for a text that is too long. */
    static QrCode of(String text) {
        byte[] data = text.getBytes(Charset.forName("UTF-8"));
        for (int v = 1; v <= MAX_VERSION; v++)
            if (4 + lengthBits(v) + 8 * data.length <= 8 * dataCodewords(v))
                return new QrCode(v, data);
        throw new IllegalArgumentException("too long: " + data.length);
    }

    private QrCode(int version, byte[] data) {
        this.version = version;
        size = 17 + 4 * version;
        dark = new boolean[size][size];
        fixed = new boolean[size][size];
        drawPatterns();
        drawData(interleaved(version, codewords(version, data)));
        int best = 0, bestPenalty = Integer.MAX_VALUE;
        for (int m = 0; m < 8; m++) {
            applyMask(m);
            drawFormat(m);
            int p = penalty();
            if (p < bestPenalty) {
                bestPenalty = p;
                best = m;
            }
            applyMask(m); // the same once more takes it off
        }
        mask = best;
        applyMask(best);
        drawFormat(best);
    }

    // ---------------------------------------------------------------- the data

    private static int lengthBits(int version) {
        return version < 10 ? 8 : 16;
    }

    /** All the codewords (the data and the error correction) that fit into the version. */
    static int totalCodewords(int version) {
        int modules = (16 * version + 128) * version + 64;
        if (version >= 2) {
            int a = version / 7 + 2;
            modules -= (25 * a - 10) * a - 55;
            if (version >= 7)
                modules -= 36;
        }
        return modules / 8;
    }

    static int dataCodewords(int version) {
        return totalCodewords(version) - EC_LENGTH[version] * BLOCKS[version];
    }

    static int blocks(int version) {
        return BLOCKS[version];
    }

    static int ecLength(int version) {
        return EC_LENGTH[version];
    }

    private static byte[] codewords(int version, byte[] data) {
        byte[] out = new byte[dataCodewords(version)];
        int bit = put(out, 0, 4, 4); // the mode: bytes
        bit = put(out, bit, data.length, lengthBits(version));
        for (byte b : data)
            bit = put(out, bit, b & 0xFF, 8);
        bit = Math.min(bit + 4, 8 * out.length); // the end
        for (int i = (bit + 7) / 8, pad = 0xEC; i < out.length; i++, pad ^= 0xEC ^ 0x11)
            out[i] = (byte) pad;
        return out;
    }

    private static int put(byte[] out, int bit, int value, int count) {
        for (int i = count - 1; i >= 0; i--, bit++)
            if ((value >> i & 1) != 0)
                out[bit / 8] |= (byte) (0x80 >> bit % 8);
        return bit;
    }

    /** The data cut into blocks, each with its error correction, and the blocks shuffled together. */
    private static byte[] interleaved(int version, byte[] data) {
        int count = BLOCKS[version], ec = EC_LENGTH[version];
        int shorter = data.length / count, longer = data.length % count; // the last {@code longer} blocks have one more
        byte[][] blocks = new byte[count][], checks = new byte[count][];
        for (int b = 0, at = 0; b < count; b++) {
            int length = shorter + (b >= count - longer ? 1 : 0);
            blocks[b] = new byte[length];
            System.arraycopy(data, at, blocks[b], 0, length);
            checks[b] = errorCorrection(blocks[b], ec);
            at += length;
        }
        byte[] out = new byte[data.length + count * ec];
        int at = 0;
        for (int i = 0; i <= shorter; i++)
            for (byte[] b : blocks)
                if (i < b.length)
                    out[at++] = b[i];
        for (int i = 0; i < ec; i++)
            for (byte[] c : checks)
                out[at++] = c[i];
        return out;
    }

    /** The remainder after dividing by (x - 1)(x - 2)(x - 4)... over GF(256). */
    private static byte[] errorCorrection(byte[] data, int length) {
        int[] generator = new int[length]; // without the leading 1
        generator[length - 1] = 1;
        for (int i = 0, root = 1; i < length; i++, root = multiply(root, 2))
            for (int j = 0; j < length; j++) {
                generator[j] = multiply(generator[j], root);
                if (j + 1 < length)
                    generator[j] ^= generator[j + 1];
            }
        byte[] rest = new byte[length];
        for (byte b : data) {
            int factor = (b ^ rest[0]) & 0xFF;
            System.arraycopy(rest, 1, rest, 0, length - 1);
            rest[length - 1] = 0;
            for (int j = 0; j < length; j++)
                rest[j] ^= (byte) multiply(generator[j], factor);
        }
        return rest;
    }

    static int multiply(int a, int b) {
        int r = 0;
        for (int i = 7; i >= 0; i--) {
            r = r << 1 ^ (r >> 7) * 0x11D;
            if ((b >> i & 1) != 0)
                r ^= a;
        }
        return r;
    }

    // ---------------------------------------------------------------- the picture

    private void set(int x, int y, boolean value) {
        dark[y][x] = value;
        fixed[y][x] = true;
    }

    private void drawPatterns() {
        for (int i = 0; i < size; i++) {
            set(6, i, i % 2 == 0);
            set(i, 6, i % 2 == 0);
        }
        drawFinder(3, 3);
        drawFinder(size - 4, 3);
        drawFinder(3, size - 4);
        int[] at = alignment();
        for (int i = 0; i < at.length; i++)
            for (int j = 0; j < at.length; j++) {
                boolean corner = i == 0 && j == 0 || i == 0 && j == at.length - 1 || i == at.length - 1 && j == 0;
                if (!corner)
                    for (int dy = -2; dy <= 2; dy++)
                        for (int dx = -2; dx <= 2; dx++)
                            set(at[i] + dx, at[j] + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        drawFormat(0); // takes the place
        drawVersion();
    }

    private void drawFinder(int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++)
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx, y = cy + dy, ring = Math.max(Math.abs(dx), Math.abs(dy));
                if (x >= 0 && x < size && y >= 0 && y < size)
                    set(x, y, ring != 2 && ring != 4);
            }
    }

    private int[] alignment() {
        if (version == 1)
            return new int[0];
        if (version < 7)
            return new int[]{6, size - 7};
        return new int[]{6, (size - 1) / 2, size - 7};
    }

    private void drawFormat(int mask) {
        int data = mask; // the level M is 00
        int rest = data;
        for (int i = 0; i < 10; i++)
            rest = rest << 1 ^ (rest >> 9) * 0x537;
        int bits = (data << 10 | rest) ^ 0x5412;
        for (int i = 0; i < 15; i++) {
            boolean on = (bits >> i & 1) != 0;
            // around the finder at the top left
            if (i < 6)
                set(8, i, on);
            else if (i < 8)
                set(8, i + 1, on);
            else if (i == 8)
                set(7, 8, on);
            else
                set(14 - i, 8, on);
            // the copy at the other two
            if (i < 8)
                set(size - 1 - i, 8, on);
            else
                set(8, size - 15 + i, on);
        }
        set(8, size - 8, true);
    }

    private void drawVersion() {
        if (version < 7)
            return;
        int rest = version;
        for (int i = 0; i < 12; i++)
            rest = rest << 1 ^ (rest >> 11) * 0x1F25;
        int bits = version << 12 | rest;
        for (int i = 0; i < 18; i++) {
            boolean on = (bits >> i & 1) != 0;
            set(size - 11 + i % 3, i / 3, on);
            set(i / 3, size - 11 + i % 3, on);
        }
    }

    /** The data go in columns of two from the bottom right, up and down in turns. */
    private void drawData(byte[] data) {
        int bit = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6)
                right = 5;
            boolean up = (right + 1 & 2) == 0;
            for (int i = 0; i < size; i++) {
                int y = up ? size - 1 - i : i;
                for (int x = right; x >= right - 1; x--)
                    if (!fixed[y][x] && bit < 8 * data.length) {
                        dark[y][x] = (data[bit / 8] >> 7 - bit % 8 & 1) != 0;
                        bit++;
                    }
            }
        }
    }

    static boolean maskAt(int mask, int x, int y) {
        switch (mask) {
            case 0:
                return (x + y) % 2 == 0;
            case 1:
                return y % 2 == 0;
            case 2:
                return x % 3 == 0;
            case 3:
                return (x + y) % 3 == 0;
            case 4:
                return (x / 3 + y / 2) % 2 == 0;
            case 5:
                return x * y % 2 + x * y % 3 == 0;
            case 6:
                return (x * y % 2 + x * y % 3) % 2 == 0;
            default:
                return ((x + y) % 2 + x * y % 3) % 2 == 0;
        }
    }

    private void applyMask(int mask) {
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                if (!fixed[y][x] && maskAt(mask, x, y))
                    dark[y][x] = !dark[y][x];
    }

    /** How badly the picture would read: long runs, blocks of one colour, something like a finder, too much of one colour. */
    private int penalty() {
        int sum = 0, blacks = 0;
        for (int pass = 0; pass < 2; pass++)
            for (int a = 0; a < size; a++) {
                int run = 0, last = 0;
                for (int b = 0; b < size; b++) {
                    boolean on = pass == 0 ? dark[a][b] : dark[b][a];
                    run = b > 0 && on == ((last & 1) != 0) ? run + 1 : 1;
                    if (run == 5)
                        sum += 3;
                    else if (run > 5)
                        sum++;
                    last = last << 1 & 0x7FF | (on ? 1 : 0);
                    if (b >= 10 && (last == 0x5D0 || last == 0x05D))
                        sum += 40;
                }
            }
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                boolean on = dark[y][x];
                if (on)
                    blacks++;
                if (x > 0 && y > 0 && on == dark[y][x - 1] && on == dark[y - 1][x] && on == dark[y - 1][x - 1])
                    sum += 3;
            }
        return sum + Math.abs(blacks * 20 - size * size * 10) / (size * size) * 10;
    }
}
