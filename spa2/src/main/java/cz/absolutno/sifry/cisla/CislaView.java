package cz.absolutno.sifry.cisla;

import android.content.Context;
import android.graphics.Color;
import android.graphics.RectF;
import android.util.AttributeSet;

import androidx.core.content.ContextCompat;

import java.util.Locale;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.widget.ButtonView;

/**
 * The keypad: the digits (or letters) of the system, and in the last row the green key that confirms the number (on the
 * left) and the red one that deletes (on the right). The decimal keypad has the zero between them, as on a telephone.
 */
public final class CislaView extends ButtonView {

    /** The tags of the keys that are not digits. */
    public static final int CONFIRM = -1, DELETE = -2;

    private int mod;
    private int zaklad;
    /** The keys with digits, without the two others. */
    private int digits;
    private boolean canConfirm;
    private final int colorConfirm, colorDelete;

    public CislaView(Context ctx, AttributeSet as) {
        super(ctx, as);

        colorConfirm = ContextCompat.getColor(ctx, R.color.entryConfirm);
        colorDelete = ContextCompat.getColor(ctx, R.color.entryDelete);
        setLayout(R.id.idCDCisla, 10, R.id.idCDPrimo1);
    }

    public void setLayout(int mod, int zaklad, int itp) {
        this.mod = mod;
        this.zaklad = zaklad;
        if (mod == R.id.idCDCisla) {
            switch (zaklad) {
                case 2:
                    setKeys(1, 2, 2);
                    break;
                case 3:
                    setKeys(1, 3, 3);
                    break;
                case 8:
                    setKeys(2, 4, 8);
                    break;
                case 10:
                    digits = 10;
                    setSize(4, 3, 12);
                    break;
                case 16:
                    setKeys(4, 4, 16);
                    break;
                default:
                    throw new IllegalArgumentException();
            }
        } else if (mod == R.id.idCDRim) {
            if (itp == R.id.idCDPrimo1 || itp == R.id.idCDPrimo0) {
                setKeys(1, 3, 3);
            } else {
                setKeys(2, 4, 7);
            }
        } else if (mod == R.id.idCDPerm1 || mod == R.id.idCDPerm2)
            setKeys(1, 4, 4);
        else
            throw new IllegalArgumentException();
    }

    /** The digits and below them one more row with the two other keys. */
    private void setKeys(int rows, int cols, int digits) {
        this.digits = digits;
        setSize(rows + 1, cols, digits + 2);
    }

    /** Whether there is a number to confirm; the green key is faint when there is not. */
    public void setCanConfirm(boolean canConfirm) {
        if (this.canConfirm == canConfirm)
            return;
        this.canConfirm = canConfirm;
        invalidate();
    }

    private boolean isDecimal() {
        return mod == R.id.idCDCisla && zaklad == 10;
    }

    @Override
    protected RectF getRectF(int ix) {
        int last = getRows() - 1;
        if (ix >= digits) {
            boolean right = (ix > digits);
            if (isDecimal())
                return new RectF(right ? 2 : 0, last, right ? 3 : 1, last + 1);
            float half = getColumns() / 2f;
            return new RectF(right ? half : 0, last, right ? 2 * half : half, last + 1);
        }
        RectF rf = super.getRectF(ix);
        if (isDecimal() && ix == 9)
            rf.offset(1, 0);
        if (mod == R.id.idCDRim && ix >= 4)
            rf.offset(0.5f, 0);
        return rf;
    }

    @Override
    protected int getIxTag(int ix) {
        if (ix == digits) return CONFIRM;
        if (ix > digits) return DELETE;
        if (mod != R.id.idCDCisla) return 0;
        if (zaklad == 10) {
            if (ix == 9) return 0;
            else return ix + 1;
        } else return ix;
    }

    @Override
    protected String getIxText(int ix) {
        if (ix >= digits)
            return "";
        if (mod == R.id.idCDCisla)
            return String.format(Locale.ROOT, "%X", getIxTag(ix));
        else if (mod == R.id.idCDRim)
            return rimske[ix];
        else if (mod == R.id.idCDPerm1 || mod == R.id.idCDPerm2)
            return String.valueOf((char) ('A' + ix));
        else
            return "";
    }

    @Override
    protected int getIxColor(int ix) {
        return ix == digits ? colorConfirm : ix > digits ? colorDelete : 0;
    }

    @Override
    protected int getIxTextColor(int ix) {
        return ix == digits ? Color.BLACK : Color.WHITE;
    }

    @Override
    protected int getIxIcon(int ix) {
        return ix == digits ? R.drawable.ic_confirm : ix > digits ? R.drawable.ic_entry_delete : 0;
    }

    @Override
    protected boolean isIxDimmed(int ix) {
        return ix == digits && !canConfirm;
    }

    @Override
    protected boolean isIxRepeating(int ix) {
        return ix > digits;
    }

    private static final String rimske[] = {"I", "V", "X", "L", "C", "D", "M"};

}
