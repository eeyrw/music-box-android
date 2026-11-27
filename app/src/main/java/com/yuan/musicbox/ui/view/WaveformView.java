package com.yuan.musicbox.ui.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;

import com.yuan.musicbox.R;

public class WaveformView extends View {
    // ================== 属性 ==================
    private int mBackgroundColor = Color.DKGRAY;
    private int mLineColor = Color.WHITE;

    // ================== 尺寸 ==================
    private int mWidth, mHeight;
    private float mCenterY;

    // ================== 数据 ==================
    private float[] mValueArray;

    // ================== 绘制缓存 ==================
    private Paint mWavePaint;
    private Paint mGridPaint;
    private Paint mFillPaint;

    private float[] mLinePoints;
    private Path mFillPath;

    // ================== 构造 ==================
    public WaveformView(Context context) {
        super(context);
        init(null, 0);
    }

    public WaveformView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(attrs, 0);
    }

    public WaveformView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(attrs, defStyleAttr);
    }


    private static float clamp(float v) {
        if (Float.isNaN(v)) {
            return 0f;
        }
        if (v < -1f) return -1f;
        if (v > 1f) return 1f;
        return v;
    }


    // ================== 初始化 ==================
    private void init(AttributeSet attrs, int defStyle) {
        if (attrs != null) {
            TypedArray a = getContext().obtainStyledAttributes(
                    attrs, R.styleable.WaveformView, defStyle, 0);
            mBackgroundColor = a.getColor(
                    R.styleable.WaveformView_backgroundColor, mBackgroundColor);
            mLineColor = a.getColor(
                    R.styleable.WaveformView_lineColor, mLineColor);
            a.recycle();
        }

        initPaints();
    }

    private void initPaints() {
        mWavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mWavePaint.setStyle(Paint.Style.STROKE);
        mWavePaint.setStrokeWidth(3f);
        mWavePaint.setColor(mLineColor);

        mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mGridPaint.setStyle(Paint.Style.STROKE);
        mGridPaint.setColor(mLineColor);
        mGridPaint.setAlpha(120);
        mGridPaint.setStrokeWidth(1f);

        mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mFillPaint.setStyle(Paint.Style.FILL);
        mFillPaint.setColor(mLineColor);
        mFillPaint.setAlpha(60);

        mFillPath = new Path();
    }

    // ================== 尺寸变化 ==================
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        mWidth = w;
        mHeight = h;
        mCenterY = h * 0.5f;
    }


    // ================== 绘制 ==================
    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(mBackgroundColor);

        // 中心线
        canvas.drawLine(0, mCenterY, mWidth, mCenterY, mGridPaint);

        drawWaveform(canvas);
    }

    // ================== 波形 ==================
    private void drawWaveform(Canvas canvas) {
        if (mValueArray == null || mValueArray.length < 2) return;

        int n = mValueArray.length;
        // 防御异常长度导致的 int 乘法溢出
        if (n > (Integer.MAX_VALUE - 4) / 4) {
            return;
        }
        int count = (n - 1) * 4;

        if (mLinePoints == null || mLinePoints.length < count) {
            mLinePoints = new float[count];
        }

        float dx = (float) mWidth / (n - 1);
        float halfH = mHeight * 0.5f;

        // 波形填充：曲线与中心线之间
        mFillPath.reset();
        mFillPath.moveTo(0, mCenterY);
        for (int i = 0; i < n; i++) {
            float v = clamp(mValueArray[i]);
            mFillPath.lineTo(dx * i, mCenterY - v * halfH);
        }
        mFillPath.lineTo(mWidth, mCenterY);
        mFillPath.close();
        canvas.drawPath(mFillPath, mFillPaint);

        int j = 0;
        for (int i = 0; i < n - 1; i++) {
            float v0 = clamp(mValueArray[i]);
            float v1 = clamp(mValueArray[i + 1]);

            mLinePoints[j++] = dx * i;
            mLinePoints[j++] = mCenterY - v0 * halfH;
            mLinePoints[j++] = dx * (i + 1);
            mLinePoints[j++] = mCenterY - v1 * halfH;
        }

        canvas.drawLines(mLinePoints, 0, j, mWavePaint);
    }

    // ================== 数据输入 ==================
    public void setValueArray(float[] values) {
        mValueArray = values;
        postInvalidateOnAnimation();
    }

    /** 清空当前波形，用于停止播放。 */
    public void clear() {
        mValueArray = null;
        invalidate();
    }

    // ================== API ==================
    @Override
    public void setBackgroundColor(int color) {
        mBackgroundColor = color;
        invalidate();
    }

    public void setLineColor(int color) {
        mLineColor = color;
        mWavePaint.setColor(color);
        mGridPaint.setColor(color);
        mFillPaint.setColor(color);
        mFillPaint.setAlpha(60);
        invalidate();
    }
}
