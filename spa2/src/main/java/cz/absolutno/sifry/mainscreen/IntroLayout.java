package cz.absolutno.sifry.mainscreen;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Holds the intro video, which is square. The video is made as large as it takes to cover the whole screen (its longer
 * side as long as the longer side of the screen) and put in the middle; what sticks out is cropped, as with
 * "aspect fill" on iOS.
 */
public final class IntroLayout extends FrameLayout {

    public IntroLayout(Context context) {
        super(context);
    }

    public IntroLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(width, height);
        int side = Math.max(width, height);
        int childSpec = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE)
                child.measure(childSpec, childSpec);
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        int side = Math.max(width, height);
        int x = (width - side) / 2;
        int y = (height - side) / 2;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE)
                child.layout(x, y, x + side, y + side);
        }
    }
}
