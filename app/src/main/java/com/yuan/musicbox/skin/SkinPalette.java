package com.yuan.musicbox.skin;

import android.content.Context;

import com.yuan.musicbox.R;

/** 当前皮肤解析后的完整色板，供 Activity / 自定义 View 一次性注入。 */
public final class SkinPalette {

    public final int primary;
    public final int accent;
    public final int background;
    public final int surface;
    public final int surfaceElevated;
    public final int textPrimary;
    public final int textSecondary;
    public final int divider;
    public final int grid;
    public final int gridStrong;
    public final int meterHigh;
    public final int pianoRollBackground;
    public final int pianoKeyWhite;
    public final int pianoKeyBlack;
    public final int pianoKeyBorder;

    private SkinPalette(Context context) {
        primary = ThemeUtils.color(context, R.attr.skinPrimary);
        accent = ThemeUtils.color(context, R.attr.skinAccent);
        background = ThemeUtils.color(context, R.attr.skinBackground);
        surface = ThemeUtils.color(context, R.attr.skinSurface);
        surfaceElevated = ThemeUtils.color(context, R.attr.skinSurfaceElevated);
        textPrimary = ThemeUtils.color(context, R.attr.skinTextPrimary);
        textSecondary = ThemeUtils.color(context, R.attr.skinTextSecondary);
        divider = ThemeUtils.color(context, R.attr.skinDivider);
        grid = ThemeUtils.color(context, R.attr.skinGrid);
        gridStrong = ThemeUtils.color(context, R.attr.skinGridStrong);
        meterHigh = ThemeUtils.color(context, R.attr.skinMeterHigh);
        pianoRollBackground = ThemeUtils.color(context, R.attr.skinPianoRollBackground);
        pianoKeyWhite = ThemeUtils.color(context, R.attr.skinPianoKeyWhite);
        pianoKeyBlack = ThemeUtils.color(context, R.attr.skinPianoKeyBlack);
        pianoKeyBorder = ThemeUtils.color(context, R.attr.skinPianoKeyBorder);
    }

    public static SkinPalette from(Context context) {
        return new SkinPalette(context);
    }
}
