package com.yuan.musicbox.audio;

import com.yuan.musicbox.model.GridLine;
import com.yuan.musicbox.model.NoteEvent;
import com.yuan.musicbox.model.VuLevel;

import java.util.List;

public interface MidiPlayerEventListener extends PlayerEventListener {
    void onSuggestTransposeChange(int transpose);

    void onGetNoteList(List<NoteEvent> noteList);

    void onGetGridLines(List<GridLine> gridLines);

    void onGetDuration(long durationMs);

    void onLoadError(String message);

    /** 解析完成；由 ViewModel 决定是否以及何时真正开始播放。 */
    default void onLoadComplete() {
    }

    void onNoteOn(int note, long ms);

    void onVisualChangeChange(float[] waveform, float[] spectrum, VuLevel vuLevel);
}
