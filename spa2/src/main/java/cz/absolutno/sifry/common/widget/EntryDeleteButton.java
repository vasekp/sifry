package cz.absolutno.sifry.common.widget;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

/**
 * The red key that deletes one character: at once on the touch, and one after another while it is held (see
 * {@link HoldRepeat}). What exactly goes is up to the listener. The whole solution at once is deleted by the round
 * cross next to it.
 */
@SuppressLint("AppCompatCustomView")
public final class EntryDeleteButton extends ImageView {

    public interface OnDeleteListener {
        void onDelete();

        /** There is something to delete; when there is not, holding the key stops deleting (and vibrating). */
        boolean hasContent();
    }

    private final GradientDrawable background = new GradientDrawable();
    private final int color, colorPressed;
    private final HoldRepeater repeater = new HoldRepeater();
    private OnDeleteListener listener;

    public EntryDeleteButton(Context ctx, AttributeSet as) {
        super(ctx, as);
        TypedArray ta = ctx.obtainStyledAttributes(as, R.styleable.EntryDeleteButton);
        float radius = ta.getDimension(R.styleable.EntryDeleteButton_keyRadius, Utils.dpToPix(12));
        ta.recycle();
        color = ContextCompat.getColor(ctx, R.color.entryDelete);
        colorPressed = ButtonView.darker(color);
        background.setColor(color);
        background.setCornerRadius(radius);
        setBackground(background);
        setImageResource(R.drawable.ic_entry_delete);
        setScaleType(ScaleType.CENTER);
        setContentDescription(ctx.getString(R.string.tBsp));
        setClickable(true);
    }

    public void setOnDeleteListener(OnDeleteListener listener) {
        this.listener = listener;
    }

    @SuppressLint("ClickableViewAccessibility") // performClick() is there for the screen reader; a touch deletes on the way down
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null)
                    getParent().requestDisallowInterceptTouchEvent(true);
                show(true);
                playSoundEffect(SoundEffectConstants.CLICK);
                delete();
                repeater.start(new HoldRepeater.Step() {
                    public boolean run() {
                        if (listener == null || !listener.hasContent())
                            return false;
                        delete();
                        return true;
                    }
                });
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                release();
                return true;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        delete();
        return true;
    }

    private void delete() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (listener != null)
            listener.onDelete();
    }

    private void show(boolean pressed) {
        background.setColor(pressed ? colorPressed : color);
        setScaleX(pressed ? 0.97f : 1);
        setScaleY(pressed ? 0.97f : 1);
    }

    private void release() {
        repeater.stop();
        show(false);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus)
            release();
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

}
