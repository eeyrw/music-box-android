package com.yuan.musicbox.ui.view;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

import java.util.List;

/**
 * 钢琴键盘渲染：白键/黑键、按下高亮、边缘辉光、C 音标签。
 */
final class PianoRollKeyboardRenderer {

    private static final String[] NOTE_NAMES_CACHE = new String[128];

    static {
        String[] names = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
        for (int i = 0; i < 128; i++) {
            NOTE_NAMES_CACHE[i] = names[i % 12] + ((i / 12) - 1);
        }
    }

    private final Paint whitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    PianoRollKeyboardRenderer() {
        whitePaint.setStyle(Paint.Style.FILL);
        blackPaint.setStyle(Paint.Style.FILL);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(2f);
        edgePaint.setColor(Color.LTGRAY);

        glowPaint.setStyle(Paint.Style.FILL);

        labelPaint.setColor(Color.DKGRAY);
        labelPaint.setTextSize(24f);
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    void setLabelColor(int color) {
        labelPaint.setColor(color);
    }

    boolean draw(Canvas canvas, List<PianoRollView.PianoKey> keys,
                 float keyHeight, float whiteKeyWidth, float blackKeyWidth,
                 float blackKeyHeight, int highlightColor, long currentTimeMs,
                 long attackTimeMs, long releaseTimeMs, float scrollX, int viewWidth,
                 int whiteKeyColor, int blackKeyColor, int keyBorderColor) {

        boolean anyAlpha = false;
        float x = 0f;
        edgePaint.setColor(keyBorderColor);

        // 白键
        for (PianoRollView.PianoKey key : keys) {
            if (!key.isBlack) {
                key.drawX = x;
                float alpha = computeAlpha(key, currentTimeMs, attackTimeMs, releaseTimeMs);

                whitePaint.setColor(whiteKeyColor);
                whitePaint.setAlpha(255);
                canvas.drawRect(x, 0, x + whiteKeyWidth, keyHeight, whitePaint);

                if (alpha > 0) {
                    whitePaint.setColor(highlightColor);
                    whitePaint.setAlpha((int) (255 * alpha));
                    canvas.drawRect(x, 0, x + whiteKeyWidth, keyHeight, whitePaint);
                    anyAlpha = true;
                }

                canvas.drawRect(x, 0, x + whiteKeyWidth, keyHeight, edgePaint);

                if (key.midiNote % 12 == 0) {
                    canvas.drawText(midiToNoteName(key.midiNote),
                            x + whiteKeyWidth / 2, keyHeight - 4, labelPaint);
                }

                x += whiteKeyWidth;
            }
        }

        // 黑键
        for (PianoRollView.PianoKey key : keys) {
            if (key.isBlack) {
                float pos = key.blackKeyX;
                key.drawX = pos;
                float alpha = computeAlpha(key, currentTimeMs, attackTimeMs, releaseTimeMs);

                blackPaint.setColor(blackKeyColor);
                blackPaint.setAlpha(255);
                canvas.drawRect(pos, 0, pos + blackKeyWidth, blackKeyHeight, blackPaint);

                if (alpha > 0) {
                    blackPaint.setColor(highlightColor);
                    blackPaint.setAlpha((int) (255 * alpha));
                    canvas.drawRect(pos, 0, pos + blackKeyWidth, blackKeyHeight, blackPaint);
                    anyAlpha = true;
                }
            }
        }

        drawGlow(canvas, keys, highlightColor, currentTimeMs, attackTimeMs, releaseTimeMs,
                scrollX, viewWidth, keyHeight, whiteKeyWidth, blackKeyWidth);

        return anyAlpha;
    }

    private void drawGlow(Canvas canvas, List<PianoRollView.PianoKey> keys, int highlightColor,
                          long currentTimeMs, long attackTimeMs, long releaseTimeMs,
                          float scrollX, int viewWidth, float keyHeight,
                          float whiteKeyWidth, float blackKeyWidth) {
        float viewStart = scrollX;
        float viewEnd = scrollX + viewWidth;
        float leftAlpha = 0f;
        float rightAlpha = 0f;

        for (PianoRollView.PianoKey key : keys) {
            float alpha = computeAlpha(key, currentTimeMs, attackTimeMs, releaseTimeMs);
            if (alpha <= 0) {
                continue;
            }
            float keyWidth = key.isBlack ? blackKeyWidth : whiteKeyWidth;
            if (key.drawX + keyWidth <= viewStart) {
                leftAlpha = Math.max(leftAlpha, alpha);
            }
            if (key.drawX >= viewEnd) {
                rightAlpha = Math.max(rightAlpha, alpha);
            }
        }

        if (leftAlpha > 0) {
            glowPaint.setShader(new LinearGradient(
                    viewStart, 0, viewStart + 50, 0,
                    new int[]{adjustAlpha(highlightColor, leftAlpha), Color.TRANSPARENT},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(viewStart, 0, viewStart + 50, keyHeight, glowPaint);
            glowPaint.setShader(null);
        }

        if (rightAlpha > 0) {
            glowPaint.setShader(new LinearGradient(
                    viewEnd - 50, 0, viewEnd, 0,
                    new int[]{Color.TRANSPARENT, adjustAlpha(highlightColor, rightAlpha)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(viewEnd - 50, 0, viewEnd, keyHeight, glowPaint);
            glowPaint.setShader(null);
        }
    }

    private int adjustAlpha(int color, float factor) {
        int alpha = Math.min(255, Math.max(0, (int) (Color.alpha(color) * factor)));
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private float computeAlpha(PianoRollView.PianoKey key, long now,
                               long attackTimeMs, long releaseTimeMs) {
        if (key.lastPressedTime < 0) {
            return 0f;
        }
        if (key.lastReleasedTime < 0 || key.lastPressedTime > key.lastReleasedTime) {
            float t = now - key.lastPressedTime;
            return Math.min(1f, t / (float) attackTimeMs);
        } else if (key.lastReleasedTime > key.lastPressedTime) {
            float t = now - key.lastReleasedTime;
            return Math.max(0f, 1f - t / (float) releaseTimeMs);
        }
        return 0f;
    }

    private String midiToNoteName(int midiNote) {
        if (midiNote < 0 || midiNote >= NOTE_NAMES_CACHE.length) {
            return "";
        }
        return NOTE_NAMES_CACHE[midiNote];
    }
}
