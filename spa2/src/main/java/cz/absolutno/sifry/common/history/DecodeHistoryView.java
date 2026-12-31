package cz.absolutno.sifry.common.history;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.Collections;
import java.util.List;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

/**
 * The deleted solutions below the current one as plain text: in grey, from the newest, each below a thin line. A tap
 * offers to copy it, as with the current solution.
 */
public final class DecodeHistoryView extends LinearLayout {

    public DecodeHistoryView(Context ctx, AttributeSet as) {
        super(ctx, as);
        setOrientation(VERTICAL);
    }

    /** The entries to show; null when the history is off. */
    public void setEntries(List<DecodeHistory.Entry> entries) {
        removeAllViews();
        if (entries == null)
            entries = Collections.emptyList();
        int color = ContextCompat.getColor(getContext(), R.color.captionColor);
        for (DecodeHistory.Entry entry : entries) {
            View line = new View(getContext());
            line.setBackgroundResource(R.color.dividerColor);
            addView(line, new LayoutParams(LayoutParams.MATCH_PARENT, Math.max(Utils.dpToPix(0.5f), 1)));

            TextView text = new TextView(getContext());
            text.setText(entry.lines.get(0).text);
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            text.setTextColor(color);
            text.setPadding(Utils.dpToPix(10), Utils.dpToPix(8), Utils.dpToPix(10), Utils.dpToPix(8));
            text.setContentDescription(getContext().getString(R.string.tHistoryRow, entry.lines.get(0).text));
            text.setOnClickListener(Utils.copyClickListener);
            addView(text, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
    }

}
