package cz.absolutno.sifry.common.widget;

import android.view.View;
import android.widget.ScrollView;

import cz.absolutno.sifry.R;

/**
 * A screen with an input field, read from the top: the options ({@code llOptions}, if there are any), the input
 * ({@code llInput}), a thin line ({@code vDivider}) and the output ({@code llOutput}). The field takes the focus when the
 * screen opens, so it does not have to be within reach of the thumb. On a phone on its side the options and the input are
 * on the left and the output is on the right.
 */
public final class InputPlacer implements PlacedLayout.Placer {

    /** An input that scrolls (more fields) leaves at least this height to the output (dp). */
    private static final int MIN_OUTPUT = 72;
    /** At least this much of an input that scrolls is visible above the keyboard: one field (dp). */
    private static final int MIN_INPUT = 76;

    public int place(PlacedLayout l, int w, int h) {
        View options = l.findViewById(R.id.llOptions), output = l.findViewById(R.id.llOutput);
        View input = l.findViewById(R.id.llInput), divider = l.findViewById(R.id.vDivider);
        int pad = l.dp(12), gap = l.dp(6), bottom = l.dp(8);
        boolean side = l.isCompact(w, h), scrolls = input instanceof ScrollView;
        int width = (side ? w / 2 : w) - 2 * pad, top = side ? gap : pad;
        int optionsHeight = l.heightOf(options, width), optionsSpace = optionsHeight > 0 ? optionsHeight + gap : 0;
        int inputHeight = l.heightOf(input, width), inputTop = top + optionsSpace;
        if (side) {
            if (scrolls)
                inputHeight = Math.min(inputHeight, Math.max(h - bottom - inputTop, Math.min(l.dp(MIN_INPUT), h - bottom)));
            // Above the keyboard there may be room for the field only: the options go up under the bar.
            inputTop = Math.min(inputTop, h - bottom - inputHeight);
        } else if (scrolls)
            inputHeight = Math.min(inputHeight, h - bottom - gap - inputTop - l.dp(MIN_OUTPUT));
        l.put(options, pad, inputTop - optionsSpace, width, optionsHeight);
        l.put(input, pad, inputTop, width, inputHeight);
        if (side) {
            l.put(divider, 0, 0, 0, 0);
            l.put(output, w / 2 + pad, top, width, h - top);
        } else {
            int line = inputTop + inputHeight + gap, y = line + gap;
            l.put(divider, 0, line, w, Math.max(l.dp(0.5f), 1));
            l.put(output, pad, y, width, h - y);
        }
        return h;
    }

}
