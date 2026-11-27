package com.yuan.musicbox.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

public class SpectrumView extends View {

    // 仅用于显示映射，不是 DSP
    private static final float DB_MIN = -80.0f;
    private static final float DB_MAX = 0.0f;

    private static final float[] GRID_DB = {-48f, -36f, -24f, -12f, -6f};
    private static final float LABEL_HEIGHT_DP = 10f;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Paint peakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint freqGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint freqTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private FrequencyScale frequencyScale;

    // 平滑后的显示高度 [0,1]
    private float[] smooth = new float[0];
    // 峰值保持 [0,1]
    private float[] peaks = new float[0];

    private int barColor = Color.WHITE;
    private int peakColor = Color.WHITE;
    private int gridColor = 0x22FFFFFF;
    private int bgColor = Color.DKGRAY;

    public SpectrumView(Context context) {
        super(context);
        init();
    }

    public SpectrumView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SpectrumView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init();
    }

    private void init() {
        barPaint.setStyle(Paint.Style.FILL);

        bgPaint.setColor(bgColor);

        peakPaint.setStyle(Paint.Style.STROKE);
        peakPaint.setStrokeWidth(dp(1.5f));
        peakPaint.setColor(peakColor);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f);
        gridPaint.setColor(gridColor);

        freqGridPaint.setStyle(Paint.Style.STROKE);
        freqGridPaint.setStrokeWidth(dp(1f));
        freqGridPaint.setColor(0xFF9AA4B2);
        freqGridPaint.setAlpha(100);

        freqTextPaint.setStyle(Paint.Style.FILL);
        freqTextPaint.setTextAlign(Paint.Align.CENTER);
        freqTextPaint.setTextSize(dp(8f));
        freqTextPaint.setColor(0xFF9AA4B2);
    }

    /**
     * 推送一帧频谱数据（dBFS）
     */
    public void setSpectrum(float[] dbBands) {
        if (dbBands == null || dbBands.length == 0) {
            clear();
            return;
        }

        synchronized (this) {
            int n = dbBands.length;
            if (smooth.length != n) {
                smooth = new float[n];
                peaks = new float[n];
            }
            for (int i = 0; i < n; i++) {
                float db = dbBands[i];

                // 非法值一律按静音处理；不能把 +Inf 映射成 0dBFS 造成满屏闪
                if (!Float.isFinite(db)) {
                    db = DB_MIN;
                } else {
                    db = Math.max(DB_MIN, Math.min(DB_MAX, db));
                }

                float target = dbToNorm(db);
                // 快速上升，缓慢回落
                if (target > smooth[i]) {
                    smooth[i] = target;
                } else {
                    smooth[i] = smooth[i] * 0.7f + target * 0.3f;
                }
                // 峰值保持 + 缓慢衰减
                if (target >= peaks[i]) {
                    peaks[i] = target;
                } else {
                    peaks[i] = Math.max(0f, peaks[i] - 0.012f);
                }
            }
        }

        postInvalidateOnAnimation();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildShader();
    }

    private void rebuildShader() {
        int h = getHeight();
        if (h <= 0) {
            barPaint.setShader(null);
            return;
        }
        // 越高越亮：顶部实色，底部半透明
        barPaint.setShader(new LinearGradient(
                0, 0, 0, h,
                adjustAlpha(barColor, 255),
                adjustAlpha(barColor, 45),
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawRect(0, 0, w, h, bgPaint);

        float labelHeight = dp(LABEL_HEIGHT_DP);
        float barBottom = Math.max(0f, h - labelHeight);

        // dB 参考线（只画在柱体区域，避免穿过底部刻度）
        for (float db : GRID_DB) {
            float y = h - dbToNorm(db) * h;
            if (y <= barBottom) {
                canvas.drawLine(0, y, w, y, gridPaint);
            }
        }

        // 频率参考线画在柱子下方，避免遮挡频谱
        if (frequencyScale != null) {
            for (int i = 0; i < frequencyScale.tickCount(); i++) {
                float x = frequencyToX(frequencyScale.tickFrequency(i), w);
                canvas.drawLine(x, 0, x, barBottom, freqGridPaint);
            }
        }

        synchronized (this) {
            if (smooth.length > 0) {
                int n = smooth.length;
                float barWidth = (float) w / n;
                float gap = barWidth * 0.1f;
                float realBarWidth = barWidth - gap;
                float usableH = barBottom;

                for (int i = 0; i < n; i++) {
                    float norm = smooth[i];
                    if (!(norm > 0.001f) && !(peaks[i] > 0.001f)) continue;

                    float left = i * barWidth + gap * 0.5f;
                    float right = left + realBarWidth;

                    if (norm > 0.001f) {
                        float top = barBottom - norm * usableH;
                        top = Math.max(0f, Math.min(barBottom, top));
                        canvas.drawRect(left, top, right, barBottom, barPaint);
                    }

                    if (peaks[i] > 0.02f) {
                        float peakY = barBottom - peaks[i] * usableH;
                        peakY = Math.max(0f, Math.min(barBottom, peakY));
                        canvas.drawLine(left, peakY, right, peakY, peakPaint);
                    }
                }
            }
        }

        drawFrequencyLabels(canvas, w, h);
    }

    private float frequencyToX(float frequency, int width) {
        if (frequencyScale == null) {
            return 0f;
        }
        return frequencyScale.positionOf(frequency) * width;
    }

    private void drawFrequencyLabels(Canvas canvas, int width, int height) {
        if (frequencyScale == null) {
            return;
        }

        float baseline = height - dp(1.5f);
        for (int i = 0; i < frequencyScale.tickCount(); i++) {
            float x = frequencyToX(frequencyScale.tickFrequency(i), width);
            float textX = Math.max(dp(9f), Math.min(width - dp(9f), x));
            canvas.drawText(frequencyScale.tickLabel(i), textX, baseline, freqTextPaint);
        }
    }

    public void setBarColor(int color) {
        barColor = color;
        rebuildShader();
        invalidate();
    }

    /** 清空当前频谱，用于停止播放。 */
    public void clear() {
        synchronized (this) {
            smooth = new float[0];
            peaks = new float[0];
        }
        invalidate();
    }

    public void setPeakColor(int color) {
        peakColor = color;
        peakPaint.setColor(color);
        invalidate();
    }

    public void setGridColor(int color) {
        gridColor = color;
        gridPaint.setColor(color);
        invalidate();
    }

    /** 设置频率轴；视图只负责按给定刻度绘制。 */
    public void setFrequencyScale(FrequencyScale scale) {
        if (frequencyScale != scale) {
            frequencyScale = scale;
            invalidate();
        }
    }

    public void setFrequencyTextColor(int color) {
        freqTextPaint.setColor(color);
        freqGridPaint.setColor(color);
        freqGridPaint.setAlpha(100);
        invalidate();
    }

    public void setBackgroundColor(int color) {
        bgColor = color;
        bgPaint.setColor(color);
        invalidate();
    }

    private static int adjustAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    /**
     * dBFS → [0,1]（仅用于 UI 映射）
     */
    private float dbToNorm(float db) {
        // 用 !(x > min) 的写法同时挡住 NaN
        if (!(db > DB_MIN)) return 0.0f;
        if (db >= DB_MAX) return 1.0f;
        return (db - DB_MIN) / (DB_MAX - DB_MIN);
    }
}
