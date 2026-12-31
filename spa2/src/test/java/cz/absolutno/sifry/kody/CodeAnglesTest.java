package cz.absolutno.sifry.kody;

import static cz.absolutno.sifry.kody.CodecTest.image;
import static cz.absolutno.sifry.kody.CodecTest.make;
import static cz.absolutno.sifry.kody.CodecTest.read;
import static cz.absolutno.sifry.kody.CodecTest.sampleText;

import org.junit.Test;


/** Reading of codes that lie obliquely. */
public class CodeAnglesTest {

    /** The picture turned by an angle, on a larger sheet of paper; soft edges as in a photo. */
    static GreyImage turnedBy(double degrees, GreyImage image, int paper) {
        byte[] pixels = image.source().getMatrix();
        double a = Math.toRadians(degrees), cos = Math.cos(a), sin = Math.sin(a);
        int side = (int) Math.ceil(Math.hypot(image.width, image.height)) + 60;
        byte[] out = new byte[side * side];
        for (int y = 0; y < side; y++)
            for (int x = 0; x < side; x++) {
                double dx = x - side / 2.0, dy = y - side / 2.0, sum = 0;
                double fx = cos * dx + sin * dy + image.width / 2.0, fy = -sin * dx + cos * dy + image.height / 2.0;
                int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy);
                for (int k = 0; k < 4; k++) {
                    int px = x0 + (k & 1), py = y0 + (k >> 1);
                    double weight = ((k & 1) == 0 ? 1 - fx + x0 : fx - x0) * (k >> 1 == 0 ? 1 - fy + y0 : fy - y0);
                    boolean inside = px >= 0 && py >= 0 && px < image.width && py < image.height;
                    sum += weight * (inside ? pixels[py * image.width + px] & 0xFF : paper);
                }
                out[y * side + x] = (byte) Math.round(sum);
            }
        return new GreyImage(side, side, out);
    }

    @Test
    public void codesTurnedByAnAngle() {
        for (CodeType type : CodeType.CREATABLE) {
            CodeDrawing d = make(sampleText(type), type);
            for (int angle : new int[]{8, 30, 45, 200})
                read(type + " " + angle, turnedBy(angle, image(d, 5), 200), type, d.content);
        }
        for (CodeType type : new CodeType[]{CodeType.QR, CodeType.AZTEC, CodeType.DATA_MATRIX}) {
            CodeDrawing d = make("Tohle je delsi text, aby byl kod vetsi nez ten nejmensi 0123456789", type);
            for (int angle = 7; angle < 90; angle += 19)
                read(type + " longer " + angle, turnedBy(angle, image(d, 3), 200), type, d.content);
        }
    }
}
