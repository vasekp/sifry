package cz.absolutno.sifry.common.scan;

import java.util.List;

/** The size of the pictures of a camera, and how they lie. */
final class CameraPicture {

    private CameraPicture() {
    }

    /** Which of the sizes {width, height} the pictures should have; -1 for an empty list. */
    static int bestSize(List<int[]> sizes, int wantedPixels) {
        int best = -1, bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < sizes.size(); i++) {
            int distance = Math.abs(sizes.get(i)[0] * sizes.get(i)[1] - wantedPixels);
            if (distance < bestDistance) {
                best = i;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** By how much the picture must be turned for a display turned by {@code display} degrees. */
    static int turn(int sensor, boolean front, int display) {
        return front ? (360 - (sensor + display) % 360) % 360 : (sensor - display + 360) % 360;
    }
}
