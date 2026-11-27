package com.yuan.musicbox.ui.view;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Choreographer;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 环境粒子运行时：负责粒子池、帧循环与绘制。
 * 具体素材和运动由皮肤的 {@link AmbientEffect} 决定。
 */
final class ParticleLayer {

    private final View host;
    private final Paint paint =
            new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF destRect = new RectF();
    private final List<Particle> particles = new ArrayList<>();
    private final Random random = new Random();

    private AmbientEffect effect;
    private Bitmap bitmap;
    private boolean scheduled;
    private boolean visible = true;
    private long lastFrameMs;
    private int width;
    private int height;

    ParticleLayer(View host) {
        this.host = host;
    }

    boolean isActive() {
        return effect != null && bitmap != null && !particles.isEmpty();
    }

    void setEffect(AmbientEffect effect) {
        this.effect = effect;
        particles.clear();
        recycleBitmap();

        if (effect != null && effect.particleRes() != 0) {
            bitmap = SpriteBitmapFactory.load(host.getContext(), effect.particleRes(), 96);
            initParticles();
            schedule();
        } else {
            stop();
        }
        host.postInvalidateOnAnimation();
    }

    void setBounds(int width, int height) {
        this.width = width;
        this.height = height;
        if (effect != null) {
            initParticles();
        }
    }

    void setVisible(boolean visible) {
        this.visible = visible;
        if (visible) {
            schedule();
        } else {
            stop();
        }
    }

    void onAttached() {
        schedule();
    }

    void onDetached() {
        stop();
    }

    void draw(Canvas canvas) {
        if (!isActive()) {
            return;
        }
        for (Particle p : particles) {
            float scale = p.size / Math.max(bitmap.getWidth(), bitmap.getHeight());
            float drawW = bitmap.getWidth() * scale;
            float drawH = bitmap.getHeight() * scale;
            destRect.set(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f);

            paint.setAlpha(p.alpha);
            canvas.save();
            canvas.translate(p.x, p.y);
            if (p.rotSpeed != 0f) {
                canvas.rotate(p.rot);
            }
            canvas.drawBitmap(bitmap, null, destRect, paint);
            canvas.restore();
        }
        paint.setAlpha(255);
    }

    private void initParticles() {
        particles.clear();
        if (effect == null || bitmap == null || width <= 0 || height <= 0) {
            return;
        }
        int count = effect.particleCount();
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            effect.init(p, width, height, random);
            p.y = random.nextFloat() * height; // 初始铺满，避免开场空白
            particles.add(p);
        }
    }

    private void update(float dtSeconds) {
        if (effect == null) {
            return;
        }
        for (Particle p : particles) {
            effect.update(p, dtSeconds, width, height, random);
        }
    }

    private void schedule() {
        if (effect == null || scheduled || !visible || !host.isAttachedToWindow()) {
            return;
        }
        scheduled = true;
        lastFrameMs = System.currentTimeMillis();
        Choreographer.getInstance().postFrameCallback(callback);
    }

    private void stop() {
        Choreographer.getInstance().removeFrameCallback(callback);
        scheduled = false;
    }

    private void recycleBitmap() {
        if (bitmap != null) {
            bitmap.recycle();
            bitmap = null;
        }
    }

    private final Choreographer.FrameCallback callback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            scheduled = false;
            if (effect == null || !host.isAttachedToWindow()) {
                return;
            }
            long now = System.currentTimeMillis();
            long dtMs = now - lastFrameMs;
            if (dtMs <= 0 || dtMs > 100) {
                dtMs = 16;
            }
            lastFrameMs = now;
            update(dtMs / 1000f);
            host.postInvalidateOnAnimation();
            schedule();
        }
    };
}
