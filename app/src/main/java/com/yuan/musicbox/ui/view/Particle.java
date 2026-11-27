package com.yuan.musicbox.ui.view;

/**
 * 通用粒子状态。具体运动规则由皮肤自己的 {@link AmbientEffect} 驱动。
 */
public class Particle {
    public float baseX;
    public float x;
    public float y;
    public float size;
    public float speed;
    public float phase;
    public float sway;
    public float swaySpeed;
    public float rot;
    public float rotSpeed;
    public int alpha;
}
