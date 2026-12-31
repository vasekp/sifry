package cz.absolutno.sifry.panels;

import android.content.SharedPreferences;

/** The two settings of the panes that are remembered between runs, kept in a preferences file of their own. */
public final class PrefsStore implements PanelModel.Store {

    public static final String FILE = "panels";
    static final String KEY_WANTED = "split_panes";
    static final String KEY_FRACTION = "split_fraction";

    private final SharedPreferences prefs;

    public PrefsStore(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public boolean wanted() {
        return prefs.getBoolean(KEY_WANTED, false);
    }

    public void setWanted(boolean wanted) {
        prefs.edit().putBoolean(KEY_WANTED, wanted).apply();
    }

    public double fraction() {
        return prefs.getFloat(KEY_FRACTION, Float.NaN);
    }

    public void setFraction(double fraction) {
        prefs.edit().putFloat(KEY_FRACTION, (float) fraction).apply();
    }

}
