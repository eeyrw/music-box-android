package com.yuan.musicbox.ui.view;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.List;

/**
 * 下落音符渲染：默认色块（带时值）或皮肤精灵音符头。
 */
final class PianoRollNoteRenderer {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint capPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spritePaint =
            new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF spriteRect = new RectF();

    PianoRollNoteRenderer() {
        paint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(2f);
        strokePaint.setColor(Color.DKGRAY);
        capPaint.setStyle(Paint.Style.FILL);
    }

    void setStrokeColor(int color) {
        strokePaint.setColor(color);
    }

    void draw(Canvas canvas, List<PianoRollView.FallingNote> notes,
              float msPerPx, float whiteKeyWidth, float blackKeyWidth,
              int noteColor, int transposeSemitone, PianoRollView.PianoKey[] keyByMidi,
              Bitmap[] sprites, boolean spriteAlphaByVelocity, boolean spriteScaleByVelocity) {

        for (PianoRollView.FallingNote fn : notes) {
            float x = 0;
            boolean isBlack = false;
            int displayNote = fn.midiNote + transposeSemitone;

            if (displayNote >= 0 && displayNote <= 127) {
                PianoRollView.PianoKey key = keyByMidi[displayNote];
                if (key != null) {
                    x = key.drawX;
                    isBlack = key.isBlack;
                }
            }

            float width = isBlack ? blackKeyWidth : whiteKeyWidth;
            float barHeight = fn.durationMs / msPerPx;
            float top = fn.y - barHeight;
            if (top < 0) {
                top = 0;
            }

            if (sprites != null && sprites.length > 0 && fn.velocity > 0f) {
                int hash = fn.midiNote * 31 + (int) (fn.startTimeMs / 37);
                Bitmap sprite = sprites[(hash & 0x7FFFFFFF) % sprites.length];
                if (sprite != null) {
                    float velocity = Math.max(0f, Math.min(1f, fn.velocity));
                    float sizeFactor = spriteScaleByVelocity
                            ? 0.65f + 0.35f * velocity : 1f;
                    float cx = x + width / 2f;
                    float maxSize = width * 1.25f * sizeFactor;
                    float scale = maxSize / Math.max(sprite.getWidth(), sprite.getHeight());
                    float drawW = sprite.getWidth() * scale;
                    float drawH = sprite.getHeight() * scale;

                    spritePaint.setAlpha(spriteAlphaByVelocity
                            ? (int) (255 * velocity) : 255);
                    spriteRect.set(cx - drawW / 2f, fn.y - drawH,
                            cx + drawW / 2f, fn.y);
                    canvas.drawBitmap(sprite, null, spriteRect, spritePaint);
                    continue;
                }
            }

            paint.setColor(noteColor);
            paint.setAlpha((int) (255 * fn.velocity));
            canvas.drawRect(x, top, x + width, fn.y, paint);

            strokePaint.setAlpha((int) (180 * fn.velocity));
            float half = strokePaint.getStrokeWidth() * 0.5f;
            canvas.drawRect(x + half, top + half,
                    x + width - half, fn.y - half, strokePaint);

            if (barHeight > 1f && fn.velocity > 0f) {
                float capHeight = Math.min(3f, barHeight);
                capPaint.setColor(lighten(noteColor, 0.35f));
                capPaint.setAlpha((int) (230 * fn.velocity));
                canvas.drawRect(x, fn.y - capHeight, x + width, fn.y, capPaint);
            }
        }
    }

    private static int lighten(int color, float fraction) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        r += (int) ((255 - r) * fraction);
        g += (int) ((255 - g) * fraction);
        b += (int) ((255 - b) * fraction);
        return Color.argb(Color.alpha(color), r, g, b);
    }
}
