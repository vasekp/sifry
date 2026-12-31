package cz.absolutno.sifry.common.activity;

import static android.content.pm.PackageManager.GET_META_DATA;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.SharedPreferences.OnSharedPreferenceChangeListener;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ListAdapter;
import android.widget.TextView;

import java.util.List;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.common.history.DecodeHistory;

@SuppressWarnings("deprecation")
public final class SettingsActivity extends PreferenceActivity implements OnSharedPreferenceChangeListener {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        App.updateLocale();

        try {
            setTitle(getPackageManager().getActivityInfo(getComponentName(), GET_META_DATA).labelRes);
        } catch (PackageManager.NameNotFoundException e) {
            // leave title as it is
        }

        final ListAdapter headers = getListAdapter();
        if (headers != null) // null on the screen of one group of settings
            setListAdapter(new HeadersAdapter(headers));

        String action = getIntent().getAction();
        if (App.PREF_CLEAR.equals(action)) {
            SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
            SharedPreferences.Editor editor = sp.edit();
            editor.clear();
            editor.commit();
            finish();
            App.restart();
        }
    }

    /** The arrow in the bar. */
    @Override
    public boolean onNavigateUp() {
        onBackPressed();
        return true;
    }

    @TargetApi(Build.VERSION_CODES.HONEYCOMB)
    @Override
    public void onBuildHeaders(List<Header> target) {
        loadHeadersFromResource(R.xml.pref_headers, target);
    }

    /** On a wide screen the first group with a screen of its own is open beside the list. */
    @Override
    public Header onGetInitialHeader() {
        ListAdapter headers = getListAdapter();
        for (int i = 0; headers != null && i < headers.getCount(); i++) {
            Header header = (Header) headers.getItem(i);
            if (header.fragment != null)
                return header;
        }
        return super.onGetInitialHeader();
    }

    @Override
    public void onHeaderClick(Header header, int position) {
        if (header.id != R.id.headerHistory) {
            super.onHeaderClick(header, position);
            return;
        }
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        sp.edit().putBoolean(DecodeHistory.PREF_KEY, !sp.getBoolean(DecodeHistory.PREF_KEY, false))
                .putBoolean("pref_changed", true).commit();
        ((BaseAdapter) getListAdapter()).notifyDataSetChanged();
    }

    /** The list of the groups; the history of solutions is not a group but a switch, so it has a check box. */
    private final class HeadersAdapter extends BaseAdapter {

        private final ListAdapter groups;

        HeadersAdapter(ListAdapter groups) {
            this.groups = groups;
        }

        private boolean isHistory(int position) {
            return ((Header) groups.getItem(position)).id == R.id.headerHistory;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (!isHistory(position))
                return groups.getView(position, convertView, parent);
            if (convertView == null)
                convertView = getLayoutInflater().inflate(R.layout.pref_switch_header, parent, false);
            Header header = (Header) groups.getItem(position);
            ((TextView) convertView.findViewById(android.R.id.title)).setText(header.getTitle(getResources()));
            ((TextView) convertView.findViewById(android.R.id.summary)).setText(header.getSummary(getResources()));
            ((CheckBox) convertView.findViewById(android.R.id.checkbox)).setChecked(PreferenceManager
                    .getDefaultSharedPreferences(SettingsActivity.this).getBoolean(DecodeHistory.PREF_KEY, false));
            return convertView;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return isHistory(position) ? 1 : 0;
        }

        @Override
        public int getCount() {
            return groups.getCount();
        }

        @Override
        public Object getItem(int position) {
            return groups.getItem(position);
        }

        @Override
        public long getItemId(int position) {
            return groups.getItemId(position);
        }

    }

    @Override
    @TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR1)
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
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

    @Override
    protected boolean isValidFragment(String fragmentName) {
        return SettingsFragment.class.getName().equals(fragmentName);
    }

    private void updateSummary(Preference pref) {
        if (pref instanceof ListPreference)
            pref.setSummary(((ListPreference) pref).getEntry().toString());
    }

}
