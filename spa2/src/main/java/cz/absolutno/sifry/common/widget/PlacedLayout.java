package cz.absolutno.sifry.common.widget;

import android.content.Context;
import android.content.res.Configuration;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/**
 * A layout whose children are placed by code ({@link Placer}) from the real size of the area. A component can be in a
 * pane that takes only a part of the window, so the resource qualifiers (layout-land) do not say what fits into it.
 * Used by the screens of the components, which are arranged as in the iOS app: the solution on top, the entry at the
 * bottom, within reach of the thumb.
 */
public final class PlacedLayout extends ViewGroup {

    public interface Placer {
        /**
         * Places the children by {@link PlacedLayout#put} into the area {@code w} × {@code h} (pixels) and returns the
         * height of the content: {@code h}, or more when it does not fit (inside {@link PlacedScrollView}).
         */
        int place(PlacedLayout layout, int w, int h);
    }

    /** Below this height of the window (a phone on its side) there is one row instead of two and so on. */
    private static final int COMPACT_HEIGHT_DP = 480;

    private static final class Params extends MarginLayoutParams {
        int x, y, w, h;
        boolean placed;

        Params(Context c, AttributeSet as) {
            super(c, as);
        }

        Params(ViewGroup.LayoutParams source) {
            super(source);
        }
    }

    private Placer placer;
    private int viewport;
    private final float density;

    public PlacedLayout(Context ctx, AttributeSet as) {
        super(ctx, as);
        density = getResources().getDisplayMetrics().density;
    }

    public void setPlacer(Placer placer) {
        this.placer = placer;
        requestLayout();
    }

    /** The visible height, when the layout is inside a scroll view. */
    void setViewport(int viewport) {
        this.viewport = viewport;
    }

    public int dp(float dp) {
        return Math.round(dp * density);
    }

    /** A phone on its side: the entry is beside the solution, not below it. */
    public boolean isCompact(int w, int h) {
        Configuration conf = getResources().getConfiguration();
        return conf.screenHeightDp < COMPACT_HEIGHT_DP && w > h;
    }

    /** The height of a child when it is {@code width} wide. */
    public int heightOf(View child, int width) {
        if (child == null || child.getVisibility() == GONE)
            return 0;
        int spec = heightSpec(child);
        child.measure(MeasureSpec.makeMeasureSpec(Math.max(width, 0), MeasureSpec.EXACTLY), spec);
        return child.getMeasuredHeight();
    }

    private static int heightSpec(View child) {
        int height = child.getLayoutParams().height;
        return height > 0 ? MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
                : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
    }

    /** The width of a child as it needs it, at most {@code max}. */
    public int widthOf(View child, int max) {
        if (child == null || child.getVisibility() == GONE)
            return 0;
        child.measure(MeasureSpec.makeMeasureSpec(Math.max(max, 0), MeasureSpec.AT_MOST), heightSpec(child));
        return child.getMeasuredWidth();
    }

    public void put(View child, int x, int y, int w, int h) {
        if (child == null)
            return;
        Params p = (Params) child.getLayoutParams();
        p.x = x;
        p.y = y;
        p.w = Math.max(w, 0);
        p.h = Math.max(h, 0);
        p.placed = true;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED ? viewport : MeasureSpec.getSize(heightMeasureSpec);
        int content = h;
        for (int i = 0; i < getChildCount(); i++)
            ((Params) getChildAt(i).getLayoutParams()).placed = false;
        if (placer != null && w > 0 && h > 0)
            content = placer.place(this, w, h);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Params p = (Params) child.getLayoutParams();
            if (p.placed && child.getVisibility() != GONE)
                child.measure(MeasureSpec.makeMeasureSpec(p.w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(p.h, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(w, MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY ? h : Math.max(content, h));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Params p = (Params) child.getLayoutParams();
            if (child.getVisibility() == GONE)
                continue;
            if (p.placed)
                child.layout(p.x, p.y, p.x + p.w, p.y + p.h);
            else
                child.layout(0, 0, 0, 0);
        }
    }

    @Override
    public LayoutParams generateLayoutParams(AttributeSet as) {
        return new Params(getContext(), as);
    }

    @Override
    protected LayoutParams generateLayoutParams(LayoutParams p) {
        return new Params(p);
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new Params(new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    @Override
    protected boolean checkLayoutParams(LayoutParams p) {
        return p instanceof Params;
    }

    @Override
    public boolean shouldDelayChildPressedState() {
        return false;
    }

}
