package cz.absolutno.sifry.kody;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * The picture of a code as large as fits into the view. A module takes a whole number of pixels, so all the bars are sharp and
 * their widths are right. It is black on white in the dark look as well: otherwise it could not be read.
 */
public final class CodeView extends View {

    private static final int CORNER_DP = 6;

    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect place = new Rect();
    private CodeDrawing drawing;
    private Bitmap bitmap;

    public CodeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        final float corner = CORNER_DP * getResources().getDisplayMetrics().density;
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(place, corner);
            }
        });
        setClipToOutline(true);
    }

    void setDrawing(CodeDrawing drawing) {
        if (this.drawing == drawing)
            return;
        this.drawing = drawing;
        fit();
        invalidate();
    }

    static Bitmap bitmap(CodeDrawing drawing, int scale) {
        int w = drawing.width() * scale, h = drawing.height() * scale;
        return Bitmap.createBitmap(drawing.pixels(scale, Color.BLACK, Color.WHITE), w, h, Bitmap.Config.ARGB_8888);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        fit();
    }

    private void fit() {
        bitmap = null;
        place.setEmpty();
        if (drawing != null && getWidth() > 0 && getHeight() > 0) {
            float most = Math.min(getWidth() / (float) drawing.width(), getHeight() / (float) drawing.height());
            int scale = Math.max((int) most, 1);
            bitmap = bitmap(drawing, scale);
            // A very long code does not fit even with a pixel for a module.
            float shrink = Math.min(most / scale, 1);
            int w = Math.round(bitmap.getWidth() * shrink), h = Math.round(bitmap.getHeight() * shrink);
            int left = (getWidth() - w) / 2, top = (getHeight() - h) / 2;
            place.set(left, top, left + w, top + h);
        }
        invalidateOutline();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bitmap != null)
            canvas.drawBitmap(bitmap, null, place, place.width() == bitmap.getWidth() ? null : smooth);
    }
}
