package cz.absolutno.sifry.common.activity;

import android.graphics.Bitmap;
import android.graphics.Bitmap.Config;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import androidx.fragment.app.FragmentActivity;

import java.util.ArrayList;
import java.util.List;

import cz.absolutno.sifry.common.vector.VectorGlyph;
import cz.absolutno.sifry.common.vector.VectorGlyphView;
import cz.absolutno.sifry.common.widget.DrawOnWhiteView;

/** Graphic characters (encoded or entered) as one picture, which can be copied, shared or saved to a station. */
final class PictureRow {

    private PictureRow() {
    }

    /** Offers the characters in {@code vg} side by side; {@code name} is the name of the shared file. */
    static void offer(FragmentActivity activity, ViewGroup vg, String name) {
        int sz = vg.getChildCount();
        if (sz == 0) return;
        int hMax = 0, wTot = 0;
        for (int i = 0; i < sz; i++) {
            View v = vg.getChildAt(i);
            if (v.getVisibility() == View.GONE) continue;
            int w = v.getWidth();
            int h = v.getHeight() - v.getPaddingTop() - v.getPaddingBottom();
            if (h > hMax) hMax = h;
            wTot += w;
        }
        if (wTot == 0 || hMax == 0) return;
        Bitmap bmp = Bitmap.createBitmap(wTot, hMax, Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(Color.WHITE);
        Drawable drw = vg.getBackground();
        if (drw != null) drw.draw(c);
        for (int i = 0; i < sz; i++) {
            View v = vg.getChildAt(i);
            if (v.getVisibility() == View.GONE) continue;
            int w = v.getWidth();
            int h = v.getHeight() - v.getPaddingTop() - v.getPaddingBottom();
            int d = c.getSaveCount();
            c.save();
            c.translate(0, (hMax - h) / 2 - v.getPaddingTop());
            c.clipRect(0, 0, w, h + v.getPaddingTop() + v.getPaddingBottom());
            if (v instanceof DrawOnWhiteView)
                ((DrawOnWhiteView) v).drawOnWhite(c);
            else
                v.draw(c);
            c.restoreToCount(d);
            c.translate(w, 0);
        }
        BitmapFragment.show(activity, bmp, vector(vg, name));
    }

    /** The same picture as a vector; null when some of the views cannot do it. */
    private static VectorPicture vector(ViewGroup vg, String name) {
        List<VectorGlyph> glyphs = new ArrayList<>();
        for (int i = 0; i < vg.getChildCount(); i++) {
            View v = vg.getChildAt(i);
            if (v.getVisibility() == View.GONE) continue;
            if (!(v instanceof VectorGlyphView)) return null;
            glyphs.add(((VectorGlyphView) v).vector());
        }
        return name == null ? null : new VectorPicture(name, VectorGlyph.row(glyphs));
    }

}
