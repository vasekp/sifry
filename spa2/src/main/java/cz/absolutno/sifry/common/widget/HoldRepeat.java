package cz.absolutno.sifry.common.widget;

/**
 * When the red delete key is held (like Backspace on a keyboard): the first character goes at once, and when the finger
 * stays, others follow after a while, slowly at first and then faster. The same times as in the iOS app.
 */
public final class HoldRepeat {

    /** How long the finger has to stay on the key before the deleting starts to repeat (ms). */
    public static final long DELAY = 400;

    private HoldRepeat() {
    }

    /** The time to the next repeat when {@code repeats} of them are done: ten characters a second, later twenty (ms). */
    public static long interval(int repeats) {
        return repeats < 8 ? 100 : 50;
    }

}
