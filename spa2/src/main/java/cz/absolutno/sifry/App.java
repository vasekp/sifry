package cz.absolutno.sifry;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.util.Log;

import java.util.Locale;

import cz.absolutno.sifry.mainscreen.IntroActivity;
import cz.absolutno.sifry.mainscreen.SplashActivity;
import cz.absolutno.sifry.zapisnik.ZapisnikTeamActivity;
import cz.absolutno.sifry.zapisnik.ZapisnikTeams;

public final class App extends Application {

    public static final String XMLNS = "http://schemas.android.com/apk/res-auto";

    public static final String VSTUP = "cz.absolutno.sifry.VSTUP";
    public static final String VSTUP1 = "cz.absolutno.sifry.VSTUP1";
    public static final String VSTUP2 = "cz.absolutno.sifry.VSTUP2";
    public static final String VSTUP3 = "cz.absolutno.sifry.VSTUP3";
    public static final String DATA = "cz.absolutno.sifry.RAW_DATA";
    public static final String VAR = "cz.absolutno.sifry.VAR";
    public static final String SPEC = "cz.absolutno.sifry.SPEC";
    public static final String RESENI = "cz.absolutno.sifry.RESENI";
    /** The settings of a component with a history of solutions (boolean). */
    public static final String HISTORY = "cz.absolutno.sifry.HISTORY";
    public static final String PREF_CLEAR = "cz.absolutno.sifry.PREF_CLEAR";

    private static App instance;
    private static float scale = 1.0f;

    public App() {
        instance = this;
    }

    /** FileProvider authority. Derived from the application ID so that the tester build
     *  (applicationIdSuffix ".test") does not clash with the Google Play version. */
    public static String fileProviderAuthority(Context context) {
        return context.getPackageName() + ".fileprovider";
    }

    @Override
    public void onCreate() {
        super.onCreate();
        setTheme(R.style.MainTheme);
        scale = getResources().getDisplayMetrics().density;
        updateLocale();
        registerActivityLifecycleCallbacks(new Foreground());
    }

    /**
     * Whether the app is on the screen: team games are synchronized only then. Between two screens (or when one is
     * created again) there is a moment without any, so leaving counts only after a while.
     */
    private static final class Foreground implements ActivityLifecycleCallbacks {

        private static final long LEFT_AFTER_MS = 1000;

        private final Handler handler = new Handler(Looper.getMainLooper());
        private int started;
        private final Runnable left = new Runnable() {
            @Override
            public void run() {
                ZapisnikTeams.onAppVisible(false);
            }
        };

        @Override
        public void onActivityStarted(@NonNull Activity activity) {
            handler.removeCallbacks(left);
            if (started++ == 0)
                ZapisnikTeams.onAppVisible(true);
        }

        @Override
        public void onActivityStopped(@NonNull Activity activity) {
            if (--started == 0)
                handler.postDelayed(left, LEFT_AFTER_MS);
        }

        @Override
        public void onActivityResumed(@NonNull Activity activity) {
            // Under the intro the app is resumed for a moment, too; a waiting link opens when the intro is gone.
            if (!(activity instanceof SplashActivity) && !IntroActivity.isShowing())
                ZapisnikTeamActivity.openWaitingLink(activity);
        }

        @Override
        public void onActivityCreated(@NonNull Activity activity, Bundle state) {
        }

        @Override
        public void onActivityPaused(@NonNull Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle out) {
        }

        @Override
        public void onActivityDestroyed(@NonNull Activity activity) {
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateLocale();
    }

    public static Context getContext() {
        return instance;
    }

    public static float getScale() {
        return scale;
    }

    @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR1)
    public static Context localizedContext(Context base) {
        String loc = PreferenceManager.getDefaultSharedPreferences(base).getString("pref_locale", "");
        Resources res = base.getResources();
        Configuration conf = res.getConfiguration();
        Locale locale = loc.equals("") ? Locale.getDefault() : new Locale(loc);
        conf.setLocale(locale);
        return base.createConfigurationContext(conf);
    }

    @Override
    @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR1)
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(localizedContext(base));
    }

    private static void updateLocale(String loc) {
        Resources res = instance.getResources();
        Configuration conf = res.getConfiguration();
        Locale locale = loc.equals("") ? Locale.getDefault() : new Locale(loc);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1)
            conf.setLocale(locale);
        else
            conf.locale = locale;
        res.updateConfiguration(conf, res.getDisplayMetrics());
    }

    public static void updateLocale() {
        updateLocale(PreferenceManager.getDefaultSharedPreferences(getContext()).getString("pref_locale", ""));
    }

    public static void restart() {
        Intent intent = new Intent(getContext(), SplashActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(intent);
        System.exit(0);
    }

}
