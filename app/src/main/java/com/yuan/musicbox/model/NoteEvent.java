package com.yuan.musicbox.model;

/** 一个音符事件（毫秒时间轴）。 */
public class NoteEvent {
    public int midiNote;
    public long startTimeMs;
    public long durationMs;
    public float velocity;
}
