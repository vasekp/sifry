package cz.absolutno.sifry.mainscreen;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.MessageQueue;
import android.view.SurfaceControl;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;

/**
 * The intro video, in a window of its own over {@link MainActivity}. The window is translucent, so the system keeps the app
 * under it alive and drawn.
 * <p>
 * The video starts as soon as it can, and the app loads while it plays: {@link MainActivity} opens empty and is told to load
 * its content once the video is on the screen ({@link #holdApp}). Loading keeps the main thread busy for a second or two on a
 * slow phone, so the video plays in a SurfaceView, which the system draws without that thread. (A TextureView would stand
 * still meanwhile.) When the video ends, it fades out over the app; it stands still only if the app needs
 * longer than the video.
 * <p>
 * A tap skips the video, and one that cannot be played is skipped quietly. When it is left before its end (Home, a call,
 * ...), it is not resumed; the app is what the person comes back to.
 */
public final class IntroActivity extends Activity implements SurfaceHolder.Callback {

    private static final long FADE_MS = 400;
    /** Frames after which a change of the window is on the screen for sure. */
    private static final int FRAMES_TO_SHOW = 2;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** From the moment the intro is asked for until it is gone. */
    private static boolean showing;
    /** The app under the intro waits with its content until the video plays. */
    private static boolean holding;
    /** What the app does when it may load. */
    private static Runnable loadApp;
    /** The app under the intro has drawn itself. */
    private static boolean appReady;
    /** Tells the open intro that the app is ready. */
    private static Runnable onAppReady;

    /** Whatever happens to the video, the app does not wait for it longer than this. */
    private static final Runnable STOP_HOLDING = new Runnable() {
        @Override
        public void run() {
            letAppLoad();
        }
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable appIsReady = new Runnable() {
        @Override
        public void run() {
            if (wantsOut)
                uncover();
        }
    };
    /** The app takes too long: it is uncovered as it is. */
    private final Runnable stopWaiting = new Runnable() {
        @Override
        public void run() {
            appReady = true;
            uncover();
        }
    };
    /** The video did not get ready, or did not say that it ended. */
    private final Runnable giveUp = new Runnable() {
        @Override
        public void run() {
            uncover();
        }
    };
    /** The player did not say that the first picture is on the screen. */
    private final Runnable assumeVisible = new Runnable() {
        @Override
        public void run() {
            videoIsVisible();
        }
    };

    private SurfaceView video;
    /** Over the video until it shows something: the colour of its first picture. */
    private View cover;

    private MediaPlayer player;
    private boolean prepared;
    private boolean surfaceReady;
    private boolean started;
    /** The video can be seen (the cover is off). */
    private boolean visible;
    /** The video ended or was skipped; the app is uncovered when it is ready. */
    private boolean wantsOut;
    private boolean leaving;
    private boolean gone;

    // ---------------------------------------------------------------- what the rest of the app needs

    static void open(Activity from) {
        showing = true;
        appReady = false;
        holding = true;
        loadApp = null;
        MAIN.removeCallbacks(STOP_HOLDING);
        MAIN.postDelayed(STOP_HOLDING, IntroPolicy.PREPARE_TIMEOUT_MS);
        from.startActivity(new Intent(from, IntroActivity.class));
    }

    /** Whether the intro covers the app now (or will in a moment): nothing else may open over it. */
    public static boolean isShowing() {
        return showing;
    }

    /** Whether the app should wait with its content now, because the video is about to start. */
    static boolean isHoldingApp() {
        return holding;
    }

    /** The app waits; {@code load} runs once the video plays (or when it is clear that it will not). */
    static void holdApp(Runnable load) {
        loadApp = load;
    }

    private static void letAppLoad() {
        MAIN.removeCallbacks(STOP_HOLDING);
        holding = false;
        Runnable load = loadApp;
        loadApp = null;
        if (load != null)
            load.run();
    }

    /** The app says when it has drawn its first picture and has nothing more to do; only then it can be uncovered. */
    static void watchAppStart(View content) {
        if (!showing || appReady)
            return;
        final View view = content;
        view.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                view.getViewTreeObserver().removeOnPreDrawListener(this);
                Looper.myQueue().addIdleHandler(new MessageQueue.IdleHandler() {
                    @Override
                    public boolean queueIdle() {
                        appReady = true;
                        if (onAppReady != null)
                            onAppReady.run();
                        return false;
                    }
                });
                return true;
            }
        });
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            // Created again after the process was gone: the intro was cut short and does not start again.
            finishNow(0);
            return;
        }
        showing = true;
        onAppReady = appIsReady;
        drawBehindSystemBars(this);
        setContentView(R.layout.intro);
        cover = findViewById(R.id.introCover);
        video = findViewById(R.id.introVideo);
        findViewById(R.id.introRoot).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                uncover();
            }
        });
        handler.postDelayed(giveUp, IntroPolicy.PREPARE_TIMEOUT_MS);
        prepare();
        // Not opaque: otherwise the system puts black under the video, and the video would fade to that and not to the app.
        video.getHolder().setFormat(PixelFormat.TRANSLUCENT);
        video.getHolder().addCallback(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Back: the app is what the person sees next.
        if (isFinishing() && !gone)
            letAppLoad();
    }

    @Override
    protected void onStop() {
        super.onStop();
        finishNow(0);
    }

    @Override
    protected void onDestroy() {
        forget();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- the way out

    /**
     * The end of the video, or a tap: what the intro shows now fades out over the app. If the app is not ready yet, the
     * video goes on (or its last picture stays) until it is.
     */
    private void uncover() {
        if (leaving || gone)
            return;
        letAppLoad();
        if (!appReady) {
            if (!wantsOut)
                handler.postDelayed(stopWaiting, IntroPolicy.APP_TIMEOUT_MS);
            wantsOut = true;
            return;
        }
        leaving = true;
        handler.removeCallbacksAndMessages(null);
        if (!visible) {
            fadeOutCover();
            return;
        }
        fadeOutVideo();
    }

    /**
     * The picture of a SurfaceView lies in a layer of its own below the window, and the window has only a hole there. So it
     * is the layer that fades, and the app shows through.
     */
    private void fadeOutVideo() {
        try {
            player.pause();
        } catch (RuntimeException ignored) {
            // it has ended by itself
        }
        final SurfaceControl layer = (Build.VERSION.SDK_INT >= 29) ? video.getSurfaceControl() : null;
        if (layer == null || !layer.isValid()) {
            // Older systems do not give the layer out; they fade the whole window.
            finishNow(android.R.anim.fade_out);
            return;
        }
        useBarsOfApp();
        final SurfaceControl.Transaction transaction = new SurfaceControl.Transaction();
        ValueAnimator fade = ValueAnimator.ofFloat(1f, 0f);
        fade.setDuration(FADE_MS);
        fade.setInterpolator(new DecelerateInterpolator());
        fade.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(@NonNull ValueAnimator animation) {
                if (!gone && surfaceReady && layer.isValid())
                    transaction.setAlpha(layer, (Float) animation.getAnimatedValue()).apply();
            }
        });
        fade.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                transaction.close();
                finishNow(0);
            }
        });
        fade.start();
    }

    /** Without the video on the screen: its cover fades out. */
    private void fadeOutCover() {
        useBarsOfApp();
        video.setVisibility(View.INVISIBLE);
        findViewById(R.id.introRoot).animate().alpha(0f).setDuration(FADE_MS).setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        finishNow(0);
                    }
                });
    }

    /** The icons of the system bars change with the app that shows up: light ones on the dark app, dark ones on the light one. */
    private void useBarsOfApp() {
        boolean light = getResources().getBoolean(R.bool.lightTheme);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(light);
        bars.setAppearanceLightNavigationBars(light);
    }

    /** The window goes away, with the given animation of the system or without any (0). */
    private void finishNow(int animation) {
        if (gone)
            return;
        letAppLoad();
        forget();
        if (!isFinishing()) {
            finish();
            overridePendingTransition(0, animation);
        }
    }

    /** The app may open other screens from now on. */
    private void forget() {
        if (gone)
            return;
        gone = true;
        handler.removeCallbacksAndMessages(null);
        if (onAppReady == appIsReady)
            onAppReady = null;
        showing = false;
        releasePlayer();
    }

    /** Runs {@code what} when that many frames of the window have been drawn. */
    private void afterFrames(final int frames, final Runnable what) {
        cover.postOnAnimation(new Runnable() {
            private int left = frames;

            @Override
            public void run() {
                if (gone)
                    return;
                if (left-- > 0)
                    cover.postOnAnimation(this);
                else
                    what.run();
            }
        });
    }

    // ---------------------------------------------------------------- the video

    /** Gets the video ready; its surface comes a moment later. */
    private void prepare() {
        try {
            boolean dark = IntroPolicy.useDarkVideo(getResources().getConfiguration().uiMode);
            AssetFileDescriptor file = getResources().openRawResourceFd(dark ? R.raw.intro_dark : R.raw.intro);
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            try {
                mp.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
            } finally {
                file.close();
            }
            mp.setVolume(0f, 0f);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    prepared = true;
                    start();
                }
            });
            mp.setOnInfoListener(new MediaPlayer.OnInfoListener() {
                @Override
                public boolean onInfo(MediaPlayer mp, int what, int extra) {
                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)
                        videoIsVisible();
                    return true;
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    uncover();
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    playerFailed();
                    return true;
                }
            });
            mp.prepareAsync();
        } catch (java.io.IOException | RuntimeException e) {
            playerFailed();
        }
    }

    /** Plays when both the video and the place for it are ready. */
    private void start() {
        if (!prepared || !surfaceReady || started || leaving || gone || player == null)
            return;
        started = true;
        // The video plays for its own length, and it is over when it says so (or a little later if that message does not
        // come).
        handler.removeCallbacks(giveUp);
        try {
            player.setDisplay(video.getHolder());
            player.start();
            handler.postDelayed(giveUp, player.getDuration() + IntroPolicy.END_GRACE_MS);
            handler.postDelayed(assumeVisible, IntroPolicy.FIRST_PICTURE_TIMEOUT_MS);
        } catch (RuntimeException e) {
            playerFailed();
        }
    }

    /** The first picture is there: the cover goes, and as soon as that can be seen, the app loads under the video. */
    private void videoIsVisible() {
        if (visible || leaving || gone)
            return;
        visible = true;
        handler.removeCallbacks(assumeVisible);
        cover.setVisibility(View.INVISIBLE);
        afterFrames(FRAMES_TO_SHOW, STOP_HOLDING);
    }

    /** Without the video the cover stays until the app is ready. */
    private void playerFailed() {
        if (leaving || gone)
            return;
        cover.setVisibility(View.VISIBLE);
        visible = false;
        releasePlayer();
        uncover();
    }

    @Override
    public void surfaceCreated(@NonNull SurfaceHolder holder) {
        surfaceReady = true;
        start();
    }

    @Override
    public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
    }

    @Override
    public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
        surfaceReady = false;
        // At the end the intro takes the video away by itself; at any other time the window is not on the screen any more.
        if (!leaving)
            finishNow(0);
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
                // nothing to do with a player that cannot be released
            }
            player = null;
        }
    }

    // ---------------------------------------------------------------- the window

    /**
     * The intro covers the whole screen: it goes under the status bar and the navigation bar, which stay (transparent,
     * with icons that show on the picture, as on iOS) and under a camera cut-out. Hiding the bars would make the system
     * show its "Viewing full screen" notice over the video the first time.
     */
    @SuppressWarnings("deprecation") // the bar colours are fixed (transparent) from Android 15 on; older versions need them
    static void drawBehindSystemBars(Activity activity) {
        boolean darkVideo = IntroPolicy.useDarkVideo(activity.getResources().getConfiguration().uiMode);
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.layoutInDisplayCutoutMode = (Build.VERSION.SDK_INT >= 30)
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attributes);
        }
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        // Dark icons on the white picture of the light video, light icons on the black picture of the dark one.
        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(!darkVideo);
        controller.setAppearanceLightNavigationBars(!darkVideo);
    }
}
