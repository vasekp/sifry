package cz.absolutno.sifry.common.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import cz.absolutno.sifry.R;

/**
 * A component above the bar with its tabs. When the keyboard of a phone on its side leaves next to no room, the bar gives
 * its place up: the field that is being written into would not fit otherwise.
 */
public final class TabbedLayout extends LinearLayout {

    /** The bar needs at least this height of the whole (dp). */
    private static final int MIN_HEIGHT = 140;

    public TabbedLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        View bar = findViewById(R.id.bottom_bar);
        boolean low = MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED
                && MeasureSpec.getSize(heightMeasureSpec) < MIN_HEIGHT * getResources().getDisplayMetrics().density;
        bar.getLayoutParams().height = low ? 0 : LayoutParams.WRAP_CONTENT;
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
