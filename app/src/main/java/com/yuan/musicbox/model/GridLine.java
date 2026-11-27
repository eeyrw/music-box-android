package com.yuan.musicbox.model;

/** 一拍或一小节的网格线（毫秒时间轴）。 */
public final class GridLine {
    public final long timeMs;
    public final boolean measure;

    public GridLine(long timeMs, boolean measure) {
        this.timeMs = timeMs;
        this.measure = measure;
    }
}
