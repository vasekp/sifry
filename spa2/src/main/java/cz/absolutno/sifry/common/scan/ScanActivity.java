package cz.absolutno.sifry.common.scan;

import android.Manifest;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.FragmentActivity;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;

/**
 * A screen that scans a code: it reads by itself, no picture is kept. What was read, and what is done with it, is up to the
 * descendants.
 */
public abstract class ScanActivity<T> extends FragmentActivity implements ScanCamera.Listener<T> {

    private static final String STATE_ASKED = "asked";
    /** The text under the frame needs this height. */
    private static final int ROOM_DP = 100;

    private ScanCamera<T> camera;
    private TextView message, refusal;
    private View frame, settings;
    /** The person was asked for the permission here: once is enough. */
    private boolean asked;
    /** The question of the system is on the screen. */
    private boolean asking;

    /** The label in the manifest is in the language of the system, which may differ from the one of the app. */
    protected abstract int title();

    /** The text that tells what to do. */
    protected abstract int hint();

    protected abstract ScanCamera.Reader<T> reader();

    /** False when it is not what is wanted: the text of {@link #refusal()} shows and the scanning goes on. */
    protected abstract boolean accept(T what);

    /** The text about something that is not wanted; 0 when everything is. */
    protected int refusal() {
        return 0;
    }

    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                asking = false;
                begin();
            });

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        App.updateLocale();
        setTitle(title());
        if (getActionBar() != null)
            getActionBar().setDisplayHomeAsUpEnabled(true);
        setContentView(R.layout.scan_layout);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        message = findViewById(R.id.tsMessage);
        refusal = findViewById(R.id.tsRefusal);
        if (refusal() != 0)
            refusal.setText(refusal());
        frame = findViewById(R.id.tsFrame);
        settings = findViewById(R.id.tsSettings);
        settings.setOnClickListener(v -> CameraPermission.openAppSettings(this));
        ((View) findViewById(R.id.tsBox).getParent()).addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL || b - t != oldB - oldT)
                v.post(() -> {
                    sizeFrame(r - l, b - t);
                    placeText(r - l, b - t);
                });
        });
        camera = new ScanCamera<>(findViewById(R.id.tsPicture), frame, reader(), this);
        asked = state != null && state.getBoolean(STATE_ASKED);
        if (!CameraPermission.isGranted(this) && !asked) {
            asked = asking = true;
            permission.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_ASKED, asked);
    }

    /** On a tablet the frame is larger: around a small one there would be a lot of the picture where nothing is searched for. */
    private void sizeFrame(int width, int height) {
        int least = getResources().getDimensionPixelSize(R.dimen.scanFrame), side = Math.max(least, Math.min(width, height) * 11 / 20);
        ViewGroup.LayoutParams p = frame.getLayoutParams();
        if (p.width == side)
            return;
        p.width = p.height = side;
        frame.setLayoutParams(p);
        camera.fill();
    }

    /** The text is under the frame; on a phone turned on its side there is no room for it there, but there is next to it. */
    private void placeText(int width, int height) {
        View box = findViewById(R.id.tsBox);
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) box.getLayoutParams();
        int side = (width - frame.getLayoutParams().width) / 2, margins = p.leftMargin + p.rightMargin;
        boolean aside = width > height && (height - frame.getLayoutParams().height) / 2 < ROOM_DP * getResources().getDisplayMetrics().density;
        p.gravity = aside ? Gravity.LEFT | Gravity.CENTER_VERTICAL : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.width = aside ? side - margins : FrameLayout.LayoutParams.WRAP_CONTENT;
        box.setLayoutParams(p);
    }

    /** Also after the question of the system and after its settings, where the permission may have changed. */
    @Override
    protected void onResume() {
        super.onResume();
        begin();
    }

    @Override
    protected void onPause() {
        camera.stop();
        super.onPause();
    }

    private void begin() {
        if (asking)
            return;
        boolean granted = CameraPermission.isGranted(this);
        show(granted ? hint() : R.string.tScanDenied, granted);
        settings.setVisibility(granted ? View.GONE : View.VISIBLE);
        if (granted)
            camera.start();
    }

    private void show(int text, boolean works) {
        message.setText(text);
        frame.setVisibility(works ? View.VISIBLE : View.INVISIBLE);
        if (!works)
            refusal.setVisibility(View.GONE);
    }

    @Override
    public void onReady(boolean works) {
        show(works ? hint() : R.string.tScanUnavailable, works);
    }

    @Override
    public void onRead(T what) {
        if (isFinishing())
            return;
        if (!accept(what)) {
            refusal.setVisibility(View.VISIBLE); // read out by itself (a live region)
            return;
        }
        frame.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        finish();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
