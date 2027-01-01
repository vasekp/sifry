package cz.absolutno.sifry.common.widget;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

/**
 * A grid of keys that work on the touch, not on the release: grey ones with a text, which turn blue when pressed, and
 * coloured ones with a symbol (delete, confirm). The cells are squares, or with {@code fill} they fill the whole area.
 */
public class ButtonView extends View {

    private int w, h;
    private final Paint p, pKey;
    private OnInputListener oil = null;
    private OnRepeatListener repeatListener = null;
    private int rd = 1, sl = 1, poc;
    private int pressed = -1;
    private final boolean alignLeft;
    private final boolean fill;
    private final float gap, radius, maxText;
    private final int keyColor, keyPressed, textColor;
    private final HoldRepeater repeater = new HoldRepeater();

    private final Runnable release = new Runnable() {
        public void run() {
            pressed = -1;
            invalidate();
        }
    };

    public ButtonView(Context ctx, AttributeSet as) {
        super(ctx, as);

        keyColor = ContextCompat.getColor(ctx, R.color.keyColor);
        keyPressed = ContextCompat.getColor(ctx, R.color.mainColor);
        textColor = isInEditMode() ? Color.WHITE : ContextCompat.getColor(ctx, R.color.priColor);

        p = new Paint();
        p.setAntiAlias(true);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextAlign(Align.CENTER);
        pKey = new Paint();
        pKey.setAntiAlias(true);

        TypedArray ta = ctx.obtainStyledAttributes(as, R.styleable.ButtonView);
        fill = ta.getBoolean(R.styleable.ButtonView_fillCells, false);
        gap = ta.getDimension(R.styleable.ButtonView_keyGap, getResources().getDimension(R.dimen.cislaPadding));
        radius = ta.getDimension(R.styleable.ButtonView_keyRadius, Utils.dpToPix(6));
        ta.recycle();
        maxText = getResources().getDimension(R.dimen.keyTextSize);

        alignLeft = as != null && as.getAttributeBooleanValue(App.XMLNS, "alignLeft", false);
    }

    @Override
    protected final void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        this.w = w;
        this.h = h;
    }

    @Override
    public final void onDraw(Canvas c) {
        super.onDraw(c);
        for (int ix = 0; ix < poc; ix++)
            drawKey(c, ix, getKeyRect(ix, w, h));
    }

    private void drawKey(Canvas c, int ix, RectF r) {
        boolean isPressed = (ix == pressed);
        int color = getIxColor(ix);
        boolean dimmed = isIxDimmed(ix);
        int face, front;
        if (color != 0) {
            face = isPressed ? darker(color) : color;
            front = getIxTextColor(ix);
            if (dimmed) {
                face = withAlpha(face, 0.35f);
                front = withAlpha(textColor, 0.35f);
            }
        } else {
            face = isPressed ? keyPressed : keyColor;
            front = isPressed ? Color.WHITE : textColor;
        }
        pKey.setColor(face);
        c.drawRoundRect(r, radius, radius, pKey);
        float side = Math.min(r.width(), r.height());
        int icon = getIxIcon(ix);
        if (icon != 0) {
            Drawable d = ContextCompat.getDrawable(getContext(), icon);
            if (d == null)
                return;
            d = d.mutate();
            int s = Math.round(Math.min(0.55f * side, Utils.dpToPix(32)));
            int x = Math.round(r.centerX() - s / 2f), y = Math.round(r.centerY() - s / 2f);
            d.setBounds(x, y, x + s, y + s);
            d.setTint(front);
            d.draw(c);
        } else {
            p.setColor(front);
            p.setTextSize(Math.min(0.8f * side, maxText));
            c.drawText(getIxText(ix), r.centerX(), r.centerY() - (p.ascent() + p.descent()) / 2, p);
        }
    }

    /** The colour of a pressed coloured key. */
    static int darker(int color) {
        return Color.argb(Color.alpha(color), (int) (Color.red(color) * 0.75f), (int) (Color.green(color) * 0.75f), (int) (Color.blue(color) * 0.75f));
    }

    private static int withAlpha(int color, float alpha) {
        return Color.argb(Math.round(Color.alpha(color) * alpha), Color.red(color), Color.green(color), Color.blue(color));
    }

    /** The place of a key in an area {@code w} × {@code h} (pixels). */
    protected RectF getKeyRect(int ix, float w, float h) {
        float sep = gap;
        float cw = (w - (sl - 1) * sep) / sl, ch = (h - (rd - 1) * sep) / rd;
        if (!fill) {
            float sz = Math.min(cw, ch);
            if (sz < getResources().getDimensionPixelSize(R.dimen.cislaMinSize)) {
                sep = 0;
                sz = Math.min(w / sl, h / rd);
            }
            cw = ch = sz;
        }
        float ux = cw + sep, uy = ch + sep;
        float x0 = alignLeft ? 0 : w / 2 - sl * ux / 2 + sep / 2;
        float y0 = h / 2 - rd * uy / 2 + sep / 2;
        RectF rf = getRectF(ix);
        return new RectF(x0 + rf.left * ux, y0 + rf.top * uy, x0 + rf.right * ux - sep, y0 + rf.bottom * uy - sep);
    }

    protected final float getGap() {
        return gap;
    }

    /** The place of a key in units of the cells. */
    protected RectF getRectF(int ix) {
        final RectF rf = new RectF();
        final int x = ix % sl, y = ix / sl;
        rf.set(x, y, x + 1, y + 1);
        return rf;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public final boolean onTouchEvent(MotionEvent e) {
        int cnt = e.getPointerCount();
        if (cnt != 1) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_UP:
                repeater.stop();
                postDelayed(release, 100);
                return true;
            case MotionEvent.ACTION_CANCEL:
                repeater.stop();
                release.run();
                return true;
            case MotionEvent.ACTION_DOWN:
                int ix = index(e.getX(), e.getY());
                if (ix != -1) {
                    if (getParent() != null)
                        getParent().requestDisallowInterceptTouchEvent(true);
                    removeCallbacks(release);
                    playSoundEffect(SoundEffectConstants.CLICK);
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    pressed = ix;
                    final int tag = getIxTag(ix);
                    if (oil != null) oil.onInput(tag, getIxText(ix));
                    if (isIxRepeating(ix))
                        repeater.start(new HoldRepeater.Step() {
                            public boolean run() {
                                if (repeatListener == null || !repeatListener.onRepeat(tag))
                                    return false;
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                                return true;
                            }
                        });
                    invalidate();
                    return true;
                }
        }
        return false;
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus)
            repeater.stop();
    }

    @Override
    protected void onDetachedFromWindow() {
        repeater.stop();
        super.onDetachedFromWindow();
    }

    private int index(float xc, float yc) {
        for (int ix = 0; ix < poc; ix++)
            if (getKeyRect(ix, w, h).contains(xc, yc))
                return ix;
        return -1;
    }

    public final void setSize(int rd, int sl, int poc) {
        this.rd = rd;
        this.sl = sl;
        this.poc = poc;
        this.pressed = -1;
        setMinimumWidth(sl * Utils.dpToPix(50));
        setMinimumHeight(rd * Utils.dpToPix(50));
        requestLayout();
        invalidate();
    }

    /** The number of rows of keys. */
    public final int getRows() {
        return rd;
    }

    /** The number of columns of keys. */
    public final int getColumns() {
        return sl;
    }

    @Override
    protected final void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(sizeOf(getSuggestedMinimumWidth(), widthMeasureSpec), sizeOf(getSuggestedMinimumHeight(), heightMeasureSpec));
    }

    private static int sizeOf(int wanted, int spec) {
        switch (MeasureSpec.getMode(spec)) {
            case MeasureSpec.EXACTLY:
                return MeasureSpec.getSize(spec);
            case MeasureSpec.AT_MOST:
                return Math.min(wanted, MeasureSpec.getSize(spec));
            default:
                return wanted;
        }
    }

    protected int getIxTag(int ix) {
        return ix;
    }

    protected String getIxText(int ix) {
        return String.valueOf(ix + 1);
    }

    /** The colour of a coloured key; 0 for the usual grey one. */
    protected int getIxColor(int ix) {
        return 0;
    }

    /** The colour of the symbol or text of a coloured key. */
    protected int getIxTextColor(int ix) {
        return Color.WHITE;
    }

    /** The symbol on the key instead of a text; 0 for none. */
    protected int getIxIcon(int ix) {
        return 0;
    }

    /** The key has nothing to do now, so it is only faint. */
    protected boolean isIxDimmed(int ix) {
        return false;
    }

    /** The key repeats when it is held (delete). */
    protected boolean isIxRepeating(int ix) {
        return false;
    }

    public final void setOnInputListener(OnInputListener oil) {
        this.oil = oil;
    }

    public final void setOnRepeatListener(OnRepeatListener listener) {
        this.repeatListener = listener;
    }

    public interface OnInputListener {
        void onInput(int tag, String text);
    }

    public interface OnRepeatListener {
        /** A key that repeats is held; false when there is nothing more to do. */
        boolean onRepeat(int tag);
    }

}
