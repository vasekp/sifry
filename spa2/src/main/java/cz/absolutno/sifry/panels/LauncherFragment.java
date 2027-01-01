package cz.absolutno.sifry.panels;

import android.content.Context;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.larvalabs.svgandroid.SVG;
import com.larvalabs.svgandroid.SVGBuilder;

import java.util.Arrays;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.widget.FixedGridLayout;
import cz.absolutno.sifry.mainscreen.AlphaBitmapCacheView;

/**
 * The menu of components (the tiles) that a pane shows while nothing is open in it. A component that is open in the
 * other pane cannot be opened again (the notebook would overwrite its own file, the settings are stored per
 * component), so its tile is greyed out with the letter of that pane; a tap on it goes to that pane.
 */
public final class LauncherFragment extends Fragment {

    /** What the menu needs from the pane that holds it. */
    interface Owner {
        PanelModel model();

        /** The number of the pane (0 = A, 1 = B). */
        int pane();

        void openComponent(Component component);

        /** The tile of a component that is open in the other pane was tapped. */
        void showPaneOf(Component component);
    }

    private static final float BUSY_ALPHA = 0.15f;
    private static final float BUSY_ALPHA_SPLIT = 0.3f;
    private static final float LABEL_MARGIN_DP = 4;

    /** Parsed icons (parsing the SVG is the slow part); every tile makes its own drawable of the shared picture. */
    private static final SparseArray<SVG> ICONS = new SparseArray<>();
    /** The colour the {@link #ICONS} were read for: the light and the dark look may have different pictures. */
    private static int iconsTint;

    private final View[] tiles = new View[Component.values().length];

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        Context context = inflater.getContext();
        FixedGridLayout grid = (FixedGridLayout) inflater.inflate(R.layout.launcher_layout, container, false);
        int tint = ContextCompat.getColor(context, R.color.tintColor);
        if (tint != iconsTint) {
            ICONS.clear();
            iconsTint = tint;
        }
        for (Component c : Component.values()) {
            View tile = inflater.inflate(R.layout.main_item, grid, false);
            AlphaBitmapCacheView icon = tile.findViewById(R.id.icon);
            icon.setImageDrawable(iconOf(context, c.tileIcon).getDrawable());
            icon.setColor(tint);
            ((TextView) tile.findViewById(R.id.text)).setText(c.caption);
            tile.setTag(c);
            tile.setOnClickListener(tileListener);
            grid.addView(tile);
            tiles[c.ordinal()] = tile;
        }
        grid.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l != or - ol)
                    fitLabels();
            }
        });
        return grid;
    }

    /**
     * The size of the captions comes from the size class of the whole screen, but a pane can be much narrower than
     * the screen, and then the longest word would break in the middle. All captions get the same size, shrunk just
     * enough for the longest word of all to fit into the tile.
     */
    private void fitLabels() {
        if (getContext() == null || tiles[0] == null || tiles[0].getWidth() == 0)
            return;
        float full = getResources().getDimension(R.dimen.mainTextSize);
        float room = tiles[0].getWidth() - 2 * getResources().getDisplayMetrics().density * LABEL_MARGIN_DP;
        TextView first = tiles[0].findViewById(R.id.text);
        Paint paint = new Paint(first.getPaint());
        paint.setTextSize(full);
        float longest = 0;
        for (Component c : Component.values())
            for (String word : getString(c.caption).split("\\s+"))
                longest = Math.max(longest, paint.measureText(word));
        float size = longest > room && longest > 0 ? full * room / longest : full;
        for (View tile : tiles) {
            TextView text = tile.findViewById(R.id.text);
            if (Math.abs(text.getTextSize() - size) > 0.5f)
                text.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
    }

    private static SVG iconOf(Context context, int resId) {
        SVG svg = ICONS.get(resId);
        if (svg == null) {
            svg = new SVGBuilder().readFromResource(context.getResources(), resId).build();
            ICONS.put(resId, svg);
        }
        return svg;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void onDestroyView() {
        Arrays.fill(tiles, null);
        super.onDestroyView();
    }

    private Owner owner() {
        return (Owner) getParentFragment();
    }

    /** Greys out the tile of the component that is open in the other pane, and writes the letter of that pane on it. */
    void refresh() {
        Owner owner = owner();
        if (owner == null || getView() == null)
            return;
        PanelModel model = owner.model();
        int busy = model.openInOtherPane(owner.pane());
        float alpha = model.isSplit() ? BUSY_ALPHA_SPLIT : BUSY_ALPHA;
        String letter = PanelModel.letter(1 - owner.pane());
        for (Component c : Component.values()) {
            View tile = tiles[c.ordinal()];
            if (tile == null)
                continue;
            boolean taken = (c.ordinal() == busy);
            float a = taken ? alpha : 1f;
            tile.findViewById(R.id.icon).setAlpha(a);
            tile.findViewById(R.id.text).setAlpha(a);
            TextView badge = tile.findViewById(R.id.badge);
            badge.setVisibility(taken ? View.VISIBLE : View.GONE);
            if (taken) {
                badge.setText(letter);
                tile.setContentDescription(getString(c.caption) + ", "
                        + getString(model.isSplit() ? R.string.tPaneOpenIn : R.string.tPaneOpenInSwitch, letter));
            } else
                tile.setContentDescription(null);
        }
    }

    private final View.OnClickListener tileListener = new View.OnClickListener() {
        public void onClick(View v) {
            Owner owner = owner();
            if (owner == null)
                return;
            Component c = (Component) v.getTag();
            if (owner.model().openInOtherPane(owner.pane()) == c.ordinal())
                owner.showPaneOf(c);
            else
                owner.openComponent(c);
        }
    };

}
