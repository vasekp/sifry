package cz.absolutno.sifry.common.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ScrollView;

/** A {@link PlacedLayout} that fills the area and scrolls only when its content does not fit into it (a low screen). */
public final class PlacedScrollView extends ScrollView {

    public PlacedScrollView(Context ctx, AttributeSet as) {
        super(ctx, as);
        setFillViewport(true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        View child = getChildCount() > 0 ? getChildAt(0) : null;
        if (child instanceof PlacedLayout)
            ((PlacedLayout) child).setViewport(MeasureSpec.getSize(heightMeasureSpec));
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

}
