package cz.absolutno.sifry.vlajky;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.vector.VectorGlyph;
import cz.absolutno.sifry.common.vector.VectorGlyphView;

/** The picture of a flag with a thin frame: without it the white part of a flag would be lost on a white background. */
@SuppressLint("AppCompatCustomView")
public final class FlagImageView extends ImageView implements VectorGlyphView {

    private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private char flag;

    public FlagImageView(Context ctx, AttributeSet as) {
        super(ctx, as);
        frame.setStyle(Paint.Style.STROKE);
        frame.setStrokeWidth(Math.max(1, Utils.dpToPix(0.5f)));
        frame.setColor(ContextCompat.getColor(ctx, R.color.flagFrameColor));
    }

    /** Shows the flag of a letter or of an ICS digit. */
    void setFlag(char c) {
        flag = c;
        setImageDrawable(VlajkySVGs.getInstance().getChar(c).getDrawable());
    }

    @Override
    public VectorGlyph vector() {
        return VlajkySVGs.source(flag).vector();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Drawable picture = getDrawable();
        if (picture == null || picture.getIntrinsicWidth() <= 0 || picture.getIntrinsicHeight() <= 0)
            return;
        rect.set(0, 0, picture.getIntrinsicWidth(), picture.getIntrinsicHeight());
        getImageMatrix().mapRect(rect);
        rect.offset(getPaddingLeft(), getPaddingTop());
        float half = frame.getStrokeWidth() / 2;
        rect.inset(half, half);
        canvas.drawRect(rect, frame);
    }

}
