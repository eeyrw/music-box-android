package com.yuan.musicbox.preferences;

import android.content.Context;

import androidx.preference.PreferenceManager;

import com.yuan.musicbox.audio.MusicBoxEngine;

/** 频谱算法偏好：滤波器组 / FFT。 */
public final class SpectrumPreferences {

    public static final String PREF_KEY = "prefSpectrumMode";

    private static final String VALUE_FILTERBANK = "filterbank";
    private static final String VALUE_FFT = "fft";

    private SpectrumPreferences() {
    }

    public static int getMode(Context context) {
        String value = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_KEY, VALUE_FILTERBANK);
        return VALUE_FFT.equals(value)
                ? MusicBoxEngine.SPECTRUM_MODE_FFT
                : MusicBoxEngine.SPECTRUM_MODE_FILTERBANK;
    }

    public static void setMode(Context context, String value) {
        String normalized = VALUE_FFT.equals(value) ? VALUE_FFT : VALUE_FILTERBANK;
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putString(PREF_KEY, normalized).apply();
    }
}
