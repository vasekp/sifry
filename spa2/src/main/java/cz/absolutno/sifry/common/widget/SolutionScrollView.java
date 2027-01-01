package cz.absolutno.sifry.common.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Rect;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

import cz.absolutno.sifry.R;

/**
 * Scrolls what was decoded so that its end stays in sight as letters are added: the end of the text {@code follow}, not
 * the end of the history below it.
 */
public final class SolutionScrollView extends ScrollView {

    private final int followId;
    private TextView follow;
    private boolean pending;

    public SolutionScrollView(Context ctx, AttributeSet as) {
        super(ctx, as);
        TypedArray ta = ctx.obtainStyledAttributes(as, R.styleable.SolutionScrollView);
        followId = ta.getResourceId(R.styleable.SolutionScrollView_follow, R.id.tvRes);
        ta.recycle();
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        follow = findViewById(followId);
        if (follow == null)
            return;
        follow.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            public void afterTextChanged(Editable s) {
                showEnd();
            }
        });
    }

    /** Scrolls to the end of the text as soon as the content is laid out. */
    public void showEnd() {
        pending = true;
        requestLayout();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!pending || follow == null || b <= t)
            return;
        pending = false;
        Rect rect = new Rect(0, 0, follow.getWidth(), follow.getHeight());
        offsetDescendantRectToMyCoords((View) follow, rect);
        scrollTo(0, Math.max(rect.bottom + getPaddingBottom() - getHeight(), 0));
    }

}
