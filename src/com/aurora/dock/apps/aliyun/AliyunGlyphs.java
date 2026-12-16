package com.aurora.dock.apps.aliyun;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import com.aurora.dock.NativeGlyphs;

/**
 * aliyun 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class AliyunGlyphs {


    public static void folder(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(20.00f * k, 20.00f * k);
        p0.cubicTo(21.10f * k, 20.00f * k, 22.00f * k, 19.10f * k, 22.00f * k, 18.00f * k);
        p0.lineTo(22.00f * k, 8.00f * k);
        p0.cubicTo(22.00f * k, 6.90f * k, 21.10f * k, 6.00f * k, 20.00f * k, 6.00f * k);
        p0.lineTo(12.10f * k, 6.00f * k);
        p0.cubicTo(11.42f * k, 6.01f * k, 10.78f * k, 5.67f * k, 10.41f * k, 5.10f * k);
        p0.lineTo(9.60f * k, 3.90f * k);
        p0.cubicTo(9.23f * k, 3.34f * k, 8.60f * k, 3.00f * k, 7.93f * k, 3.00f * k);
        p0.lineTo(4.00f * k, 3.00f * k);
        p0.cubicTo(2.90f * k, 3.00f * k, 2.00f * k, 3.90f * k, 2.00f * k, 5.00f * k);
        p0.lineTo(2.00f * k, 18.00f * k);
        p0.cubicTo(2.00f * k, 19.10f * k, 2.90f * k, 20.00f * k, 4.00f * k, 20.00f * k);
        p0.close();
        if (filled) {
            c.drawPath(p0, NativeGlyphs.filler(p));
        } else {
            Paint s = NativeGlyphs.stroker(p, k);
            c.drawPath(p0, s);
        }
    }

    public static void photo(Canvas c, Paint p, float k, boolean filled) {
        Path frame = new Path();
        frame.addRoundRect(new RectF(3.2f * k, 4.6f * k, 20.8f * k, 19.4f * k),
                2.6f * k, 2.6f * k, Path.Direction.CW);
        NativeGlyphs.part(c, k, filled, frame);
        Path hill = new Path();
        hill.moveTo(5.4f * k, 17.4f * k);
        hill.lineTo(10.0f * k, 11.6f * k);
        hill.lineTo(13.4f * k, 15.4f * k);
        hill.lineTo(15.6f * k, 13.0f * k);
        hill.lineTo(18.6f * k, 17.4f * k);
        if (filled) {
            NativeGlyphs.cutFace(c, hill);
        } else {
            c.drawPath(hill, p);
        }
        Path sun = new Path();
        sun.addCircle(15.8f * k, 8.6f * k, 1.5f * k, Path.Direction.CW);
        if (filled) NativeGlyphs.cutFace(c, sun); else c.drawPath(sun, p);
    }

    private AliyunGlyphs() {
    }
}
