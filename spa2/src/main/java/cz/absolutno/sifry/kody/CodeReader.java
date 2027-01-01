package cz.absolutno.sifry.kody;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.Binarizer;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.ReaderException;
import com.google.zxing.Result;
import com.google.zxing.ResultMetadataType;
import com.google.zxing.ResultPoint;
import com.google.zxing.aztec.AztecDetectorResult;
import com.google.zxing.common.BitArray;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.DecoderResult;
import com.google.zxing.common.DetectorResult;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.GenericMultipleBarcodeReader;
import com.google.zxing.multi.qrcode.detector.MultiDetector;
import com.google.zxing.oned.MultiFormatOneDReader;
import com.google.zxing.oned.OneDReader;
import com.google.zxing.pdf417.PDF417Reader;
import com.google.zxing.qrcode.decoder.QRCodeDecoderMetaData;
import com.google.zxing.qrcode.detector.Detector;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Reading codes by the ZXing library, from pictures and from the frames of the camera. The library is used by its parts, not as
 * a whole: so it tells also the details of a code, and the picture can be tried in several ways.
 */
final class CodeReader {

    private static final Map<DecodeHintType, Object> QUICK = new EnumMap<>(DecodeHintType.class);
    private static final Map<DecodeHintType, Object> THOROUGH = new EnumMap<>(DecodeHintType.class);

    static {
        QUICK.put(DecodeHintType.RETURN_CODABAR_START_END, Boolean.TRUE);
        QUICK.put(DecodeHintType.ALLOWED_LENGTHS, new int[]{4, 6, 8, 10, 12, 14});
        THOROUGH.putAll(QUICK);
        THOROUGH.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
    }

    /** A picture this large is read in the original size and in half of it. */
    static final int MAX_SIDE = 2000;
    private static final int LARGE_SIDE = 1200;

    private CodeReader() {
    }

    // ---------------------------------------------------------------- what to try

    /**
     * All the codes in a picture (at most {@link #MAX_SIDE} pixels), from the top. The library reads only dark codes on a light
     * background with a border around, so the picture is tried in negative too, and always with a border added.
     */
    static List<ReadCode> read(GreyImage picture) {
        int side = Math.max(picture.width, picture.height);
        if (side < 400)
            picture = picture.enlarged(Math.min(Math.max(800 / side, 1), 4));
        List<GreyImage> sizes = new ArrayList<>();
        sizes.add(picture);
        if (Math.max(picture.width, picture.height) > LARGE_SIDE)
            sizes.add(0, picture.half()); // the smaller one is quick, and without the noise
        Findings found = new Findings();
        for (GreyImage image : sizes)
            tryAll(image, false, found);
        if (found.isEmpty())
            tryAll(sizes.get(0).half(), false, found);
        if (found.isEmpty())
            tryAll(sizes.get(0), true, found);
        if (found.isEmpty())
            tryParts(sizes.get(0), found);
        return found.sorted();
    }

    private static void tryAll(GreyImage image, boolean mirrored, Findings found) {
        if (image.width < 10 || image.height < 10)
            return;
        int border = Math.max(image.width, image.height) / 7; // UPC-E needs over six of its fifty modules
        GreyImage turned = mirrored ? image.mirrored() : image;
        for (int negative = 0; negative < 2; negative++) {
            GreyImage ready = (negative == 0 ? turned : turned.inverted()).framed(border);
            Pass pass = new Pass(found, ready, negative == 1, mirrored, THOROUGH);
            pass.run(new HybridBinarizer(ready.source()), !mirrored);
            pass.run(new GlobalHistogramBinarizer(ready.source()), !mirrored);
            pass.sideways(ready, false);
        }
    }

    /** The codes in a picture larger than {@link #MAX_SIDE}, where nothing was found when it was made smaller. */
    static List<ReadCode> readDetails(GreyImage picture) {
        Findings found = new Findings();
        tryParts(picture, found);
        return found.sorted();
    }

    /** What is around can confuse the search for a small code. */
    private static void tryParts(GreyImage image, Findings found) {
        int w = image.width / 2, h = image.height / 2;
        for (int i = 0; i < 9; i++) {
            int left = i % 3 * w / 2, top = i / 3 * h / 2;
            GreyImage part = image.part(left, top, w, h);
            Pass pass = new Pass(found, part, false, false, THOROUGH);
            pass.within(left / (float) image.width, top / (float) image.height, 0.5f);
            pass.run(new HybridBinarizer(part.source()), true);
        }
    }

    /**
     * The codes in a frame of the camera. Only one way is tried with each frame, so that there are more of them in a second:
     * {@code attempt} is the number of the frame.
     */
    static List<ReadCode> readFrame(GreyImage frame, int attempt) {
        Findings found = new Findings();
        int way = attempt % 8;
        boolean negative = way % 4 == 2;
        GreyImage image = negative ? frame.inverted() : way % 4 == 3 ? frame.half() : frame;
        Pass pass = new Pass(found, image, negative, false, QUICK);
        pass.run(way == 1 || way == 5 || way == 6 ? new GlobalHistogramBinarizer(image.source()) : new HybridBinarizer(image.source()), true);
        if (way % 4 == 1)
            pass.sideways(image, true);
        return found.sorted();
    }

    // ---------------------------------------------------------------- what was found

    private static final class Findings {
        private final List<ReadCode> codes = new ArrayList<>();
        /** {left, top, right, bottom} of the matrix codes. */
        private final List<float[]> areas = new ArrayList<>();

        void add(ReadCode code, float[] area) {
            if (code.type.matrix)
                areas.add(area);
            for (ReadCode c : codes)
                if (c.isSame(code))
                    return;
            codes.add(code);
        }

        boolean isIn(float[] area) {
            for (ReadCode code : codes)
                if (isInside(code, area))
                    return true;
            return false;
        }

        private static boolean isInside(ReadCode code, float[] area) {
            return code.x > area[0] && code.x < area[2] && code.y > area[1] && code.y < area[3];
        }

        /** There are no barcodes inside of a matrix code. */
        private boolean isSure(ReadCode code) {
            for (float[] a : areas)
                if (!code.type.matrix && isInside(code, a))
                    return false;
            return true;
        }

        boolean isEmpty() {
            return sorted().isEmpty();
        }

        List<ReadCode> sorted() {
            List<ReadCode> sure = new ArrayList<>();
            for (ReadCode code : codes)
                if (isSure(code))
                    sure.add(code);
            Collections.sort(sure, new Comparator<ReadCode>() {
                public int compare(ReadCode a, ReadCode b) {
                    // Codes side by side are seldom exactly at the same height.
                    int rowA = Math.round(a.y * 12), rowB = Math.round(b.y * 12);
                    return rowA != rowB ? rowA - rowB : Float.compare(a.x, b.x);
                }
            });
            return sure;
        }
    }

    // ---------------------------------------------------------------- one way of reading

    private static final class Pass {
        private final Findings found;
        private final int width, height;
        private final boolean negative, mirrored;
        private final Map<DecodeHintType, Object> hints;
        private float left, top, part = 1;
        private boolean turned;
        /** Where the results are (two corners) when the picture they are read from is not the original one. */
        private ResultPoint[] place;

        Pass(Findings found, GreyImage image, boolean negative, boolean mirrored, Map<DecodeHintType, Object> hints) {
            this.found = found;
            width = image.width;
            height = image.height;
            this.negative = negative;
            this.mirrored = mirrored;
            this.hints = hints;
        }

        /** The picture is a part of a larger one. */
        void within(float left, float top, float part) {
            this.left = left;
            this.top = top;
            this.part = part;
        }

        void run(Binarizer binarizer, boolean bars) {
            BinaryBitmap bitmap = new BinaryBitmap(binarizer);
            BitMatrix matrix;
            try {
                matrix = bitmap.getBlackMatrix();
            } catch (ReaderException e) {
                return; // it is all of one colour
            }
            // The library fails on some damaged codes also in other ways than it says: the others are read all the same.
            try {
                qr(matrix);
            } catch (ReaderException | RuntimeException e) {
                // none
            }
            middle(matrix);
            List<CodeGrid> unread = new ArrayList<>();
            List<ResultPoint[]> places = new ArrayList<>();
            for (int[] at : CodePlaces.find(matrix)) {
                place = new ResultPoint[]{new ResultPoint(at[0], at[1]), new ResultPoint(at[0] + at[2], at[1] + at[3])};
                BitMatrix cut = CodePlaces.cut(matrix, at);
                CodeGrid grid = middle(cut) ? null : CodeGrid.of(cut);
                if (grid != null && !straightened(grid)) {
                    unread.add(grid);
                    places.add(place);
                }
            }
            place = null;
            pdf417(bitmap);
            if (bars)
                bars(bitmap);
            for (int i = 0; i < unread.size(); i++) {
                place = places.get(i);
                GreyImage straight = found.isIn(area(place)) ? null : unread.get(i).straight();
                if (straight == null)
                    continue;
                bitmap = new BinaryBitmap(new GlobalHistogramBinarizer(straight.source()));
                pdf417(bitmap);
                pdf417(new BinaryBitmap(new GlobalHistogramBinarizer(straight.turnedLeft().source())));
                bars(bitmap);
            }
            place = null;
        }

        /** The kinds that are not read when they lie on their side ({@code bars}: only the quick reading of barcodes does not). */
        void sideways(GreyImage image, boolean bars) {
            GreyImage left = image.turnedLeft();
            Pass pass = new Pass(found, left, negative, mirrored, hints);
            pass.turned = true;
            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(left.source()));
            pass.pdf417(bitmap);
            if (bars)
                pass.bars(bitmap);
        }

        /** The kinds that the library looks for only in the middle of a picture. */
        private boolean middle(BitMatrix matrix) {
            return dataMatrix(matrix) | aztec(matrix);
        }

        private boolean dataMatrix(BitMatrix matrix) {
            try {
                DetectorResult found = new com.google.zxing.datamatrix.detector.Detector(matrix).detect();
                dataMatrix(found.getBits(), found.getPoints());
                return true;
            } catch (ReaderException | RuntimeException e) {
                return false;
            }
        }

        private void dataMatrix(BitMatrix bits, ResultPoint[] where) throws ReaderException {
            size(add(CodeType.DATA_MATRIX, new com.google.zxing.datamatrix.decoder.Decoder().decode(bits), where), bits);
        }

        /** Where the library has found nothing. */
        private boolean straightened(CodeGrid grid) {
            for (BitMatrix bits : grid.dataMatrix())
                try {
                    dataMatrix(bits, place);
                    return true;
                } catch (ReaderException | RuntimeException e) {
                    // another size
                }
            for (BitMatrix clean : grid.aztec())
                if (aztec(clean))
                    return true;
            return false;
        }

        private void pdf417(BinaryBitmap bitmap) {
            try {
                for (Result r : new PDF417Reader().decodeMultiple(bitmap, hints))
                    add(type(r), r.getText(), null, r.getRawBytes(), r.getResultPoints());
            } catch (ReaderException | RuntimeException e) {
                // none
            }
        }

        private void qr(BitMatrix matrix) throws ReaderException {
            DetectorResult[] places;
            try {
                places = new MultiDetector(matrix).detectMulti(hints);
            } catch (ReaderException e) {
                places = new DetectorResult[0];
            }
            boolean any = false;
            for (DetectorResult place : places)
                try {
                    qr(place);
                    any = true;
                } catch (ReaderException e) {
                    // only something like a code
                }
            if (!any)
                qr(new Detector(matrix).detect(hints));
        }

        private void qr(DetectorResult place) throws ReaderException {
            BitMatrix bits = place.getBits().clone(); // the decoder changes them
            DecoderResult r = new com.google.zxing.qrcode.decoder.Decoder().decode(place.getBits(), hints);
            ReadCode code = add(CodeType.QR, r, place.getPoints());
            if (code == null)
                return;
            code.columns = code.rows = bits.getWidth();
            code.version = (bits.getWidth() - 17) / 4;
            code.correction = QrCorrection.of(r.getECLevel());
            code.mask = mask(bits, r.getOther() instanceof QRCodeDecoderMetaData && ((QRCodeDecoderMetaData) r.getOther()).isMirrored());
        }

        private boolean aztec(BitMatrix matrix) {
            for (int mirror = 0; mirror < 2; mirror++)
                try {
                    AztecDetectorResult found = new com.google.zxing.aztec.detector.Detector(matrix).detect(mirror == 1);
                    DecoderResult r = new com.google.zxing.aztec.decoder.Decoder().decode(found);
                    size(add(CodeType.AZTEC, r, found.getPoints()), found.getBits());
                    return true;
                } catch (ReaderException | RuntimeException e) {
                    // none
                }
            return false;
        }

        private static void size(ReadCode code, BitMatrix bits) {
            if (code != null) {
                code.columns = bits.getWidth();
                code.rows = bits.getHeight();
            }
        }

        private void bars(BinaryBitmap bitmap) {
            try {
                OneDReader reader = new MultiFormatOneDReader(hints);
                for (Result r : new GenericMultipleBarcodeReader(reader).decodeMultiple(bitmap, hints)) {
                    CodeType type = type(r);
                    if (type == null || isWeak(type) && !isTall(r, reader, bitmap))
                        continue;
                    String text = r.getText();
                    if (type == CodeType.CODE_93)
                        text = text.replace((char) 127, '@'); // the library does not tell them apart
                    ReadCode code = add(type, text, null, null, r.getResultPoints());
                    Object supplement = r.getResultMetadata() == null ? null : r.getResultMetadata().get(ResultMetadataType.UPC_EAN_EXTENSION);
                    if (code != null && supplement != null)
                        code.supplement = supplement.toString();
                }
            } catch (ReaderException | RuntimeException e) {
                // none
            }
            try {
                OneDReader reader = new MsiReader();
                Result r = reader.decode(bitmap, hints);
                if (isTall(r, reader, bitmap))
                    add(CodeType.MSI, r.getText(), null, null, r.getResultPoints());
            } catch (ReaderException | RuntimeException e) {
                // none
            }
        }

        /** Some barcodes have no check digit, or just one, and they are easily found where there are none. */
        private static boolean isWeak(CodeType type) {
            switch (type) {
                case UPC_E:
                case EAN_8:
                case ITF:
                case CODE_39:
                case CODABAR:
                    return true;
                default:
                    return false;
            }
        }

        /** The same is read also a little above and below: in a picture that only looks like bars there is something else. */
        private boolean isTall(Result r, OneDReader reader, BinaryBitmap bitmap) throws ReaderException {
            ResultPoint a = r.getResultPoints()[0], b = r.getResultPoints()[1];
            float dx = Math.abs(a.getX() - b.getX()), dy = Math.abs(a.getY() - b.getY());
            float middle = (a.getY() + b.getY()) / 2;
            if (dy > dx) {
                middle = bitmap.getWidth() - 1 - (a.getX() + b.getX()) / 2;
                bitmap = bitmap.rotateCounterClockwise();
            }
            int same = 0;
            for (int i = -5; i <= 5; i++) {
                int y = Math.round(middle + i * 0.015f * Math.max(dx, dy));
                if (Math.abs(i) < 2 || y < 0 || y >= bitmap.getHeight())
                    continue;
                BitArray row = bitmap.getBlackRow(y, null);
                for (int turn = 0; turn < 2; turn++, row.reverse())
                    try {
                        if (reader.decodeRow(y, row, hints).getText().equals(r.getText())) {
                            same++;
                            break;
                        }
                    } catch (ReaderException e) {
                        // nothing in this row
                    }
            }
            return same >= 3;
        }

        private ReadCode add(CodeType type, DecoderResult r, ResultPoint[] points) {
            return add(type, r.getText(), r.getByteSegments(), r.getRawBytes(), points);
        }

        private ReadCode add(CodeType type, String text, List<byte[]> segments, byte[] raw, ResultPoint[] points) {
            if (type == null || text == null || text.isEmpty() && (raw == null || raw.length == 0))
                return null;
            text = repaired(text);
            // UPC-A is an EAN-13 with a zero at the start.
            if (type == CodeType.EAN_13 && text.length() == 13 && text.charAt(0) == '0') {
                type = CodeType.UPC_A;
                text = text.substring(1);
            }
            boolean readable = !text.isEmpty() && isText(text);
            ReadCode code = new ReadCode(type, readable ? text : null);
            code.raw = raw;
            code.inverted = negative;
            if (!readable)
                code.data = bytes(text, segments, raw);
            float[] area = area(place != null ? place : points);
            code.x = (area[0] + area[2]) / 2;
            code.y = (area[1] + area[3]) / 2;
            found.add(code, area);
            return code;
        }

        private float[] area(ResultPoint[] points) {
            float[] a = {1, 1, 0, 0};
            for (ResultPoint p : points == null ? new ResultPoint[0] : points) {
                if (p == null)
                    continue;
                float px = p.getX() / width, py = p.getY() / height, x = px;
                if (turned) { // back to the right
                    x = 1 - py;
                    py = px;
                }
                if (mirrored)
                    x = 1 - x;
                x = left + x * part;
                float y = top + py * part;
                a[0] = Math.min(a[0], x);
                a[1] = Math.min(a[1], y);
                a[2] = Math.max(a[2], x);
                a[3] = Math.max(a[3], y);
            }
            return a[0] > a[2] ? new float[]{left, top, left + part, top + part} : a;
        }
    }

    // ---------------------------------------------------------------- the content

    private static CodeType type(Result r) {
        BarcodeFormat format = r.getBarcodeFormat();
        if (format == null)
            return null;
        switch (format) {
            case PDF_417:
                return CodeType.PDF417;
            case CODE_128:
                return CodeType.CODE_128;
            case CODE_39:
                return CodeType.CODE_39;
            case CODE_93:
                return CodeType.CODE_93;
            case EAN_13:
                return CodeType.EAN_13;
            case EAN_8:
                return CodeType.EAN_8;
            case UPC_A:
                return CodeType.UPC_A;
            case UPC_E:
                return CodeType.UPC_E;
            case ITF:
                return CodeType.ITF;
            case CODABAR:
                return CodeType.CODABAR;
            case RSS_14:
                return CodeType.DATA_BAR;
            case RSS_EXPANDED:
                return CodeType.DATA_BAR_EXPANDED;
            default:
                return null;
        }
    }

    /** The control characters that belong to texts: ends of lines, and what the parts of a GS1 number are separated by. */
    private static boolean isText(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\uFFFD' || c == 127 || c < 32 && c != '\t' && c != '\n' && c != '\r' && c != 4 && c < 28)
                return false;
        }
        return true;
    }

    private static byte[] bytes(String text, List<byte[]> segments, byte[] raw) {
        int length = 0;
        for (byte[] s : segments == null ? Collections.<byte[]>emptyList() : segments)
            length += s.length;
        if (length > 0) {
            byte[] all = new byte[length];
            int at = 0;
            for (byte[] s : segments) {
                System.arraycopy(s, 0, all, at, s.length);
                at += s.length;
            }
            return all;
        }
        byte[] latin = text.isEmpty() ? null : encoded(text, "ISO-8859-1");
        return latin != null ? latin : raw != null ? raw : new byte[0];
    }

    /** Null when some of the characters cannot be written so. */
    private static byte[] encoded(String text, String charset) {
        try {
            ByteBuffer out = Charset.forName(charset).newEncoder().encode(CharBuffer.wrap(text));
            byte[] bytes = new byte[out.remaining()];
            out.get(bytes);
            return bytes;
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /** A text in UTF-8 comes from some kinds of codes by its bytes (two strange characters instead of an accented one). */
    static String repaired(String text) {
        boolean plain = true;
        for (int i = 0; i < text.length(); i++)
            plain &= text.charAt(i) < 128;
        if (plain)
            return text;
        for (String charset : new String[]{"ISO-8859-1", "windows-1252"}) {
            byte[] bytes = encoded(text, charset);
            if (bytes != null)
                try {
                    return CodeEncoder.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                } catch (CharacterCodingException e) {
                    // it is not UTF-8
                }
        }
        return text;
    }

    /** The number of the mask of a QR code from the information about its format, which is next to the corner at the top left. */
    static int mask(BitMatrix bits, boolean mirrored) {
        int read = 0;
        for (int i = 0; i < 15; i++) {
            int x = i < 8 ? 8 : i == 8 ? 7 : 14 - i, y = i < 6 ? i : i < 8 ? i + 1 : 8;
            if (mirrored ? bits.get(y, x) : bits.get(x, y))
                read |= 1 << i;
        }
        int best = 0, distance = 16;
        for (int data = 0; data < 32; data++) {
            int rest = data;
            for (int i = 0; i < 10; i++)
                rest = rest << 1 ^ (rest >> 9) * 0x537;
            int different = Integer.bitCount(((data << 10 | rest) ^ 0x5412) ^ read);
            if (different < distance) {
                distance = different;
                best = data & 7;
            }
        }
        return best;
    }
}
