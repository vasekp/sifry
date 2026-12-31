package cz.absolutno.sifry.mainscreen;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Bundle;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.regexp.Dictionaries;
import cz.absolutno.sifry.zapisnik.ZapisnikTeams;

/** The first screen of the app: it opens {@link MainActivity} and stays below it; the result of the app closes it. */
public final class SplashActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        App.updateLocale();
        // Debug builds only: "am start ... --es SifryDictionaryURL <url>" downloads the Czech dictionary from there and
        // "--es SifryTeamServer <url>" uses that relay for the team games.
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            String url = getIntent().getStringExtra("SifryDictionaryURL");
            if (url != null)
                Dictionaries.setDebugSourceUrl(url);
            String relay = getIntent().getStringExtra("SifryTeamServer");
            if (relay != null)
                ZapisnikTeams.setDebugServer(relay);
        }

        // The app is open already and something started it once more (a link to a team game, "Open" of an installer): what is
        // below stays as it is, without another window.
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

        startActivityForResult(new Intent(this, MainActivity.class), 0);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        finish();
    }
}
