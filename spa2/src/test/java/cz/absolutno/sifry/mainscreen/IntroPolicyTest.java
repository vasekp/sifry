package cz.absolutno.sifry.mainscreen;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.res.Configuration;

import org.junit.Test;

/** When the intro plays and which video goes with the system theme. */
public class IntroPolicyTest {

    @Test
    public void playsByDefault() {
        assertTrue(IntroPolicy.shouldPlay(false, false, null));
    }

    @Test
    public void doesNotPlayWithAnimationsOffOrAScreenReader() {
        assertFalse(IntroPolicy.shouldPlay(true, false, null));
        assertFalse(IntroPolicy.shouldPlay(false, true, null));
        assertFalse(IntroPolicy.shouldPlay(true, true, null));
    }

    @Test
    public void forcedOverridesTheRules() {
        assertTrue(IntroPolicy.shouldPlay(true, true, Boolean.TRUE));
        assertFalse(IntroPolicy.shouldPlay(false, false, Boolean.FALSE));
    }

    @Test
    public void darkVideoIsForTheDarkThemeOnly() {
        assertTrue(IntroPolicy.useDarkVideo(Configuration.UI_MODE_NIGHT_YES));
        // the other bits of uiMode (the type of the device) do not matter
        assertTrue(IntroPolicy.useDarkVideo(Configuration.UI_MODE_NIGHT_YES | Configuration.UI_MODE_TYPE_NORMAL));
        assertTrue(IntroPolicy.useDarkVideo(Configuration.UI_MODE_NIGHT_YES | Configuration.UI_MODE_TYPE_TELEVISION));
        assertFalse(IntroPolicy.useDarkVideo(Configuration.UI_MODE_NIGHT_NO));
        assertFalse(IntroPolicy.useDarkVideo(Configuration.UI_MODE_NIGHT_NO | Configuration.UI_MODE_TYPE_NORMAL));
        assertFalse(IntroPolicy.useDarkVideo(Configuration.UI_MODE_NIGHT_UNDEFINED));
    }

    @Test
    public void timeoutsLeaveRoomForTheVideoButDoNotHoldTheAppBackLong() {
        assertTrue(IntroPolicy.APP_TIMEOUT_MS >= 3000 && IntroPolicy.APP_TIMEOUT_MS <= 8000);
        assertTrue(IntroPolicy.PREPARE_TIMEOUT_MS >= 1000 && IntroPolicy.PREPARE_TIMEOUT_MS <= 5000);
        assertTrue(IntroPolicy.FIRST_PICTURE_TIMEOUT_MS >= 200 && IntroPolicy.FIRST_PICTURE_TIMEOUT_MS <= 1000);
        assertTrue(IntroPolicy.END_GRACE_MS >= 500 && IntroPolicy.END_GRACE_MS <= 5000);
    }
}
