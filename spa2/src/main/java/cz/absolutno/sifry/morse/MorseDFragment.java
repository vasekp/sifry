package cz.absolutno.sifry.morse;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.activity.AbstractDecodeFragment;
import cz.absolutno.sifry.common.history.DecodeHistory;
import cz.absolutno.sifry.common.widget.ButtonView.OnInputListener;
import cz.absolutno.sifry.common.widget.PlacedLayout;

public final class MorseDFragment extends AbstractDecodeFragment {

    private TextView vstup;
    private MorseLA adapter;

    @Override
    protected int getMenuCaps() {
        return HAS_CLEAR;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (adapter == null)
            adapter = new MorseLA();
        if (savedInstanceState != null)
            adapter.load(savedInstanceState.getIntegerArrayList(App.VSTUP2));
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.morsed_layout, container, false);

        vstup = v.findViewById(R.id.tvMDVstup);

        ((MorseView) v.findViewById(R.id.mvMDVstup)).setOnInputListener(new OnInputListener() {
            public void onInput(int tag, String text) {
                vstup.append(text);
                adapter.append(tag);
            }
        });

        ((ListView) v.findViewById(R.id.lvMDReseni)).setAdapter(adapter);
        ((ListView) v.findViewById(R.id.lvMDReseni)).setOnItemClickListener(Utils.copyItemClickListener);
        ((PlacedLayout) v.findViewById(R.id.plMain)).setPlacer(placer);
        return v;
    }

    private final PlacedLayout.Placer placer = new PlacedLayout.Placer() {
        public int place(PlacedLayout l, int w, int h) {
            View inputCaption = l.findViewById(R.id.tvMDInputCaption), input = l.findViewById(R.id.llMDInput);
            View results = l.findViewById(R.id.llMDResults), keysCaption = l.findViewById(R.id.tvMDKeysCaption);
            MorseView keys = l.findViewById(R.id.mvMDVstup);
            View delete = l.findViewById(R.id.btDelete);
            boolean compact = l.isCompact(w, h);
            int pad = l.dp(12), gap = l.dp(6), width = w - 2 * pad;

            keys.setOneRow(compact);
            int keysHeight = keys.getKeysHeight(), side = keys.getDeleteSide();
            int keysWidth = compact ? width : Math.min(width, l.dp(600));
            int keysLeft = (w - keysWidth) / 2, keysTop = h - l.dp(8) - keysHeight;
            l.put(keys, keysLeft, keysTop, keysWidth, keysHeight);
            l.put(delete, keysLeft + keysWidth - side, keysTop + keysHeight - side, side, side);
            int captionHeight = l.heightOf(keysCaption, width);
            int bottom = keysTop - gap - captionHeight;
            l.put(keysCaption, pad, bottom, width, captionHeight);
            bottom -= gap;

            int inputCaptionHeight = l.heightOf(inputCaption, width);
            if (compact) {
                int half = w / 2, top = l.dp(4), columnWidth = half - 2 * pad;
                l.put(results, pad, top, columnWidth, bottom - top);
                l.put(inputCaption, half + pad, top, columnWidth, inputCaptionHeight);
                top += inputCaptionHeight;
                l.put(input, half + pad, top, columnWidth, bottom - top);
            } else {
                int y = pad;
                l.put(inputCaption, pad, y, width, inputCaptionHeight);
                y += inputCaptionHeight;
                // A long input scrolls when it would leave nothing for the solution.
                int inputHeight = Math.min(l.heightOf(input, width), Math.max((bottom - y) * 2 / 5, l.dp(44)));
                l.put(input, pad, y, width, inputHeight);
                y += inputHeight + gap;
                l.put(results, pad, y, width, bottom - y);
            }
            return h;
        }
    };

    @Override
    protected void backspace() {
        if (vstup.length() > 0)
            vstup.setText(vstup.getText().subSequence(0, vstup.length() - 1));
        adapter.removeLast();
    }

    @Override
    protected boolean hasDecodeInput() {
        return adapter.hasInput();
    }

    @Override
    protected void clearDecode() {
        vstup.setText("");
        adapter.clear();
    }

    @Override
    protected List<DecodeHistory.Line> getSolutionLines() {
        return adapter.getLines();
    }

    @Override
    protected void showHistory(List<DecodeHistory.Entry> entries) {
        adapter.setHistory(entries);
    }

    @Override
    public void loadData(Bundle data) {
        adapter.load(data.getIntegerArrayList(App.VSTUP2));
    }

    @Override
    public boolean saveData(Bundle data) {
        data.putString(App.VSTUP, adapter.decodeRaw(false, false));
        return true;
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putIntegerArrayList(App.VSTUP2, adapter.getData());
    }

    @Override
    public void onResume() {
        super.onResume();
        String[] znaky = getResources().getStringArray(R.array.saMDZnaky);
        StringBuilder sb = new StringBuilder();
        ArrayList<Integer> raw = adapter.getData();
        for (Integer i : raw)
            sb.append(znaky[i]);
        vstup.setText(sb.toString());
    }


    /** The variants of the solution and below them the deleted ones (all the variants of each), when they are shown. */
    private static final class MorseLA extends BaseAdapter {

        private final String[] varianty;
        private ArrayList<Integer> raw = new ArrayList<>();
        private final ArrayList<DecodeHistory.Line> history = new ArrayList<>();
        /** The positions in {@link #history} where another solution begins. */
        private final ArrayList<Integer> starts = new ArrayList<>();
        private final MorseDecoder md = new MorseDecoder();

        MorseLA() {
            varianty = App.getContext().getResources().getStringArray(R.array.saMDVarianty);
        }

        void load(ArrayList<Integer> raw) {
            this.raw = raw != null ? raw : new ArrayList<Integer>();
            notifyDataSetChanged();
        }

        void setHistory(List<DecodeHistory.Entry> entries) {
            history.clear();
            starts.clear();
            if (entries != null)
                for (DecodeHistory.Entry entry : entries) {
                    starts.add(history.size());
                    history.addAll(entry.lines);
                }
            notifyDataSetChanged();
        }

        boolean hasInput() {
            return !raw.isEmpty();
        }

        void clear() {
            raw = new ArrayList<>();
            notifyDataSetChanged();
        }

        void append(int x) {
            raw.add(x);
            notifyDataSetChanged();
        }

        void removeLast() {
            int sz = raw.size();
            if (sz == 0) return;
            raw.remove(sz - 1);
            notifyDataSetChanged();
        }

        ArrayList<Integer> getData() {
            return raw;
        }

        List<DecodeHistory.Line> getLines() {
            if (raw.isEmpty())
                return Collections.emptyList();
            ArrayList<DecodeHistory.Line> lines = new ArrayList<>();
            for (int i = 0; i < varianty.length; i++)
                lines.add(new DecodeHistory.Line(varianty[i], variant(i)));
            return lines;
        }


        private int liveCount() {
            return raw.isEmpty() ? 0 : varianty.length;
        }

        public int getCount() {
            return liveCount() + history.size();
        }

        private String variant(int ix) {
            return decodeRaw((ix & 1) != 0, (ix & 2) != 0);
        }

        public String getItem(int position) {
            int live = liveCount();
            return position < live ? variant(position) : history.get(position - live).text;
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null)
                convertView = LayoutInflater.from(parent.getContext()).inflate(R.layout.gen_list_item, parent, false);
            TextView tvDesc = convertView.findViewById(R.id.desc);
            TextView tvCont = convertView.findViewById(R.id.cont);
            int old = position - liveCount();
            tvDesc.setText(old < 0 ? varianty[position] : history.get(old).caption);
            tvCont.setText(getItem(position));
            tvCont.setTextColor(ContextCompat.getColor(parent.getContext(), old < 0 ? R.color.priColor : R.color.captionColor));
            // A gap separates the deleted solutions from each other and from the current one.
            int pad = Utils.dpToPix(7);
            convertView.setPadding(0, pad + (starts.contains(old) ? Utils.dpToPix(14) : 0), 0, pad);
            return convertView;
        }


        String decodeRaw(boolean invert, boolean reverse) {
            final int sz = raw.size();
            int l = 0, v = 0;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < sz; i++) {
                int t = raw.get(reverse ? sz - i - 1 : i);
                if (t < 2) {
                    if (invert) t = 1 - t;
                    v = 2 * v + t;
                    l++;
                } else {
                    if (i > 1 || l > 0) /* ignorovat lomítko na začátku */
                        sb.append(md.decode((1 << l) + v));
                    l = 0;
                    v = 0;
                }
            }
            if (l > 0)
                sb.append(md.decode((1 << l) + v));
            return sb.toString();
        }

    }

}
