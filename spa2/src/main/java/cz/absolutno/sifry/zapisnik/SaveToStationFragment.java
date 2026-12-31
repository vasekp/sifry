package cz.absolutno.sifry.zapisnik;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

/**
 * The choice of the checkpoint a solution is saved to: a new one, or one of the list or of the team games, the newest first.
 * It opens over the dialog with the solution ({@link cz.absolutno.sifry.common.activity.SolutionFragment}), which closes
 * together with it once the solution is saved.
 */
public final class SaveToStationFragment extends DialogFragment {

    /** Exactly one of the two is not null: a text, or the path of a PNG picture. */
    public static void show(FragmentManager fm, String text, String picture) {
        if (fm.isStateSaved())
            return;
        Bundle args = new Bundle();
        args.putString(App.VSTUP, text);
        args.putString(App.VSTUP1, picture);
        SaveToStationFragment dialog = new SaveToStationFragment();
        dialog.setArguments(args);
        dialog.show(fm, "save");
    }

    private final ZapisnikModel model = ZapisnikModel.shared();

    private boolean isPicture() {
        return requireArguments().getString(App.VSTUP) == null;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle state) {
        View content = LayoutInflater.from(requireActivity()).inflate(R.layout.save_station_dialog, null);
        ((TextView) content.findViewById(R.id.ssHint)).setText(isPicture() ? R.string.tSaveImageHint : R.string.tSaveTextHint);
        ListView list = content.findViewById(R.id.ssList);
        final Rows rows = new Rows();
        list.setAdapter(rows);
        list.setOnItemClickListener((parent, view, position, id) -> save(rows.getItem(position)));
        return new AlertDialog.Builder(requireActivity())
                .setTitle(R.string.tSaveTitle)
                .setView(content)
                .setNegativeButton(R.string.tClose, null)
                .create();
    }

    private void save(Row row) {
        String picture = requireArguments().getString(App.VSTUP1);
        SolutionSaver saver = new SolutionSaver(model, requireArguments().getString(App.VSTUP), picture == null ? null : new File(picture));
        long now = System.currentTimeMillis();
        String saved = row.station != null ? saver.save(row.station.id, now) : saver.saveToNew(row.game, now, game -> create(game, now));
        Checkpoint station = saved == null ? null : model.station(saved);
        if (station == null) {
            new AlertDialog.Builder(requireActivity())
                    .setMessage(R.string.tZFileAddFailed)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        Utils.toast(station.nazev.trim().isEmpty() ? getString(R.string.tSaved) : getString(R.string.tSavedTo, station.nazev));
        if (getParentFragment() instanceof DialogFragment)
            ((DialogFragment) getParentFragment()).dismissAllowingStateLoss(); // this one goes with it
        else
            dismissAllowingStateLoss();
    }

    /** The same as the button of the logbook does; the position only when it is allowed already (nothing is asked here). */
    private String create(String game, long now) {
        Context context = requireContext();
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        boolean locate = sp.getBoolean(ZapisnikStationsFragment.PREF_GPS, false) && AndroidLocationProvider.isPermitted(context);
        return model.addNew(game, now, ZapisnikFormat.timeZone(), sp.getBoolean(ZapisnikStationsFragment.PREF_AUTO, true),
                getString(R.string.patZDDefault), locate ? new AndroidLocationProvider(context) : null);
    }

    // ---------------------------------------------------------------- the list

    private static final class Row {
        /** The name of a team game: a heading, it cannot be chosen. */
        final String heading;
        /** Null = a new one. */
        final Checkpoint station;
        /** The team game of a new checkpoint; null = the own list. */
        final String game;

        Row(String heading, Checkpoint station, String game) {
            this.heading = heading;
            this.station = station;
            this.game = game;
        }
    }

    private final class Rows extends BaseAdapter {

        private final List<Row> rows = new ArrayList<>();

        Rows() {
            add(null, model.items());
            for (ArchivedGame game : model.teamGames()) {
                rows.add(new Row(game.name, null, game.id));
                add(game.id, game.stations);
            }
        }

        /** The newest at the top: a solution is mostly saved to where the team just is. */
        private void add(String game, List<Checkpoint> stations) {
            rows.add(new Row(null, null, game));
            for (int i = stations.size() - 1; i >= 0; i--)
                rows.add(new Row(null, stations.get(i), game));
        }

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Row getItem(int position) {
            return rows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 3;
        }

        @Override
        public int getItemViewType(int position) {
            Row row = rows.get(position);
            return row.heading != null ? 0 : row.station == null ? 1 : 2;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return rows.get(position).heading == null;
        }

        @Override
        public View getView(int position, View view, ViewGroup parent) {
            int type = getItemViewType(position);
            if (view == null)
                view = LayoutInflater.from(requireActivity()).inflate(
                        type == 0 ? R.layout.save_station_heading : type == 1 ? R.layout.save_station_new : R.layout.save_station_row, parent, false);
            Row row = rows.get(position);
            if (type != 1)
                ((TextView) view).setText(type == 0 ? row.heading : ZapisnikFormat.displayName(requireContext(), row.station));
            return view;
        }
    }
}
