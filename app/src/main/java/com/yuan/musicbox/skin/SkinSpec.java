package com.yuan.musicbox.skin;

import com.yuan.musicbox.ui.view.AmbientEffect;

/** 一套完整皮肤：名称、颜色主题、音符精灵、环境粒子。 */
public final class SkinSpec {

    public final String key;
    public final String label;
    public final int themeRes;
    public final int[] noteSprites;
    public final AmbientEffect ambient;
    public final AmbientEffect ambientAccent;

    public SkinSpec(String key, String label, int themeRes,
                    int[] noteSprites, AmbientEffect ambient) {
        this(key, label, themeRes, noteSprites, ambient, null);
    }

    public SkinSpec(String key, String label, int themeRes,
                    int[] noteSprites, AmbientEffect ambient, AmbientEffect ambientAccent) {
        this.key = key;
        this.label = label;
        this.themeRes = themeRes;
        this.noteSprites = noteSprites;
        this.ambient = ambient;
        this.ambientAccent = ambientAccent;
    }
}
