package com.aurora.dock.apps.googleplay;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import com.aurora.dock.NativeGlyphs;

/**
 * googleplay 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class GooglePlayGlyphs {


    public static void plGrid(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(5.200f * k, 3.000f * k);
            g.lineTo(8.800f * k, 3.000f * k);
            g.quadTo(11.000f * k, 3.000f * k, 11.000f * k, 5.200f * k);
            g.lineTo(11.000f * k, 8.800f * k);
            g.quadTo(11.000f * k, 11.000f * k, 8.800f * k, 11.000f * k);
            g.lineTo(5.200f * k, 11.000f * k);
            g.quadTo(3.000f * k, 11.000f * k, 3.000f * k, 8.800f * k);
            g.lineTo(3.000f * k, 5.200f * k);
            g.quadTo(3.000f * k, 3.000f * k, 5.200f * k, 3.000f * k);
            g.close();
            g.moveTo(15.200f * k, 3.000f * k);
            g.lineTo(18.800f * k, 3.000f * k);
            g.quadTo(21.000f * k, 3.000f * k, 21.000f * k, 5.200f * k);
            g.lineTo(21.000f * k, 8.800f * k);
            g.quadTo(21.000f * k, 11.000f * k, 18.800f * k, 11.000f * k);
            g.lineTo(15.200f * k, 11.000f * k);
            g.quadTo(13.000f * k, 11.000f * k, 13.000f * k, 8.800f * k);
            g.lineTo(13.000f * k, 5.200f * k);
            g.quadTo(13.000f * k, 3.000f * k, 15.200f * k, 3.000f * k);
            g.close();
            g.moveTo(5.200f * k, 13.000f * k);
            g.lineTo(8.800f * k, 13.000f * k);
            g.quadTo(11.000f * k, 13.000f * k, 11.000f * k, 15.200f * k);
            g.lineTo(11.000f * k, 18.800f * k);
            g.quadTo(11.000f * k, 21.000f * k, 8.800f * k, 21.000f * k);
            g.lineTo(5.200f * k, 21.000f * k);
            g.quadTo(3.000f * k, 21.000f * k, 3.000f * k, 18.800f * k);
            g.lineTo(3.000f * k, 15.200f * k);
            g.quadTo(3.000f * k, 13.000f * k, 5.200f * k, 13.000f * k);
            g.close();
            g.moveTo(15.200f * k, 13.000f * k);
            g.lineTo(18.800f * k, 13.000f * k);
            g.quadTo(21.000f * k, 13.000f * k, 21.000f * k, 15.200f * k);
            g.lineTo(21.000f * k, 18.800f * k);
            g.quadTo(21.000f * k, 21.000f * k, 18.800f * k, 21.000f * k);
            g.lineTo(15.200f * k, 21.000f * k);
            g.quadTo(13.000f * k, 21.000f * k, 13.000f * k, 18.800f * k);
            g.lineTo(13.000f * k, 15.200f * k);
            g.quadTo(13.000f * k, 13.000f * k, 15.200f * k, 13.000f * k);
            g.close();
        } else {
            g.moveTo(5.200f * k, 3.000f * k);
            g.lineTo(8.800f * k, 3.000f * k);
            g.quadTo(11.000f * k, 3.000f * k, 11.000f * k, 5.200f * k);
            g.lineTo(11.000f * k, 8.800f * k);
            g.quadTo(11.000f * k, 11.000f * k, 8.800f * k, 11.000f * k);
            g.lineTo(5.200f * k, 11.000f * k);
            g.quadTo(3.000f * k, 11.000f * k, 3.000f * k, 8.800f * k);
            g.lineTo(3.000f * k, 5.200f * k);
            g.quadTo(3.000f * k, 3.000f * k, 5.200f * k, 3.000f * k);
            g.close();
            g.moveTo(6.000f * k, 4.900f * k);
            g.lineTo(8.000f * k, 4.900f * k);
            g.quadTo(9.100f * k, 4.900f * k, 9.100f * k, 6.000f * k);
            g.lineTo(9.100f * k, 8.000f * k);
            g.quadTo(9.100f * k, 9.100f * k, 8.000f * k, 9.100f * k);
            g.lineTo(6.000f * k, 9.100f * k);
            g.quadTo(4.900f * k, 9.100f * k, 4.900f * k, 8.000f * k);
            g.lineTo(4.900f * k, 6.000f * k);
            g.quadTo(4.900f * k, 4.900f * k, 6.000f * k, 4.900f * k);
            g.close();
            g.moveTo(15.200f * k, 3.000f * k);
            g.lineTo(18.800f * k, 3.000f * k);
            g.quadTo(21.000f * k, 3.000f * k, 21.000f * k, 5.200f * k);
            g.lineTo(21.000f * k, 8.800f * k);
            g.quadTo(21.000f * k, 11.000f * k, 18.800f * k, 11.000f * k);
            g.lineTo(15.200f * k, 11.000f * k);
            g.quadTo(13.000f * k, 11.000f * k, 13.000f * k, 8.800f * k);
            g.lineTo(13.000f * k, 5.200f * k);
            g.quadTo(13.000f * k, 3.000f * k, 15.200f * k, 3.000f * k);
            g.close();
            g.moveTo(16.000f * k, 4.900f * k);
            g.lineTo(18.000f * k, 4.900f * k);
            g.quadTo(19.100f * k, 4.900f * k, 19.100f * k, 6.000f * k);
            g.lineTo(19.100f * k, 8.000f * k);
            g.quadTo(19.100f * k, 9.100f * k, 18.000f * k, 9.100f * k);
            g.lineTo(16.000f * k, 9.100f * k);
            g.quadTo(14.900f * k, 9.100f * k, 14.900f * k, 8.000f * k);
            g.lineTo(14.900f * k, 6.000f * k);
            g.quadTo(14.900f * k, 4.900f * k, 16.000f * k, 4.900f * k);
            g.close();
            g.moveTo(5.200f * k, 13.000f * k);
            g.lineTo(8.800f * k, 13.000f * k);
            g.quadTo(11.000f * k, 13.000f * k, 11.000f * k, 15.200f * k);
            g.lineTo(11.000f * k, 18.800f * k);
            g.quadTo(11.000f * k, 21.000f * k, 8.800f * k, 21.000f * k);
            g.lineTo(5.200f * k, 21.000f * k);
            g.quadTo(3.000f * k, 21.000f * k, 3.000f * k, 18.800f * k);
            g.lineTo(3.000f * k, 15.200f * k);
            g.quadTo(3.000f * k, 13.000f * k, 5.200f * k, 13.000f * k);
            g.close();
            g.moveTo(6.000f * k, 14.900f * k);
            g.lineTo(8.000f * k, 14.900f * k);
            g.quadTo(9.100f * k, 14.900f * k, 9.100f * k, 16.000f * k);
            g.lineTo(9.100f * k, 18.000f * k);
            g.quadTo(9.100f * k, 19.100f * k, 8.000f * k, 19.100f * k);
            g.lineTo(6.000f * k, 19.100f * k);
            g.quadTo(4.900f * k, 19.100f * k, 4.900f * k, 18.000f * k);
            g.lineTo(4.900f * k, 16.000f * k);
            g.quadTo(4.900f * k, 14.900f * k, 6.000f * k, 14.900f * k);
            g.close();
            g.moveTo(15.200f * k, 13.000f * k);
            g.lineTo(18.800f * k, 13.000f * k);
            g.quadTo(21.000f * k, 13.000f * k, 21.000f * k, 15.200f * k);
            g.lineTo(21.000f * k, 18.800f * k);
            g.quadTo(21.000f * k, 21.000f * k, 18.800f * k, 21.000f * k);
            g.lineTo(15.200f * k, 21.000f * k);
            g.quadTo(13.000f * k, 21.000f * k, 13.000f * k, 18.800f * k);
            g.lineTo(13.000f * k, 15.200f * k);
            g.quadTo(13.000f * k, 13.000f * k, 15.200f * k, 13.000f * k);
            g.close();
            g.moveTo(16.000f * k, 14.900f * k);
            g.lineTo(18.000f * k, 14.900f * k);
            g.quadTo(19.100f * k, 14.900f * k, 19.100f * k, 16.000f * k);
            g.lineTo(19.100f * k, 18.000f * k);
            g.quadTo(19.100f * k, 19.100f * k, 18.000f * k, 19.100f * k);
            g.lineTo(16.000f * k, 19.100f * k);
            g.quadTo(14.900f * k, 19.100f * k, 14.900f * k, 18.000f * k);
            g.lineTo(14.900f * k, 16.000f * k);
            g.quadTo(14.900f * k, 14.900f * k, 16.000f * k, 14.900f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }

    private GooglePlayGlyphs() {
    }

    public static void plGame(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        g.moveTo(0.00f * k, 0.00f * k);
        g.lineTo(24.00f * k, 0.00f * k);
        g.lineTo(24.00f * k, 24.00f * k);
        g.lineTo(0.00f * k, 24.00f * k);
        g.close();
        g.moveTo(21.58f * k, 16.09f * k);
        g.lineTo(20.49f * k, 8.43f * k);
        g.cubicTo(20.21f * k, 6.46f * k, 18.52f * k, 5.00f * k, 16.53f * k, 5.00f * k);
        g.lineTo(7.47f * k, 5.00f * k);
        g.cubicTo(5.48f * k, 5.00f * k, 3.79f * k, 6.46f * k, 3.51f * k, 8.43f * k);
        g.lineTo(2.42f * k, 16.09f * k);
        g.cubicTo(2.20f * k, 17.63f * k, 3.39f * k, 19.00f * k, 4.94f * k, 19.00f * k);
        g.lineTo(4.94f * k, 19.00f * k);
        g.cubicTo(5.62f * k, 19.00f * k, 6.26f * k, 18.73f * k, 6.74f * k, 18.25f * k);
        g.lineTo(9.00f * k, 16.00f * k);
        g.lineTo(15.00f * k, 16.00f * k);
        g.lineTo(17.25f * k, 18.25f * k);
        g.cubicTo(17.73f * k, 18.73f * k, 18.38f * k, 19.00f * k, 19.05f * k, 19.00f * k);
        g.lineTo(19.05f * k, 19.00f * k);
        g.cubicTo(20.61f * k, 19.00f * k, 21.80f * k, 17.63f * k, 21.58f * k, 16.09f * k);
        g.close();
        g.moveTo(11.00f * k, 11.00f * k);
        g.lineTo(9.00f * k, 11.00f * k);
        g.lineTo(9.00f * k, 13.00f * k);
        g.lineTo(8.00f * k, 13.00f * k);
        g.lineTo(8.00f * k, 11.00f * k);
        g.lineTo(6.00f * k, 11.00f * k);
        g.lineTo(6.00f * k, 10.00f * k);
        g.lineTo(8.00f * k, 10.00f * k);
        g.lineTo(8.00f * k, 8.00f * k);
        g.lineTo(9.00f * k, 8.00f * k);
        g.lineTo(9.00f * k, 10.00f * k);
        g.lineTo(11.00f * k, 10.00f * k);
        g.lineTo(11.00f * k, 11.00f * k);
        g.close();
        g.moveTo(15.00f * k, 10.00f * k);
        g.cubicTo(14.45f * k, 10.00f * k, 14.00f * k, 9.55f * k, 14.00f * k, 9.00f * k);
        g.cubicTo(14.00f * k, 8.45f * k, 14.45f * k, 8.00f * k, 15.00f * k, 8.00f * k);
        g.cubicTo(15.55f * k, 8.00f * k, 16.00f * k, 8.45f * k, 16.00f * k, 9.00f * k);
        g.cubicTo(16.00f * k, 9.55f * k, 15.55f * k, 10.00f * k, 15.00f * k, 10.00f * k);
        g.close();
        g.moveTo(17.00f * k, 13.00f * k);
        g.cubicTo(16.45f * k, 13.00f * k, 16.00f * k, 12.55f * k, 16.00f * k, 12.00f * k);
        g.cubicTo(16.00f * k, 11.45f * k, 16.45f * k, 11.00f * k, 17.00f * k, 11.00f * k);
        g.cubicTo(17.55f * k, 11.00f * k, 18.00f * k, 11.45f * k, 18.00f * k, 12.00f * k);
        g.cubicTo(18.00f * k, 12.55f * k, 17.55f * k, 13.00f * k, 17.00f * k, 13.00f * k);
        g.close();
        if (filled) {
            c.drawPath(g, NativeGlyphs.filler(p));
        } else {
            Path l0 = new Path();
            l0.moveTo(6.00f * k, 11.00f * k);
            l0.lineTo(10.00f * k, 11.00f * k);
            Path l1 = new Path();
            l1.moveTo(8.00f * k, 9.00f * k);
            l1.lineTo(8.00f * k, 13.00f * k);
            Path l2 = new Path();
            l2.moveTo(15.00f * k, 12.00f * k);
            l2.lineTo(15.01f * k, 12.00f * k);
            Path l3 = new Path();
            l3.moveTo(18.00f * k, 10.00f * k);
            l3.lineTo(18.01f * k, 10.00f * k);
            Path l4 = new Path();
            l4.moveTo(17.32f * k, 5.00f * k);
            l4.lineTo(6.68f * k, 5.00f * k);
            l4.cubicTo(4.64f * k, 5.00f * k, 2.91f * k, 6.56f * k, 2.70f * k, 8.59f * k);
            l4.lineTo(2.68f * k, 8.74f * k);
            l4.cubicTo(2.60f * k, 9.42f * k, 2.00f * k, 14.46f * k, 2.00f * k, 16.00f * k);
            l4.cubicTo(2.00f * k, 17.65f * k, 3.35f * k, 19.00f * k, 5.00f * k, 19.00f * k);
            l4.cubicTo(6.00f * k, 19.00f * k, 6.50f * k, 18.50f * k, 7.00f * k, 18.00f * k);
            l4.lineTo(8.41f * k, 16.59f * k);
            l4.cubicTo(8.79f * k, 16.21f * k, 9.30f * k, 16.00f * k, 9.83f * k, 16.00f * k);
            l4.lineTo(14.17f * k, 16.00f * k);
            l4.cubicTo(14.70f * k, 16.00f * k, 15.21f * k, 16.21f * k, 15.59f * k, 16.59f * k);
            l4.lineTo(17.00f * k, 18.00f * k);
            l4.cubicTo(17.50f * k, 18.50f * k, 18.00f * k, 19.00f * k, 19.00f * k, 19.00f * k);
            l4.cubicTo(20.65f * k, 19.00f * k, 22.00f * k, 17.65f * k, 22.00f * k, 16.00f * k);
            l4.cubicTo(22.00f * k, 14.46f * k, 21.40f * k, 9.42f * k, 21.32f * k, 8.74f * k);
            l4.quadTo(21.30f * k, 8.67f * k, 21.30f * k, 8.59f * k);
            l4.cubicTo(21.09f * k, 6.56f * k, 19.36f * k, 5.00f * k, 17.32f * k, 5.00f * k);
            Paint s = NativeGlyphs.stroker(p, k);
            c.drawPath(l0, s);
            c.drawPath(l1, s);
            c.drawPath(l2, s);
            c.drawPath(l3, s);
            c.drawPath(l4, s);
        }
    }
    public static void plSearch(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(21.00f * k, 21.00f * k);
        p0.lineTo(16.66f * k, 16.66f * k);
        Path p1 = new Path();
        p1.moveTo(3.00f * k, 11.00f * k);
        p1.cubicTo(3.00f * k, 6.61f * k, 6.61f * k, 3.00f * k, 11.00f * k, 3.00f * k);
        p1.cubicTo(15.39f * k, 3.00f * k, 19.00f * k, 6.61f * k, 19.00f * k, 11.00f * k);
        p1.cubicTo(19.00f * k, 15.39f * k, 15.39f * k, 19.00f * k, 11.00f * k, 19.00f * k);
        p1.cubicTo(6.61f * k, 19.00f * k, 3.00f * k, 15.39f * k, 3.00f * k, 11.00f * k);
        p1.close();
        if (filled) {
            c.drawPath(p0, NativeGlyphs.filler(p));
            c.drawPath(p1, NativeGlyphs.filler(p));
        } else {
            Paint s = NativeGlyphs.stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
        }
    }
    public static void plPerson(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(7.00f * k, 8.00f * k);
        p0.cubicTo(7.00f * k, 5.26f * k, 9.26f * k, 3.00f * k, 12.00f * k, 3.00f * k);
        p0.cubicTo(14.74f * k, 3.00f * k, 17.00f * k, 5.26f * k, 17.00f * k, 8.00f * k);
        p0.cubicTo(17.00f * k, 10.74f * k, 14.74f * k, 13.00f * k, 12.00f * k, 13.00f * k);
        p0.cubicTo(9.26f * k, 13.00f * k, 7.00f * k, 10.74f * k, 7.00f * k, 8.00f * k);
        p0.close();
        Path p1 = new Path();
        p1.moveTo(20.00f * k, 21.00f * k);
        p1.cubicTo(20.00f * k, 16.61f * k, 16.39f * k, 13.00f * k, 12.00f * k, 13.00f * k);
        p1.cubicTo(7.61f * k, 13.00f * k, 4.00f * k, 16.61f * k, 4.00f * k, 21.00f * k);
        if (filled) {
            c.drawPath(p0, NativeGlyphs.filler(p));
            c.drawPath(p1, NativeGlyphs.filler(p));
        } else {
            Paint s = NativeGlyphs.stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
        }
    }

    /** 图书（地区变体格）：Material book 轮廓（圆角书身 + 书脊线）。 */
    public static void plBook(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        g.moveTo(6.00f * k, 3.00f * k);
        g.lineTo(18.00f * k, 3.00f * k);
        g.quadTo(20.00f * k, 3.00f * k, 20.00f * k, 5.00f * k);
        g.lineTo(20.00f * k, 19.00f * k);
        g.quadTo(20.00f * k, 21.00f * k, 18.00f * k, 21.00f * k);
        g.lineTo(6.00f * k, 21.00f * k);
        g.quadTo(4.00f * k, 21.00f * k, 4.00f * k, 19.00f * k);
        g.lineTo(4.00f * k, 5.00f * k);
        g.quadTo(4.00f * k, 3.00f * k, 6.00f * k, 3.00f * k);
        g.close();
        if (filled) {
            g.moveTo(7.60f * k, 5.20f * k);
            g.lineTo(17.80f * k, 5.20f * k);
            g.lineTo(17.80f * k, 18.80f * k);
            g.lineTo(7.60f * k, 18.80f * k);
            g.close();
            c.drawPath(g, NativeGlyphs.filler(p));
        } else {
            Path spine = new Path();
            spine.moveTo(7.60f * k, 3.00f * k);
            spine.lineTo(7.60f * k, 21.00f * k);
            Paint s = NativeGlyphs.stroker(p, k);
            c.drawPath(g, s);
            c.drawPath(spine, s);
        }
    }
}
