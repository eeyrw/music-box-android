package com.yuan.musicbox.skin;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

/** 皮肤选择的持久化。 */
public final class SkinPreferences {

    public static final String PREF_KEY = "prefAppSkin";
    public static final String DEFAULT_KEY = "amber";

    private SkinPreferences() {
    }

    public static String getKey(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String value = prefs.getString(PREF_KEY, DEFAULT_KEY);
        return value != null ? value : DEFAULT_KEY;
    }

    public static int themeRes(Context context) {
        return SkinCatalog.byKey(getKey(context)).themeRes;
    }
}
