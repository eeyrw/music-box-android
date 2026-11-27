package com.yuan.musicbox.ui.view;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

import com.yuan.musicbox.model.GridLine;
import com.yuan.musicbox.model.NoteEvent;
import com.yuan.musicbox.skin.SkinPalette;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 简化版 PianoRollView
 * <p>
 * 1. 上方垂直卷帘显示 FallingNote
 * 2. 底部固定钢琴键盘（完善版，带 attack/release 动画和辉光效果）
 * 3. 网格显示
 * 4. 键盘高亮（渐入渐出动画）
 * 5. 所有渲染状态由外部传入 playbackTimeMs
 * 6. 支持设置当前时刻线在卷帘中的位置
 */
public class PianoRollView extends View {

    private final List<PianoKey> keys = new ArrayList<>();
    private final List<FallingNote> activeNotes = new ArrayList<>();
    private final List<NoteEvent> noteEvents = new ArrayList<>();
    private final List<GridLine> gridLines = new ArrayList<>();

    private final PianoKey[] keyByMidi = new PianoKey[128];

    private final PianoRollKeyboardRenderer keyboardRenderer;
    private final PianoRollNoteRenderer fallingRenderer;

    private float whiteKeyWidth = 40f;
    private float blackKeyWidth = 24f;
    private float keyHeight;
    private float blackKeyHeight;
    private float scrollX = 0f;
    private float lastX;
    private float maxScrollX = 0f;

    private int highlightColor = Color.YELLOW;
    private long attackTimeMs = 20; // 琴键按下渐入时间
    private long releaseTimeMs = 60; // 琴键松开渐出时间
    private int initialCenterMidi = 60;
    // 单位：半音，可正可负
    private int transposeSemitone = 0;
    private boolean needRebuildKeyState = false;
    // 时间轴标尺：每 1px 对应多少毫秒（系统级参数）
    private float msPerPx = 20.0f; // 例如 1px = 20ms
    private int nextEventIndex = 0;


    // 当前时刻线配置
    private float currentTimeLineRatio = 1.0f; // 当前时刻线在瀑布帘中的位置比例 (0.0 = 顶部, 1.0 = 底部，默认底部)
    private boolean showCurrentTimeLine = true; // 是否显示当前时刻线
    private int currentTimeLineColor = Color.RED; // 当前时刻线的颜色
    private float currentTimeLineWidth = 3f; // 当前时刻线的宽度

    // 颜色配置
    private int fallingNoteColor = Color.YELLOW; // 下落音符的颜色
    private int gridColor = 0x22000000; // 网格颜色（半透明黑色）
    private int measureGridColor = 0x44FFFFFF; // 小节网格颜色
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint measureGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint currentTimeLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int backgroundColor = Color.TRANSPARENT; // 背景颜色
    private int whiteKeyColor = Color.WHITE; // 白键颜色
    private int blackKeyColor = Color.BLACK; // 黑键颜色
    private int keyBorderColor = Color.LTGRAY; // 琴键边框颜色
    // ------------------- 外部接口 -------------------
    private long externalTimeMs = 0;
    private boolean isPlaying = false; // 播放状态
    private long lastFrameNanos = 0; // 上次 VSync 帧时间
    private Choreographer.FrameCallback frameCallback; // VSync 回调

    // ---- 音符精灵 & 环境粒子 ----
    private Bitmap[] noteSpriteBitmaps;
    private boolean spriteAlphaByVelocity = true;
    private boolean spriteScaleByVelocity = false;
    private AmbientEffect ambientEffect;
    private AmbientEffect ambientAccentEffect;
    private final ParticleLayer particleLayer;
    private final ParticleLayer accentParticleLayer;

    public PianoRollView(Context context, AttributeSet attrs) {
        super(context, attrs);

        // 初始化 128 个 MIDI 键
        for (int i = 0; i <= 127; i++) {
            PianoKey key = new PianoKey();
            key.midiNote = i;
            key.isBlack = isBlackKey(i);
            keys.add(key);

            keyByMidi[i] = key; // ⭐关键
        }

        keyboardRenderer = new PianoRollKeyboardRenderer();
        fallingRenderer = new PianoRollNoteRenderer();
        particleLayer = new ParticleLayer(this);
        accentParticleLayer = new ParticleLayer(this);

        gridPaint.setStrokeWidth(1f);
        measureGridPaint.setStrokeWidth(2f);
        currentTimeLinePaint.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        keyHeight = Math.min(h * 0.14f, 80f * getResources().getDisplayMetrics().density);
        blackKeyHeight = keyHeight * 0.6f;

        int whiteKeyCount = countWhiteKeys(0, 127);
        maxScrollX = whiteKeyCount * whiteKeyWidth - w;
        if (maxScrollX < 0) maxScrollX = 0;


        scrollToInitialMidi();
        computeKeyPositions();

        particleLayer.setBounds(w, Math.max(1, h - (int) keyHeight));
        accentParticleLayer.setBounds(w, Math.max(1, h - (int) keyHeight));

        // 重建/旋转后 view 尺寸才确定，需要按当前时间重新计算可见音符与琴键状态
        updateActiveNotes(externalTimeMs);
        invalidate();
    }

    private void computeKeyPositions() {
        float x = 0f;

        // 1️⃣ 先算白键 X
        for (PianoKey key : keys) {
            if (!key.isBlack) {
                key.drawX = x;
                x += whiteKeyWidth;
            }
        }

        // 2️⃣ 再算黑键 X（一次性）
        for (PianoKey key : keys) {
            if (key.isBlack) {
                int leftWhiteIndex = 0;
                for (PianoKey k : keys) {
                    if (!k.isBlack) {
                        if (k.midiNote < key.midiNote) {
                            leftWhiteIndex++;
                        } else {
                            break;
                        }
                    }
                }
                key.blackKeyX =
                        leftWhiteIndex * whiteKeyWidth
                                - whiteKeyWidth
                                + whiteKeyWidth * 0.65f;
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = lastX - event.getX();
                scrollX += dx;
                scrollX = Math.max(0, Math.min(scrollX, maxScrollX));
                lastX = event.getX();
                invalidate();
                break;
            case MotionEvent.ACTION_UP:
                performClick();
                break;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // 绘制背景
        if (backgroundColor != Color.TRANSPARENT) {
            canvas.drawColor(backgroundColor);
        }

        canvas.save();
        canvas.translate(-scrollX, 0);
        float waterfallHeight = getHeight() - keyHeight;

        drawGrid(canvas, waterfallHeight);
        fallingRenderer.draw(canvas, activeNotes, msPerPx, whiteKeyWidth, blackKeyWidth,
                fallingNoteColor, transposeSemitone, keyByMidi, noteSpriteBitmaps,
                spriteAlphaByVelocity, spriteScaleByVelocity);


        // 绘制当前时刻线
        if (showCurrentTimeLine) {
            drawCurrentTimeLine(canvas, waterfallHeight);
        }

        canvas.translate(0, waterfallHeight);

        // currentTimeMs 由外部传入
        long currentTimeMs = externalTimeMs;
        boolean anyAlpha = keyboardRenderer.draw(canvas, keys, keyHeight, whiteKeyWidth, blackKeyWidth,
                blackKeyHeight, highlightColor, currentTimeMs,
                attackTimeMs, releaseTimeMs, scrollX, getWidth(),
                whiteKeyColor, blackKeyColor, keyBorderColor);

        canvas.restore();

        // 环境粒子（屏幕坐标，限制在瀑布区内）
        if (particleLayer.isActive() || accentParticleLayer.isActive()) {
            int save = canvas.save();
            canvas.clipRect(0, 0, getWidth(), waterfallHeight);
            if (particleLayer.isActive()) {
                particleLayer.draw(canvas);
            }
            if (accentParticleLayer.isActive()) {
                accentParticleLayer.draw(canvas);
            }
            canvas.restoreToCount(save);
        }

        // 如果有键在动画中，继续刷新
        if (anyAlpha) {
            postInvalidateOnAnimation();
        }
    }

    /**
     * 一次性注入当前皮肤色板。
     */
    public void applyPalette(SkinPalette palette) {
        setBackgroundColor(palette.pianoRollBackground);
        setGridColor(palette.grid);
        setMeasureGridColor(palette.gridStrong);
        setCurrentTimeLineColor(palette.accent);
        setHighlightColor(palette.primary);
        setFallingNoteColor(palette.primary);
        setWhiteKeyColor(palette.pianoKeyWhite);
        setBlackKeyColor(palette.pianoKeyBlack);
        setKeyBorderColor(palette.pianoKeyBorder);
        keyboardRenderer.setLabelColor(palette.background);
        fallingRenderer.setStrokeColor(palette.divider);
    }

    /**
     * 设置音符头精灵；传空数组恢复默认色块样式。
     */
    public void setNoteSprites(int[] resIds) {
        recycleNoteSprites();
        if (resIds == null || resIds.length == 0) {
            noteSpriteBitmaps = null;
        } else {
            Bitmap[] bitmaps = new Bitmap[resIds.length];
            for (int i = 0; i < resIds.length; i++) {
                bitmaps[i] = SpriteBitmapFactory.load(getContext(), resIds[i], 160);
            }
            noteSpriteBitmaps = bitmaps;
        }
        invalidate();
    }

    private void recycleNoteSprites() {
        if (noteSpriteBitmaps != null) {
            for (Bitmap bitmap : noteSpriteBitmaps) {
                if (bitmap != null && !bitmap.isRecycled()) {
                    bitmap.recycle();
                }
            }
        }
        noteSpriteBitmaps = null;
    }

    /**
     * 设置音符精灵是否随力度改变透明度。
     */
    public void setSpriteAlphaByVelocity(boolean enabled) {
        if (spriteAlphaByVelocity != enabled) {
            spriteAlphaByVelocity = enabled;
            invalidate();
        }
    }

    /**
     * 设置音符精灵是否随力度改变大小。
     */
    public void setSpriteScaleByVelocity(boolean enabled) {
        if (spriteScaleByVelocity != enabled) {
            spriteScaleByVelocity = enabled;
            invalidate();
        }
    }

    /**
     * 设置环境粒子效果；具体素材与运动由皮肤实现。传 null 关闭。
     */
    public void setAmbientEffect(AmbientEffect effect) {
        if (ambientEffect == effect) {
            return;
        }
        ambientEffect = effect;
        particleLayer.setEffect(effect);
    }

    /**
     * 设置叠在主环境粒子之上的点缀层；传 null 关闭。
     */
    public void setAmbientAccentEffect(AmbientEffect effect) {
        if (ambientAccentEffect == effect) {
            return;
        }
        ambientAccentEffect = effect;
        accentParticleLayer.setEffect(effect);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        particleLayer.onAttached();
        accentParticleLayer.onAttached();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        particleLayer.onDetached();
        accentParticleLayer.onDetached();
        if (frameCallback != null) {
            Choreographer.getInstance().removeFrameCallback(frameCallback);
        }
        isPlaying = false;
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        particleLayer.setVisible(visibility == VISIBLE);
        accentParticleLayer.setVisible(visibility == VISIBLE);
    }

    private void drawGrid(Canvas canvas, float waterfallHeight) {
        gridPaint.setColor(gridColor);
        measureGridPaint.setColor(measureGridColor);

        // 竖向：每个白键一条线，C 音（八度边界）加粗
        float x = 0;
        for (PianoKey key : keys) {
            if (!key.isBlack) {
                Paint paint = (key.midiNote % 12 == 0) ? measureGridPaint : gridPaint;
                canvas.drawLine(x, 0, x, waterfallHeight, paint);
                x += whiteKeyWidth;
            }
        }

        // 横向：随时间滚动的拍/小节线
        if (gridLines.isEmpty()) {
            // 尚未载入拍点数据时退化为固定 500ms 网格
            final long beatMs = 500;
            final float step = beatMs / msPerPx;
            int index = 0;
            for (float y = 0; y < waterfallHeight; y += step, index++) {
                Paint paint = (index % 4 == 0) ? measureGridPaint : gridPaint;
                canvas.drawLine(0, y, getWidth() + scrollX, y, paint);
            }
            return;
        }

        // y 随时间增大而增大：未来拍点在上方，过去拍点在下方
        final float lineY = waterfallHeight * currentTimeLineRatio;
        final long now = externalTimeMs;

        // 可见窗口对应的时间范围，二分查找起点，避免长曲目每帧从头遍历
        long windowStart = now - (long) ((waterfallHeight - lineY) * msPerPx);
        int size = gridLines.size();
        int lo = 0;
        int hi = size - 1;
        int start = size;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (gridLines.get(mid).timeMs >= windowStart) {
                start = mid;
                hi = mid - 1;
            } else {
                lo = mid + 1;
            }
        }

        for (int i = start; i < size; i++) {
            GridLine line = gridLines.get(i);
            float y = lineY + (now - line.timeMs) / msPerPx;
            if (y < 0) {
                // 更晚的拍点只会更靠上，直接结束
                break;
            }
            if (y > waterfallHeight) {
                continue;
            }
            Paint paint = line.measure ? measureGridPaint : gridPaint;
            canvas.drawLine(0, y, getWidth() + scrollX, y, paint);
        }
    }

    /**
     * 绘制当前时刻线
     */
    private void drawCurrentTimeLine(Canvas canvas, float waterfallHeight) {
        currentTimeLinePaint.setColor(currentTimeLineColor);
        currentTimeLinePaint.setStrokeWidth(currentTimeLineWidth);

        float lineY = waterfallHeight * currentTimeLineRatio;
        float lineWidth = getWidth() + scrollX;

        // 当时刻线在底部（ratio = 1.0）时，绘制在瀑布区域和键盘的交界处
        // 这样音符落到线上就正好对应琴键被按下
        canvas.drawLine(0, lineY, lineWidth, lineY, currentTimeLinePaint);
    }

    /**
     * 外部每帧调用，传入播放时间
     */
    public void setPlaybackTime(long timeMs) {
        // 以 MidiProcessor 推送的绝对时间为准（允许前后校正），
        // 否则卷帘内部时钟一旦跑快就再也拉不回来，音画会逐渐错位。
        this.externalTimeMs = Math.max(0, timeMs);
        this.lastFrameNanos = System.nanoTime();
        updateActiveNotes(this.externalTimeMs);
        invalidate();
    }

    /**
     * 获取当前播放时间
     */
    public long getCurrentTime() {
        return externalTimeMs;
    }

    /**
     * 检查是否正在播放
     */
    public boolean isPlaying() {
        return isPlaying;
    }

    /**
     * 开始播放（启动内部定时刷新）
     */
    public void startPlayback() {
        if (isPlaying) return;
        isPlaying = true;
        lastFrameNanos = System.nanoTime();
        scheduleUpdate();
    }

    /**
     * 暂停播放（停止内部定时刷新）
     */
    public void pausePlayback() {
        isPlaying = false;
        if (frameCallback != null) {
            Choreographer.getInstance().removeFrameCallback(frameCallback);
        }
        // 暂停时保持当前状态，不做任何清理
    }

    /**
     * 恢复播放（从暂停位置继续）
     */
    public void resumePlayback() {
        if (isPlaying) return;
        isPlaying = true;
        lastFrameNanos = System.nanoTime(); // 重置时间基准
        scheduleUpdate();
    }

    /**
     * 停止播放并重置到开始位置
     */
    public void stopPlayback() {
        pausePlayback();

        // 重置时间相关状态
        externalTimeMs = 0;
        lastFrameNanos = 0;
        nextEventIndex = 0;

        // 清空当前的 activeNotes，准备重新加载
        activeNotes.clear();

        // 重置琴键状态
        resetAllKeys();

        // ✅ 重新从 0 时刻开始加载和计算状态
        updateActiveNotes(0);

        invalidate();
    }

    /**
     * 定时更新任务（使用 Choreographer 实现 VSync 同步）
     */
    private void scheduleUpdate() {
        if (!isPlaying) return;

        if (frameCallback == null) {
            frameCallback = new Choreographer.FrameCallback() {
                @Override
                public void doFrame(long frameTimeNanos) {
                    if (!isPlaying) return;

                    long elapsed;
                    if (lastFrameNanos == 0) {
                        elapsed = 0;
                    } else {
                        elapsed = (frameTimeNanos - lastFrameNanos) / 1_000_000L;
                    }
                    lastFrameNanos = frameTimeNanos;

                    // UI 卡顿保护：单帧最多推进 100ms，绝对时间校正会在下一个音符拉回
                    if (elapsed < 0 || elapsed > 100) {
                        elapsed = 16;
                    }

                    // 更新播放时间
                    externalTimeMs += elapsed;
                    updateActiveNotes(externalTimeMs);
                    invalidate();

                    // 继续下一帧（VSync 同步）
                    scheduleUpdate();
                }
            };
        }

        // 注册到 Choreographer，与屏幕刷新同步
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    /**
     * 设置随播放时间滚动的拍/小节线。
     */
    public void setGridLines(List<GridLine> lines) {
        gridLines.clear();
        if (lines != null) {
            for (GridLine line : lines) {
                gridLines.add(new GridLine(line.timeMs, line.measure));
            }
        }
        invalidate();
    }

    public void clearGridLines() {
        gridLines.clear();
        invalidate();
    }

    public void loadNoteEvents(List<NoteEvent> events) {
        // 清空所有音符相关状态
        noteEvents.clear();
        activeNotes.clear();

        nextEventIndex = 0;


        // 深拷贝 NoteEvent，避免修改外部对象
        for (NoteEvent ev : events) {
            NoteEvent copy = new NoteEvent();
            copy.midiNote = ev.midiNote;
            copy.startTimeMs = ev.startTimeMs;
            copy.durationMs = ev.durationMs;
            copy.velocity = ev.velocity;
            noteEvents.add(copy);
        }

        // 重置所有琴键的状态
        resetAllKeys();

        // 重置播放时间（可选，根据需求）
        // externalTimeMs = 0;

        invalidate();
    }

    /**
     * 重置所有琴键的状态
     */
    private void resetAllKeys() {
        for (PianoKey key : keys) {
            key.velocity = 0f;
            key.lastPressedTime = -1;
            key.lastReleasedTime = -1;
        }
    }

    /**
     * 清空所有音符和状态（用于停止播放或重置）
     */
    public void clear() {
        pausePlayback(); // 停止内部刷新
        noteEvents.clear();
        activeNotes.clear();
        resetAllKeys();
        externalTimeMs = 0;
        lastFrameNanos = 0;
        invalidate();
    }

    public void setTransposeSemitone(int semitone) {
        if (transposeSemitone != semitone) {
            transposeSemitone = semitone;
            needRebuildKeyState = true;
            updateActiveNotes(externalTimeMs);
            invalidate();
        }
    }

    /**
     * 设置当前时刻线的颜色
     *
     * @param color 颜色值
     */
    public void setCurrentTimeLineColor(int color) {
        this.currentTimeLineColor = color;
        invalidate();
    }

    /**
     * 设置 attack 和 release 时间
     */
    public void setAttackRelease(long attack, long release) {
        this.attackTimeMs = attack;
        this.releaseTimeMs = release;
        invalidate();
    }

    // ------------------- 颜色配置 getter/setter -------------------

    /**
     * 设置琴键高亮颜色
     */
    public void setHighlightColor(int color) {
        this.highlightColor = color;
        invalidate();
    }

    /**
     * 设置下落音符颜色
     */
    public void setFallingNoteColor(int color) {
        this.fallingNoteColor = color;
        invalidate();
    }

    /**
     * 设置网格颜色
     */
    public void setGridColor(int color) {
        this.gridColor = color;
        invalidate();
    }

    public void setMeasureGridColor(int color) {
        this.measureGridColor = color;
        invalidate();
    }

    /**
     * 设置背景颜色
     */
    public void setBackgroundColor(int color) {
        this.backgroundColor = color;
        invalidate();
    }

    public void setWhiteKeyColor(int color) {
        this.whiteKeyColor = color;
        invalidate();
    }

    public void setBlackKeyColor(int color) {
        this.blackKeyColor = color;
        invalidate();
    }

    public void setKeyBorderColor(int color) {
        this.keyBorderColor = color;
        invalidate();
    }

    private void updateActiveNotes(long currentTimeMs) {
        if (getHeight() <= 0 || keyHeight <= 0) {
            return;
        }
        final float waterfallHeight = getHeight() - keyHeight;

        // 当前时刻线以上可提前显示的时间长度
        final long advanceTimeMs =
                (long) (currentTimeLineRatio * waterfallHeight * msPerPx);



        /* =========================
         * 1️⃣ 处理 transpose 后的键盘状态重建
         * ========================= */
        if (needRebuildKeyState) {
            // 清空所有键的状态
            for (PianoKey key : keys) {
                key.velocity = 0f;
                key.lastPressedTime = -1;
                key.lastReleasedTime = -1;  // ✅ 改为 -1
            }

            // 重新激活当前仍在 hold 的音符
            for (FallingNote fn : activeNotes) {
                long on = fn.startTimeMs;
                long off = fn.startTimeMs + fn.durationMs;

                if (on <= currentTimeMs && currentTimeMs < off) {
                    int displayNote = fn.midiNote + transposeSemitone;
                    if (displayNote >= 0 && displayNote <= 127) {
                        PianoKey key = keyByMidi[displayNote];
                        if (key != null) {
                            key.velocity = fn.velocity;
                            key.lastPressedTime = on;
                            key.lastReleasedTime = -1;  // ✅ 改为 -1（表示还在按下）
                        }
                    }
                }
            }

            needRebuildKeyState = false;
        }

        /* =========================
         * 2️⃣ 推进事件游标：把即将进入屏幕的 NoteEvent 变成 FallingNote
         * ========================= */
        while (nextEventIndex < noteEvents.size()) {
            NoteEvent ev = noteEvents.get(nextEventIndex);

            // 还没到预加载时间窗口，停
            if (ev.startTimeMs > currentTimeMs + advanceTimeMs) {
                break;
            }

            // 生成 FallingNote
            FallingNote fn = new FallingNote();
            fn.midiNote = ev.midiNote;
            fn.startTimeMs = ev.startTimeMs;
            fn.durationMs = ev.durationMs;
            fn.velocity = ev.velocity;
            fn.y = 0f;

            activeNotes.add(fn);
            nextEventIndex++;
        }

        /* =========================
         * 3️⃣ 更新 activeNotes：位置 + 键盘状态
         * ========================= */
        final float currentLineY = currentTimeLineRatio * waterfallHeight;

        Iterator<FallingNote> it = activeNotes.iterator();
        while (it.hasNext()) {
            FallingNote fn = it.next();

            // 时间差
            long dt = currentTimeMs - fn.startTimeMs;

            // 位置：时间向前，y 向下
            fn.y = currentLineY + dt / msPerPx;

            // 键盘映射（transpose 后）
            int displayNote = fn.midiNote + transposeSemitone;
            PianoKey key = null;
            if (displayNote >= 0 && displayNote <= 127) {
                key = keyByMidi[displayNote];
            }

            long noteOn = fn.startTimeMs;
            long noteOff = fn.startTimeMs + fn.durationMs;

// === note-on 区间 ===
            if (currentTimeMs >= noteOn && currentTimeMs < noteOff) {
                if (key != null) {
                    key.velocity = fn.velocity;

                    // 第一次进入 attack（避免重复设置）
                    if (key.lastPressedTime != noteOn) {
                        key.lastPressedTime = noteOn;
                        key.lastReleasedTime = -1;  // 确保在按下期间 release 时间无效
                    }
                }
            }
// === note-off 之后 ===
            else if (currentTimeMs >= noteOff) {
                if (key != null) {
                    // 只在第一次到达 note-off 时设置
                    if (key.lastReleasedTime != noteOff) {
                        key.lastReleasedTime = noteOff;
                    }
                }
            }

            // === 完全掉出屏幕底部，移除 ===
            float barHeight = fn.durationMs / msPerPx;
            if (fn.y - barHeight > waterfallHeight) {
                it.remove();
            }
        }
    }


    // ------------------- 工具 -------------------
    private boolean isBlackKey(int midiNote) {
        int mod = midiNote % 12;
        return mod == 1 || mod == 3 || mod == 6 || mod == 8 || mod == 10;
    }

    private int countWhiteKeys(int min, int max) {
        int c = 0;
        for (int i = min; i <= max; i++) if (!isBlackKey(i)) c++;
        return c;
    }

    private void scrollToInitialMidi() {
        int whiteIndex = 0;
        for (PianoKey key : keys) {
            if (!key.isBlack) {
                if (key.midiNote < initialCenterMidi) whiteIndex++;
                else break;
            }
        }
        float centerX = whiteIndex * whiteKeyWidth + whiteKeyWidth / 2f;
        scrollX = Math.max(0, Math.min(centerX - getWidth() / 2f, maxScrollX));
    }

    // ------------------- 数据结构 -------------------
    public static class PianoKey {
        public int midiNote;
        public boolean isBlack;
        public float drawX;
        // 新增：缓存黑键 X
        public float blackKeyX = -1f;
        public float velocity;
        public long lastPressedTime = -1;  // 改为 -1
        public long lastReleasedTime = -1; // 改为 -1
    }

    public static class FallingNote {
        public int midiNote;
        public float velocity;
        public long startTimeMs;      // 音符开始时间
        public long durationMs;     // 音符持续时间
        public float y;             // 当前 Y 坐标
    }
}
