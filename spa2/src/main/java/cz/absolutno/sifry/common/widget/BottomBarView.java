package cz.absolutno.sifry.common.widget;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Parcel;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

/**
 * The tabs of a component at the bottom of the screen: all next to each other, the current one in blue with a line
 * below it. A tap chooses a tab; a drag along the bar goes to the next one.
 */
public final class BottomBarView extends LinearLayout {

    private String[] entries = null;
    private int index, root;
    private OnChangeListener ocl = null;

    private final int colorOn, colorOff;
    private final Paint pLine, pTop;
    private final int slop;
    private float downX, downY;

    public BottomBarView(Context ctx, AttributeSet as) {
        super(ctx, as);
        setOrientation(HORIZONTAL);
        setWillNotDraw(false);
        setBackgroundColor(ContextCompat.getColor(ctx, R.color.barColor));
        colorOn = ContextCompat.getColor(ctx, R.color.mainColor);
        colorOff = ContextCompat.getColor(ctx, R.color.captionColor);
        pLine = new Paint();
        pLine.setColor(colorOn);
        pTop = new Paint();
        pTop.setColor(ContextCompat.getColor(ctx, R.color.dividerColor));
        slop = ViewConfiguration.get(ctx).getScaledTouchSlop();
    }

    public void setEntries(String[] entries, int def) {
        this.entries = entries;
        index = root = def;
        removeAllViews();
        setVisibility(entries == null ? GONE : VISIBLE);
        if (entries == null)
            return;
        for (int i = 0; i < entries.length; i++) {
            final int which = i;
            TextView tab = new TextView(getContext());
            tab.setText(entries[i]);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tab.setGravity(Gravity.CENTER);
            tab.setMaxLines(1);
            tab.setMinHeight(Utils.dpToPix(44));
            tab.setBackgroundResource(R.drawable.press_bg);
            tab.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    goTo(which);
                }
            });
            addView(tab, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        }
        showIndex();
    }

    public String[] getEntries() {
        return entries;
    }

    /** The tab the component opened with; the others are opened from it. */
    public int getRoot() {
        return root;
    }

    private void showIndex() {
        for (int i = 0; i < getChildCount(); i++) {
            TextView tab = (TextView) getChildAt(i);
            tab.setTextColor(i == index ? colorOn : colorOff);
            tab.setTypeface(Typeface.DEFAULT, i == index ? Typeface.BOLD : Typeface.NORMAL);
            tab.setSelected(i == index);
        }
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        c.drawRect(0, 0, getWidth(), Math.max(Utils.dpToPix(0.5f), 1), pTop);
        View tab = getChildAt(index);
        if (tab != null)
            c.drawRect(tab.getLeft(), getHeight() - Utils.dpToPix(3), tab.getRight(), getHeight(), pLine);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                return false;
            case MotionEvent.ACTION_MOVE:
                return Math.abs(e.getX() - downX) > 2 * slop && Math.abs(e.getX() - downX) > Math.abs(e.getY() - downY);
        }
        return false;
    }

    @SuppressLint("ClickableViewAccessibility") // the tabs themselves are clickable; this is only the drag along the bar
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP && entries != null) {
            float dx = e.getX() - downX;
            int next = index + (dx < 0 ? 1 : -1);
            if (Math.abs(dx) > 2 * slop && next >= 0 && next < entries.length)
                goTo(next);
        }
        return true;
    }

    /** Goes to a tab. The listener learns of it a while later, not from within the call. */
    public void goTo(final int which) {
        if (entries == null || which == index || which < 0 || which >= entries.length)
            return;
        final int last = index;
        index = which;
        showIndex();
        post(new Runnable() {
            public void run() {
                if (ocl != null && entries != null)
                    ocl.onChange(which, last);
            }
        });
    }

    public interface OnChangeListener {
        void onChange(int curIx, int lastIx);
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
        setEntries(state.entries, state.root);
        index = state.index;
        showIndex();
    }

    @Override
    protected Parcelable onSaveInstanceState() {
        SavedState state = new SavedState(super.onSaveInstanceState());
        state.entries = entries;
        state.index = index;
        state.root = root;
        return state;
    }


    private static final class SavedState extends BaseSavedState {

        private String[] entries;
        private int index, root;

        SavedState(Parcelable in) {
            super(in);
        }

        SavedState(Parcel in) {
            super(in);
            entries = in.createStringArray();
            index = in.readInt();
            root = in.readInt();
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
            super.writeToParcel(dest, flags);
            dest.writeStringArray(entries);
            dest.writeInt(index);
            dest.writeInt(root);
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
