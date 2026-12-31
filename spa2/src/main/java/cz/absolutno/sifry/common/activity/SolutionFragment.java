package cz.absolutno.sifry.common.activity;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import cz.absolutno.sifry.R;

/**
 * What can be done with a solution that was tapped: it can be copied, shared, or saved to a checkpoint of the logbook. A text
 * is in {@link CopyFragment}, a picture in {@link BitmapFragment}.
 */
abstract class SolutionFragment extends DialogFragment {

    /** Fills in what the solution is. */
    protected abstract void describe(View content, TextView message);

    protected abstract void copy(Context context);

    protected abstract Intent share(Context context);

    /** Opens the choice of where to send the solution. */
    protected void share(View button) {
        send(share(requireContext()));
    }

    protected final void send(Intent intent) {
        startActivity(Intent.createChooser(intent, null));
        dismiss();
    }

    /** Opens the choice of a checkpoint. */
    protected abstract void save();

    @NonNull
    @Override
    public final Dialog onCreateDialog(Bundle savedInstanceState) {
        @SuppressLint("InflateParams") // exception for AlertDialog
        View content = LayoutInflater.from(requireActivity()).inflate(R.layout.solution_dialog, null);
        describe(content, (TextView) content.findViewById(R.id.sdMessage));
        content.findViewById(R.id.sdCopy).setOnClickListener(v -> {
            copy(requireContext());
            dismiss();
        });
        content.findViewById(R.id.sdShare).setOnClickListener(this::share);
        content.findViewById(R.id.sdSave).setOnClickListener(v -> save());
        content.findViewById(R.id.sdClose).setOnClickListener(v -> dismiss());
        return new AlertDialog.Builder(requireActivity()).setView(content).create();
    }

}
