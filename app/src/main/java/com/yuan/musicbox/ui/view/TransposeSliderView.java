package com.yuan.musicbox.ui.view;

import com.yuan.musicbox.R;
import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import com.yuan.musicbox.skin.SkinPalette;

public class TransposeSliderView extends View {

    /* =======================
     * 配置
     * ======================= */

    private int minSemitone = -24;
    private int maxSemitone = 24;

    private int semitone = 0; // 当前值

    /* =======================
     * 几何
     * ======================= */

    private float trackLeft;
    private float trackRight;
    private float trackY;

    private float thumbX;
    private float thumbWidth;
    private float thumbHeight;

    /* =======================
     * 状态
     * ======================= */

    private boolean dragging = false;

    /* =======================
     * 画笔
     * ======================= */

    private Paint trackPaint;
    private Paint fillPaint;
    private Paint tickPaint;
    private Paint textPaint;
    private Paint thumbBodyPaint;
    private Paint thumbLinePaint;
    private Paint valuePaint;

    /* =======================
     * 颜色
     * ======================= */
    private int mainColor = Color.BLUE; // 默认主色
    private int tickColor = Color.LTGRAY;

    public void setMainColor(int color) {
        mainColor = color;
        fillPaint.setColor(adjustAlpha(color, 110));
        valuePaint.setColor(color);
        invalidate(); // 改颜色后刷新
    }

    public void applyPalette(SkinPalette palette) {
        setMainColor(palette.primary);
        tickColor = palette.textSecondary;
        trackPaint.setColor(palette.surfaceElevated);
        textPaint.setColor(palette.textSecondary);
        invalidate();
    }

    /* =======================
     * 回调
     * ======================= */
    private OnSemitoneChangeListener listener;

    public TransposeSliderView(Context c) {
        super(c);
        init();
    }

    public TransposeSliderView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    public TransposeSliderView(Context c, AttributeSet a, int s) {
        super(c, a, s);
        init();
    }

    public void setOnSemitoneChangeListener(OnSemitoneChangeListener l) {
        listener = l;
    }

    private void init() {

        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setColor(Color.DKGRAY);
        trackPaint.setStyle(Paint.Style.FILL);

        fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setColor(adjustAlpha(mainColor, 110));
        fillPaint.setStyle(Paint.Style.FILL);

        tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickPaint.setColor(Color.LTGRAY);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.LTGRAY);
        textPaint.setTextSize(dp(10));
        textPaint.setTextAlign(Paint.Align.CENTER);

        thumbBodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        thumbLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        valuePaint.setColor(mainColor);
        valuePaint.setTextSize(dp(12));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setFakeBoldText(true);

        updateContentDescription();
    }

    private void updateContentDescription() {
        setContentDescription(getContext().getString(R.string.transpose_content_desc, semitone));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        thumbWidth = dp(26);
        thumbHeight = dp(20);

        trackLeft = getPaddingLeft() + thumbWidth / 2f;
        trackRight = w - getPaddingRight() - thumbWidth / 2f;
        trackY = h * 0.5f;

        updateThumbFromSemitone();
    }

    /* =======================
     * 尺寸
     * ======================= */

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);

        drawTrack(c);
        drawFill(c);
        drawTicks(c);
        drawThumb(c);
        drawValue(c);
    }

    /* =======================
     * 绘制
     * ======================= */

    private void drawTrack(Canvas c) {
        c.drawRect(
                trackLeft,
                trackY - dp(3),
                trackRight,
                trackY + dp(3),
                trackPaint
        );
    }

    private void drawFill(Canvas c) {
        int total = maxSemitone - minSemitone;
        float zeroX = trackLeft + (0 - minSemitone) * (trackRight - trackLeft) / total;
        float left = Math.min(zeroX, thumbX);
        float right = Math.max(zeroX, thumbX);
        if (right - left > 0.5f) {
            c.drawRect(left, trackY - dp(3), right, trackY + dp(3), fillPaint);
        }
    }

    private void drawTicks(Canvas c) {
        int total = maxSemitone - minSemitone;
        float step = (trackRight - trackLeft) / total;

        for (int i = minSemitone; i <= maxSemitone; i++) {
            float x = trackLeft + (i - minSemitone) * step;

            boolean isZero = (i == 0);
            boolean isOctave = (i % 12 == 0);

            tickPaint.setColor(isZero ? mainColor : tickColor);
            tickPaint.setStrokeWidth(isZero ? dp(3) : dp(1.5f));
            float h = isZero ? dp(14) : isOctave ? dp(10) : dp(6);

            c.drawLine(x, trackY - h, x, trackY + h, tickPaint);

            if (isOctave || isZero) {
                String label = (i > 0 ? "+" : "") + i;
                c.drawText(label, x, trackY + h + dp(12), textPaint);
            }
        }
    }

    private void drawThumb(Canvas c) {
        RectF r = new RectF(
                thumbX - thumbWidth / 2f,
                trackY - thumbHeight / 2f,
                thumbX + thumbWidth / 2f,
                trackY + thumbHeight / 2f
        );

        // 主体拟物渐变：顶端亮，中间主色，底部稍暗
        int topColor = lightenColor(mainColor, 0.4f);  // 顶端更亮
        int middleColor = mainColor;                   // 中间主色
        int bottomColor = darkenColor(mainColor, 0.15f); // 底部略暗

        LinearGradient grad = new LinearGradient(
                r.left, r.top, r.left, r.bottom,
                new int[]{topColor, middleColor, bottomColor},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        );
        thumbBodyPaint.setShader(grad);
        c.drawRect(r, thumbBodyPaint);
        thumbBodyPaint.setShader(null);

        // 中央刻线
        thumbLinePaint.setColor(Color.argb(140, 0, 0, 0));
        c.drawLine(
                thumbX,
                r.top + dp(3),
                thumbX,
                r.bottom - dp(3),
                thumbLinePaint
        );
    }

    private void drawValue(Canvas c) {
        String label = (semitone > 0 ? "+" : "") + semitone;
        float x = clamp(thumbX, trackLeft, trackRight);
        float y = trackY - thumbHeight / 2f - dp(8);
        c.drawText(label, x, y, valuePaint);
    }

    private int lightenColor(int color, float fraction) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);

        r += (int) ((255 - r) * fraction);
        g += (int) ((255 - g) * fraction);
        b += (int) ((255 - b) * fraction);

        return Color.argb(Color.alpha(color), r, g, b);
    }

    private int darkenColor(int color, float fraction) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);

        r -= (int) (r * fraction);
        g -= (int) (g * fraction);
        b -= (int) (b * fraction);

        return Color.argb(Color.alpha(color), r, g, b);
    }

    private static int adjustAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX();

        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (isOnTrack(x)) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    moveThumbTo(x);
                    return true;
                }
                break;

            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    moveThumbTo(x);
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
                if (dragging) {
                    dragging = false;
                    updateThumbFromSemitone(); // 强制吸附
                    invalidate();
                }
                performClick();
                break;

            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    updateThumbFromSemitone();
                    invalidate();
                }
                break;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    /* =======================
     * 触摸
     * ======================= */

    private boolean isOnTrack(float x) {
        return x >= trackLeft - dp(12) && x <= trackRight + dp(12);
    }

    private void moveThumbTo(float x) {
        int before = semitone;
        thumbX = clamp(x, trackLeft, trackRight);
        updateSemitoneFromThumb();
        if (before != semitone) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            notifyChange();
            updateContentDescription();
        }
        invalidate();
    }

    private void updateSemitoneFromThumb() {
        float t = (thumbX - trackLeft) / (trackRight - trackLeft);
        int total = maxSemitone - minSemitone;
        semitone = Math.round(minSemitone + t * total);
    }

    /* =======================
     * 映射
     * ======================= */

    private void updateThumbFromSemitone() {
        int total = maxSemitone - minSemitone;
        float t = (float) (semitone - minSemitone) / total;
        thumbX = trackLeft + t * (trackRight - trackLeft);
    }

    public int getSemitone() {
        return semitone;
    }

    /* =======================
     * API
     * ======================= */

    public void setSemitone(int s) {
        semitone = clamp(s, minSemitone, maxSemitone);
        updateThumbFromSemitone();
        updateContentDescription();
        invalidate();
        notifyChange();
    }

    private void notifyChange() {
        if (listener != null) {
            listener.onSemitoneChanged(semitone);
        }
    }

    private int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /* =======================
     * 工具
     * ======================= */

    private float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    public interface OnSemitoneChangeListener {
        void onSemitoneChanged(int semitone);
    }
}
