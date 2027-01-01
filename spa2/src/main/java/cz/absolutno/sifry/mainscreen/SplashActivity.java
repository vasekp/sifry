package cz.absolutno.sifry.mainscreen;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.regexp.Dictionaries;
import cz.absolutno.sifry.zapisnik.ZapisnikTeams;

/**
 * The first screen of the app: it opens {@link MainActivity} and, over it, the intro ({@link IntroActivity}). It shows only
 * the colour the intro starts with.
 * <p>
 * The activity is the root of the task, so the intro plays only at a cold start; a return from the background never comes
 * here again. The intro does not play at all with the system animations off or with a screen reader on (see
 * {@link IntroPolicy}). This activity stays below the app as before, and the result of the app closes it.
 */
public final class SplashActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        App.updateLocale();
        Boolean forced = null;
        // Debug builds only: "am start ... --es SifryDictionaryURL <url>" downloads the Czech dictionary from there,
        // "--es SifryIntro on|off" plays or skips the intro whatever the system settings say, and
        // "--es SifryTeamServer <url>" uses that relay for the team games.
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            String url = getIntent().getStringExtra("SifryDictionaryURL");
            if (url != null)
                Dictionaries.setDebugSourceUrl(url);
            String relay = getIntent().getStringExtra("SifryTeamServer");
            if (relay != null)
                ZapisnikTeams.setDebugServer(relay);
            String intro = getIntent().getStringExtra("SifryIntro");
            if ("on".equals(intro))
                forced = Boolean.TRUE;
            else if ("off".equals(intro))
                forced = Boolean.FALSE;
        }

        // The app is open already and something started it once more (a link to a team game, "Open" of an installer): what is
        // below stays as it is, without another intro and another window.
        if (savedInstanceState == null && !isTaskRoot() && Intent.ACTION_MAIN.equals(getIntent().getAction())) {
            finish();
            return;
        }
        // Created again after the process was gone: this is the screen below the app, and the way back from the app leads
        // out of it.
        if (savedInstanceState != null) {
            finish();
            return;
        }

        boolean intro = IntroPolicy.shouldPlay(animationsOff(), screenReaderOn(), forced);
        startActivityForResult(new Intent(this, MainActivity.class), 0);
        if (intro) {
            // Both at once: the system opens the intro on the top and the app under it. The app opens empty and loads while
            // the video plays.
            overridePendingTransition(0, 0);
            IntroActivity.drawBehindSystemBars(this);
            IntroActivity.open(this);
            overridePendingTransition(0, 0);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        finish();
    }

    // ---------------------------------------------------------------- facts for the rules

    /** "Remove animations" (and the matching developer option) set the animation scale to zero. */
    private boolean animationsOff() {
        return Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
    }

    private boolean screenReaderOn() {
        AccessibilityManager manager = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        return manager != null && manager.isEnabled() && manager.isTouchExplorationEnabled();
    }
}
