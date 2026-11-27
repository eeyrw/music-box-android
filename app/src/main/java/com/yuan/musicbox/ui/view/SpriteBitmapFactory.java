package com.yuan.musicbox.ui.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

/** 把矢量/图片资源栅格化为精灵位图，并裁掉透明边距。 */
final class SpriteBitmapFactory {

    private SpriteBitmapFactory() {
    }

    static Bitmap load(Context context, int resId, int size) {
        Drawable drawable = ContextCompat.getDrawable(context, resId);
        if (drawable == null) {
            return null;
        }
        Bitmap full = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(full);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(canvas);

        int[] pixels = new int[size * size];
        full.getPixels(pixels, 0, size, 0, 0, size, size);
        int minX = size;
        int minY = size;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < size; y++) {
            int row = y * size;
            for (int x = 0; x < size; x++) {
                if ((pixels[row + x] >>> 24) > 8) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            return full;
        }

        int pad = Math.max(1, size / 64);
        int left = Math.max(0, minX - pad);
        int top = Math.max(0, minY - pad);
        int right = Math.min(size - 1, maxX + pad);
        int bottom = Math.min(size - 1, maxY + pad);
        Bitmap cropped = Bitmap.createBitmap(full, left, top,
                right - left + 1, bottom - top + 1);
        if (cropped != full) {
            full.recycle();
        }
        return cropped;
    }
}
