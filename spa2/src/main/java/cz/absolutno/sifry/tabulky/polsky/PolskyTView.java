package cz.absolutno.sifry.tabulky.polsky;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Paint.Cap;
import android.graphics.Paint.Style;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.vector.VectorGlyph;
import cz.absolutno.sifry.common.vector.VectorGlyphView;
import cz.absolutno.sifry.common.widget.DrawOnWhiteView;
import cz.absolutno.sifry.tabulky.TabulkyGlyph;

public final class PolskyTView extends View implements DrawOnWhiteView, VectorGlyphView {

    private final boolean[] steny = new boolean[4];
    private int x, y, tecky;
    private boolean alt;
    private final int color;
    private final Paint pLine, pFill;

    public PolskyTView(Context ctx, AttributeSet as) {
        super(ctx, as);

        color = isInEditMode() ? Color.WHITE : ContextCompat.getColor(ctx, R.color.priColor);
        pLine = new Paint();
        pLine.setColor(color);
        pLine.setStrokeWidth(Utils.dpToPix(1));
        pLine.setStrokeCap(Cap.ROUND);
        pLine.setAntiAlias(true);
        pLine.setStyle(Style.STROKE);

        pFill = new Paint(pLine);
        pFill.setStyle(Style.FILL);
    }

    public void setIn(int x, int y, int z, boolean alt) {
        this.x = x;
        this.y = y;
        steny[0] = (x >= 1);
        steny[1] = (x <= 1);
        steny[2] = (y >= 1);
        steny[3] = (y <= 1);
        tecky = z;
        this.alt = alt;
        invalidate();
    }

    /** The symbol by its code: 9 · row + 3 · column + dot ({@code alt}: the number of dots, the row and the column). */
    public void setCode(int x, boolean alt) {
        int a = x / 9, b = (x / 3) % 3, c = x % 3;
        if (alt)
            setIn(c, b, a, true);
        else
            setIn(b, a, c, false);
    }

    @Override
    public VectorGlyph vector() {
        return TabulkyGlyph.large(x, y, tecky, alt);
    }

    @Override
    public void onDraw(Canvas c) {
        super.onDraw(c);

        float w = getWidth() - getPaddingLeft() - getPaddingRight();
        float h = getHeight() - getPaddingTop() - getPaddingBottom();
        c.translate(getPaddingLeft(), getPaddingTop());
        if (steny[0])
            c.drawLine(w / 6, h / 4, w / 6, h * 3 / 4, pLine);
        if (steny[1])
            c.drawLine(w * 5 / 6, h / 4, w * 5 / 6, h * 3 / 4, pLine);
        if (steny[2])
            c.drawLine(w / 6, h / 4, w * 5 / 6, h / 4, pLine);
        if (steny[3])
            c.drawLine(w / 6, h * 3 / 4, w * 5 / 6, h * 3 / 4, pLine);
        if (alt)
            for (int i = 0; i < tecky; i++)
                c.drawCircle(w / 2 + w / 4 * (i + (1 - tecky) / 2f), h / 2, w / 18, pFill);
        else
            c.drawCircle(w / 2 + w / 6 * (tecky - 1), h / 2, w / 18, pFill);
    }

    public void drawOnWhite(Canvas c) {
        pLine.setColor(Color.BLACK);
        pFill.setColor(Color.BLACK);
        draw(c);
        pLine.setColor(color);
        pFill.setColor(color);
    }

}