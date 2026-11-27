package com.yuan.musicbox.playback;

import android.app.Application;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.SavedStateHandle;
import androidx.preference.PreferenceManager;

import com.yuan.musicbox.audio.MidiPlayer;
import com.yuan.musicbox.audio.MidiPlayerEventListener;
import com.yuan.musicbox.audio.Player;
import com.yuan.musicbox.R;
import com.yuan.musicbox.model.GridLine;
import com.yuan.musicbox.model.NoteEvent;
import com.yuan.musicbox.model.VuLevel;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 播放状态的唯一持有者。Activity 只负责渲染，皮肤重建不会影响播放器。
 */
public class PlaybackViewModel extends AndroidViewModel {

    private static final String TAG = PlaybackViewModel.class.getSimpleName();

    public static final int SRC_NONE = 0;
    public static final int SRC_ASSET = 1;
    public static final int SRC_URI = 2;
    public static final int SRC_QR = 3;

    private static final String KEY_SOURCE_TYPE = "sourceType";
    private static final String KEY_SOURCE_ASSET = "sourceAsset";
    private static final String KEY_SOURCE_URI = "sourceUri";
    private static final String KEY_SOURCE_NAME = "sourceName";
    private static final String KEY_QR_BYTES = "qrBytes";

    public interface Observer {
        void onTrackInfo(String displayName, boolean loading);

        void onTrackCleared();

        void onPlaybackState(Player.PlayerState state);

        void onPlaybackTime(long positionMs);

        void onNoteList(List<NoteEvent> notes);

        void onGridLines(List<GridLine> lines);

        void onDuration(long durationMs);

        void onTransposeChanged(int semitone);

        void onVisualData(float[] waveform, float[] spectrum, VuLevel vuLevel);

        void onLoadError(String message);
    }

    private final Application app;
    private final SavedStateHandle savedState;
    private final ExecutorService parseExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MidiPlayer player;

    private Observer observer;

    private int sourceType = SRC_NONE;
    private String sourceAsset;
    private Uri sourceUri;
    private String sourceName;

    private boolean hasTrack;
    private boolean loading;
    private long durationMs;
    private List<NoteEvent> noteEvents;
    private List<GridLine> gridLines;
    private Player.PlayerState state = Player.PlayerState.STOP;
    private long positionMs;
    private int transpose;

    private volatile int loadToken;
    private volatile int parsingToken;
    private volatile boolean attached;
    private boolean pendingPlay;
    private boolean loadComplete;

    private boolean isCurrentParse(int token) {
        return token == loadToken;
    }

    private final MidiPlayerEventListener playerListener = new MidiPlayerEventListener() {
        @Override
        public void onPlayStateChange(Player.PlayerState newState) {
            mainHandler.post(() -> {
                state = newState;
                if (newState != Player.PlayerState.STOP) {
                    loading = false;
                }
                if (newState == Player.PlayerState.STOP) {
                    positionMs = 0;
                } else {
                    positionMs = player.getCurrentPositionMs();
                }
                if (observer != null) {
                    observer.onPlaybackState(newState);
                }
            });
        }

        @Override
        public void onSuggestTransposeChange(int suggestion) {
            int token = parsingToken;
            if (!isCurrentParse(token)) {
                return;
            }
            mainHandler.post(() -> {
                if (!isCurrentParse(token)) {
                    return;
                }
                applySuggestedTranspose(suggestion);
            });
        }

        @Override
        public void onGetNoteList(List<NoteEvent> notes) {
            int token = parsingToken;
            if (!isCurrentParse(token)) {
                return;
            }
            mainHandler.post(() -> {
                if (!isCurrentParse(token)) {
                    return;
                }
                noteEvents = notes;
                long total = 0;
                for (NoteEvent event : notes) {
                    long end = event.startTimeMs + event.durationMs;
                    if (end > total) {
                        total = end;
                    }
                }
                durationMs = Math.max(durationMs, total);
                if (observer != null) {
                    observer.onNoteList(notes);
                }
            });
        }

        @Override
        public void onGetGridLines(List<GridLine> lines) {
            int token = parsingToken;
            if (!isCurrentParse(token)) {
                return;
            }
            mainHandler.post(() -> {
                if (!isCurrentParse(token)) {
                    return;
                }
                gridLines = lines;
                if (observer != null) {
                    observer.onGridLines(lines);
                }
            });
        }

        @Override
        public void onGetDuration(long duration) {
            int token = parsingToken;
            if (!isCurrentParse(token)) {
                return;
            }
            mainHandler.post(() -> {
                if (!isCurrentParse(token)) {
                    return;
                }
                durationMs = duration;
                if (observer != null) {
                    observer.onDuration(duration);
                }
            });
        }

        @Override
        public void onLoadError(String message) {
            notifyLoadError(parsingToken, message);
        }

        @Override
        public void onLoadComplete() {
            int token = parsingToken;
            if (!isCurrentParse(token)) {
                return;
            }
            mainHandler.post(() -> {
                if (!isCurrentParse(token)) {
                    return;
                }
                loadComplete = true;
                maybePlay();
            });
        }

        @Override
        public void onNoteOn(int note, long ms) {
            mainHandler.post(() -> {
                positionMs = ms;
                if (observer != null) {
                    observer.onPlaybackTime(ms);
                }
            });
        }

        @Override
        public void onVisualChangeChange(float[] waveform, float[] spectrum, VuLevel vuLevel) {
            if (!attached) {
                return;
            }
            mainHandler.post(() -> {
                if (observer != null) {
                    observer.onVisualData(waveform, spectrum, vuLevel);
                }
            });
        }
    };

    public PlaybackViewModel(@NonNull Application application,
                             @NonNull SavedStateHandle savedState) {
        super(application);
        app = application;
        this.savedState = savedState;
        player = new MidiPlayer(app, playerListener);
        restoreSavedSource();
    }

    private void restoreSavedSource() {
        Integer boxedType = savedState.get(KEY_SOURCE_TYPE);
        int type = boxedType != null ? boxedType : SRC_NONE;
        if (type == SRC_NONE) {
            return;
        }

        String name = savedState.get(KEY_SOURCE_NAME);
        sourceType = type;
        sourceName = name;
        if (type == SRC_ASSET) {
            String path = savedState.get(KEY_SOURCE_ASSET);
            if (path == null) {
                return;
            }
            sourceAsset = path;
            startLoad(name != null ? name : simpleName(path),
                    () -> app.getAssets().open(path));
        } else if (type == SRC_URI) {
            String uriString = savedState.get(KEY_SOURCE_URI);
            if (uriString == null) {
                return;
            }
            Uri uri = Uri.parse(uriString);
            sourceUri = uri;
            startLoad(name != null ? name : displayName(uri),
                    () -> app.getContentResolver().openInputStream(uri));
        } else if (type == SRC_QR) {
            byte[] bytes = savedState.get(KEY_QR_BYTES);
            if (bytes == null || bytes.length == 0) {
                return;
            }
            startLoad(name != null ? name : app.getString(R.string.qr_song),
                    () -> new ByteArrayInputStream(bytes));
        }
    }

    private void persistSource(int type, String asset, Uri uri, String name, byte[] qrBytes) {
        savedState.set(KEY_SOURCE_TYPE, type);
        savedState.set(KEY_SOURCE_ASSET, asset);
        savedState.set(KEY_SOURCE_URI, uri != null ? uri.toString() : null);
        savedState.set(KEY_SOURCE_NAME, name);
        savedState.set(KEY_QR_BYTES, qrBytes);
    }

    private void clearPersistedSource() {
        persistSource(SRC_NONE, null, null, null, null);
    }

    public void attach(Observer newObserver) {
        observer = newObserver;
        attached = true;
        if (!hasTrack) {
            newObserver.onTrackCleared();
            newObserver.onTransposeChanged(transpose);
            newObserver.onPlaybackState(state);
            maybePlay();
            return;
        }

        newObserver.onTrackInfo(sourceName, loading);
        if (noteEvents != null) {
            newObserver.onNoteList(noteEvents);
        }
        if (gridLines != null) {
            newObserver.onGridLines(gridLines);
        }
        if (durationMs > 0) {
            newObserver.onDuration(durationMs);
        }
        newObserver.onTransposeChanged(transpose);

        long position = player.getCurrentPositionMs();
        newObserver.onPlaybackTime(position > 0 ? position : positionMs);
        newObserver.onPlaybackState(state);
        maybePlay();
    }

    public void detach(Observer oldObserver) {
        if (observer == oldObserver) {
            observer = null;
            attached = false;
        }
    }

    public boolean hasTrack() {
        return hasTrack;
    }

    public boolean isLoading() {
        return loading;
    }

    public int getSourceType() {
        return sourceType;
    }

    public String getSourceAsset() {
        return sourceAsset;
    }

    public Uri getSourceUri() {
        return sourceUri;
    }

    public String getSourceName() {
        return sourceName;
    }

    public Player.PlayerState getState() {
        return state;
    }

    public long getDurationMs() {
        return durationMs;
    }

    private interface InputStreamSource {
        InputStream open() throws IOException;
    }

    public void loadAsset(String path) {
        sourceType = SRC_ASSET;
        sourceAsset = path;
        sourceUri = null;
        sourceName = simpleName(path);
        persistSource(SRC_ASSET, path, null, sourceName, null);
        startLoad(sourceName, () -> app.getAssets().open(path));
    }

    public void loadUri(Uri uri) {
        sourceType = SRC_URI;
        sourceAsset = null;
        sourceUri = uri;
        sourceName = displayName(uri);
        try {
            app.getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // 非 OPEN_DOCUMENT / 没有持久授权时退回临时权限
        }
        persistSource(SRC_URI, null, uri, sourceName, null);
        startLoad(sourceName, () -> app.getContentResolver().openInputStream(uri));
    }

    public void loadQr(byte[] content) {
        sourceType = SRC_QR;
        sourceAsset = null;
        sourceUri = null;
        sourceName = app.getString(R.string.qr_song);
        persistSource(SRC_QR, null, null, sourceName, content);
        startLoad(sourceName, () -> new ByteArrayInputStream(content));
    }

    private void startLoad(String displayName, InputStreamSource source) {
        int token = ++loadToken;
        beginLoad(displayName, token);
        parseExecutor.execute(() -> {
            if (!isCurrentParse(token)) {
                return;
            }
            parsingToken = token;
            try (InputStream input = source.open()) {
                if (input == null) {
                    notifyLoadError(token, app.getString(R.string.error_read_midi_file));
                    return;
                }
                player.playMidiFile(input);
            } catch (IOException | SecurityException e) {
                Log.e(TAG, "Unable to open MIDI " + displayName, e);
                notifyLoadError(token, app.getString(R.string.error_read_midi_file));
            }
        });
    }

    private void beginLoad(String displayName, int token) {
        hasTrack = true;
        loading = true;
        loadComplete = false;
        pendingPlay = true;
        state = Player.PlayerState.STOP;
        durationMs = 0;
        noteEvents = null;
        gridLines = null;
        positionMs = 0;
        if (observer != null) {
            observer.onTrackInfo(displayName, true);
            observer.onPlaybackTime(0);
        }
        player.stop();
    }

    private void notifyLoadError(int token, String message) {
        if (!isCurrentParse(token)) {
            return;
        }
        mainHandler.post(() -> {
            if (!isCurrentParse(token)) {
                return;
            }
            loading = false;
            hasTrack = false;
            loadComplete = false;
            pendingPlay = false;
            state = Player.PlayerState.STOP;
            noteEvents = null;
            gridLines = null;
            durationMs = 0;
            positionMs = 0;
            sourceType = SRC_NONE;
            sourceAsset = null;
            sourceUri = null;
            sourceName = null;
            clearPersistedSource();
            if (observer != null) {
                observer.onLoadError(message);
            }
        });
    }

    private void maybePlay() {
        if (attached && pendingPlay && loadComplete) {
            pendingPlay = false;
            // 覆盖“解析期间已经收到过 PLAY、但当时还没有 processor”的情况
            player.stop();
            player.play();
        }
    }

    private void applySuggestedTranspose(int suggestion) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
        boolean applySuggestion = prefs.getBoolean("prefApplySuggestionTranspose", false);
        setTranspose(applySuggestion ? suggestion : 0);
    }

    public void play() {
        player.play();
    }

    public void pause() {
        player.pause();
    }

    public void stop() {
        player.stop();
    }

    public void goToBack() {
        // 仅暂停播放；观察者的 attach/detach 由 onStart/onStop 管理。
        // 录屏等场景会 onPause→onResume 而不触发 onStop，这里不能把 attached 置 false。
        player.goToBack();
    }

    public void returnFromBack() {
        player.returnFromBack();
    }

    public void setTranspose(int semitone) {
        transpose = Math.max(-24, Math.min(24, semitone));
        player.setTranspose(transpose);
        if (observer != null) {
            observer.onTransposeChanged(transpose);
        }
    }

    public void setSpectrumMode(int mode) {
        player.setSpectrumMode(mode);
    }

    @Override
    protected void onCleared() {
        attached = false;
        observer = null;
        loadToken++;
        parseExecutor.shutdownNow();
        player.releaseResource();
        super.onCleared();
    }

    private String simpleName(String path) {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = app.getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null) {
                        return name;
                    }
                }
            }
        } catch (RuntimeException ignored) {
        }
        String lastSegment = uri.getLastPathSegment();
        return lastSegment != null ? lastSegment : uri.toString();
    }
}
