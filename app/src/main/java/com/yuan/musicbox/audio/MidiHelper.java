package com.yuan.musicbox.audio;

import com.yuan.musicbox.model.GridLine;
import com.yuan.musicbox.model.NoteEvent;
import com.pgf.mididroid.MidiFile;
import com.pgf.mididroid.MidiTrack;
import com.pgf.mididroid.event.MidiEvent;
import com.pgf.mididroid.event.NoteOn;
import com.pgf.mididroid.event.NoteOff;
import com.pgf.mididroid.event.meta.Tempo;
import com.pgf.mididroid.event.meta.TimeSignature;
import com.pgf.mididroid.util.MetronomeTick;
import com.pgf.mididroid.util.MidiUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class MidiHelper {
    private MidiFile mMidiFile;
    private int mMPQN;
    private int mPPQ;
    private HashMap<Long, ArrayList<Integer>> tickNoteMap = new HashMap<>();
    private int tickPerSecond = 120;
    private final String TAG = MidiHelper.class.getSimpleName();

    private MetronomeTick mMetronome;

    public MidiHelper(MidiFile midiFile) {
        mMidiFile = midiFile;
        mMPQN = Tempo.DEFAULT_MPQN;
        mPPQ = mMidiFile.getResolution();

        mMetronome = new MetronomeTick(new TimeSignature(), mPPQ);
    }

    public List<NoteEvent> generateNoteEvents() {

        List<NoteEvent> noteEvents = new ArrayList<>();
        // Same pitch can overlap on the same channel; keep them in FIFO order.
        HashMap<Integer, ArrayDeque<NoteEvent>> activeNotes = new HashMap<>();

        // 1. 合并所有 Track 的事件
        List<MidiEvent> allEvents = new ArrayList<>();
        for (MidiTrack track : mMidiFile.getTracks()) {
            allEvents.addAll(track.getEvents());
        }

        // 2. 按 tick 排序（这是正确处理 Tempo 的关键）
        allEvents.sort((a, b) -> Long.compare(a.getTick(), b.getTick()));

        // 3. 时间推进状态
        int currentMPQN = Tempo.DEFAULT_MPQN;
        long currentMs = 0;

        long lastTempoChangeMs = 0;
        long lastTempoChangeTick = 0;

        // 如果你后面要用 Metronome，这里状态是对的
        mMetronome = new MetronomeTick(new TimeSignature(), mPPQ);

        // 4. 顺序扫描事件
        for (MidiEvent event : allEvents) {

            long eventTick = event.getTick();
            long currentTempoPeriodTick = eventTick - lastTempoChangeTick;
            long currentTempoPeriodMs = MidiUtil.ticksToMs(currentTempoPeriodTick, currentMPQN, mPPQ);
            currentMs = lastTempoChangeMs + currentTempoPeriodMs;

            // ---- Tempo 变化 ----
            if (event instanceof Tempo) {
                lastTempoChangeMs = currentMs;
                lastTempoChangeTick = eventTick;
                currentMPQN = ((Tempo) event).getMpqn();
                continue;
            }

            // ---- 拍号变化（这里不直接影响时间，但影响节拍）----
            if (event instanceof TimeSignature) {
                mMetronome.setTimeSignature((TimeSignature) event);
                continue;
            }

            // ---- NoteOn ----
            if (event instanceof NoteOn) {
                NoteOn no = (NoteOn) event;
                int channel = no.getChannel();
                if (channel == 0x09) continue; // 排除打击乐

                int note = no.getNoteValue();
                int velocity = no.getVelocity();
                int key = note + (channel << 8);

                if (velocity == 0) {
                    // NoteOn velocity=0 -> NoteOff
                    NoteEvent ne = pollActiveNote(activeNotes, key);
                    if (ne != null) {
                        ne.durationMs = (long) currentMs - ne.startTimeMs;
                        noteEvents.add(ne);
                    }
                } else {
                    NoteEvent ne = new NoteEvent();
                    ne.midiNote = note;
                    ne.startTimeMs = (long) currentMs;
                    ne.velocity = velocity / 127f;
                    ArrayDeque<NoteEvent> queue = activeNotes.get(key);
                    if (queue == null) {
                        queue = new ArrayDeque<>();
                        activeNotes.put(key, queue);
                    }
                    queue.addLast(ne);
                }
                continue;
            }

            // ---- NoteOff ----
            if (event instanceof NoteOff) {
                NoteOff off = (NoteOff) event;
                int key = off.getNoteValue() + (off.getChannel() << 8);

                NoteEvent ne = pollActiveNote(activeNotes, key);
                if (ne != null) {
                    ne.durationMs = (long) currentMs - ne.startTimeMs;
                    noteEvents.add(ne);
                }
            }
        }

        // 5. 清理没有 NoteOff 的音符（兜底）
        for (ArrayDeque<NoteEvent> queue : activeNotes.values()) {
            for (NoteEvent ne : queue) {
                ne.durationMs = 200;
                noteEvents.add(ne);
            }
        }

        // 6. 按开始时间排序（安全起见）
        noteEvents.sort((a, b) -> Long.compare(a.startTimeMs, b.startTimeMs));

        return noteEvents;
    }

    /**
     * 根据 tempo 与拍号变化生成拍/小节网格线（毫秒时间轴）。
     * <p>
     * 速度变化后每拍的毫秒间隔会随之改变，因此网格会自动“伸缩”。
     */
    public List<GridLine> generateGridLines() {
        List<GridLine> lines = new ArrayList<>();
        long endTick = Math.max(0, mMidiFile.getLengthInTicks());
        if (endTick <= 0) {
            return lines;
        }

        List<MidiEvent> allEvents = new ArrayList<>();
        for (MidiTrack track : mMidiFile.getTracks()) {
            allEvents.addAll(track.getEvents());
        }
        allEvents.sort((a, b) -> Long.compare(a.getTick(), b.getTick()));

        int currentMPQN = Tempo.DEFAULT_MPQN;
        long segmentStartMs = 0;
        long segmentStartTick = 0;

        int beatsPerBar = 4;
        int ticksPerBeat = Math.max(1, mPPQ);
        long nextBeatTick = 0;
        int beatInBar = 0;

        for (MidiEvent event : allEvents) {
            long tick = event.getTick();
            if (tick > endTick) {
                break;
            }

            // 用当前速度补齐到该事件之前的拍点
            while (nextBeatTick < tick) {
                long ms = segmentStartMs + MidiUtil.ticksToMs(
                        nextBeatTick - segmentStartTick, currentMPQN, mPPQ);
                lines.add(new GridLine(ms, beatInBar == 0));
                beatInBar = (beatInBar + 1) % beatsPerBar;
                nextBeatTick += ticksPerBeat;
            }

            long eventMs = segmentStartMs + MidiUtil.ticksToMs(
                    tick - segmentStartTick, currentMPQN, mPPQ);

            if (event.getClass().equals(Tempo.class)) {
                // 新的速度段从该 tick 起生效
                segmentStartMs = eventMs;
                segmentStartTick = tick;
                currentMPQN = ((Tempo) event).getMpqn();
            } else if (event.getClass().equals(TimeSignature.class)) {
                TimeSignature ts = (TimeSignature) event;
                beatsPerBar = Math.max(1, ts.getNumerator());
                int denominator = Math.max(1, ts.getRealDenominator());
                ticksPerBeat = Math.max(1, mPPQ * 4 / denominator);
                // 新拍号从下一拍开始对齐
                nextBeatTick = Math.max(nextBeatTick, tick);
                beatInBar = 0;
            }
        }

        // 补齐到曲尾
        while (nextBeatTick <= endTick) {
            long ms = segmentStartMs + MidiUtil.ticksToMs(
                    nextBeatTick - segmentStartTick, currentMPQN, mPPQ);
            lines.add(new GridLine(ms, beatInBar == 0));
            beatInBar = (beatInBar + 1) % beatsPerBar;
            nextBeatTick += ticksPerBeat;
        }

        return lines;
    }

    /**
     * 计算整首 MIDI 的实际播放时长（毫秒），以最后一个事件为准并考虑 tempo 变化。
     */
    public long getDurationMs() {
        long endTick = Math.max(0, mMidiFile.getLengthInTicks());
        if (endTick <= 0) {
            return 0;
        }

        List<MidiEvent> allEvents = new ArrayList<>();
        for (MidiTrack track : mMidiFile.getTracks()) {
            allEvents.addAll(track.getEvents());
        }
        allEvents.sort((a, b) -> Long.compare(a.getTick(), b.getTick()));

        int currentMPQN = Tempo.DEFAULT_MPQN;
        long segmentStartMs = 0;
        long segmentStartTick = 0;
        long lastMs = 0;

        for (MidiEvent event : allEvents) {
            long tick = event.getTick();
            if (tick > endTick) {
                break;
            }
            long eventMs = segmentStartMs + MidiUtil.ticksToMs(
                    tick - segmentStartTick, currentMPQN, mPPQ);
            lastMs = Math.max(lastMs, eventMs);
            if (event.getClass().equals(Tempo.class)) {
                segmentStartMs = eventMs;
                segmentStartTick = tick;
                currentMPQN = ((Tempo) event).getMpqn();
            }
        }
        return lastMs;
    }

    private static NoteEvent pollActiveNote(HashMap<Integer, ArrayDeque<NoteEvent>> activeNotes, int key) {
        ArrayDeque<NoteEvent> queue = activeNotes.get(key);
        if (queue == null) {
            return null;
        }
        NoteEvent note = queue.pollFirst();
        if (queue.isEmpty()) {
            activeNotes.remove(key);
        }
        return note;
    }


    public HashMap<Long, ArrayList<Integer>> getTickNoteMap() {

        for (MidiTrack midiTrack : mMidiFile.getTracks()) {
            for (MidiEvent trackEvent : midiTrack.getEvents()) {
                dispatch(trackEvent);
            }
        }
        return tickNoteMap;
    }

    protected void dispatch(MidiEvent event) {
        // Tempo and Time Signature events are always needed by the processor
        if (event.getClass().equals(Tempo.class)) {
            mMPQN = ((Tempo) event).getMpqn();
        } else if (event.getClass().equals(TimeSignature.class)) {

            boolean shouldDispatch = mMetronome.getBeatNumber() != 1;
            mMetronome.setTimeSignature((TimeSignature) event);

            if (shouldDispatch) {
                dispatch(mMetronome);
            }
        } else if (event.getClass().equals(NoteOn.class)) {
            long absoluteMs = MidiUtil.ticksToMs(event.getTick(), mMPQN, mPPQ);
            long tick = absoluteMs * tickPerSecond / 1000;
            Integer note = ((NoteOn) event).getNoteValue();
            int channel = ((NoteOn) event).getChannel();
            int velocity = ((NoteOn) event).getVelocity();
            if (channel != 0x09 && velocity != 0) {
                if (tickNoteMap.containsKey(Long.valueOf(tick))) {
                    tickNoteMap.get(Long.valueOf(tick)).add(note);
                } else {
                    tickNoteMap.put(Long.valueOf(tick), new ArrayList<Integer>() {{
                        add(note);
                    }});
                }
            }
        }

    }
}