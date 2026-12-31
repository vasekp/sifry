package cz.absolutno.sifry.zapisnik;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.DatePicker;
import android.widget.TimePicker;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import java.util.Calendar;

import cz.absolutno.sifry.R;

/** The choice of the date and the time of an arrival or a departure. The result carries the moment in milliseconds. */
public final class ZapisnikTimeDialog extends DialogFragment {

    static final String RESULT_MS = "ms";
    static final String RESULT_EXTRA = "extra";

    private static final String ARG_KEY = "key";
    private static final String ARG_TITLE = "title";
    private static final String ARG_MS = "ms";
    private static final String ARG_EXTRA = "extra";

    static void show(Fragment host, String key, CharSequence title, long ms, Bundle extra) {
        show(host.getChildFragmentManager(), key, title, ms, extra);
    }

    static void show(FragmentManager fm, String key, CharSequence title, long ms, Bundle extra) {
        if (fm.isStateSaved())
            return;
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putCharSequence(ARG_TITLE, title);
        args.putLong(ARG_MS, ms);
        args.putBundle(ARG_EXTRA, extra);
        ZapisnikTimeDialog dialog = new ZapisnikTimeDialog();
        dialog.setArguments(args);
        dialog.show(fm, "time");
    }

    private DatePicker datePicker;
    private TimePicker timePicker;

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle state) {
        final Bundle args = requireArguments();
        View view = LayoutInflater.from(requireActivity()).inflate(R.layout.zapisnik_time_dialog, null);
        datePicker = view.findViewById(R.id.ztDate);
        timePicker = view.findViewById(R.id.ztTime);
        timePicker.setIs24HourView(DateFormat.is24HourFormat(requireActivity()));
        if (state == null) {
            Calendar c = Calendar.getInstance(ZapisnikFormat.timeZone());
            c.setTimeInMillis(args.getLong(ARG_MS));
            datePicker.updateDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            setTime(timePicker, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        }
        return new AlertDialog.Builder(requireActivity())
                .setTitle(args.getCharSequence(ARG_TITLE))
                .setView(view)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        answer();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
    }

    private void answer() {
        Bundle args = requireArguments();
        timePicker.clearFocus();
        datePicker.clearFocus();
        Calendar c = Calendar.getInstance(ZapisnikFormat.timeZone());
        c.clear();
        c.set(datePicker.getYear(), datePicker.getMonth(), datePicker.getDayOfMonth(), hour(timePicker), minute(timePicker), 0);
        Bundle result = new Bundle();
        result.putLong(RESULT_MS, c.getTimeInMillis());
        result.putBundle(RESULT_EXTRA, args.getBundle(ARG_EXTRA));
        getParentFragmentManager().setFragmentResult(args.getString(ARG_KEY), result);
    }

    @SuppressWarnings("deprecation")
    private static void setTime(TimePicker p, int hour, int minute) {
        if (Build.VERSION.SDK_INT >= 23) {
            p.setHour(hour);
            p.setMinute(minute);
        } else {
            p.setCurrentHour(hour);
            p.setCurrentMinute(minute);
        }
    }

    @SuppressWarnings("deprecation")
    private static int hour(TimePicker p) {
        return Build.VERSION.SDK_INT >= 23 ? p.getHour() : p.getCurrentHour();
    }

    @SuppressWarnings("deprecation")
    private static int minute(TimePicker p) {
        return Build.VERSION.SDK_INT >= 23 ? p.getMinute() : p.getCurrentMinute();
    }
}
