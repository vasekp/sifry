package cz.absolutno.sifry.zapisnik;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import cz.absolutno.sifry.mainscreen.SplashActivity;

/**
 * Takes a link to a team game from another app (the camera, a message) and opens this one as its icon does; the screen of the
 * team game then opens over whatever is there (see {@link ZapisnikTeamActivity#openWaitingLink}). It shows nothing itself.
 */
public final class TeamLinkActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String text = getIntent().getDataString();
        if (text != null && TeamLink.parse(text) != null)
            ZapisnikTeamActivity.setWaitingLink(text);
        startActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClass(this, SplashActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        finish();
    }
}
