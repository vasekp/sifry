package cz.absolutno.sifry.semafor;

/** The directions of both arms for a character (bits 0–7, 0 = down, then clockwise as seen by the viewer). */
public final class SemaforPose {

    final int s1, s2;
    /** False unless there are exactly two directions. */
    final boolean valid;

    public SemaforPose(int x) {
        int i, s1 = -1, s2 = -1;
        for (i = 0; i < 8; i++)
            if ((x & (1 << i)) != 0) {
                s1 = i;
                break;
            }
        for (i++; i < 8; i++)
            if ((x & (1 << i)) != 0) {
                s2 = i;
                break;
            }
        for (i++; i < 8; i++)
            if ((x & (1 << i)) != 0) {
                s2 = -1; // More than two bits: invalid
                break;
            }
        valid = (s1 >= 0) && (s2 >= 0);
        if (s1 == 0 && s2 <= 4) {
            s1 = s2;
            s2 = 8;
        }
        if (s2 == 2) {
            s2 = s1;
            s1 = 2;
        }
        if (s1 == 6) {
            s1 = s2;
            s2 = 6;
        }
        this.s1 = s1;
        this.s2 = s2;
    }

}
