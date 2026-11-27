package com.yuan.musicbox.skin;

import com.yuan.musicbox.R;

/** 各皮肤的环境粒子参数。 */
public final class SkinEffects {

    private SkinEffects() {
    }

    public static ParticleEffect snow() {
        return new ParticleEffect(new ParticleConfig()
                .res(R.drawable.sprite_snowflake).count(46)
                .size(10, 24)
                .speed(30, 85)
                .sway(8, 30)
                .swaySpeed(0.6f, 1.8f)
                .rotation(-20, 40)
                .randomStartRotation()
                .alpha(110, 230));
    }

    /** 圣诞主雪景上叠一层稀疏的金色星星。 */
    public static ParticleEffect goldStars() {
        return new ParticleEffect(new ParticleConfig()
                .res(R.drawable.sprite_star).count(14)
                .size(10, 22)
                .speed(12, 38)
                .sway(12, 42)
                .swaySpeed(0.4f, 1.3f)
                .rotation(-25, 25)
                .randomStartRotation()
                .alpha(70, 170));
    }

    public static ParticleEffect leaves() {
        return new ParticleEffect(new ParticleConfig()
                .res(R.drawable.sprite_leaf).count(22)
                .size(26, 46)
                .speed(45, 105)
                .sway(24, 64)
                .swaySpeed(0.5f, 1.5f)
                .rotation(-70, 70)
                .randomStartRotation()
                .alpha(150, 240));
    }

    public static ParticleEffect bubbles() {
        return new ParticleEffect(new ParticleConfig()
                .res(R.drawable.sprite_bubble).count(28)
                .rising()
                .size(14, 36)
                .speed(30, 85)
                .sway(10, 30)
                .swaySpeed(0.6f, 1.9f)
                .rotation(0, 0)
                .alpha(90, 200));
    }

    public static ParticleEffect petals() {
        return new ParticleEffect(new ParticleConfig()
                .res(R.drawable.sprite_petal).count(26)
                .size(18, 34)
                .speed(35, 85)
                .sway(18, 48)
                .swaySpeed(0.5f, 1.6f)
                .rotation(-40, 40)
                .randomStartRotation()
                .alpha(130, 230));
    }

    public static ParticleEffect motes() {
        return new ParticleEffect(new ParticleConfig()
                .res(R.drawable.sprite_glow).count(34)
                .size(8, 22)
                .speed(8, 26)
                .sway(18, 52)
                .swaySpeed(0.3f, 1.2f)
                .rotation(0, 0)
                .alpha(50, 140));
    }
}
