package com.hoverbar.app.apps.douyin;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import java.util.HashMap;
import java.util.Map;

/**
 * 抖音五格图标位图：首页/朋友/消息/我用用户选定的 Remix Icon
 * 线/面两态，中间加号保留官方双色造型（DouyinGlyphs 原图路径）。
 */
public final class DouyinIcons {

    private static final Map<String, Bitmap> CACHE = new HashMap<>();

    private DouyinIcons() {
    }

    public static Bitmap line(int index, float density) {
        return icon(index, density, false);
    }

    public static Bitmap fill(int index, float density) {
        return icon(index, density, true);
    }

    private static Bitmap icon(int index, float density, boolean filled) {
        int px = Math.max(192, Math.min(384,
                (int) (32f * Math.max(3f, density) * 2f)));
        String key = index + "|" + filled + "|" + px;
        Bitmap cached = CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        float k = px / 24f;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setStrokeWidth(1.9f * k);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        switch (index) {
            case 0: DouyinGlyphs.dyHome(canvas, paint, k, filled); break;
            case 1: DouyinGlyphs.dyFriends(canvas, paint, k, filled); break;
            case 2: DouyinGlyphs.dyPlus(canvas, k, filled); break;
            case 3: DouyinGlyphs.dyMsg(canvas, paint, k, filled); break;
            default: DouyinGlyphs.dyMine(canvas, paint, k, filled); break;
        }
        CACHE.put(key, bmp);
        return bmp;
    }
}
