package cz.absolutno.sifry.panels;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;

/**
 * The divider between the panes side by side: a bar with a handle in the middle which can be dragged. A double
 * tap brings back equal widths. It lies outside both panes (it has a width of its own in the layout).
 */
public final class PanelDivider extends View {

    private PanelModel model;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int bar, line, handle, handleDragged;
    private final float density;
    private final GestureDetector detector;
    private boolean dragging;
    /** Where the drag began: the position of the finger and the width of the left pane at that moment. */
    private float grabX;
    private float grabLeft;

    public PanelDivider(Context ctx) {
        this(ctx, null);
    }

    public PanelDivider(Context ctx, AttributeSet as) {
        super(ctx, as);
        density = getResources().getDisplayMetrics().density;
        bar = ContextCompat.getColor(ctx, R.color.splitBarColor);
        line = ContextCompat.getColor(ctx, R.color.splitLineColor);
        handle = ContextCompat.getColor(ctx, R.color.splitHandleColor);
        handleDragged = ContextCompat.getColor(ctx, R.color.mainColor);
        detector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (model != null) {
                    model.resetFraction();
                    relayout();
                }
                return true;
            }
        });
        setContentDescription(ctx.getString(R.string.tPaneDivider));
        setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
            }

            @Override
            public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (model != null && (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                    model.nudge(action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1);
                    relayout();
                    return true;
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
    }

    public void attach(PanelModel model) {
        this.model = model;
    }

    private void relayout() {
        ViewParent parent = getParent();
        if (parent != null)
            parent.requestLayout();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (model == null)
            return false;
        detector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // The position is taken in screen coordinates: the divider moves with the finger and in
                // its own coordinates the finger would seem to run away.
                grabX = e.getRawX();
                grabLeft = model.leftWidth();
                dragging = true;
                if (getParent() != null)
                    getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    model.drag(grabLeft + (e.getRawX() - grabX) / density);
                    relayout();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    model.endDrag();
                    invalidate();
                }
                break;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        paint.setColor(bar);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setColor(line);
        canvas.drawRect(0, 0, 1, h, paint);
        canvas.drawRect(w - 1, 0, w, h, paint);
        paint.setColor(dragging ? handleDragged : handle);
        float hw = 5 * density;
        float hh = 44 * density;
        canvas.drawRoundRect(w / 2f - hw / 2, h / 2f - hh / 2, w / 2f + hw / 2, h / 2f + hh / 2, hw / 2, hw / 2, paint);
    }

}
