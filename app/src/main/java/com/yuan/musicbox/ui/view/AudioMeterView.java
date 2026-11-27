package com.yuan.musicbox.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.ViewGroup;

import com.yuan.musicbox.model.VuLevel;
import com.yuan.musicbox.skin.SkinPalette;

public class AudioMeterView extends ViewGroup {

    private final WaveformView waveformView;
    private final SpectrumView spectrumView;
    private final VuMeterView vuMeterView;

    private final float vuRatio = 0.18f; // 右侧宽度占比

    private int dividerColor = 0x22FFFFFF;
    private final Paint dividerPaint = new Paint();

    public AudioMeterView(Context context, AttributeSet attrs) {
        super(context, attrs);

        waveformView = new WaveformView(context);
        spectrumView = new SpectrumView(context);
        vuMeterView = new VuMeterView(context);

        dividerPaint.setStrokeWidth(1f);

        addView(waveformView);
        addView(spectrumView);
        addView(vuMeterView);
    }

    public void applyPalette(SkinPalette palette) {
        dividerColor = palette.divider;

        waveformView.setBackgroundColor(palette.surface);
        waveformView.setLineColor(palette.accent);

        spectrumView.setBackgroundColor(palette.surface);
        spectrumView.setBarColor(palette.primary);
        spectrumView.setPeakColor(palette.accent);
        spectrumView.setGridColor(palette.divider);
        spectrumView.setFrequencyTextColor(palette.textSecondary);

        vuMeterView.setBackgroundColor(palette.surface);
        vuMeterView.setTrackColor(palette.surfaceElevated);
        vuMeterView.setBarColor(palette.primary);
        vuMeterView.setLowColor(palette.accent);
        vuMeterView.setHighColor(palette.meterHigh);
        vuMeterView.setLineColor(palette.accent);
        vuMeterView.setTextColor(palette.textSecondary);
        vuMeterView.setGridColor(palette.divider);

        invalidate();
    }

    /**
     * 清空波形/频谱并把 VU 归零（停止播放时调用）。
     */
    public void reset() {
        waveformView.clear();
        spectrumView.clear();
        vuMeterView.reset();
    }

    /**
     * 推送音频帧数据
     */
    public void setAudioVisualData(float[] pcm, float[] spectrumDb, VuLevel vuLevel) {
        waveformView.setValueArray(pcm);
        spectrumView.setSpectrum(spectrumDb);
        vuMeterView.setVuLevel(vuLevel);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);

        int vuW = (int) (w * vuRatio);
        int leftW = w - vuW;
        int halfH = (int) (h * 0.65);

        measureChild(
                waveformView,
                MeasureSpec.makeMeasureSpec(leftW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(halfH, MeasureSpec.EXACTLY)
        );

        measureChild(
                spectrumView,
                MeasureSpec.makeMeasureSpec(leftW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h - halfH, MeasureSpec.EXACTLY)
        );

        measureChild(
                vuMeterView,
                MeasureSpec.makeMeasureSpec(vuW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        );

        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;

        int vuW = (int) (w * vuRatio);
        int leftW = w - vuW;
        int halfH = (int) (h * 0.65);

        waveformView.layout(0, 0, leftW, halfH);
        spectrumView.layout(0, halfH, leftW, h);
        vuMeterView.layout(leftW, 0, w, h);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        int vuW = (int) (w * vuRatio);
        int leftW = w - vuW;
        int halfH = (int) (h * 0.65);

        dividerPaint.setColor(dividerColor);
        canvas.drawLine(leftW, 0, leftW, h, dividerPaint);
        canvas.drawLine(0, halfH, leftW, halfH, dividerPaint);
    }

    // 对外暴露子 View（可选）
    public SpectrumView getSpectrumView() {
        return spectrumView;
    }
}
