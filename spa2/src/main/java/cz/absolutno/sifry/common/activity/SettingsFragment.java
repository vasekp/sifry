package cz.absolutno.sifry.common.activity;

import android.annotation.TargetApi;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.SharedPreferences.OnSharedPreferenceChangeListener;
import android.os.Build;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceGroup;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.regexp.DictionaryPreference;

public final class SettingsFragment extends PreferenceFragment implements OnSharedPreferenceChangeListener {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int id = 0;

        String action = getArguments().getString("action");
        if (action != null) {
            // The headers name resources by the code package (namespace), which differs from the
            // application ID in the tester build.
            String prefix = R.class.getName() + ".xml.";
            if (action.startsWith(prefix)) {
                try {
                    id = R.xml.class.getField(action.substring(prefix.length())).getInt(null);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        id = getArguments().getInt(App.SPEC, id);
        if (id != 0)
            addPreferencesFromResource(id);
        if (getArguments().getBoolean(App.HISTORY))
            addPreferencesFromResource(R.xml.pref_history);
        retargetIntents(getPreferenceScreen());

        int cnt = getPreferenceScreen().getPreferenceCount();
        for (int i = 0; i < cnt; i++) {
            Preference pref = getPreferenceScreen().getPreference(i);
            updateSummary(pref);
            if (pref instanceof CheckBoxPreference)
                pref.setWidgetLayoutResource(R.layout.pref_widget_switch);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        // The row of the downloaded dictionary follows the state of the download while the screen is shown.
        int cnt = getPreferenceScreen().getPreferenceCount();
        for (int i = 0; i < cnt; i++) {
            Preference pref = getPreferenceScreen().getPreference(i);
            if (pref instanceof DictionaryPreference)
                ((DictionaryPreference) pref).attach();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        int cnt = getPreferenceScreen().getPreferenceCount();
        for (int i = 0; i < cnt; i++) {
            Preference pref = getPreferenceScreen().getPreference(i);
            if (pref instanceof DictionaryPreference)
                ((DictionaryPreference) pref).detach();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        getPreferenceScreen().getSharedPreferences().unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        getPreferenceScreen().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);
    }

    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        if (key.equals("pref_changed")) return;
        updateSummary(findPreference(key));
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putBoolean("pref_changed", true);
        editor.commit();
        if (key.equals("pref_locale"))
            App.restart();
    }

    private void updateSummary(Preference pref) {
        if (pref instanceof ListPreference)
            pref.setSummary(((ListPreference) pref).getEntry().toString());
    }

    /** Intents in the preference XML name the package "cz.absolutno.sifry"; point them at this
     *  app instead, so that the tester build (own application ID) opens its own activities. */
    private void retargetIntents(PreferenceGroup group) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference pref = group.getPreference(i);
            Intent intent = pref.getIntent();
            if (intent != null && intent.getComponent() != null)
                intent.setClassName(getActivity(), intent.getComponent().getClassName());
            if (pref instanceof PreferenceGroup)
                retargetIntents((PreferenceGroup) pref);
        }
    }

}