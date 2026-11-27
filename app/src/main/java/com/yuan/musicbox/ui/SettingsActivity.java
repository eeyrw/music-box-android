package com.yuan.musicbox.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.widget.Toolbar;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceFragmentCompat;

import com.yuan.musicbox.R;
import com.yuan.musicbox.skin.SkinCatalog;
import com.yuan.musicbox.skin.SkinPreferences;
import com.yuan.musicbox.skin.SkinSpec;

import java.util.List;


public class SettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings_activity);

        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> finish());

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.settings, new SettingsFragment())
                .commit();
    }

    public static class SettingsFragment extends PreferenceFragmentCompat {
        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            setPreferencesFromResource(R.xml.root_preferences, rootKey);

            ListPreference skin = findPreference(SkinPreferences.PREF_KEY);
            if (skin != null) {
                List<SkinSpec> specs = SkinCatalog.all();
                CharSequence[] entries = new CharSequence[specs.size()];
                CharSequence[] values = new CharSequence[specs.size()];
                for (int i = 0; i < specs.size(); i++) {
                    entries[i] = getString(specs.get(i).labelRes);
                    values[i] = specs.get(i).key;
                }
                skin.setEntries(entries);
                skin.setEntryValues(values);
                skin.setDefaultValue(SkinPreferences.DEFAULT_KEY);

                skin.setOnPreferenceChangeListener((preference, newValue) -> {
                    // 等偏好写入后再重建，立即套用新皮肤
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (isAdded()) {
                            requireActivity().recreate();
                        }
                    });
                    return true;
                });
            }
        }

    }

}