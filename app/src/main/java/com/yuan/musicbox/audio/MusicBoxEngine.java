package com.yuan.musicbox.audio;

import android.util.Log;

import com.yuan.musicbox.model.VuLevel;

import java.util.Arrays;

public class MusicBoxEngine {
    private static final int WAVEFORM_POINTS = 256;
    private static final int SPECTRUM_BANDS = 128;
    /** dBFS 地板：不能用 0 表示“无数据”，0 在这个模型里等于满幅。 */
    private static final float DB_FLOOR = -120f;
    private volatile long mEngineHandle = 0;
    private final String TAG = MusicBoxEngine.class.getSimpleName();

    private static native long createNativeEngine(int[] cpuIds);

    private static native void deleteNativeEngine(long engineHandle);

    private static native void nativePause(long engineHandle, boolean isPause);

    private static native void nativeStopAndFlush(long engineHandle);

    private static native void nativeResetForNewTrack(long engineHandle);

    private static native void nativeResetSynthesizer(long engineHandle);

    private static native boolean nativeIsSilent(long engineHandle);

    private static native void nativeNoteOn(long engineHandle, int note);

    private static native void nativeSetSpectrumMode(long engineHandle, int mode);

    public static final int SPECTRUM_MODE_FILTERBANK = 0;
    public static final int SPECTRUM_MODE_FFT = 1;

    private static native void nativeSetDefaultStreamValues(int sampleRate, int framesPerBurst);

    private static native float[] nativeGetWaveformData(long engineHandle);

    private static native float[] nativeGetSpectrumData(long engineHandle);

    private static native VuLevel nativeGetVuLevel(long engineHandle);


    // Used to load the 'native-lib' library on application startup.
    static {
        System.loadLibrary("native-lib");
    }

    MusicBoxEngine() {
        mEngineHandle = createNativeEngine(getExclusiveCores());
    }

    public synchronized void noteOn(int note) {
        if (mEngineHandle != 0)
            nativeNoteOn(mEngineHandle, note);
    }

    public synchronized void pause(boolean isPause) {
        if (mEngineHandle != 0)
            nativePause(mEngineHandle, isPause);
    }

    public synchronized void stopAndFlush() {
        if (mEngineHandle != 0)
            nativeStopAndFlush(mEngineHandle);
    }

    public synchronized void resetForNewTrack() {
        if (mEngineHandle != 0)
            nativeResetForNewTrack(mEngineHandle);
    }

    public synchronized void resetSynthesizer() {
        if (mEngineHandle != 0)
            nativeResetSynthesizer(mEngineHandle);
    }

    public synchronized boolean isSilent() {
        return mEngineHandle == 0 || nativeIsSilent(mEngineHandle);
    }

    public synchronized void setSpectrumMode(int mode) {
        if (mEngineHandle != 0)
            nativeSetSpectrumMode(mEngineHandle, mode);
    }

    public synchronized void releaseResource() {
        long handle = mEngineHandle;
        mEngineHandle = 0;
        if (handle != 0)
            deleteNativeEngine(handle);
    }

    public synchronized float[] getWaveformData() {
        if (mEngineHandle != 0)
            return nativeGetWaveformData(mEngineHandle);
        else
            return new float[WAVEFORM_POINTS];
    }

    public synchronized float[] getSpectrumData() {
        if (mEngineHandle != 0)
            return nativeGetSpectrumData(mEngineHandle);
        else {
            float[] silent = new float[SPECTRUM_BANDS];
            Arrays.fill(silent, DB_FLOOR);
            return silent;
        }
    }

    public synchronized VuLevel getVuLevelData() {
        if (mEngineHandle != 0)
            return nativeGetVuLevel(mEngineHandle);
        else
            return null;
    }

    // Obtain CPU cores which are reserved for the foreground app. The audio thread can be
    // bound to these cores to avoids the risk of it being migrated to slower or more contended
    // core(s).
    private int[] getExclusiveCores() {
        try {
            return android.os.Process.getExclusiveCores();
        } catch (RuntimeException e) {
            Log.w(TAG, "getExclusiveCores() is not supported on this device.");
            return new int[]{};
        }
    }
}
