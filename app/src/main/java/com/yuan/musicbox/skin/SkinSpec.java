package com.yuan.musicbox.skin;

import androidx.annotation.StringRes;

import com.yuan.musicbox.ui.view.AmbientEffect;

/** 一套完整皮肤：名称、颜色主题、音符精灵、环境粒子。 */
public final class SkinSpec {

    public final String key;
    @StringRes public final int labelRes;
    public final int themeRes;
    public final int[] noteSprites;
    public final AmbientEffect ambient;
    public final AmbientEffect ambientAccent;

    public SkinSpec(String key, @StringRes int labelRes, int themeRes,
                    int[] noteSprites, AmbientEffect ambient) {
        this(key, labelRes, themeRes, noteSprites, ambient, null);
    }

    public SkinSpec(String key, @StringRes int labelRes, int themeRes,
                    int[] noteSprites, AmbientEffect ambient, AmbientEffect ambientAccent) {
        this.key = key;
        this.labelRes = labelRes;
        this.themeRes = themeRes;
        this.noteSprites = noteSprites;
        this.ambient = ambient;
        this.ambientAccent = ambientAccent;
    }
}
