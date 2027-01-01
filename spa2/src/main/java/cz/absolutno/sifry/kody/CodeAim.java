package cz.absolutno.sifry.kody;

import cz.absolutno.sifry.common.scan.ScanCamera;

import java.util.List;

/** Finds the code at which the camera is pointed. */
final class CodeAim implements ScanCamera.Reader<ReadCode> {

    private int attempt;
    private ReadCode candidate;

    @Override
    public int wantedPixels() {
        return 1920 * 1080;
    }

    /** Only the frame and as much around it is searched: a code can stick out, its middle cannot. */
    @Override
    public ReadCode read(byte[] data, int width, int height, int turn, int frameSide) {
        if (data.length < width * height)
            return null;
        int frame = frameSide > 0 ? frameSide : Math.min(width, height) / 2;
        GreyImage image = GreyImage.ofFrame(data, width, height, 2 * frame, turn);
        ReadCode code = aimed(CodeReader.readFrame(image, attempt++), frame / (float) image.width, frame / (float) image.height);
        if (code == null)
            return null;
        // A barcode is read wrong now and then (the shortest kinds have no check digit), so it has to come out the same twice.
        boolean sure = code.type.matrix || candidate != null && candidate.isSame(code);
        candidate = code;
        return sure ? code : null;
    }

    /** The one with its middle in the frame ({@code w} × {@code h} of the picture) and the nearest to the middle of it. */
    static ReadCode aimed(List<ReadCode> codes, float w, float h) {
        ReadCode best = null;
        double least = Double.MAX_VALUE;
        for (ReadCode c : codes) {
            double x = (c.x - 0.5) / w, y = (c.y - 0.5) / h, distance = Math.hypot(x, y);
            if (Math.abs(x) <= 0.5 && Math.abs(y) <= 0.5 && distance < least) {
                least = distance;
                best = c;
            }
        }
        return best;
    }
}
