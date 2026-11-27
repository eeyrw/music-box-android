package com.yuan.musicbox.ui;

import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.PopupMenu;
import androidx.lifecycle.ViewModelProvider;

import com.yuan.musicbox.R;
import com.yuan.musicbox.ui.view.AudioMeterView;
import com.yuan.musicbox.ui.view.PianoRollView;
import com.yuan.musicbox.ui.view.TransposeSliderView;
import com.yuan.musicbox.audio.Player;
import com.yuan.musicbox.model.GridLine;
import com.yuan.musicbox.model.NoteEvent;
import com.yuan.musicbox.model.VuLevel;
import com.yuan.musicbox.preferences.SpectrumPreferences;
import com.yuan.musicbox.preferences.SpritePreferences;
import com.yuan.musicbox.ui.view.SpectrumScales;
import com.yuan.musicbox.playback.PlaybackViewModel;
import com.yuan.musicbox.skin.SkinCatalog;
import com.yuan.musicbox.skin.SkinPalette;
import com.yuan.musicbox.skin.SkinPreferences;
import com.yuan.musicbox.skin.SkinSpec;

import java.util.List;


public class MainActivity extends BaseActivity {
    private final String TAG = MainActivity.class.getSimpleName();

    private PlaybackViewModel playback;
    private SkinPalette palette;

    private PianoRollView pianoRollView;

    private AudioMeterView meterView;

    private int appliedSpectrumMode = -1;

    private int transposeSemitone;
    private boolean updatingTransposeSlider;
    private Dialog transposeDialog;
    private TransposeSliderView transposeDialogSlider;
    private TextView transposeDialogValue;
    private ImageButton btnTranspose;

    private final PlaybackViewModel.Observer playbackObserver = new PlaybackViewModel.Observer() {
        @Override
        public void onTrackInfo(String displayName, boolean isLoading) {
            emptyState.setVisibility(View.GONE);
            tvFileName.setText(displayName);
            if (isLoading) {
                playbackProgress.setMax(1);
                playbackProgress.setProgress(0);
                tvTime.setText(getString(R.string.time_default));
                meterView.reset();
            }
            updateTransportUi(playback.getState());
        }

        @Override
        public void onTrackCleared() {
            showEmptyState();
        }

        @Override
        public void onPlaybackState(Player.PlayerState state) {
            updateTransportUi(state);
            switch (state) {
                case PLAYING:
                    pianoRollView.startPlayback();
                    break;
                case RESUME:
                    pianoRollView.resumePlayback();
                    break;
                case PAUSE:
                case PAUSE_BY_OS:
                    pianoRollView.pausePlayback();
                    break;
                case STOP:
                    pianoRollView.stopPlayback();
                    meterView.reset();
                    break;
            }
        }

        @Override
        public void onPlaybackTime(long positionMs) {
            pianoRollView.setPlaybackTime(positionMs);
        }

        @Override
        public void onNoteList(List<NoteEvent> notes) {
            long duration = playback.getDurationMs();
            playbackProgress.setMax(duration > 0
                    ? (int) Math.min(Integer.MAX_VALUE, duration) : 1);
            long current = Math.max(0, pianoRollView.getCurrentTime());
            tvTime.setText(getString(R.string.time_pair,
                    formatTime(current), formatTime(duration)));
            pianoRollView.loadNoteEvents(notes);
        }

        @Override
        public void onGridLines(List<GridLine> lines) {
            pianoRollView.setGridLines(lines);
        }

        @Override
        public void onDuration(long durationMs) {
            playbackProgress.setMax(durationMs > 0
                    ? (int) Math.min(Integer.MAX_VALUE, durationMs) : 1);
            long current = Math.max(0, pianoRollView.getCurrentTime());
            tvTime.setText(getString(R.string.time_pair,
                    formatTime(current), formatTime(durationMs)));
        }

        @Override
        public void onTransposeChanged(int semitone) {
            updateTransposeState(semitone);
        }

        @Override
        public void onVisualData(float[] waveform, float[] spectrum, VuLevel vuLevel) {
            meterView.setAudioVisualData(waveform, spectrum, vuLevel);
        }

        @Override
        public void onLoadError(String message) {
            showEmptyState();
            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
        }
    };

    private void showEmptyState() {
        emptyState.setVisibility(View.VISIBLE);
        tvFileName.setText(getString(R.string.no_track));
        playbackProgress.setMax(1);
        playbackProgress.setProgress(0);
        tvTime.setText(getString(R.string.time_default));
        pianoRollView.clearGridLines();
        pianoRollView.clear();
        updateTransportUi(Player.PlayerState.STOP);
    }

    private static final int REQ_PICK_ASSET = 0;
    private static final int REQ_PICK_FILE = 2;
    private static final int REQ_SCAN_QR = 3;

    private TextView tvPlayStatus;
    private TextView tvFileName;
    private TextView tvTime;
    private ImageButton btnPlay;
    private ImageButton btnPause;
    private ImageButton btnStop;
    private ProgressBar playbackProgress;
    private View emptyState;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            if (playback.hasTrack() && playbackProgress != null && tvTime != null) {
                long duration = playback.getDurationMs();
                long current = Math.max(0, pianoRollView.getCurrentTime());
                long display = duration > 0 ? Math.min(current, duration) : current;
                if (duration > 0) {
                    playbackProgress.setProgress((int) Math.min(Integer.MAX_VALUE, display));
                }
                tvTime.setText(getString(R.string.time_pair,
                        formatTime(display), formatTime(duration)));
            }
            uiHandler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Log.d(TAG, "onCreate");
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        palette = SkinPalette.from(this);

        playback = new ViewModelProvider(this).get(PlaybackViewModel.class);

        meterView = findViewById(R.id.audio_meter);

        pianoRollView = findViewById(R.id.pianoRollView);

        // 设置 attack/release 时间
        pianoRollView.setAttackRelease(20, 150);
        pianoRollView.applyPalette(palette);

        meterView.applyPalette(palette);
        appliedSpectrumMode = SpectrumPreferences.getMode(this);
        meterView.getSpectrumView().setFrequencyScale(SpectrumScales.forMode(appliedSpectrumMode));
        playback.setSpectrumMode(appliedSpectrumMode);

        // 套用当前皮肤包：音符精灵 + 环境粒子
        SkinSpec skinSpec = SkinCatalog.byKey(SkinPreferences.getKey(this));
        pianoRollView.setNoteSprites(skinSpec.noteSprites);
        applySpritePreferences();

        tvPlayStatus = findViewById(R.id.tvPlayStatus);
        tvFileName = findViewById(R.id.tvFileName);
        tvTime = findViewById(R.id.tvTime);
        playbackProgress = findViewById(R.id.playbackProgress);
        emptyState = findViewById(R.id.emptyState);
        tvFileName.setSelected(true);

        btnTranspose = findViewById(R.id.btnTranspose);
        btnTranspose.setOnClickListener(v -> showTransposeDialog());

        btnPlay = findViewById(R.id.btnPlay);
        btnPause = findViewById(R.id.btnPause);
        btnStop = findViewById(R.id.btnStop);

        btnPlay.setOnClickListener(v -> playback.play());
        btnPause.setOnClickListener(v -> playback.pause());
        btnStop.setOnClickListener(v -> playback.stop());

        findViewById(R.id.btnEmptyBrowse).setOnClickListener(v -> openFileList());

        ImageButton btnMore = findViewById(R.id.btnMore);
        btnMore.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(this, v);
            popup.getMenuInflater().inflate(R.menu.file_menu, popup.getMenu());
            popup.setOnMenuItemClickListener(item -> {
                int id = item.getItemId();
                if (id == R.id.action_choose_sample) {
                    playback.pause();
                    openFileList();
                    return true;
                } else if (id == R.id.action_choose_file) {
                    openLocalFile();
                    return true;
                } else if (id == R.id.action_scan_qr) {
                    playback.pause();
                    startActivityForResult(
                            new Intent(MainActivity.this, ContinuousCaptureActivity.class), REQ_SCAN_QR);
                    return true;
                }
                return false;
            });
            popup.show();
        });

        ImageButton btnSettings = findViewById(R.id.btnSettings);
        btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        boolean debugHandled = savedInstanceState == null && handleDebugIntent(getIntent());
        if (savedInstanceState == null && !debugHandled) {
            openFileList();
        }

        updateTransportUi(Player.PlayerState.STOP);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleDebugIntent(intent);
    }

    /**
     * debug 包专用：通过 am start extras 直接驱动播放，跳过 UI 点击。
     * 例：adb shell am start --activity-single-top -n com.yuan.musicbox/.ui.MainActivity \
     *     --es debugAsset "midi-sample/154.mid" --es debugAction play
     */
    private boolean handleDebugIntent(Intent intent) {
        if (intent == null
                || (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            return false;
        }

        boolean handled = false;
        String asset = intent.getStringExtra("debugAsset");
        if (asset != null) {
            String path = asset.startsWith("assets/") ? asset.substring(7) : asset;
            playback.loadAsset(path);
            handled = true;
        }

        String spectrum = intent.getStringExtra("debugSpectrumMode");
        if (spectrum != null) {
            SpectrumPreferences.setMode(this, spectrum);
            int mode = SpectrumPreferences.getMode(this);
            appliedSpectrumMode = mode;
            if (meterView != null) {
                meterView.getSpectrumView().setFrequencyScale(SpectrumScales.forMode(mode));
            }
            playback.setSpectrumMode(mode);
            handled = true;
        }

        String action = intent.getStringExtra("debugAction");
        if (action != null) {
            switch (action) {
                case "play":
                    playback.play();
                    break;
                case "pause":
                    playback.pause();
                    break;
                case "stop":
                    playback.stop();
                    break;
                case "back":
                    playback.goToBack();
                    break;
                case "return":
                    playback.returnFromBack();
                    break;
                case "recreate":
                    recreate();
                    break;
                default:
                    break;
            }
            handled = true;
        }

        // debug extras 只能消费一次；否则皮肤/配置重建会重放并让播放从头开始
        intent.removeExtra("debugAsset");
        intent.removeExtra("debugSpectrumMode");
        intent.removeExtra("debugAction");
        return handled;
    }

    private void applySpritePreferences() {
        SkinSpec skinSpec = SkinCatalog.byKey(SkinPreferences.getKey(this));
        pianoRollView.setSpriteAlphaByVelocity(SpritePreferences.isVelocityAlphaEnabled(this));
        pianoRollView.setSpriteScaleByVelocity(SpritePreferences.isVelocityScaleEnabled(this));
        pianoRollView.setAmbientEffect(
                SpritePreferences.isAmbientEnabled(this) ? skinSpec.ambient : null);
        pianoRollView.setAmbientAccentEffect(
                SpritePreferences.isAmbientEnabled(this) ? skinSpec.ambientAccent : null);
    }

    private String signedSemitone(int semitone) {
        return semitone > 0 ? "+" + semitone : String.valueOf(semitone);
    }

    private void applyTranspose(int semitone) {
        playback.setTranspose(semitone);
    }

    private void updateTransposeState(int semitone) {
        transposeSemitone = Math.max(-24, Math.min(24, semitone));
        pianoRollView.setTransposeSemitone(transposeSemitone);
        updateTransposeButton();

        if (transposeDialogValue != null) {
            transposeDialogValue.setText(getString(R.string.transpose_current, transposeSemitone));
        }
        if (transposeDialogSlider != null
                && transposeDialogSlider.getSemitone() != transposeSemitone) {
            updatingTransposeSlider = true;
            transposeDialogSlider.setSemitone(transposeSemitone);
            updatingTransposeSlider = false;
        }
    }

    private void updateTransposeButton() {
        if (btnTranspose == null) {
            return;
        }
        boolean active = transposeSemitone != 0;
        btnTranspose.setImageTintList(ColorStateList.valueOf(
                active ? palette.accent : palette.textPrimary));
        btnTranspose.setContentDescription(active
                ? getString(R.string.transpose_chip, signedSemitone(transposeSemitone))
                : getString(R.string.transpose_button));
    }

    private void showTransposeDialog() {
        if (transposeDialog != null && transposeDialog.isShowing()) {
            return;
        }

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_transpose);
        dialog.setCanceledOnTouchOutside(true);

        transposeDialogSlider = dialog.findViewById(R.id.transposeSlider);
        transposeDialogValue = dialog.findViewById(R.id.tvDialogTransposeValue);

        transposeDialogSlider.applyPalette(palette);
        updatingTransposeSlider = true;
        transposeDialogSlider.setSemitone(transposeSemitone);
        updatingTransposeSlider = false;
        transposeDialogValue.setText(getString(R.string.transpose_current, transposeSemitone));

        transposeDialogSlider.setOnSemitoneChangeListener(semitone -> {
            if (!updatingTransposeSlider) {
                applyTranspose(semitone);
            }
        });

        dialog.findViewById(R.id.tvDialogTransposeReset).setOnClickListener(v -> applyTranspose(0));
        dialog.findViewById(R.id.tvDialogTransposeDone).setOnClickListener(v -> dialog.dismiss());

        transposeDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (transposeDialog == d) {
                transposeDialog = null;
                transposeDialogSlider = null;
                transposeDialogValue = null;
            }
        });
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.6f;
            window.setAttributes(params);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);

            float density = getResources().getDisplayMetrics().density;
            int maxWidth = (int) (420 * density);
            int width = Math.min(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.9f), maxWidth);
            window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    //结果处理函数，当从secondActivity中返回时调用此函数
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null) {
            return;
        }

        if (requestCode == REQ_PICK_ASSET) {
            Bundle bundle = data.getExtras();
            String path = bundle != null ? bundle.getString("filePath") : null;
            if (path != null) {
                playback.loadAsset(path);
            }

        } else if (requestCode == REQ_PICK_FILE) {
            Uri uri = data.getData();
            if (uri != null) {
                playback.loadUri(uri);
            }

        } else if (requestCode == REQ_SCAN_QR) {
            Bundle bundle = data.getExtras();
            byte[] content = bundle != null ? bundle.getByteArray("songContent") : null;
            if (content != null && content.length > 0) {
                playback.loadQr(content);
            }
        }
    }

    private void openFileList() {
        startActivityForResult(
                new Intent(MainActivity.this, FileListActivity.class), REQ_PICK_ASSET);
    }

    private void openLocalFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "audio/midi", "audio/x-midi", "audio/mid", "application/x-midi"
        });
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, REQ_PICK_FILE);
    }

    private void updateTransportUi(Player.PlayerState state) {
        String label;
        int color;
        boolean playing = state == Player.PlayerState.PLAYING || state == Player.PlayerState.RESUME;
        boolean paused = state == Player.PlayerState.PAUSE || state == Player.PlayerState.PAUSE_BY_OS;
        boolean hasTrack = playback.hasTrack();
        boolean loading = playback.isLoading();

        if (loading) {
            label = getString(R.string.status_loading);
            color = palette.accent;
        } else {
            switch (state) {
                case PLAYING:
                case RESUME:
                    label = getString(R.string.status_playing);
                    color = palette.primary;
                    break;
                case PAUSE:
                case PAUSE_BY_OS:
                    label = getString(R.string.status_paused);
                    color = palette.accent;
                    break;
                case STOP:
                default:
                    label = getString(hasTrack ? R.string.status_stopped : R.string.status_ready);
                    color = palette.textSecondary;
                    break;
            }
        }

        tvPlayStatus.setText(label);
        tvPlayStatus.setTextColor(color);

        boolean canControl = hasTrack && !loading;
        boolean canStop = canControl && (playing || paused);

        // 主操作始终用琥珀色实心圆，非当前操作使用深色圆，避免整体调透明度发暗
        if (playing) {
            applyAccentStyle(btnPause, true);
            applySecondaryStyle(btnPlay, false);
        } else {
            if (canControl) {
                applyAccentStyle(btnPlay, true);
            } else {
                applySecondaryStyle(btnPlay, false);
            }
            applySecondaryStyle(btnPause, false);
        }
        applySecondaryStyle(btnStop, canStop);
    }

    private void applyAccentStyle(ImageButton button, boolean enabled) {
        button.setBackgroundResource(R.drawable.bg_circle_accent);
        button.setImageTintList(ColorStateList.valueOf(palette.background));
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.4f);
    }

    private void applySecondaryStyle(ImageButton button, boolean enabled) {
        button.setBackgroundResource(R.drawable.bg_circle_button);
        button.setImageTintList(ColorStateList.valueOf(palette.textPrimary));
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.4f);
    }

    private String formatTime(long ms) {
        if (ms < 0) {
            ms = 0;
        }
        long totalSeconds = ms / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds);
    }

    @Override
    protected void onStart() {
        super.onStart();
        playback.attach(playbackObserver);
    }

    @Override
    protected void onStop() {
        playback.detach(playbackObserver);
        super.onStop();
    }

    @Override
    protected void onResume() {
        Log.d(TAG, "onResume");
        super.onResume();
        if (isSkinRecreatePending()) {
            // 当前实例马上会被皮肤重建替换，不要在这里再恢复播放。
            uiHandler.removeCallbacks(progressTicker);
            return;
        }
        int spectrumMode = SpectrumPreferences.getMode(this);
        if (spectrumMode != appliedSpectrumMode) {
            appliedSpectrumMode = spectrumMode;
            if (meterView != null) {
                meterView.getSpectrumView().setFrequencyScale(SpectrumScales.forMode(spectrumMode));
                meterView.getSpectrumView().clear();
            }
            playback.setSpectrumMode(spectrumMode);
        }
        applySpritePreferences();
        playback.returnFromBack();
        uiHandler.removeCallbacks(progressTicker);
        uiHandler.post(progressTicker);
    }


    @Override
    protected void onPause() {
        Log.d(TAG, "onPause");
        super.onPause();
        pianoRollView.pausePlayback();
        playback.goToBack();
        uiHandler.removeCallbacks(progressTicker);
    }

    @Override
    protected void onDestroy() {
        Log.d(TAG, "onDestroy");
        uiHandler.removeCallbacks(progressTicker);
        if (transposeDialog != null) {
            transposeDialog.dismiss();
            transposeDialog = null;
        }
        playback.detach(playbackObserver);
        super.onDestroy();
    }
}
