package cz.absolutno.sifry.common.widget;

import android.view.View;
import android.widget.ScrollView;

import cz.absolutno.sifry.R;

/**
 * A screen with an input field: the options ({@code llOptions}, if there are any) and the output ({@code llOutput}) on top,
 * a thin line ({@code vDivider}) and the input ({@code llInput}) at the bottom, where the thumb reaches it and the
 * keyboard only lifts it. On a phone on its side the output is beside the input.
 */
public final class InputPlacer implements PlacedLayout.Placer {

    /** An input that scrolls (more fields) leaves at least this height to the output (dp). */
    private static final int MIN_OUTPUT = 72;

    private final boolean outputRight, optionsByOutput;

    /**
     * On a phone on its side:
     *
     * @param outputRight     the output is on the right of the input, not on the left
     * @param optionsByOutput the options are above the output (and the input is at the top), not above the input
     */
    public InputPlacer(boolean outputRight, boolean optionsByOutput) {
        this.outputRight = outputRight;
        this.optionsByOutput = optionsByOutput;
    }

    public int place(PlacedLayout l, int w, int h) {
        View options = l.findViewById(R.id.llOptions), output = l.findViewById(R.id.llOutput);
        View input = l.findViewById(R.id.llInput), divider = l.findViewById(R.id.vDivider);
        int pad = l.dp(12), gap = l.dp(6), bottom = l.dp(8);
        if (l.isCompact(w, h)) {
            int half = w / 2, width = half - 2 * pad;
            int xOutput = (outputRight ? half : 0) + pad, xInput = (outputRight ? 0 : half) + pad;
            int inputHeight = l.heightOf(input, width), y = gap;
            if (input instanceof ScrollView)
                inputHeight = Math.min(inputHeight, h - gap - bottom);
            int inputTop = optionsByOutput ? gap : h - bottom - inputHeight;
            l.put(input, xInput, inputTop, width, inputHeight);
            if (options != null) {
                int height = l.heightOf(options, width);
                if (optionsByOutput) {
                    l.put(options, xOutput, y, width, height);
                    y += height + gap;
                } else
                    // Above the keyboard there may be room for the field only.
                    l.put(options, xInput, Math.min(gap, inputTop - height), width, height);
            }
            l.put(output, xOutput, y, width, h - y);
            l.put(divider, 0, 0, 0, 0);
        } else {
            int width = w - 2 * pad, y = pad;
            if (options != null) {
                int height = l.heightOf(options, width);
                l.put(options, pad, y, width, height);
                y += height + gap;
            }
            int inputHeight = l.heightOf(input, width);
            if (input instanceof ScrollView)
                inputHeight = Math.min(inputHeight, h - bottom - gap - y - l.dp(MIN_OUTPUT));
            int inputTop = h - bottom - inputHeight;
            l.put(input, pad, inputTop, width, inputHeight);
            l.put(divider, 0, inputTop - gap, w, Math.max(l.dp(0.5f), 1));
            l.put(output, pad, y, width, inputTop - gap - y);
        }
        return h;
    }

}
