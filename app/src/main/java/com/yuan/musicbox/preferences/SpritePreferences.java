package com.yuan.musicbox.preferences;

import android.content.Context;

import androidx.preference.PreferenceManager;

/** 音符精灵与环境粒子的显示偏好。 */
public final class SpritePreferences {

    public static final String KEY_VELOCITY_ALPHA = "prefSpriteVelocityAlpha";
    public static final String KEY_VELOCITY_SCALE = "prefSpriteVelocityScale";
    public static final String KEY_AMBIENT_ENABLED = "prefAmbientParticles";

    private SpritePreferences() {
    }

    public static boolean isVelocityAlphaEnabled(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(KEY_VELOCITY_ALPHA, true);
    }

    public static boolean isVelocityScaleEnabled(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(KEY_VELOCITY_SCALE, false);
    }

    public static boolean isAmbientEnabled(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(KEY_AMBIENT_ENABLED, true);
    }
}
