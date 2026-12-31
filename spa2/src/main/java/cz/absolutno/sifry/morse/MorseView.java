package cz.absolutno.sifry.morse;

import android.content.Context;
import android.graphics.RectF;
import android.util.AttributeSet;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.widget.ButtonView;

/**
 * The keys of the Morse code: the dot and the dash and below them the separator, or all three in one row (dot,
 * separator, dash) on a phone on its side. In the last row there is a free square on the right for the delete key.
 */
public final class MorseView extends ButtonView {

    /** The height of the row with the dot and the dash and of the row with the separator (dp). */
    private static final int SIGNAL_HEIGHT = 100, SEPARATOR_HEIGHT = 76;
    /** The height of the only row (dp). */
    private static final int ROW_HEIGHT = 72;

    private final String[] znaky;
    private boolean oneRow;

    public MorseView(Context ctx, AttributeSet as) {
        super(ctx, as);

        if (isInEditMode())
            znaky = new String[]{".", "-", "/"};
        else
            znaky = getResources().getStringArray(R.array.saMDZnaky);

        setSize(2, 2, 3);
    }

    public void setOneRow(boolean oneRow) {
        if (this.oneRow == oneRow)
            return;
        this.oneRow = oneRow;
        invalidate();
    }

    /** The height of all the keys (pixels). */
    int getKeysHeight() {
        return oneRow ? Utils.dpToPix(ROW_HEIGHT) : Utils.dpToPix(SIGNAL_HEIGHT) + Math.round(getGap()) + Utils.dpToPix(SEPARATOR_HEIGHT);
    }

    /** The side of the free square for the delete key in the bottom right corner (pixels). */
    int getDeleteSide() {
        return Utils.dpToPix(oneRow ? ROW_HEIGHT : SEPARATOR_HEIGHT);
    }

    @Override
    protected RectF getKeyRect(int ix, float w, float h) {
        float gap = getGap();
        float free = w - getDeleteSide() - gap;
        if (oneRow) {
            int place = (ix == 0) ? 0 : (ix == 2) ? 1 : 2;
            float cw = (free - 2 * gap) / 3;
            float x = place * (cw + gap);
            return new RectF(x, 0, x + cw, h);
        }
        float top = h - getDeleteSide();
        if (ix == 2)
            return new RectF(0, top, free, h);
        float cw = (w - gap) / 2;
        float x = ix * (cw + gap);
        return new RectF(x, 0, x + cw, top - gap);
    }

    @Override
    protected String getIxText(int ix) {
        return znaky[ix];
    }

}
