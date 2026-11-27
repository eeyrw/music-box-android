package com.yuan.musicbox.ui.view;

import java.util.Random;

/**
 * 皮肤自定义的环境粒子效果。
 * <p>
 * PianoRollView 只负责粒子池、帧循环和绘制；具体用什么素材、
 * 怎么生成与移动，都由各皮肤自己的实现决定。
 */
public interface AmbientEffect {

    /** 粒子贴图资源。 */
    int particleRes();

    /** 同时存在的粒子数量。 */
    int particleCount();

    /** 初始化 / 重生一个粒子。 */
    void init(Particle particle, int width, int height, Random random);

    /** 每帧更新；粒子离开边界时由实现自行调用 {@link #init} 重生。 */
    void update(Particle particle, float dtSeconds, int width, int height, Random random);
}
