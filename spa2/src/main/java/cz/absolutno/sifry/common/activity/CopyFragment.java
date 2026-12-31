package cz.absolutno.sifry.common.activity;

import android.content.Context;
import android.content.Intent;
import android.text.ClipboardManager;
import android.view.View;
import android.widget.TextView;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.zapisnik.SaveToStationFragment;

/** A text that was tapped. */
@SuppressWarnings("deprecation")
public final class CopyFragment extends SolutionFragment {

    private String text() {
        return requireArguments().getString(App.VSTUP);
    }

    @Override
    protected void describe(View content, TextView message) {
        message.setText(getString(R.string.patCopyCap, text()));
    }

    @Override
    protected void copy(Context context) {
        //noinspection ConstantConditions
        ((ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE)).setText(text());
    }

    @Override
    protected Intent share(Context context) {
        return new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text()).setType("text/plain");
    }

    @Override
    protected void save() {
        SaveToStationFragment.show(getChildFragmentManager(), text(), null);
    }

}
