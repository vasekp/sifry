package cz.absolutno.sifry.common.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.TypedValue;
import android.view.View;

import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Swiping the rows of a list sideways: to the right and to the left one command each (such as "Odchod" and "Smazat"),
 * a coloured strip with the name of the command shows behind the row. A command is carried out by swiping the row
 * far enough; the row then returns to its place (the list shows what the command changed).
 */
public final class SwipeCallback extends ItemTouchHelper.Callback {

    public interface Actions {
        /** Whether the row may be swiped in the direction ({@link ItemTouchHelper#LEFT} or {@link ItemTouchHelper#RIGHT}). */
        boolean canSwipe(int position, int direction);

        void onSwiped(int position, int direction);
    }

    public static final int ORANGE = 0xFFE08A00;
    public static final int RED = 0xFFC62828;
    public static final int BLUE = 0xFF1565C0;

    private final Actions actions;
    private final String rightLabel;
    private final String leftLabel;
    private final int rightColor;
    private final int leftColor;
    private final Paint fill = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float margin;
    private boolean enabled = true;

    public SwipeCallback(Context context, Actions actions, String rightLabel, int rightColor, String leftLabel, int leftColor) {
        this.actions = actions;
        this.rightLabel = rightLabel;
        this.leftLabel = leftLabel;
        this.rightColor = rightColor;
        this.leftColor = leftColor;
        float density = context.getResources().getDisplayMetrics().density;
        margin = 16 * density;
        text.setColor(0xFFFFFFFF);
        text.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16, context.getResources().getDisplayMetrics()));
        text.setFakeBoldText(true);
    }

    /** No swiping (while checkpoints are being selected). */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public int getMovementFlags(RecyclerView rv, RecyclerView.ViewHolder holder) {
        int position = holder.getAdapterPosition();
        int flags = 0;
        if (enabled && position != RecyclerView.NO_POSITION) {
            if (actions.canSwipe(position, ItemTouchHelper.RIGHT))
                flags |= ItemTouchHelper.RIGHT;
            if (actions.canSwipe(position, ItemTouchHelper.LEFT))
                flags |= ItemTouchHelper.LEFT;
        }
        return makeMovementFlags(0, flags);
    }

    @Override
    public boolean onMove(RecyclerView rv, RecyclerView.ViewHolder holder, RecyclerView.ViewHolder target) {
        return false;
    }

    @Override
    public boolean isLongPressDragEnabled() {
        return false;
    }

    @Override
    public float getSwipeThreshold(RecyclerView.ViewHolder holder) {
        return 0.5f;
    }

    @Override
    public void onSwiped(RecyclerView.ViewHolder holder, int direction) {
        int position = holder.getAdapterPosition();
        RecyclerView.Adapter<?> adapter = holder.itemView.getParent() instanceof RecyclerView
                ? ((RecyclerView) holder.itemView.getParent()).getAdapter() : null;
        if (position != RecyclerView.NO_POSITION)
            actions.onSwiped(position, direction);
        // The row returns to its place; when the command changed the list, the list shows the new state anyway.
        if (adapter != null)
            adapter.notifyDataSetChanged();
    }

    @Override
    public void onChildDraw(Canvas c, RecyclerView rv, RecyclerView.ViewHolder holder, float dX, float dY,
                            int actionState, boolean isCurrentlyActive) {
        View v = holder.itemView;
        if (dX != 0) {
            boolean right = dX > 0;
            fill.setColor(right ? rightColor : leftColor);
            String label = right ? rightLabel : leftLabel;
            if (right)
                c.drawRect(v.getLeft(), v.getTop(), v.getLeft() + dX, v.getBottom(), fill);
            else
                c.drawRect(v.getRight() + dX, v.getTop(), v.getRight(), v.getBottom(), fill);
            Rect bounds = new Rect();
            text.getTextBounds(label, 0, label.length(), bounds);
            float y = v.getTop() + (v.getHeight() + bounds.height()) / 2f;
            float x = right ? v.getLeft() + margin : v.getRight() - margin - bounds.width();
            c.save();
            if (right)
                c.clipRect(v.getLeft(), v.getTop(), v.getLeft() + dX, v.getBottom());
            else
                c.clipRect(v.getRight() + dX, v.getTop(), v.getRight(), v.getBottom());
            c.drawText(label, x, y, text);
            c.restore();
        }
        super.onChildDraw(c, rv, holder, dX, dY, actionState, isCurrentlyActive);
    }
}
