package com.yuan.musicbox.skin;

/** 一套粒子的可配置参数；每套皮肤按需组合。 */
public final class ParticleConfig {

    public int resId;
    public int count;
    public boolean rising;
    public boolean randomStartRotation;

    public float sizeMin;
    public float sizeMax;
    public float speedMin;
    public float speedMax;
    public float swayMin;
    public float swayMax;
    public float swaySpeedMin;
    public float swaySpeedMax;
    public float rotSpeedMin;
    public float rotSpeedMax;
    public int alphaMin;
    public int alphaMax;

    public ParticleConfig res(int resId) {
        this.resId = resId;
        return this;
    }

    public ParticleConfig count(int count) {
        this.count = count;
        return this;
    }

    public ParticleConfig rising() {
        this.rising = true;
        return this;
    }

    public ParticleConfig size(float min, float max) {
        this.sizeMin = min;
        this.sizeMax = max;
        return this;
    }

    public ParticleConfig speed(float min, float max) {
        this.speedMin = min;
        this.speedMax = max;
        return this;
    }

    public ParticleConfig sway(float min, float max) {
        this.swayMin = min;
        this.swayMax = max;
        return this;
    }

    public ParticleConfig swaySpeed(float min, float max) {
        this.swaySpeedMin = min;
        this.swaySpeedMax = max;
        return this;
    }

    public ParticleConfig rotation(float minSpeed, float maxSpeed) {
        this.rotSpeedMin = minSpeed;
        this.rotSpeedMax = maxSpeed;
        return this;
    }

    public ParticleConfig randomStartRotation() {
        this.randomStartRotation = true;
        return this;
    }

    public ParticleConfig alpha(int min, int max) {
        this.alphaMin = min;
        this.alphaMax = max;
        return this;
    }
}
