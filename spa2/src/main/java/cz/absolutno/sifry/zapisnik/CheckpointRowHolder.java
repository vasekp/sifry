package cz.absolutno.sifry.zapisnik;

import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import cz.absolutno.sifry.R;

/** The row of a checkpoint in the lists (of the logbook, of a team game and of a game of the archive). */
final class CheckpointRowHolder extends RecyclerView.ViewHolder {

    private final CheckBox check;
    private final TextView name;
    private final TextView time;
    private final TextView solution;
    private final ImageView pin;
    private final TextView files;
    private final TextView note;

    CheckpointRowHolder(View v) {
        super(v);
        check = v.findViewById(R.id.zrCheck);
        name = v.findViewById(R.id.zrName);
        time = v.findViewById(R.id.zrTime);
        solution = v.findViewById(R.id.zrSolution);
        pin = v.findViewById(R.id.zrPin);
        files = v.findViewById(R.id.zrFiles);
        note = v.findViewById(R.id.zrNote);
    }

    /** {@code selecting}: the row shows a check box (the checkpoints are being chosen). */
    void bind(ZapisnikModel model, Checkpoint cp, boolean selecting, boolean checked) {
        check.setVisibility(selecting ? View.VISIBLE : View.GONE);
        check.setChecked(checked);
        name.setText(ZapisnikFormat.displayName(itemView.getContext(), cp));
        String when = cp.fmtCas(System.currentTimeMillis(), ZapisnikFormat.locale(), ZapisnikFormat.timeZone());
        time.setText(when);
        time.setVisibility(when.isEmpty() ? View.GONE : View.VISIBLE);
        solution.setText(cp.reseni.replace('\n', ' ').trim());
        pin.setVisibility(cp.hasGPS() ? View.VISIBLE : View.GONE);
        int count = model.fileCount(cp.id);
        files.setText(String.valueOf(count));
        files.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        note.setVisibility(cp.hasNote() ? View.VISIBLE : View.GONE);
    }
}
