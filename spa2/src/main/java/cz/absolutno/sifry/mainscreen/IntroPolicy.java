package cz.absolutno.sifry.mainscreen;

import android.content.res.Configuration;

/**
 * When the intro video plays and which of the two videos it is. Pure logic without Android objects, so it is tested
 * on the JVM (see IntroPolicyTest); {@link SplashActivity} and {@link IntroActivity} only look the facts up and ask.
 */
final class IntroPolicy {

    /** How long the last picture of the video waits for an app that is not ready yet; after that it goes anyway. */
    static final long APP_TIMEOUT_MS = 5000;

    /** How long the video itself may take to get ready; after that the app opens without it. */
    static final long PREPARE_TIMEOUT_MS = 3000;

    /** How long after its start the video may stay silent about its first picture before it is taken for visible. */
    static final long FIRST_PICTURE_TIMEOUT_MS = 500;

    /** How long after its end the video may stay silent about it (no "completed" message) before the app opens anyway. */
    static final long END_GRACE_MS = 2000;

    private IntroPolicy() {
    }

    /**
     * @param animationsOff the system animations are switched off ("Remove animations" in the accessibility settings)
     * @param screenReader  a screen reader (TalkBack) is on
     * @param forced        a debug build was told to play (TRUE) or not to play (FALSE) the intro, null = by the rules
     */
    static boolean shouldPlay(boolean animationsOff, boolean screenReader, Boolean forced) {
        if (forced != null)
            return forced;
        return !animationsOff && !screenReader;
    }

    /** The dark video goes with the dark system theme, the light one with everything else. */
    static boolean useDarkVideo(int uiMode) {
        return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}
