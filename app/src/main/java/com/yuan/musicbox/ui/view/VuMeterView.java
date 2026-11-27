package com.yuan.musicbox.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.yuan.musicbox.model.VuLevel;

/**
 * VuMeterView
 * <p>
 * - 纯显示控件
 * - 数据由外部传入 VuLevel
 * - 低频段青色、中频段琥珀、接近 0dB 红色
 */
public class VuMeterView extends View {

    private static final float DB_FLOOR = -60f;
    private static final float DB_STEP = 6f;

    // 绘制对象
    private final Paint barPaint;
    private final Paint linePaint;
    private final Paint textPaint;
    private final Paint gridPaint;
    private final Paint trackPaint;

    // 最新 VuLevel 数据
    private VuLevel vuLevel = emptyLevel();

    // 默认颜色
    private int barColor = Color.WHITE;
    private int lowColor = Color.CYAN;
    private int highColor = Color.RED;
    private int lineColor = Color.WHITE;
    private int textColor = Color.WHITE;
    private int gridColor = Color.WHITE;
    private int trackColor = 0x33FFFFFF;
    private int backgroundColor = Color.DKGRAY;
    private float chartTop;

    public VuMeterView(Context context) {
        this(context, null);
    }

    public VuMeterView(Context context, AttributeSet attrs) {
        super(context, attrs);

        barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barPaint.setStyle(Paint.Style.FILL);
        barPaint.setColor(barColor);

        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setStrokeWidth(dp(2f));
        linePaint.setColor(lineColor);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTextSize(dp(9f));
        textPaint.setColor(textColor);

        gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setStrokeWidth(1f);
        gridPaint.setAlpha(120);
        gridPaint.setColor(gridColor);

        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setStyle(Paint.Style.FILL);
        trackPaint.setColor(trackColor);
    }

    /**
     * 外部调用，传入最新 VuLevel
     */
    public void setVuLevel(VuLevel level) {
        if (level == null) {
            // JNI 读取失败 / 引擎已释放：归零而不是冻结在上一帧
            reset();
            return;
        }
        this.vuLevel = level;
        postInvalidateOnAnimation();
    }

    /** 置为无信号状态（表头全部落到底部）。 */
    public void reset() {
        vuLevel = emptyLevel();
        invalidate();
    }

    private static VuLevel emptyLevel() {
        VuLevel level = new VuLevel();
        level.rmsDb = DB_FLOOR;
        level.peakDb = DB_FLOOR;
        level.peakHoldDb = DB_FLOOR;
        return level;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        chartTop = 0f; // 单位直接叠加在电平条上，无需顶部留白
        rebuildShader(h);
    }

    private void rebuildShader(int h) {
        if (h <= 0) {
            barPaint.setShader(null);
            return;
        }
        // 由下至上：静音段青 → 主体琥珀 → 接近削波红
        barPaint.setShader(new LinearGradient(
                0, h, 0, chartTop,
                new int[]{lowColor, barColor, highColor},
                new float[]{0f, 0.35f, 1f},
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawColor(backgroundColor);
        if (barPaint.getShader() == null) {
            rebuildShader(h);
        }

        // 区域宽度按控件宽度自适应，文字区尽量窄，把主要宽度留给电平条
        float textArea = w * 0.28f;
        float tickArea = w * 0.08f;
        float barLeft = textArea + tickArea;
        float barRight = w;
        if (barRight - barLeft < dp(6f)) {
            textArea = w * 0.24f;
            tickArea = w * 0.06f;
            barLeft = textArea + tickArea;
        }

        // 轨道底槽，让电平条的占比与范围更清晰
        trackPaint.setColor(trackColor);
        canvas.drawRect(barLeft, chartTop, barRight, h, trackPaint);

        // --- 绘制 RMS 条 ---
        float rmsY = dbToY(vuLevel.rmsDb, h);
        canvas.drawRect(barLeft, rmsY, barRight, h, barPaint);

        // --- 绘制 PeakHold 线 ---
        float peakY = dbToY(vuLevel.peakHoldDb, h);
        canvas.drawLine(barLeft, peakY, barRight, peakY, linePaint);

        float labelX = textArea - dp(2f);

        // dBFS 单位竖排叠加在电平条上
        float barCx = (barLeft + barRight) / 2f;
        float barCy = h / 2f;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(textColor);
        textPaint.setTextSize(dp(7f));
        textPaint.setAlpha(170);
        Paint.FontMetrics unitFm = textPaint.getFontMetrics();
        canvas.save();
        canvas.rotate(-90f, barCx, barCy);
        canvas.drawText("dBFS", barCx,
                barCy - (unitFm.ascent + unitFm.descent) / 2f, textPaint);
        canvas.restore();
        textPaint.setAlpha(255);

        textPaint.setTextSize(Math.min(dp(7.5f), textArea * 0.66f));
        textPaint.setColor(textColor);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        gridPaint.setColor(gridColor);

        // --- 刻度线：每 6dB 一格，每 12dB 一个带数字的主刻度 ---
        for (float db = 0f; db >= DB_FLOOR - 0.01f; db -= DB_STEP) {
            float y = dbToY(db, h);
            boolean major = Math.abs(((int) db) % 12) == 0;

            gridPaint.setAlpha(major ? 200 : 110);
            float tickLeft = major
                    ? textArea
                    : textArea + (barLeft - textArea) * 0.4f;
            canvas.drawLine(tickLeft, y, barLeft, y, gridPaint);

            if (major) {
                String label = String.valueOf((int) db);
                float baseline;
                if (db == 0f) {
                    // 顶部不裁切
                    baseline = -fm.ascent + dp(0.5f);
                } else if (db <= DB_FLOOR) {
                    // 底部不裁切
                    baseline = h - fm.descent - dp(0.5f);
                } else {
                    // 垂直居中于刻度线
                    baseline = y - (fm.ascent + fm.descent) / 2f;
                }
                canvas.drawText(label, labelX, baseline, textPaint);
            }
        }
    }

    /**
     * dB 转 Y 坐标
     */
    private float dbToY(float db, int height) {
        float norm = (db - DB_FLOOR) / (0f - DB_FLOOR);
        // !(norm > 0) 同时挡住 NaN；NaN 归到底部
        if (!(norm > 0f)) {
            norm = 0f;
        } else if (norm > 1f) {
            norm = 1f;
        }
        float span = height - chartTop;
        if (span <= 0) {
            return height;
        }
        return chartTop + (1f - norm) * span;
    }

    // -------------------- Setter --------------------

    public void setBarColor(int color) {
        this.barColor = color;
        rebuildShader(getHeight());
        invalidate();
    }

    public void setLowColor(int color) {
        this.lowColor = color;
        rebuildShader(getHeight());
        invalidate();
    }

    public void setHighColor(int color) {
        this.highColor = color;
        rebuildShader(getHeight());
        invalidate();
    }

    public void setLineColor(int color) {
        this.lineColor = color;
        linePaint.setColor(color);
        invalidate();
    }

    public void setTextColor(int color) {
        this.textColor = color;
        textPaint.setColor(color);
        invalidate();
    }

    public void setGridColor(int color) {
        this.gridColor = color;
        gridPaint.setColor(color);
        invalidate();
    }

    public void setTrackColor(int color) {
        this.trackColor = color;
        trackPaint.setColor(color);
        invalidate();
    }

    public void setBackgroundColor(int color) {
        this.backgroundColor = color;
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
