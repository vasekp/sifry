package cz.absolutno.sifry.panels;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;

/**
 * The two letters A and B in the bar of a pane; the pane that is shown is highlighted. A tap switches to the other
 * pane, a long press shows what is open in both (the pane does that, the view only draws).
 */
public final class PaneSwitchView extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int activeFill, activeText, inactiveText;
    private final float diameter;
    private final float padding;
    private int current = 0;

    public PaneSwitchView(Context ctx) {
        this(ctx, null);
    }

    public PaneSwitchView(Context ctx, AttributeSet as) {
        super(ctx, as);
        float density = getResources().getDisplayMetrics().density;
        diameter = 22 * density;
        padding = 6 * density;
        activeFill = ContextCompat.getColor(ctx, R.color.markColor);
        activeText = ContextCompat.getColor(ctx, R.color.onMarkColor);
        inactiveText = ContextCompat.getColor(ctx, R.color.iconOffColor);
        fill.setStyle(Paint.Style.FILL);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setTextSize(14 * density);
        setClickable(true);
        TypedValue tv = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true))
            setBackgroundResource(tv.resourceId);
    }

    /** The pane (0 = A, 1 = B) that is shown. */
    public void setCurrent(int pane) {
        if (pane != current) {
            current = pane;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = Math.round(2 * diameter + 2 * padding);
        int height = Math.round(diameter + 2 * padding);
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cy = getHeight() / 2f;
        for (int i = 0; i < PanelModel.PANES; i++) {
            float cx = padding + diameter * (i + 0.5f);
            boolean active = (i == current);
            if (active) {
                fill.setColor(activeFill);
                canvas.drawCircle(cx, cy, diameter / 2, fill);
            }
            text.setColor(active ? activeText : inactiveText);
            canvas.drawText(PanelModel.letter(i), cx, cy - (text.ascent() + text.descent()) / 2, text);
        }
    }

}
