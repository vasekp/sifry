package cz.absolutno.sifry.zapisnik;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import java.util.List;

import cz.absolutno.sifry.R;

/**
 * The name of a game of the archive: when checkpoints are archived (an empty name means the suggested one, the date;
 * a name that is already in the archive means adding to that game; the games of the archive can be tapped to pick
 * their names) and when a game is renamed (an empty name or the name of another game is refused). It serves the names of a
 * team game and of its player too ({@link #edit}).
 */
public final class ZapisnikNameDialog extends DialogFragment {

    static final String RESULT_NAME = "name";
    static final String RESULT_EXTRA = "extra";

    private static final String ARG_KEY = "key";
    private static final String ARG_TITLE = "title";
    private static final String ARG_RENAME = "rename";
    private static final String ARG_INITIAL = "initial";
    private static final String ARG_FALLBACK = "fallback";
    private static final String ARG_SUMMARY = "summary";
    private static final String ARG_OWN_ID = "ownId";
    private static final String ARG_EXTRA = "extra";
    private static final String ARG_CAPTION = "caption";
    private static final String ARG_OPTIONAL = "optional";

    /**
     * Archiving: {@code fallback} is the name used when nothing is typed, {@code summary} tells how many checkpoints
     * are archived. Renaming ({@code ownId} = the game): {@code initial} is the name it has.
     */
    static void show(Fragment host, String key, CharSequence title, boolean rename, String initial, String fallback,
                     CharSequence summary, String ownId, Bundle extra) {
        FragmentManager fm = host.getChildFragmentManager();
        if (fm.isStateSaved())
            return;
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putCharSequence(ARG_TITLE, title);
        args.putBoolean(ARG_RENAME, rename);
        args.putString(ARG_INITIAL, initial);
        args.putString(ARG_FALLBACK, fallback);
        args.putCharSequence(ARG_SUMMARY, summary);
        args.putString(ARG_OWN_ID, ownId);
        args.putBundle(ARG_EXTRA, extra);
        show(fm, args);
    }

    /**
     * Another name than that of a game of the archive: {@code caption} stands above the field, {@code note} (or null) over it;
     * {@code optional}: the name may be empty.
     */
    static void edit(FragmentManager fm, String key, CharSequence title, CharSequence caption, String initial, CharSequence note,
                     boolean optional) {
        if (fm.isStateSaved())
            return;
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putCharSequence(ARG_TITLE, title);
        args.putBoolean(ARG_RENAME, true);
        args.putString(ARG_INITIAL, initial);
        args.putCharSequence(ARG_SUMMARY, note);
        args.putCharSequence(ARG_CAPTION, caption);
        args.putBoolean(ARG_OPTIONAL, optional);
        show(fm, args);
    }

    private static void show(FragmentManager fm, Bundle args) {
        ZapisnikNameDialog dialog = new ZapisnikNameDialog();
        dialog.setArguments(args);
        dialog.show(fm, "name");
    }

    private EditText name;
    private TextView note;
    private boolean rename;
    private String fallback;
    private String ownId;
    private boolean optional;

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle state) {
        final Bundle args = requireArguments();
        rename = args.getBoolean(ARG_RENAME);
        fallback = args.getString(ARG_FALLBACK, "");
        ownId = args.getString(ARG_OWN_ID);
        optional = args.getBoolean(ARG_OPTIONAL);
        View view = LayoutInflater.from(requireActivity()).inflate(R.layout.zapisnik_name_dialog, null);
        name = view.findViewById(R.id.znName);
        note = view.findViewById(R.id.znNote);
        TextView summary = view.findViewById(R.id.znSummary);
        CharSequence summaryText = args.getCharSequence(ARG_SUMMARY);
        if (summaryText != null) {
            summary.setText(summaryText);
            summary.setVisibility(View.VISIBLE);
        }
        CharSequence caption = args.getCharSequence(ARG_CAPTION);
        if (caption != null)
            ((TextView) view.findViewById(R.id.znCaption)).setText(caption);
        if (state == null) {
            name.setText(args.getString(ARG_INITIAL, ""));
            name.setSelection(name.length());
        }
        if (!rename)
            name.setHint(fallback);
        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            public void afterTextChanged(Editable s) {
                refresh();
            }
        });
        fillExisting(view);
        AlertDialog dialog = new AlertDialog.Builder(requireActivity())
                .setTitle(args.getCharSequence(ARG_TITLE))
                .setView(view)
                .setPositiveButton(rename ? android.R.string.ok : R.string.tZArcDo, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        answer();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                refresh();
            }
        });
        return dialog;
    }

    /** The games that are in the archive: a tap takes the name of one (when archiving). */
    private void fillExisting(View view) {
        if (rename)
            return;
        List<ArchivedGame> games = ZapisnikModel.shared().gamesNewestFirst();
        if (games.isEmpty())
            return;
        view.findViewById(R.id.znExistingCaption).setVisibility(View.VISIBLE);
        LinearLayout box = view.findViewById(R.id.znExisting);
        for (final ArchivedGame g : games) {
            int dp10 = Math.round(10 * getResources().getDisplayMetrics().density);
            TextView row = new TextView(requireActivity());
            row.setText(g.name);
            row.setTextAppearance(requireActivity(), android.R.style.TextAppearance_Medium);
            row.setPadding(0, dp10, 0, dp10);
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    name.setText(g.name);
                    name.setSelection(name.length());
                }
            });
            box.addView(row);
        }
    }

    private String typed() {
        return name.getText().toString().trim();
    }

    /** Whether the game of this name already exists (the one that is being renamed does not count against itself). */
    private boolean taken(String typed) {
        for (ArchivedGame g : ZapisnikModel.shared().games())
            if (!g.id.equals(ownId) && ZapisnikModel.sameGameName(g.name, typed))
                return true;
        return false;
    }

    private void refresh() {
        String typed = typed();
        boolean ok = true;
        String message = null;
        if (rename) {
            if (typed.isEmpty())
                ok = optional;
            else if (ownId != null && taken(typed)) {
                ok = false;
                message = getString(R.string.tZArcNameTaken);
            }
        } else if (!typed.isEmpty() && taken(typed)) {
            message = getString(R.string.tZArcExistsNote);
        }
        note.setText(message);
        note.setVisibility(message == null ? View.GONE : View.VISIBLE);
        AlertDialog dialog = (AlertDialog) getDialog();
        if (dialog != null && dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(ok);
    }

    private void answer() {
        Bundle args = requireArguments();
        String typed = typed();
        if (!rename && typed.isEmpty())
            typed = fallback;
        Bundle result = new Bundle();
        result.putString(RESULT_NAME, typed);
        result.putBundle(RESULT_EXTRA, args.getBundle(ARG_EXTRA));
        getParentFragmentManager().setFragmentResult(args.getString(ARG_KEY), result);
    }
}
