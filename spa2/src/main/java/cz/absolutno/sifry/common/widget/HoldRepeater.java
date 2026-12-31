package cz.absolutno.sifry.common.widget;

import android.os.Handler;
import android.os.Looper;

/** Repeats a step with the timing of {@link HoldRepeat} until it is stopped (the finger went up) or has nothing to do. */
public final class HoldRepeater {

    public interface Step {
        /** Does the step; false when there was nothing to do, so that the repeating ends. */
        boolean run();
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Step step;
    private int repeats;

    private final Runnable tick = new Runnable() {
        public void run() {
            if (step == null)
                return;
            if (!step.run()) {
                step = null;
                return;
            }
            repeats++;
            if (step != null)
                handler.postDelayed(this, HoldRepeat.interval(repeats));
        }
    };

    public void start(Step step) {
        stop();
        this.step = step;
        repeats = 0;
        handler.postDelayed(tick, HoldRepeat.DELAY);
    }

    public void stop() {
        step = null;
        handler.removeCallbacks(tick);
    }

}
