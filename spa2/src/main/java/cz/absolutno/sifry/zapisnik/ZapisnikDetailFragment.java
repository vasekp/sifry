package cz.absolutno.sifry.zapisnik;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;
import cz.absolutno.sifry.common.scan.CameraPermission;

/**
 * The detail of a checkpoint: all the fields at once, the times of arrival and departure with a switch each, the
 * position (a button next to the field finds the current one or shows the written one on a map), and the files.
 * Everything is edited in place and saved at once (the text with a short delay after the last key, the rest right
 * away); nothing is confirmed.
 */
public final class ZapisnikDetailFragment extends ZapisnikScreen {

    private static final String ARG_ID = "id";
    private static final String ARG_NEW = "new";
    private static final String ARG_LOCATE = "locate";

    private static final String STATE_CAMERA = "camera";
    private static final String STATE_ONLY_IF_EMPTY = "onlyIfEmpty";

    private static final String KEY_TIME = "time";
    private static final String KEY_DELETE = "delete";
    private static final String KEY_FILE_MENU = "fileMenu";
    private static final String KEY_FILE_DELETE = "fileDelete";
    private static final String EXTRA_WHICH = "which";
    private static final String EXTRA_FOLDER = "folder";

    private static final int CMD_OPEN = 1;
    private static final int CMD_SHARE = 2;
    private static final int CMD_DELETE = 3;

    private static final int F_NAME = 1;
    private static final int F_CODE = 2;
    private static final int F_GPS = 4;
    private static final int F_RESULT = 8;
    private static final int F_SPEC = 16;
    private static final int F_NOTE = 32;

    private static final long SAVE_DELAY_MS = 300;

    static ZapisnikDetailFragment create(String id, boolean isNew, boolean locate) {
        Bundle args = new Bundle();
        args.putString(ARG_ID, id);
        args.putBoolean(ARG_NEW, isNew);
        args.putBoolean(ARG_LOCATE, locate);
        ZapisnikDetailFragment f = new ZapisnikDetailFragment();
        f.setArguments(args);
        return f;
    }

    private String stationId;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable saver = new Runnable() {
        public void run() {
            flush();
        }
    };
    /** The fields in which the person has typed what the model does not know yet. */
    private int dirty;
    private boolean binding;

    private EditText nazev, heslo, gps, reseni, upres, pozn;
    private Button prichodTime, odchodTime, gpsSettings, addButton;
    private Switch prichodOn, odchodOn;
    private ImageButton gpsButton;
    private ProgressBar gpsProgress, filesProgress;
    private TextView gpsMessage, filesTitle, filesNone, filesBusy;
    private LinearLayout filesList;

    private List<Attachment> shownFiles;
    private String cameraPath;
    private boolean pendingOnlyIfEmpty;

    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> startLookup(pendingOnlyIfEmpty));
    private final ActivityResultLauncher<Uri> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), this::onPhotoTaken);
    private final ActivityResultLauncher<String> cameraPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted)
                    takePhoto();
                else
                    CameraPermission.showDenied(requireActivity());
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.PickMultipleVisualMedia(), this::importUris);
    private final ActivityResultLauncher<String[]> documentsLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), this::importUris);

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        stationId = requireArguments().getString(ARG_ID);
        if (state != null) {
            cameraPath = state.getString(STATE_CAMERA);
            pendingOnlyIfEmpty = state.getBoolean(STATE_ONLY_IF_EMPTY);
        }
        getChildFragmentManager().setFragmentResultListener(KEY_TIME, this, (key, result) -> {
            Bundle extra = result.getBundle(ZapisnikTimeDialog.RESULT_EXTRA);
            if (extra == null)
                return;
            final Checkpoint.Time which = extra.getInt(EXTRA_WHICH) == 0 ? Checkpoint.Time.ARRIVAL : Checkpoint.Time.DEPARTURE;
            final long ms = result.getLong(ZapisnikTimeDialog.RESULT_MS);
            model.modify(stationId, c -> c.setTime(which, ms, ZapisnikFormat.timeZone()));
        });
        getChildFragmentManager().setFragmentResultListener(KEY_DELETE, this, (key, result) -> model.remove(stationId));
        getChildFragmentManager().setFragmentResultListener(KEY_FILE_MENU, this, (key, result) -> {
            Attachment a = attachmentOf(result.getBundle(ZapisnikDialog.RESULT_EXTRA));
            if (a == null)
                return;
            switch (result.getInt(ZapisnikDialog.RESULT_CHOICE)) {
                case CMD_OPEN:
                    openFile(a);
                    break;
                case CMD_SHARE:
                    shareFile(a);
                    break;
                case CMD_DELETE:
                    confirmFileDelete(a);
                    break;
                default:
                    break;
            }
        });
        getChildFragmentManager().setFragmentResultListener(KEY_FILE_DELETE, this, (key, result) -> {
            Attachment a = attachmentOf(result.getBundle(ZapisnikDialog.RESULT_EXTRA));
            if (a != null) {
                model.files().remove(a);
                model.filesChanged();
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        View root = inflater.inflate(R.layout.zapisnik_detail, container, false);
        nazev = root.findViewById(R.id.zdNazev);
        heslo = root.findViewById(R.id.zdHeslo);
        gps = root.findViewById(R.id.zdGps);
        reseni = root.findViewById(R.id.zdReseni);
        upres = root.findViewById(R.id.zdUpres);
        pozn = root.findViewById(R.id.zdPozn);
        prichodTime = root.findViewById(R.id.zdPrichodTime);
        odchodTime = root.findViewById(R.id.zdOdchodTime);
        prichodOn = root.findViewById(R.id.zdPrichodOn);
        odchodOn = root.findViewById(R.id.zdOdchodOn);
        gpsButton = root.findViewById(R.id.zdGpsButton);
        gpsProgress = root.findViewById(R.id.zdGpsProgress);
        gpsMessage = root.findViewById(R.id.zdGpsMessage);
        gpsSettings = root.findViewById(R.id.zdGpsSettings);
        filesTitle = root.findViewById(R.id.zdFilesTitle);
        filesProgress = root.findViewById(R.id.zdFilesProgress);
        filesBusy = root.findViewById(R.id.zdFilesBusy);
        filesNone = root.findViewById(R.id.zdFilesNone);
        filesList = root.findViewById(R.id.zdFilesList);
        addButton = root.findViewById(R.id.zdAdd);

        watch(nazev, F_NAME);
        watch(heslo, F_CODE);
        watch(gps, F_GPS);
        watch(reseni, F_RESULT);
        watch(upres, F_SPEC);
        watch(pozn, F_NOTE);

        gps.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                String text = gps.getText().toString();
                String trimmed = text.trim();
                if (!trimmed.equals(text))
                    gps.setText(trimmed);
                flush();
            }
            refreshGps();
        });
        gpsButton.setOnClickListener(v -> onGpsButton());
        gpsButton.setOnLongClickListener(v -> onGpsButtonHeld());
        gpsSettings.setOnClickListener(v -> openAppSettings());

        prichodTime.setOnClickListener(v -> pickTime(Checkpoint.Time.ARRIVAL));
        odchodTime.setOnClickListener(v -> pickTime(Checkpoint.Time.DEPARTURE));
        prichodOn.setOnCheckedChangeListener((b, checked) -> switchTime(Checkpoint.Time.ARRIVAL, checked));
        odchodOn.setOnCheckedChangeListener((b, checked) -> switchTime(Checkpoint.Time.DEPARTURE, checked));
        addButton.setOnClickListener(this::showAddMenu);

        // On a low window (a phone on its side with the keyboard up) the button pinned at the bottom would take most of
        // the little room the fields have, so it steps aside until the window is higher again.
        final View addLine = root.findViewById(R.id.zdAddLine);
        final int tight = dp(300);
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (addButton == null || root.getHeight() <= 0)
                return;
            int visibility = root.getHeight() < tight ? View.GONE : View.VISIBLE;
            if (addButton.getVisibility() != visibility) {
                addButton.setVisibility(visibility);
                addLine.setVisibility(visibility);
            }
        });

        shownFiles = null;
        bind();
        if (state == null) {
            Bundle args = requireArguments();
            if (args.getBoolean(ARG_NEW))
                focusName();
            if (args.getBoolean(ARG_LOCATE)) {
                root.post(() -> {
                    if (isAdded())
                        requestLocate(true);
                });
            }
        }
        return root;
    }

    @Override
    public void onDestroyView() {
        handler.removeCallbacks(saver);
        nazev = heslo = gps = reseni = upres = pozn = null;
        prichodTime = odchodTime = gpsSettings = addButton = null;
        prichodOn = odchodOn = null;
        gpsButton = null;
        gpsProgress = filesProgress = null;
        gpsMessage = filesTitle = filesNone = filesBusy = null;
        filesList = null;
        shownFiles = null;
        super.onDestroyView();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        flush();
        out.putString(STATE_CAMERA, cameraPath);
        out.putBoolean(STATE_ONLY_IF_EMPTY, pendingOnlyIfEmpty);
    }

    @Override
    public void onPause() {
        flush();
        super.onPause();
    }

    @Override
    public void onStop() {
        flush();
        super.onStop();
    }

    // ---------------------------------------------------------------- the bar

    @Override
    protected int getMenuCaps() {
        return HAS_CLEAR;
    }

    @Override
    protected CharSequence getClearTitle() {
        return getString(R.string.tZSmaz);
    }

    @Override
    protected void onClear() {
        ZapisnikDialog.confirm(this, KEY_DELETE, getString(R.string.tZDelQ),
                ZapisnikFormat.deletionNote(requireContext(), model.fileCount(stationId), false),
                getString(R.string.tZSmaz), null);
    }

    // ---------------------------------------------------------------- the fields

    private void watch(final EditText field, final int flag) {
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            public void afterTextChanged(Editable s) {
                if (binding)
                    return;
                dirty |= flag;
                handler.removeCallbacks(saver);
                handler.postDelayed(saver, SAVE_DELAY_MS);
                if (flag == F_GPS) {
                    model.clearGpsFailure(stationId);
                    refreshGps();
                }
            }
        });
    }

    /** Writes what was typed into the model (and so into the file). */
    private void flush() {
        handler.removeCallbacks(saver);
        if (dirty == 0 || nazev == null)
            return;
        final int flags = dirty;
        dirty = 0;
        final String n = nazev.getText().toString();
        final String h = heslo.getText().toString();
        final String g = gps.getText().toString();
        final String r = reseni.getText().toString();
        final String u = upres.getText().toString();
        final String p = pozn.getText().toString();
        model.modify(stationId, c -> {
            if ((flags & F_NAME) != 0)
                c.nazev = n;
            if ((flags & F_CODE) != 0)
                c.heslo = h;
            if ((flags & F_GPS) != 0)
                c.gps = g;
            if ((flags & F_RESULT) != 0)
                c.reseni = r;
            if ((flags & F_SPEC) != 0)
                c.upres = u;
            if ((flags & F_NOTE) != 0)
                c.pozn = p;
        });
    }

    private void focusName() {
        nazev.requestFocus();
        nazev.setSelection(nazev.length());
        nazev.post(() -> {
            if (nazev == null)
                return;
            InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null)
                imm.showSoftInput(nazev, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    // ---------------------------------------------------------------- the model changed

    @Override
    public void onLogbookChanged() {
        if (nazev == null)
            return;
        if (model.station(stationId) == null) {
            leave();
            return;
        }
        bind();
    }

    private void setText(EditText field, String value, int flag) {
        if ((dirty & flag) != 0)
            return; // the person's text is waiting to be saved
        if (field.getText().toString().equals(value))
            return;
        field.setText(value);
        if (field.hasFocus())
            field.setSelection(field.length());
    }

    private void bind() {
        Checkpoint cp = model.station(stationId);
        if (cp == null || nazev == null)
            return;
        binding = true;
        try {
            setText(nazev, cp.nazev, F_NAME);
            setText(heslo, cp.heslo, F_CODE);
            setText(gps, cp.gps, F_GPS);
            setText(reseni, cp.reseni, F_RESULT);
            setText(upres, cp.upres, F_SPEC);
            setText(pozn, cp.pozn, F_NOTE);
            bindTime(prichodOn, prichodTime, cp.prichod);
            bindTime(odchodOn, odchodTime, cp.odchod);
        } finally {
            binding = false;
        }
        refreshGps();
        bindFiles();
    }

    private void bindTime(Switch toggle, Button button, @Nullable Long when) {
        toggle.setChecked(when != null);
        button.setEnabled(when != null);
        button.setText(when == null ? getString(R.string.tZTimeOff)
                : Checkpoint.fmtTime(when, System.currentTimeMillis(), ZapisnikFormat.locale(), ZapisnikFormat.timeZone()));
    }

    // ---------------------------------------------------------------- the times

    private void switchTime(final Checkpoint.Time which, final boolean on) {
        if (binding)
            return;
        model.modify(stationId, c -> c.setTime(which, on, System.currentTimeMillis(), ZapisnikFormat.timeZone()));
    }

    private void pickTime(Checkpoint.Time which) {
        Checkpoint cp = model.station(stationId);
        Long when = cp == null ? null : cp.time(which);
        if (when == null)
            return;
        Bundle extra = new Bundle();
        extra.putInt(EXTRA_WHICH, which == Checkpoint.Time.ARRIVAL ? 0 : 1);
        ZapisnikTimeDialog.show(this, KEY_TIME,
                getString(which == Checkpoint.Time.ARRIVAL ? R.string.tZDPrichod : R.string.tZDOdchod).replace(":", ""),
                when, extra);
    }

    // ---------------------------------------------------------------- the position

    private void refreshGps() {
        if (gps == null)
            return;
        GPSCoordinate.FieldAction action = GPSCoordinate.FieldAction.forText(gps.getText().toString());
        ZapisnikModel.GpsLookup lookup = model.lookup(stationId);
        boolean locating = lookup == ZapisnikModel.GpsLookup.LOCATING;

        gpsProgress.setVisibility(locating ? View.VISIBLE : View.GONE);
        gpsButton.setVisibility(locating ? View.INVISIBLE : View.VISIBLE);
        boolean locate = action.kind == GPSCoordinate.FieldAction.LOCATE;
        gpsButton.setImageResource(locate ? R.drawable.ic_zapisnik_locate : R.drawable.ic_zapisnik_map);
        gpsButton.setContentDescription(getString(locate ? R.string.tZGpsLocate : R.string.tZGpsMap));
        gpsButton.setAlpha(action.kind == GPSCoordinate.FieldAction.UNREADABLE ? 0.4f : 1f);

        CharSequence message = null;
        boolean denied = false;
        if (locating) {
            message = getString(R.string.tZGpsLocating);
        } else if (lookup == ZapisnikModel.GpsLookup.DENIED) {
            message = getString(R.string.tZGpsDenied);
            denied = true;
        } else if (lookup == ZapisnikModel.GpsLookup.FAILED) {
            message = getString(R.string.tZGpsFailed);
        } else if (action.kind == GPSCoordinate.FieldAction.UNREADABLE && !gps.hasFocus()) {
            message = getString(R.string.tZGpsUnreadable);
        }
        gpsMessage.setText(message);
        gpsMessage.setVisibility(message == null ? View.GONE : View.VISIBLE);
        gpsSettings.setVisibility(denied ? View.VISIBLE : View.GONE);
    }

    private void onGpsButton() {
        GPSCoordinate.FieldAction action = GPSCoordinate.FieldAction.forText(gps.getText().toString());
        if (action.kind == GPSCoordinate.FieldAction.LOCATE) {
            requestLocate(false);
        } else if (action.kind == GPSCoordinate.FieldAction.OPEN_MAP) {
            openMap(action.coordinate);
        } else {
            gps.requestFocus();
            gps.setSelection(gps.length());
            gpsMessage.setText(R.string.tZGpsUnreadable);
            gpsMessage.setVisibility(View.VISIBLE);
        }
    }

    /** A long press on the button of a filled-in field offers to replace it with the current position. */
    private boolean onGpsButtonHeld() {
        if (gps.getText().toString().trim().isEmpty())
            return false;
        PopupMenu popup = new PopupMenu(requireContext(), gpsButton);
        popup.getMenu().add(Menu.NONE, 1, Menu.NONE, R.string.tZGpsOverwrite);
        popup.setOnMenuItemClickListener((MenuItem item) -> {
            requestLocate(false);
            return true;
        });
        popup.show();
        return true;
    }

    /** Looks for the current position; the system asks for the permission first when the app does not have it. */
    private void requestLocate(boolean onlyIfEmpty) {
        pendingOnlyIfEmpty = onlyIfEmpty;
        flush();
        if (AndroidLocationProvider.isPermitted(requireContext()))
            startLookup(onlyIfEmpty);
        else
            permissionLauncher.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    private void startLookup(boolean onlyIfEmpty) {
        if (model.station(stationId) == null)
            return;
        // Without the permission the provider reports it at once and the screen shows the message with the way to the settings.
        model.lookupGps(stationId, onlyIfEmpty, new AndroidLocationProvider(requireContext()));
    }

    private void openAppSettings() {
        CameraPermission.openAppSettings(requireContext());
    }

    private void openMap(GPSCoordinate c) {
        Checkpoint cp = model.station(stationId);
        String label = cp == null ? "" : Uri.encode(cp.nazev.trim());
        String where = String.format(Locale.ROOT, "%.6f,%.6f", c.latitude, c.longitude);
        Intent geo = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + where + (label.isEmpty() ? "" : "(" + label + ")")));
        try {
            startActivity(geo);
            return;
        } catch (ActivityNotFoundException e) {
            // no map application: the web page of the map
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(c.mapUrl())));
        } catch (ActivityNotFoundException e) {
            Utils.toast(R.string.tZMapFailed);
        }
    }

    // ---------------------------------------------------------------- the files

    private void bindFiles() {
        if (filesList == null)
            return;
        List<Attachment> files = model.files().files(stationId);
        boolean busy = ZapisnikImporter.shared().isBusy(stationId);
        filesTitle.setText(files.isEmpty() ? getString(R.string.tZFiles) : getString(R.string.tZFilesN, files.size()));
        filesProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        filesBusy.setVisibility(busy ? View.VISIBLE : View.GONE);
        filesNone.setVisibility(files.isEmpty() && !busy ? View.VISIBLE : View.GONE);
        if (files.equals(shownFiles))
            return;
        shownFiles = new ArrayList<>(files);
        filesList.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (final Attachment a : files) {
            View row = inflater.inflate(R.layout.zapisnik_file_row, filesList, false);
            ImageView thumb = row.findViewById(R.id.zfThumb);
            if (a.isImage()) {
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                ZapisnikThumbs.shared().load(thumb, a.key(), model.files().file(a), dp(56));
            } else {
                thumb.setScaleType(ImageView.ScaleType.CENTER);
                thumb.setImageResource(R.drawable.ic_zapisnik_file);
            }
            ((TextView) row.findViewById(R.id.zfName)).setText(a.name);
            String kind = a.kindLabel();
            String size = Formatter.formatShortFileSize(requireContext(), a.size);
            ((TextView) row.findViewById(R.id.zfInfo)).setText(kind.isEmpty() ? size : kind + " · " + size);
            row.setOnClickListener(v -> openFile(a));
            row.setOnLongClickListener(v -> {
                showFileMenu(a);
                return true;
            });
            row.findViewById(R.id.zfMore).setOnClickListener(v -> showFileMenu(a));
            filesList.addView(row);
        }
    }

    @Nullable
    private Attachment attachmentOf(@Nullable Bundle extra) {
        String folder = extra == null ? null : extra.getString(EXTRA_FOLDER);
        if (folder == null)
            return null;
        for (Attachment a : model.files().files(stationId))
            if (a.folder.equals(folder))
                return a;
        return null;
    }

    private void showFileMenu(Attachment a) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_FOLDER, a.folder);
        ZapisnikDialog.choose(this, KEY_FILE_MENU, a.name,
                new CharSequence[]{getString(R.string.tZFileOpen), getString(R.string.tZFileShare), getString(R.string.tZSmaz)},
                new int[]{CMD_OPEN, CMD_SHARE, CMD_DELETE}, extra);
    }

    private void confirmFileDelete(Attachment a) {
        Bundle extra = new Bundle();
        extra.putString(EXTRA_FOLDER, a.folder);
        ZapisnikDialog.confirm(this, KEY_FILE_DELETE, getString(R.string.tZFileDeleteQ), a.name, getString(R.string.tZSmaz), extra);
    }

    private static String mimeType(Attachment a) {
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(a.extension().toLowerCase(Locale.ROOT));
        return type != null ? type : "*/*";
    }

    private Uri uriOf(Attachment a) {
        return FileProvider.getUriForFile(requireContext(), App.fileProviderAuthority(requireContext()), model.files().file(a));
    }

    private void openFile(Attachment a) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uriOf(a), mimeType(a))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Utils.toast(R.string.tZFileOpenFailed);
        }
    }

    private void shareFile(Attachment a) {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(mimeType(a))
                .putExtra(Intent.EXTRA_STREAM, uriOf(a))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, a.name));
        } catch (ActivityNotFoundException e) {
            Utils.toast(R.string.tZFileOpenFailed);
        }
    }

    // ---------------------------------------------------------------- adding files

    private void showAddMenu(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(Menu.NONE, 1, Menu.NONE, R.string.tZPhotoCamera);
        popup.getMenu().add(Menu.NONE, 2, Menu.NONE, R.string.tZPhotoLibrary);
        popup.getMenu().add(Menu.NONE, 3, Menu.NONE, R.string.tZFilePick);
        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    takePhoto();
                    break;
                case 2:
                    galleryLauncher.launch(new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
                    break;
                default:
                    documentsLauncher.launch(new String[]{"*/*"});
                    break;
            }
            return true;
        });
        popup.show();
    }

    private void takePhoto() {
        if (!CameraPermission.isGranted(requireContext())) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            return;
        }
        try {
            File file = ZapisnikImporter.cameraFile(requireContext());
            cameraPath = file.getPath();
            cameraLauncher.launch(FileProvider.getUriForFile(requireContext(), App.fileProviderAuthority(requireContext()), file));
        } catch (IOException | ActivityNotFoundException | IllegalArgumentException | SecurityException e) {
            cameraPath = null;
            Utils.toast(R.string.tZCameraFailed);
        }
    }

    private void onPhotoTaken(boolean taken) {
        String path = cameraPath;
        cameraPath = null;
        if (path == null)
            return;
        File file = new File(path);
        if (taken && file.isFile() && file.length() > 0) {
            ZapisnikImporter.shared().importCameraPhoto(file, stationId);
            model.filesChanged();
        } else {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private void importUris(@Nullable List<Uri> uris) {
        if (uris == null || uris.isEmpty())
            return;
        ZapisnikImporter.shared().importUris(requireContext(), stationId, uris);
        model.filesChanged();
    }
}
