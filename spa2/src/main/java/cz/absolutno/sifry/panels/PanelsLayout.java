package cz.absolutno.sifry.panels;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

import cz.absolutno.sifry.R;

/**
 * Layout of the window: the panes A and B and the divider between them. It is either both panes side by side with
 * the divider between them, or a single pane on the whole window.
 *
 * <p>A pane that is not visible is not thrown away: it lies next to the visible one, of the same size, and is only
 * invisible, so it keeps its layout and state. When the user switches between A and B ({@link #update}), the panes
 * slide next to each other like pages.
 *
 * <p>The width of the left pane is computed from the width the layout got, so that panes cannot go apart for a
 * moment when the window is resized.
 */
public final class PanelsLayout extends ViewGroup {

    /** A window lower than this (dp) is a phone in landscape: two panes would be too flat. */
    private static final int COMPACT_HEIGHT_DP = 480;
    private static final long PAGE_MS = 220;

    public interface Listener {
        /** The size of the window changed what fits in it (two panes or one). */
        void onLayoutModeChanged();

        /** The user touched the pane (when both are visible): it is the pane used last. */
        void onPaneTouched(int pane);
    }

    private PanelModel model;
    private Listener listener;
    private final View[] panes = new View[PanelModel.PANES];
    private PanelDivider divider;
    /** Which pane is on the window when there is only one: 0 = A, 1 = B, in between while the panes slide. */
    private float page;
    private boolean wasSplit;
    private ValueAnimator pager;
    private int contentWidth;

    private final Runnable modeChanged = new Runnable() {
        public void run() {
            if (listener != null)
                listener.onLayoutModeChanged();
        }
    };

    public PanelsLayout(Context ctx) {
        this(ctx, null);
    }

    public PanelsLayout(Context ctx, AttributeSet as) {
        super(ctx, as);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        panes[0] = findViewById(R.id.paneA);
        panes[1] = findViewById(R.id.paneB);
        divider = (PanelDivider) findViewById(R.id.divider);
    }

    /**
     * The window is closing (the activity is being re-created, for example when the size of the text changes): what
     * waits in the queue would come to a listener whose fragments are gone.
     */
    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(modeChanged);
        super.onDetachedFromWindow();
    }

    public void setModel(PanelModel model, Listener listener) {
        this.model = model;
        this.listener = listener;
        divider.attach(model);
        page = model.focus();
        wasSplit = model.isSplit();
        divider.setVisibility(wasSplit ? VISIBLE : GONE);
        applyPage();
    }

    /**
     * The model changed (another pane is shown, both side by side, swapped panes): lays the panes out again. A
     * switch between A and B is animated when {@code animate} is set.
     */
    public void update(boolean animate) {
        if (model == null)
            return;
        boolean split = model.isSplit();
        divider.setVisibility(split ? VISIBLE : GONE);
        cancelPager();
        float target = model.focus();
        if (!split && !wasSplit && animate && page != target && isLaidOut() && contentWidth > 0) {
            startPager(target);
        } else {
            page = target;
            applyPage();
        }
        wasSplit = split;
        requestLayout();
    }

    private void startPager(final float target) {
        pager = ValueAnimator.ofFloat(page, target);
        pager.setDuration(PAGE_MS);
        pager.setInterpolator(new DecelerateInterpolator());
        pager.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator animation) {
                page = (Float) animation.getAnimatedValue();
                applyTranslation();
            }
        });
        pager.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                pager = null;
                page = target;
                applyPage();
            }
        });
        applyVisibility();
        pager.start();
    }

    private void cancelPager() {
        if (pager != null) {
            pager.removeAllListeners();
            pager.cancel();
            pager = null;
        }
    }

    private void applyPage() {
        applyTranslation();
        applyVisibility();
    }

    private void applyTranslation() {
        if (model == null)
            return;
        boolean split = model.isSplit();
        for (int i = 0; i < panes.length; i++)
            panes[i].setTranslationX(split ? 0 : (i - page) * contentWidth);
    }

    /** What is not visible stays in the layout, only invisible: no touch, no keyboard, no screen reader. */
    private void applyVisibility() {
        if (model == null)
            return;
        for (int i = 0; i < panes.length; i++)
            panes[i].setVisibility(pager != null || model.isShown(i) ? VISIBLE : INVISIBLE);
    }

    private float density() {
        return getResources().getDisplayMetrics().density;
    }

    private int gutter() {
        return Math.round(PanelGeometry.GUTTER * density());
    }

    private int leftWidth(int contentWidth) {
        return Math.min(Math.round(model.leftWidth() * density()), Math.max(contentWidth - gutter(), 0));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
        if (model == null)
            return;
        int cw = Math.max(w - getPaddingLeft() - getPaddingRight(), 0);
        int ch = Math.max(h - getPaddingTop() - getPaddingBottom(), 0);
        boolean compact = getResources().getConfiguration().screenHeightDp < COMPACT_HEIGHT_DP;
        boolean split = model.isSplit();
        boolean canSplit = model.canSplit();
        model.layoutChanged(cw / density(), compact);
        if (split != model.isSplit() || canSplit != model.canSplit())
            post(modeChanged);
        contentWidth = cw;
        if (model.isSplit()) {
            int left = leftWidth(cw);
            int gutter = gutter();
            measureExactly(panes[model.leftPane()], left, ch);
            measureExactly(panes[model.rightPane()], Math.max(cw - gutter - left, 0), ch);
            if (divider.getVisibility() != GONE)
                measureExactly(divider, gutter, ch);
        } else {
            for (View pane : panes)
                measureExactly(pane, cw, ch);
        }
    }

    private static void measureExactly(View v, int width, int height) {
        v.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (model == null)
            return;
        int left0 = getPaddingLeft();
        int top = getPaddingTop();
        int cw = r - l - getPaddingLeft() - getPaddingRight();
        int ch = b - t - getPaddingTop() - getPaddingBottom();
        if (model.isSplit()) {
            int left = leftWidth(cw);
            int gutter = gutter();
            panes[model.leftPane()].layout(left0, top, left0 + left, top + ch);
            if (divider.getVisibility() != GONE)
                divider.layout(left0 + left, top, left0 + left + gutter, top + ch);
            panes[model.rightPane()].layout(left0 + left + gutter, top, left0 + cw, top + ch);
        } else {
            for (View pane : panes)
                pane.layout(left0, top, left0 + cw, top + ch);
        }
        contentWidth = cw;
        applyTranslation();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && model != null && listener != null && model.isSplit()) {
            float x = ev.getX();
            for (int i = 0; i < panes.length; i++) {
                View pane = panes[i];
                if (pane.getVisibility() == VISIBLE && x >= pane.getLeft() && x < pane.getRight()) {
                    listener.onPaneTouched(i);
                    break;
                }
            }
        }
        return false;
    }

}
