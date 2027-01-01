package cz.absolutno.sifry.kody;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** An example of a kind of a code for the tab Reference. */
final class CodeSample {

    final CodeType type;
    /** What is written in the example; for the kinds that can be created also the text to try. */
    final String text;
    final CodeDrawing drawing;

    private CodeSample(CodeType type, String text, CodeDrawing drawing) {
        this.type = type;
        this.text = text;
        this.drawing = drawing;
    }

    // The kinds the app cannot create: finished pictures.
    private static final String[] MICRO_QR_ROWS = {
            "#######.#.#.#", "#.....#.###..", "#.###.#.#.###", "#.###.#.##.#.", "#.###.#....##", "#.....#.#.###",
            "#######.#....", "........#....", "##.##.#.#.##.", ".#..#.###.#.#", "##.#.#..##..#", ".#####..##...",
            "###.##.#...#.",
    };
    private static final String DATA_BAR = ".#.....#.#.....#.#..#######....#.####...#.#.##..##....#.#...#..#.#####.....###...#....#..#.###.#";
    private static final String MSI = "##.#..#..#..##.#..#..##.#..#..#..##.##.#..##.#..#..#..##.#..##.#..##.##.#..#..##.##.##.#..##.#..#..#..#";

    static final List<CodeSample> MATRIX = samples(CodeType.QR, CodeType.AZTEC, CodeType.DATA_MATRIX, CodeType.PDF417);
    static final List<CodeSample> BARS = samples(CodeType.EAN_13, CodeType.EAN_8, CodeType.UPC_A, CodeType.UPC_E, CodeType.CODE_128,
            CodeType.CODE_39, CodeType.CODE_93, CodeType.ITF, CodeType.CODABAR);
    /** The kinds the app cannot create, at the bottom of the Reference; the one it cannot even read is the last. */
    static final List<CodeSample> INFO_ONLY = samples(CodeType.DATA_BAR, CodeType.MSI, CodeType.MICRO_QR);

    static List<CodeSample> all() {
        List<CodeSample> all = new ArrayList<>(MATRIX);
        all.addAll(BARS);
        all.addAll(INFO_ONLY);
        return all;
    }

    /** Whether the text is one of the examples. */
    static boolean isSample(String text) {
        for (CodeSample s : all())
            if (s.text.equals(text))
                return true;
        return false;
    }

    private static List<CodeSample> samples(CodeType... types) {
        List<CodeSample> list = new ArrayList<>();
        for (CodeType type : types)
            list.add(sample(type));
        return Collections.unmodifiableList(list);
    }

    /** Short texts, for the bars to be thick enough. The numbers of EAN start with 952, which is reserved for examples. */
    private static CodeSample sample(CodeType type) {
        switch (type) {
            case MICRO_QR:
                return new CodeSample(type, "ABSO", new CodeDrawing(13, 13, dark(MICRO_QR_ROWS), 1, 2, ""));
            case DATA_BAR:
                return new CodeSample(type, "09521234567899", CodeDrawing.bars(dark(DATA_BAR), 4, ""));
            case MSI:
                return new CodeSample(type, "12345674", CodeDrawing.bars(dark(MSI), 6, ""));
            default:
                break;
        }
        try {
            CodeDrawing made = CodeEncoder.encode(text(type), type, QrCorrection.M);
            int[][] longer = longGuards(type);
            return new CodeSample(type, made.content, longer != null ? made.lengthened(longer) : made.framed(type.matrix ? 2 : 4));
        } catch (CodeException e) {
            throw new IllegalStateException(type.title, e);
        }
    }

    private static String text(CodeType type) {
        switch (type) {
            case EAN_13:
                return "952123456789";
            case EAN_8:
                return "9521234";
            case UPC_A:
                return "01234567890";
            case UPC_E:
                return "123456";
            case ITF:
                return "12345678";
            case CODABAR:
                return "A12345B";
            case CODE_128:
                return "Abso 26";
            case CODE_39:
            case CODE_93:
                return "ABSO";
            default:
                return "Absolutno";
        }
    }

    /** Which bars are longer than the others on goods: those at the ends and in the middle, with UPC-A also the first and the last digit. */
    private static int[][] longGuards(CodeType type) {
        switch (type) {
            case EAN_13:
                return new int[][]{{0, 3}, {45, 50}, {92, 95}};
            case EAN_8:
                return new int[][]{{0, 3}, {31, 36}, {64, 67}};
            case UPC_A:
                return new int[][]{{0, 10}, {45, 50}, {85, 95}};
            case UPC_E:
                return new int[][]{{0, 3}, {45, 51}};
            default:
                return null;
        }
    }

    private static boolean[] dark(String... rows) {
        StringBuilder all = new StringBuilder();
        for (String row : rows)
            all.append(row);
        boolean[] dark = new boolean[all.length()];
        for (int i = 0; i < dark.length; i++)
            dark[i] = all.charAt(i) == '#';
        return dark;
    }
}
