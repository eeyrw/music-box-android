package com.yuan.musicbox.ui.view;

/**
 * 频率轴描述：视图只按该对象绘制刻度，不关心背后的频谱算法。
 * 线性/对数映射、频率范围、刻度与标签都由提供方决定。
 */
public final class FrequencyScale {

    private static final int MAPPING_LINEAR = 0;
    private static final int MAPPING_LOGARITHMIC = 1;

    private final int mapping;
    private final float minHz;
    private final float maxHz;
    private final float[] tickHz;
    private final String[] tickLabels;

    private FrequencyScale(int mapping, float minHz, float maxHz,
                           float[] tickHz, String[] tickLabels) {
        this.mapping = mapping;
        this.minHz = minHz;
        this.maxHz = maxHz;
        this.tickHz = tickHz.clone();
        this.tickLabels = tickLabels.clone();
    }

    public static FrequencyScale linear(float minHz, float maxHz,
                                        float[] tickHz, String[] tickLabels) {
        validate(minHz, maxHz, tickHz, tickLabels);
        return new FrequencyScale(MAPPING_LINEAR, minHz, maxHz, tickHz, tickLabels);
    }

    public static FrequencyScale logarithmic(float minHz, float maxHz,
                                             float[] tickHz, String[] tickLabels) {
        if (!(minHz > 0f)) {
            throw new IllegalArgumentException("logarithmic scale requires minHz > 0");
        }
        validate(minHz, maxHz, tickHz, tickLabels);
        return new FrequencyScale(MAPPING_LOGARITHMIC, minHz, maxHz, tickHz, tickLabels);
    }

    private static void validate(float minHz, float maxHz, float[] tickHz, String[] tickLabels) {
        if (!(maxHz > minHz)) {
            throw new IllegalArgumentException("maxHz must be greater than minHz");
        }
        if (tickHz == null || tickLabels == null || tickHz.length != tickLabels.length) {
            throw new IllegalArgumentException("ticks and labels must have the same length");
        }
    }

    /** 频率 -> 归一化横坐标 [0,1]。 */
    public float positionOf(float frequencyHz) {
        float norm;
        if (mapping == MAPPING_LOGARITHMIC) {
            float f = Math.max(frequencyHz, minHz);
            norm = (float) (Math.log(f / minHz) / Math.log(maxHz / minHz));
        } else {
            norm = (frequencyHz - minHz) / (maxHz - minHz);
        }
        return Math.max(0f, Math.min(1f, norm));
    }

    public int tickCount() {
        return tickHz.length;
    }

    public float tickFrequency(int index) {
        return tickHz[index];
    }

    public String tickLabel(int index) {
        return tickLabels[index];
    }
}
