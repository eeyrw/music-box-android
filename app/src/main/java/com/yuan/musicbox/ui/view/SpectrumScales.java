package com.yuan.musicbox.ui.view;

import com.yuan.musicbox.ui.view.FrequencyScale;
import com.yuan.musicbox.audio.MusicBoxEngine;

/** 各频谱算法对应的频率轴。新增算法时只需在这里登记刻度。 */
public final class SpectrumScales {

    private static final FrequencyScale FILTERBANK = FrequencyScale.logarithmic(
            50f, 12000f,
            new float[]{50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f},
            new String[]{"50", "100", "200", "500", "1k", "2k", "5k", "10k"});

    private static final FrequencyScale FFT = FrequencyScale.linear(
            0f, 16000f,
            new float[]{0f, 2000f, 4000f, 6000f, 8000f, 10000f, 12000f, 14000f, 16000f},
            new String[]{"0", "2k", "4k", "6k", "8k", "10k", "12k", "14k", "16k"});

    private SpectrumScales() {
    }

    public static FrequencyScale forMode(int mode) {
        return mode == MusicBoxEngine.SPECTRUM_MODE_FFT ? FFT : FILTERBANK;
    }
}
