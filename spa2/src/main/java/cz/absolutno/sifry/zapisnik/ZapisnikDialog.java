package cz.absolutno.sifry.zapisnik;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;


/**
 * The simple dialogs of the logbook: a question with a button (a confirmation of a deletion), and a choice from a short
 * list (the menu of a row). They are fragments, so they survive the rotation; the answer goes to the screen that asked
 * (through the fragment result of its child manager, under the key the screen has chosen), together with the
 * {@code extra} data it passed, because after the screen was re-created nothing else would remind it what the question
 * was about.
 */
public final class ZapisnikDialog extends DialogFragment {

    static final String RESULT_CHOICE = "choice";
    static final String RESULT_EXTRA = "extra";

    private static final String ARG_KEY = "key";
    private static final String ARG_TITLE = "title";
    private static final String ARG_MESSAGE = "message";
    private static final String ARG_POSITIVE = "positive";
    private static final String ARG_ITEMS = "items";
    private static final String ARG_CODES = "codes";
    private static final String ARG_EXTRA = "extra";

    /** A question with a confirming button; the result has {@link #RESULT_CHOICE} = 1 and the extra data. */
    static void confirm(Fragment host, String key, CharSequence title, CharSequence message, CharSequence positive, Bundle extra) {
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putCharSequence(ARG_TITLE, title);
        args.putCharSequence(ARG_MESSAGE, message);
        args.putCharSequence(ARG_POSITIVE, positive);
        args.putBundle(ARG_EXTRA, extra);
        show(host, args);
    }

    /** A list of commands; the result has {@link #RESULT_CHOICE} = the code of the chosen one and the extra data. */
    static void choose(Fragment host, String key, CharSequence title, CharSequence[] items, int[] codes, Bundle extra) {
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putCharSequence(ARG_TITLE, title);
        args.putCharSequenceArray(ARG_ITEMS, items);
        args.putIntArray(ARG_CODES, codes);
        args.putBundle(ARG_EXTRA, extra);
        show(host, args);
    }

    private static void show(Fragment host, Bundle args) {
        FragmentManager fm = host.getChildFragmentManager();
        if (fm.isStateSaved())
            return;
        ZapisnikDialog dialog = new ZapisnikDialog();
        dialog.setArguments(args);
        dialog.show(fm, "dialog");
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle state) {
        final Bundle args = requireArguments();
        AlertDialog.Builder b = new AlertDialog.Builder(requireActivity());
        CharSequence title = args.getCharSequence(ARG_TITLE);
        if (title != null)
            b.setTitle(title);
        CharSequence message = args.getCharSequence(ARG_MESSAGE);
        if (message != null)
            b.setMessage(message);
        CharSequence[] items = args.getCharSequenceArray(ARG_ITEMS);
        final int[] codes = args.getIntArray(ARG_CODES);
        if (items != null) {
            b.setItems(items, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    answer(codes != null ? codes[which] : which);
                }
            });
        } else {
            b.setPositiveButton(args.getCharSequence(ARG_POSITIVE), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    answer(1);
                }
            });
            b.setNegativeButton(android.R.string.cancel, null);
        }
        return b.create();
    }

    private void answer(int choice) {
        Bundle args = requireArguments();
        Bundle result = new Bundle();
        result.putInt(RESULT_CHOICE, choice);
        result.putBundle(RESULT_EXTRA, args.getBundle(ARG_EXTRA));
        getParentFragmentManager().setFragmentResult(args.getString(ARG_KEY), result);
    }

}
