package com.yuan.musicbox.audio;

import android.content.Context;
import android.util.Log;

import com.yuan.musicbox.R;
import com.pgf.mididroid.MidiFile;
import com.pgf.mididroid.event.MidiEvent;
import com.pgf.mididroid.event.NoteOn;
import com.pgf.mididroid.util.MidiEventListener;
import com.pgf.mididroid.util.MidiProcessor;

import java.io.IOException;
import java.io.InputStream;
import java.util.Timer;
import java.util.TimerTask;


public class MidiPlayer extends Player {
    private final String TAG = MidiPlayer.class.getSimpleName();
    private final Context context;
    public volatile MusicBoxEngine mEngine;
    private volatile MidiProcessor mProcessor;
    private volatile int mTransposeValue = 0;
    private volatile MidiPlayerEventListener mListener;
    private volatile boolean released;
    private Timer visualizeTaskTimer;
    private TimerTask visualizeTask;


    public MidiPlayer(Context context, MidiPlayerEventListener listener) {
        super(listener);
        this.context = context.getApplicationContext();
        mListener = listener;
        mEngine = new MusicBoxEngine();
    }

    public void setTranspose(int transposeValue) {
        mTransposeValue = transposeValue;
    }

    public void setSpectrumMode(int mode) {
        MusicBoxEngine engine = mEngine;
        if (engine != null) {
            engine.setSpectrumMode(mode);
        }
    }
    public long getCurrentPositionMs() {
        MidiProcessor processor = mProcessor;
        return processor != null ? processor.getElapsedMs() : 0;
    }

    @Override
    protected void internalPlay() {
        startPlayback();
    }

    @Override
    protected void internalPause() {
        MidiProcessor processor = mProcessor;
        if (processor != null)
            processor.stop();
        MusicBoxEngine engine = mEngine;
        if (engine != null)
            engine.pause(true);
        stopInternalTimer();
    }

    @Override
    protected void internalResume() {
        startPlayback();
    }

    private void startPlayback() {
        MidiProcessor processor = mProcessor;
        if (processor != null)
            processor.start();
        MusicBoxEngine engine = mEngine;
        if (engine != null)
            engine.pause(false);
        startInternalTimer();
    }

    @Override
    protected void internalStop() {
        MidiProcessor processor = mProcessor;
        if (processor != null)
            processor.reset();
        MusicBoxEngine engine = mEngine;
        if (engine != null) {
            engine.pause(true);
            engine.resetSynthesizer();
        }
        stopInternalTimer();
    }

    synchronized void stopInternalTimer() {
        if (visualizeTaskTimer != null) {
            visualizeTaskTimer.cancel();
            visualizeTaskTimer = null;
        }
        if (visualizeTask != null) {
            visualizeTask.cancel();
            visualizeTask = null;
        }
    }

    synchronized void startInternalTimer() {
        if (visualizeTaskTimer == null) {
            visualizeTaskTimer = new Timer();
        }

        if (visualizeTask == null) {
            visualizeTask = new TimerTask() {
                @Override
                public void run() {
                    final MusicBoxEngine engine = mEngine;
                    final MidiPlayerEventListener listener = mListener;
                    if (engine == null || listener == null) {
                        return;
                    }
                    listener.onVisualChangeChange(engine.getWaveformData(),
                            engine.getSpectrumData(),
                            engine.getVuLevelData());
                }
            };
        }

        if (visualizeTaskTimer != null && visualizeTask != null)
            visualizeTaskTimer.schedule(visualizeTask, 0, 30);
    }

    public void playMidiFile(InputStream input) {
        MidiPlayerEventListener listener = mListener;
        if (released) {
            return;
        }
        if (input == null) {
            Log.e(TAG, "playMidiFile: input is null");
            if (listener != null) {
                listener.onLoadError(context.getString(R.string.error_read_midi_data));
            }
            return;
        }
        try {
            // Stop the previous processor before replacing it, otherwise both
            // tunes keep rendering into the same engine.
            MidiProcessor previous = mProcessor;
            if (previous != null) {
                previous.stop();
                previous.reset();
                mProcessor = null;
            }

            // File input = new File(midiFilePath);
            MidiFile midi = new MidiFile(input);
            NoteListProcessor np = new NoteListProcessor(midi);
            np.recommHighestPitch = 60; //C4 in midi number
            np.recommLowestPitch = 60; //C4 in midi number
            np.analyzeNoteMapByCentroid();
            if (listener != null) {
                listener.onSuggestTransposeChange(np.suggestTranpose);
            }
            // Create a new MidiProcessor:
            MidiEventPlayer ep = new MidiEventPlayer();
            MidiProcessor processor = new MidiProcessor(midi);
            mProcessor = processor;
            processor.registerEventListener(ep, NoteOn.class);

            MidiHelper helper = new MidiHelper(midi);
            if (listener != null) {
                listener.onGetNoteList(helper.generateNoteEvents());
                listener.onGetGridLines(helper.generateGridLines());
                listener.onGetDuration(helper.getDurationMs());
            }

            if (released) {
                processor.stop();
                processor.reset();
                mProcessor = null;
                return;
            }
            if (listener != null) {
                listener.onLoadComplete();
            }
            // Start the processor:
        } catch (IOException e) {
            Log.e(TAG, "Unable to read MIDI file", e);
            if (listener != null) {
                listener.onLoadError(context.getString(R.string.error_read_midi_file));
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "Invalid MIDI file", e);
            if (listener != null) {
                listener.onLoadError(context.getString(R.string.error_invalid_midi));
            }
        } finally {
            try {
                input.close();
            } catch (IOException ignored) {
            }
        }
    }

    public void releaseResource() {
        released = true;

        // Stop the Player worker first so it can no longer start the processor
        // or the visualizer timer after teardown.
        release();
        stopInternalTimer();

        MidiProcessor processor = mProcessor;
        mProcessor = null;
        if (processor != null) {
            processor.stop();
            processor.reset();
            processor.unregisterAllEventListeners();
        }

        MusicBoxEngine engine = mEngine;
        mEngine = null;
        if (engine != null) {
            engine.pause(true);
            engine.releaseResource();
        }

        mListener = null;
    }

    // This class will print any event it receives to the console
    public class MidiEventPlayer implements MidiEventListener {

        @Override
        public void onStart(boolean fromBeginning) {
        }

        @Override
        public void onEvent(MidiEvent event, long ms) {
            NoteOn ev = (NoteOn) event;
            final int note = ev.getNoteValue();
            int velocity = ev.getVelocity();
            int channel = ev.getChannel();
            if (velocity != 0 && channel != 9) {
                final int noteTranspose = note + mTransposeValue;
                if (noteTranspose >= 0 && noteTranspose <= 127) {
                    MusicBoxEngine engine = mEngine;
                    MidiPlayerEventListener listener = mListener;
                    if (engine == null) {
                        return;
                    }
                    engine.noteOn(noteTranspose);
                    if (listener != null) {
                        listener.onNoteOn(noteTranspose, ms);
                    }

                    //Log.d(TAG, String.format("onMidiEvent: %d", noteTranspose));
                }
            }
        }

        @Override
        public void onStop(boolean finished) {
            if (finished) {
                Log.d(TAG, "onMidiEvent: Stop");
                stop();
            }
        }

    }
}
