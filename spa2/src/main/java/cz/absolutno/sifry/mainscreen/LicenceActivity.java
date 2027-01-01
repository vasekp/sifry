package cz.absolutno.sifry.mainscreen;

import static android.content.pm.PackageManager.GET_META_DATA;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseExpandableListAdapter;
import android.widget.ExpandableListView;
import android.widget.TextView;

import androidx.fragment.app.FragmentActivity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import cz.absolutno.sifry.App;
import cz.absolutno.sifry.R;
import cz.absolutno.sifry.Utils;

public final class LicenceActivity extends FragmentActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(App.localizedContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        App.updateLocale();
        setContentView(R.layout.licence_layout);
        ExpandableListView el = findViewById(R.id.list);
        el.setAdapter(new LicenceELA());

        try {
            setTitle(getPackageManager().getActivityInfo(getComponentName(), GET_META_DATA).labelRes);
        } catch (PackageManager.NameNotFoundException e) {
            // leave title as it is
        }
    }

    /** The arrow in the bar. */
    @Override
    public boolean onNavigateUp() {
        onBackPressed();
        return true;
    }

    static final class LicenceELA extends BaseExpandableListAdapter {

        private final String[] groups;
        private final int[] groupIDs;

        LicenceELA() {
            String[] baseGroups = App.getContext().getResources().getStringArray(R.array.saLicence);
            int[] baseIDs = Utils.getIdArray(R.array.iaLicence);
            // The first word list shown is the one of the interface language. The one of the other language is always
            // listed too: the English one is part of the app, the Czech one is downloaded, and either can be chosen
            // with any interface language.
            boolean czech = "cs.canon".equals(App.getContext().getString(R.string.pref_re_dictionary_default));
            groups = Arrays.copyOf(baseGroups, baseGroups.length + 1);
            groupIDs = Arrays.copyOf(baseIDs, baseIDs.length + 1);
            groups[baseGroups.length] = App.getContext().getString(R.string.tLicDictOther);
            groupIDs[baseIDs.length] = czech ? R.raw.lic_dict_en : R.raw.lic_dict_cs;
        }

        public int getGroupCount() {
            return groups.length;
        }

        public long getGroupId(int groupPosition) {
            return groupIDs[groupPosition];
        }

        public String getGroup(int groupPosition) {
            if (getGroupId(groupPosition) == R.raw.lic_sifry) {
                try {
                    String thisVersion = App.getContext().getPackageManager().getPackageInfo(App.getContext().getPackageName(), 0).versionName;
                    return String.format(groups[groupPosition], App.getContext().getString(R.string.app_name), thisVersion);
                } catch (NameNotFoundException e) {
                    e.printStackTrace();
                    return "";
                }
            } else if (getGroupId(groupPosition) == R.raw.lic_dict)
                return String.format(groups[groupPosition], App.getContext().getString(R.string.tLicDict));
            else
                return groups[groupPosition];
        }

        public View getGroupView(int groupPosition, boolean isExpanded, View convertView, ViewGroup parent) {
            if (convertView == null)
                convertView = LayoutInflater.from(parent.getContext()).inflate(R.layout.gen_group_item, parent, false);
            ((TextView) convertView).setText(getGroup(groupPosition));
            return convertView;
        }

        public int getChildrenCount(int groupPosition) {
            return 1;
        }

        public long getChildId(int groupPosition, int childPosition) {
            return 1;
        }

        public String getChild(int groupPosition, int childPosition) {
            InputStream is = App.getContext().getResources().openRawResource((int) getGroupId(groupPosition));
            ByteArrayOutputStream os = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int size;
            try {
                while ((size = is.read(buffer)) >= 0)
                    os.write(buffer, 0, size);
            } catch (IOException e) {
                e.printStackTrace();
            }
            return os.toString();
        }

        public View getChildView(int groupPosition, int childPosition,
                                 boolean isLastChild, View convertView, ViewGroup parent) {
            if (convertView == null)
                convertView = LayoutInflater.from(parent.getContext()).inflate(R.layout.licence_item, parent, false);
            ((TextView) convertView).setText(getChild(groupPosition, childPosition));
            return convertView;
        }

        public boolean hasStableIds() {
            return true;
        }

        public boolean isChildSelectable(int groupPosition, int childPosition) {
            return false;
        }
    }
}
