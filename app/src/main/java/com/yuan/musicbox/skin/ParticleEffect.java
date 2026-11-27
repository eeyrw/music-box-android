package com.yuan.musicbox.skin;

import com.yuan.musicbox.ui.view.AmbientEffect;
import com.yuan.musicbox.ui.view.Particle;

import java.util.Random;

/**
 * 通用粒子效果：一份实现覆盖下落 / 上升、旋转 / 摆动、尺寸和透明度范围。
 * 每套皮肤通过 {@link ParticleConfig} 描述自己的视觉效果。
 */
public final class ParticleEffect implements AmbientEffect {

    private static final float TWO_PI = (float) (Math.PI * 2);

    private final ParticleConfig config;

    public ParticleEffect(ParticleConfig config) {
        this.config = config;
    }

    @Override
    public int particleRes() {
        return config.resId;
    }

    @Override
    public int particleCount() {
        return config.count;
    }

    @Override
    public void init(Particle p, int width, int height, Random random) {
        p.baseX = random.nextFloat() * width;
        p.phase = random.nextFloat() * TWO_PI;
        p.rot = config.randomStartRotation ? random.nextFloat() * 360f : 0f;
        p.size = rand(config.sizeMin, config.sizeMax, random);
        p.speed = rand(config.speedMin, config.speedMax, random);
        p.sway = rand(config.swayMin, config.swayMax, random);
        p.swaySpeed = rand(config.swaySpeedMin, config.swaySpeedMax, random);
        p.rotSpeed = rand(config.rotSpeedMin, config.rotSpeedMax, random);
        p.alpha = random.nextInt(
                Math.max(1, config.alphaMax - config.alphaMin + 1)) + config.alphaMin;
        p.x = p.baseX;
        p.y = config.rising ? height + p.size : -p.size;
    }

    @Override
    public void update(Particle p, float dt, int width, int height, Random random) {
        p.phase += p.swaySpeed * dt;
        p.x = p.baseX + (float) Math.sin(p.phase) * p.sway;
        p.rot += p.rotSpeed * dt;
        p.y += (config.rising ? -p.speed : p.speed) * dt;

        boolean out = config.rising
                ? p.y < -p.size
                : p.y > height + p.size;
        if (out) {
            init(p, width, height, random);
        }
    }

    private static float rand(float min, float max, Random random) {
        return min + random.nextFloat() * (max - min);
    }
}
