package cz.absolutno.sifry.common.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/**
 * Buttons next to each other, spread over the whole width. When they do not fit (a narrow display, a larger font), they are
 * in two columns of the same width, or even in a single one.
 */
public final class ButtonRow extends ViewGroup {

    private static final float GAP_DP = 8;
    private int columns;

    public ButtonRow(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    private int gap() {
        return Math.round(GAP_DP * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int count = getChildCount(), all = 0, widest = 0, height = 0, gap = gap();
        int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        for (int i = 0; i < count; i++) {
            View v = getChildAt(i);
            v.measure(free, free);
            all += v.getMeasuredWidth();
            widest = Math.max(widest, v.getMeasuredWidth());
        }
        all += (count - 1) * gap;
        int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED ? all : MeasureSpec.getSize(widthSpec);
        columns = all <= width ? count : 2 * widest + gap <= width ? 2 : 1;
        for (int i = 0; i < count; i++) {
            View v = getChildAt(i);
            int w = columns == count ? v.getMeasuredWidth() : (width - (columns - 1) * gap) / columns;
            v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), free);
            height = Math.max(height, v.getMeasuredHeight());
        }
        int rows = (count + columns - 1) / columns;
        setMeasuredDimension(width, rows * height + (rows - 1) * gap);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int count = getChildCount(), gap = gap(), used = 0;
        for (int i = 0; i < count; i++)
            used += getChildAt(i).getMeasuredWidth();
        float space = columns < count ? gap : count > 1 ? (r - l - used) / (float) (count - 1) : 0;
        float x = 0;
        int y = 0;
        for (int i = 0; i < count; i++) {
            View v = getChildAt(i);
            v.layout(Math.round(x), y, Math.round(x) + v.getMeasuredWidth(), y + v.getMeasuredHeight());
            x += v.getMeasuredWidth() + space;
            if ((i + 1) % columns == 0) {
                x = 0;
                y += v.getMeasuredHeight() + gap;
            }
        }
    }
}
