package cz.absolutno.sifry.common.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ExpandableListView;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;

/**
 * A list of groups that unfold. The arrow is at the right end of the row, as in the iOS app: it points to the right, and
 * down when the group is open.
 */
public final class GroupListView extends ExpandableListView {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;

    public GroupListView(Context ctx, AttributeSet as) {
        super(ctx, as);
        density = getResources().getDisplayMetrics().density;
        setGroupIndicator(null);
        setClipToOutline(true); // the round corners of the card, when the list has one for its background
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(ContextCompat.getColor(ctx, R.color.priColor));
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        float r = 5 * density;
        float x = getWidth() - getPaddingRight() - 8 * density - r;
        for (int i = 0; i < getChildCount(); i++) {
            long position = getExpandableListPosition(getFirstVisiblePosition() + i);
            if (getPackedPositionType(position) != PACKED_POSITION_TYPE_GROUP)
                continue;
            View row = getChildAt(i);
            float y = (row.getTop() + row.getBottom()) / 2f;
            path.rewind();
            if (isGroupExpanded(getPackedPositionGroup(position))) {
                path.moveTo(x - r, y - r / 2);
                path.lineTo(x, y + r / 2);
                path.lineTo(x + r, y - r / 2);
            } else {
                path.moveTo(x - r / 2, y - r);
                path.lineTo(x + r / 2, y);
                path.lineTo(x - r / 2, y + r);
            }
            canvas.drawPath(path, paint);
        }
    }
}
