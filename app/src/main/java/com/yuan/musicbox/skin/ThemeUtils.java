package com.yuan.musicbox.skin;

import android.content.Context;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;

/** 主题属性颜色解析。 */
public final class ThemeUtils {

    private ThemeUtils() {
    }

    public static int color(Context context, int attr) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, value, true)) {
            if (value.resourceId != 0) {
                return ContextCompat.getColor(context, value.resourceId);
            }
            return value.data;
        }
        return 0xFF000000;
    }
}
