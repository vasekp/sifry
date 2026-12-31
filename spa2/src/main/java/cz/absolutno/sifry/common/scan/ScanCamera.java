package cz.absolutno.sifry.common.scan;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.TextureView;
import android.view.View;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The camera looking for codes, with its picture in a view. The older interface of the system is used on purpose: it does
 * all that is needed here from Android 5 up to the newest one, with a fraction of the code of Camera2. Everything about the
 * camera, reading the pictures included, happens on a thread of its own.
 */
@SuppressWarnings("deprecation")
public final class ScanCamera<T> implements TextureView.SurfaceTextureListener, DisplayManager.DisplayListener {

    /** Looks for what is wanted in a picture of the camera. Called on the thread of the camera. */
    public interface Reader<T> {
        /** How many pixels the pictures should have. */
        int wantedPixels();

        /**
         * Null when there is nothing. The brightness comes first in {@code data}; the picture has to be turned by
         * {@code turn} degrees to the right to be as the person sees it, and the frame on the screen takes
         * {@code frameSide} of its pixels each way around its middle.
         */
        T read(byte[] data, int width, int height, int turn, int frameSide);
    }

    /** Called on the main thread. */
    interface Listener<T> {
        void onRead(T what);

        void onReady(boolean works);
    }

    private static final int FOCUS_AGAIN_MS = 2000;

    private final TextureView view;
    private final View frame;
    private final Reader<T> reader;
    private final Listener<T> listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final DisplayManager displays;
    private HandlerThread thread;
    private Handler worker;

    // Only on the thread of the camera.
    private Camera camera;
    private final Camera.CameraInfo info = new Camera.CameraInfo();
    private int width, height, turn;

    // Only on the main thread: the size of the picture on the display (0 = not known yet).
    private int shownWidth, shownHeight;
    private volatile int frameSide;

    ScanCamera(TextureView view, View frame, Reader<T> reader, Listener<T> listener) {
        this.view = view;
        this.frame = frame;
        this.reader = reader;
        this.listener = listener;
        displays = (DisplayManager) view.getContext().getSystemService(Context.DISPLAY_SERVICE);
        view.setSurfaceTextureListener(this);
    }

    void start() {
        if (thread != null)
            return;
        thread = new HandlerThread("ScanCamera");
        thread.start();
        worker = new Handler(thread.getLooper());
        displays.registerDisplayListener(this, main);
        if (view.isAvailable())
            open(view.getSurfaceTexture());
    }

    /** The camera is free for other apps when this returns. */
    void stop() {
        if (thread == null)
            return;
        displays.unregisterDisplayListener(this);
        worker.removeCallbacksAndMessages(null);
        worker.post(this::close);
        thread.quitSafely();
        try {
            thread.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        thread = null;
        worker = null;
    }

    // ---------------------------------------------------------------- the thread of the camera

    private void open(final SurfaceTexture texture) {
        final Handler mine = worker;
        final int display = displayDegrees();
        mine.post(() -> {
            if (camera != null)
                return;
            try {
                camera = Camera.open(pickCamera());
                setUp();
                camera.setPreviewTexture(texture);
                turn(display);
                camera.setErrorCallback((error, c) -> tell(mine, false));
                camera.setPreviewCallbackWithBuffer((data, c) -> read(mine, data));
                camera.addCallbackBuffer(new byte[width * height * 3 / 2]);
                camera.startPreview();
                tell(mine, true);
            } catch (IOException | RuntimeException e) {
                close(); // another app has it, or the administrator of the device forbids it
                tell(mine, false);
            }
        });
    }

    private void close() {
        if (camera == null)
            return;
        try {
            camera.setPreviewCallbackWithBuffer(null);
            camera.stopPreview();
        } catch (RuntimeException e) {
            // it failed before; it only has to be let go
        }
        camera.release();
        camera = null;
    }

    private int pickCamera() {
        int count = Camera.getNumberOfCameras();
        for (int i = 0; i < count; i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK)
                return i;
        }
        Camera.getCameraInfo(0, info);
        return 0;
    }

    private void setUp() {
        Camera.Parameters p = camera.getParameters();
        List<int[]> sizes = new ArrayList<>();
        for (Camera.Size size : p.getSupportedPreviewSizes())
            sizes.add(new int[]{size.width, size.height});
        int best = CameraPicture.bestSize(sizes, reader.wantedPixels());
        if (best >= 0)
            p.setPreviewSize(sizes.get(best)[0], sizes.get(best)[1]);
        List<String> focus = p.getSupportedFocusModes();
        boolean again = false;
        if (focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
            p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
        } else if (focus.contains(Camera.Parameters.FOCUS_MODE_AUTO)) {
            p.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
            again = true;
        }
        try {
            camera.setParameters(p);
        } catch (RuntimeException e) {
            again = false; // some devices refuse what they offer: what the camera has set by itself will do
        }
        Camera.Size size = camera.getParameters().getPreviewSize();
        width = size.width;
        height = size.height;
        if (again)
            new Handler(Looper.myLooper()).postDelayed(this::focusAgain, FOCUS_AGAIN_MS);
    }

    private void focusAgain() {
        if (camera == null)
            return;
        try {
            camera.autoFocus((success, c) -> {
            });
        } catch (RuntimeException e) {
            // the next time
        }
        new Handler(Looper.myLooper()).postDelayed(this::focusAgain, FOCUS_AGAIN_MS);
    }

    private void turn(int display) {
        turn = CameraPicture.turn(info.orientation, info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT, display);
        camera.setDisplayOrientation(turn);
        final int w = turn % 180 == 0 ? width : height, h = turn % 180 == 0 ? height : width;
        main.post(() -> {
            shownWidth = w;
            shownHeight = h;
            fill();
        });
    }

    private void read(Handler mine, byte[] data) {
        final T what = reader.read(data, width, height, turn, frameSide);
        if (what != null)
            main.post(() -> {
                if (worker == mine)
                    listener.onRead(what);
            });
        if (camera != null)
            camera.addCallbackBuffer(data);
    }

    private void tell(Handler mine, boolean works) {
        main.post(() -> {
            if (worker == mine)
                listener.onReady(works);
        });
    }

    // ---------------------------------------------------------------- the view

    private int displayDegrees() {
        return view.getDisplay() == null ? 0 : view.getDisplay().getRotation() * 90;
    }

    /**
     * The view stretches the picture over itself; it has to cover the view in its own proportions instead. To be called also
     * when the size of the frame changes.
     */
    void fill() {
        float w = view.getWidth(), h = view.getHeight();
        if (shownWidth == 0 || w == 0 || h == 0)
            return;
        float scale = Math.max(w / shownWidth, h / shownHeight);
        Matrix m = new Matrix();
        m.setScale(shownWidth * scale / w, shownHeight * scale / h, w / 2, h / 2);
        view.setTransform(m);
        frameSide = Math.round(frame.getLayoutParams().width / scale);
    }

    @Override
    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture texture, int w, int h) {
        if (thread != null)
            open(texture);
    }

    @Override
    public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture texture, int w, int h) {
        fill();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture texture) {
        stop();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(@NonNull SurfaceTexture texture) {
    }

    @Override
    public void onDisplayChanged(int id) {
        if (worker == null)
            return;
        final int display = displayDegrees();
        worker.post(() -> {
            if (camera != null)
                turn(display);
        });
    }

    @Override
    public void onDisplayAdded(int id) {
    }

    @Override
    public void onDisplayRemoved(int id) {
    }
}
