package cz.absolutno.sifry.braille;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Paint.Cap;
import android.graphics.Paint.Style;
import android.graphics.Typeface;
import android.os.Parcel;
import android.os.Parcelable;
import androidx.core.content.ContextCompat;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

public final class BrailleView extends View {

    private final BrailleTouch dots = new BrailleTouch();
    private int strokeId;
    private final float wd;
    private final Paint pDash, pFill, pText;
    private final int textColor;
    private OnChangeListener ocl = null;
    /** The setting "Potvrdit po zadání tahem": every touch begins a new cell, which is taken when the finger goes up. */
    private boolean tah = false;

    public BrailleView(Context ctx, AttributeSet as) {
        super(ctx, as);

        wd = Utils.dpToPix(3);

        pDash = new Paint();
        pDash.setColor(ContextCompat.getColor(ctx, R.color.mainColor));
        pDash.setAntiAlias(true);
        pDash.setStrokeWidth(wd);
        pDash.setStrokeCap(Cap.ROUND);
        pDash.setStyle(Style.STROKE);

        pFill = new Paint(pDash);
        pFill.setStyle(Style.FILL);

        pText = new Paint();
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTypeface(Typeface.DEFAULT_BOLD);
        textColor = isInEditMode() ? Color.WHITE : ContextCompat.getColor(ctx, R.color.priColor);
        pText.setAntiAlias(true);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int index = e.getActionIndex();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                strokeId = e.getPointerId(0);
                if (tah) clear();
                changed(dots.down(e.getX(), e.getY()));
                if (ocl != null) ocl.onChange(getVal(), true);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                changed(dots.tap(e.getX(index), e.getY(index)));
                break;
            case MotionEvent.ACTION_MOVE:
                int first = e.findPointerIndex(strokeId);
                if (first >= 0)
                    changed(dots.move(e.getX(first), e.getY(first), e.getPointerCount() == 1));
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                // The drag is led by the first finger: it ends with it, the others only tap.
                if (e.getPointerId(index) != strokeId || !dots.isActive())
                    break;
                changed(dots.up());
                if (tah) {
                    if (ocl != null) ocl.onChange(getVal(), false);
                    clear();
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                dots.cancel();
                if (tah) clear();
                break;
        }
        return true;
    }

    private void changed(boolean changed) {
        if (!changed)
            return;
        playSoundEffect(SoundEffectConstants.CLICK);
        if (ocl != null) ocl.onChange(getVal(), true);
        invalidate();
    }

    public int getVal() {
        return dots.getVal();
    }

    public void clear() {
        dots.setVal(0);
        if (ocl != null) ocl.onChange(0, false);
        invalidate();
    }

    public void setTah(boolean tah) {
        if (this.tah == tah)
            return;
        this.tah = tah;
        clear();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dots.setSize(w, h);
        float o = 2 * (float) Math.PI * dots.getRadius();
        pDash.setPathEffect(new DashPathEffect(new float[]{o / 48, o / 16}, 0));
    }

    @Override
    public void onDraw(Canvas c) {
        super.onDraw(c);
        for (int i = 0; i < 6; i++)
            drawOne(c, i, dots.isMarked(i));
    }

    private void drawOne(Canvas c, int ix, boolean b) {
        float x = dots.getX(ix), y = dots.getY(ix), r = dots.getRadius();
        c.drawCircle(x, y, r, pDash);
        if (b) c.drawCircle(x, y, r - 2 * wd, pFill);

        pText.setTextSize(Math.min(2 * r - 5 * wd, getResources().getDimensionPixelSize(R.dimen.defTextSize)));
        pText.setColor(b ? Color.WHITE : textColor);
        c.drawText(String.valueOf(ix + 1), x, y - (pText.ascent() + pText.descent()) / 2, pText);
    }

    public interface OnChangeListener {
        void onChange(int x, boolean down);
    }

    public void setOnChangeListener(OnChangeListener ocl) {
        this.ocl = ocl;
    }

    @Override
    protected void onRestoreInstanceState(Parcelable in) {
        if (!(in instanceof SavedState)) {
            super.onRestoreInstanceState(in);
            return;
        }

        SavedState state = (SavedState) in;
        super.onRestoreInstanceState(state.getSuperState());
        state.apply(this);
    }

    @Override
    protected Parcelable onSaveInstanceState() {
        SavedState state = new SavedState(super.onSaveInstanceState());
        state.read(this);
        return state;
    }


    private static final class SavedState extends BaseSavedState {

        private boolean tah;
        private int val;

        SavedState(Parcelable in) {
            super(in);
        }

        void read(BrailleView bv) {
            tah = bv.tah;
            val = bv.getVal();
        }

        SavedState(Parcel in) {
            super(in);
            tah = (in.readInt() != 0);
            val = in.readInt();
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
            super.writeToParcel(dest, flags);
            dest.writeInt(tah ? 1 : 0);
            dest.writeInt(val);
        }

        void apply(BrailleView bv) {
            bv.tah = tah;
            bv.dots.setVal(val);
            bv.invalidate();
        }

        @SuppressWarnings("unused")
        public static final Parcelable.Creator<SavedState> CREATOR = new Parcelable.Creator<SavedState>() {
            public SavedState createFromParcel(Parcel in) {
                return new SavedState(in);
            }

            public SavedState[] newArray(int size) {
                return new SavedState[size];
            }
        };

    }

}
