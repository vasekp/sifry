package cz.absolutno.sifry.kody;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.activity.AbstractRFragment;

/** The tab "Reference": what the kinds of codes look like, what they hold and where they are used. */
public final class KodyRFragment extends AbstractRFragment {

    /** With letters larger than this the text does not fit next to the picture. */
    private static final float LARGE_LETTERS = 1.5f;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        View v = inflater.inflate(R.layout.kodyr_layout, container, false);
        fill(inflater, v.findViewById(R.id.krMatrix), CodeSample.MATRIX);
        fill(inflater, v.findViewById(R.id.krBars), CodeSample.BARS);
        fill(inflater, v.findViewById(R.id.krInfoOnly), CodeSample.INFO_ONLY);
        return v;
    }

    private void fill(LayoutInflater inflater, LinearLayout card, List<CodeSample> samples) {
        boolean large = getResources().getConfiguration().fontScale >= LARGE_LETTERS;
        for (final CodeSample sample : samples) {
            if (card.getChildCount() > 0)
                inflater.inflate(R.layout.kodyr_line, card, true);
            LinearLayout row = (LinearLayout) inflater.inflate(R.layout.kodyr_item, card, false);
            if (large) {
                row.setOrientation(LinearLayout.VERTICAL);
                View text = row.findViewById(R.id.krText);
                text.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                ((ViewGroup.MarginLayoutParams) text.getLayoutParams()).topMargin = getResources().getDimensionPixelSize(R.dimen.kodyRefGap);
            }
            ((CodeView) row.findViewById(R.id.krPicture)).setDrawing(sample.drawing);
            ((TextView) row.findViewById(R.id.krTitle)).setText(sample.type.title);
            String[] parts = getString(description(sample.type)).split("\\|");
            ((TextView) row.findViewById(R.id.krLook)).setText(parts[0]);
            ((TextView) row.findViewById(R.id.krHolds)).setText(getString(R.string.tKodyRefHolds, parts[1]));
            ((TextView) row.findViewById(R.id.krUse)).setText(getString(R.string.tKodyRefUse, parts[2]));
            TextView note = row.findViewById(R.id.krNote);
            if (sample.type.isCreatable()) {
                note.setVisibility(View.GONE);
                row.setOnClickListener(v -> ((KodyComponent) requireParentFragment()).tryOut(sample));
            } else {
                note.setText(sample.type.isReadable() ? R.string.tKodyRefReadOnly : R.string.tKodyRefUnreadable);
                row.setBackground(null);
            }
            card.addView(row);
        }
    }

    /** {what it looks like}|{what it holds}|{where it is used} */
    private static int description(CodeType type) {
        switch (type) {
            case QR:
                return R.string.tKodyRef_qr;
            case MICRO_QR:
                return R.string.tKodyRef_microQR;
            case AZTEC:
                return R.string.tKodyRef_aztec;
            case DATA_MATRIX:
                return R.string.tKodyRef_dataMatrix;
            case PDF417:
                return R.string.tKodyRef_pdf417;
            case EAN_13:
                return R.string.tKodyRef_ean13;
            case EAN_8:
                return R.string.tKodyRef_ean8;
            case UPC_A:
                return R.string.tKodyRef_upca;
            case UPC_E:
                return R.string.tKodyRef_upce;
            case CODE_128:
                return R.string.tKodyRef_code128;
            case CODE_39:
                return R.string.tKodyRef_code39;
            case CODE_93:
                return R.string.tKodyRef_code93;
            case ITF:
                return R.string.tKodyRef_itf;
            case CODABAR:
                return R.string.tKodyRef_codabar;
            case DATA_BAR:
                return R.string.tKodyRef_dataBar;
            case MSI:
                return R.string.tKodyRef_msi;
            default:
                throw new IllegalArgumentException(type.title);
        }
    }

}
