package com.aurora.dock;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;

/**
 * 共享图标字形库：多家共用的通用字形 + 各家 Glyphs 共用的笔刷。
 * 路径数据来源：Lucide（ISC）、GitHub Octicons（MIT）、Material Icons（Apache-2.0）、
 * 坐标统一到 24 网格，k 为缩放系数。
 * 线框版描边、实心版填充；细节线在实心版里挖掉，和原生两态一致。
 * 各家专属字形不在这里，放在 apps/<应用>/<应用>Glyphs.java。
 */
public final class NativeGlyphs {

    /** 通用描边宽（24 网格单位），各家 Glyphs 共用。 */
    public static final float STROKE = 1.9f;
    private NativeGlyphs() {}

    public static Paint filler(Paint src) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(src.getColor());
        return p;
    }

    public static Paint stroker(Paint src, float k) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(src.getColor());
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.1f * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private static Paint clearStroke(float k, float w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        return p;
    }

    private static Paint clearFill() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        return p;
    }

    static void home(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(15.00f * k, 21.00f * k);
        p0.lineTo(15.00f * k, 13.00f * k);
        p0.cubicTo(15.00f * k, 12.45f * k, 14.55f * k, 12.00f * k, 14.00f * k, 12.00f * k);
        p0.lineTo(10.00f * k, 12.00f * k);
        p0.cubicTo(9.45f * k, 12.00f * k, 9.00f * k, 12.45f * k, 9.00f * k, 13.00f * k);
        p0.lineTo(9.00f * k, 21.00f * k);
        Path p1 = new Path();
        p1.moveTo(3.00f * k, 10.00f * k);
        p1.cubicTo(3.00f * k, 9.41f * k, 3.26f * k, 8.85f * k, 3.71f * k, 8.47f * k);
        p1.lineTo(10.71f * k, 2.47f * k);
        p1.cubicTo(11.45f * k, 1.84f * k, 12.55f * k, 1.84f * k, 13.29f * k, 2.47f * k);
        p1.lineTo(20.29f * k, 8.47f * k);
        p1.cubicTo(20.74f * k, 8.85f * k, 21.00f * k, 9.41f * k, 21.00f * k, 10.00f * k);
        p1.lineTo(21.00f * k, 19.00f * k);
        p1.cubicTo(21.00f * k, 20.10f * k, 20.10f * k, 21.00f * k, 19.00f * k, 21.00f * k);
        p1.lineTo(5.00f * k, 21.00f * k);
        p1.cubicTo(3.90f * k, 21.00f * k, 3.00f * k, 20.10f * k, 3.00f * k, 19.00f * k);
        p1.close();
        if (filled) {
            c.drawPath(p1, filler(p));
            c.drawPath(p0, clearFill());
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p1, s);
            c.drawPath(p0, s);
        }
    }


    static void search(Canvas c, Paint p, float k, boolean filled) {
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
            c.drawPath(p0, filler(p));
            c.drawPath(p1, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
        }
    }

    static void bell(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(10.27f * k, 21.00f * k);
        p0.cubicTo(10.62f * k, 21.62f * k, 11.29f * k, 22.00f * k, 12.00f * k, 22.00f * k);
        p0.cubicTo(12.71f * k, 22.00f * k, 13.38f * k, 21.62f * k, 13.73f * k, 21.00f * k);
        Path p1 = new Path();
        p1.moveTo(3.26f * k, 15.33f * k);
        p1.cubicTo(3.00f * k, 15.62f * k, 2.93f * k, 16.04f * k, 3.09f * k, 16.40f * k);
        p1.cubicTo(3.25f * k, 16.77f * k, 3.60f * k, 17.00f * k, 4.00f * k, 17.00f * k);
        p1.lineTo(20.00f * k, 17.00f * k);
        p1.cubicTo(20.40f * k, 17.00f * k, 20.76f * k, 16.77f * k, 20.91f * k, 16.40f * k);
        p1.cubicTo(21.07f * k, 16.04f * k, 21.01f * k, 15.62f * k, 20.74f * k, 15.33f * k);
        p1.cubicTo(19.41f * k, 13.96f * k, 18.00f * k, 12.50f * k, 18.00f * k, 8.00f * k);
        p1.cubicTo(18.00f * k, 4.71f * k, 15.29f * k, 2.00f * k, 12.00f * k, 2.00f * k);
        p1.cubicTo(8.71f * k, 2.00f * k, 6.00f * k, 4.71f * k, 6.00f * k, 8.00f * k);
        p1.cubicTo(6.00f * k, 12.50f * k, 4.59f * k, 13.96f * k, 3.26f * k, 15.33f * k);
        if (filled) {
            c.drawPath(p0, filler(p));
            c.drawPath(p1, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
        }
    }

    static void person(Canvas c, Paint p, float k, boolean filled) {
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
            c.drawPath(p0, filler(p));
            c.drawPath(p1, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
        }
    }








    static void grid4(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(4.00f * k, 3.00f * k);
        p0.lineTo(9.00f * k, 3.00f * k);
        p0.cubicTo(9.55f * k, 3.00f * k, 10.00f * k, 3.45f * k, 10.00f * k, 4.00f * k);
        p0.lineTo(10.00f * k, 9.00f * k);
        p0.cubicTo(10.00f * k, 9.55f * k, 9.55f * k, 10.00f * k, 9.00f * k, 10.00f * k);
        p0.lineTo(4.00f * k, 10.00f * k);
        p0.cubicTo(3.45f * k, 10.00f * k, 3.00f * k, 9.55f * k, 3.00f * k, 9.00f * k);
        p0.lineTo(3.00f * k, 4.00f * k);
        p0.cubicTo(3.00f * k, 3.45f * k, 3.45f * k, 3.00f * k, 4.00f * k, 3.00f * k);
        p0.close();
        Path p1 = new Path();
        p1.moveTo(15.00f * k, 3.00f * k);
        p1.lineTo(20.00f * k, 3.00f * k);
        p1.cubicTo(20.55f * k, 3.00f * k, 21.00f * k, 3.45f * k, 21.00f * k, 4.00f * k);
        p1.lineTo(21.00f * k, 9.00f * k);
        p1.cubicTo(21.00f * k, 9.55f * k, 20.55f * k, 10.00f * k, 20.00f * k, 10.00f * k);
        p1.lineTo(15.00f * k, 10.00f * k);
        p1.cubicTo(14.45f * k, 10.00f * k, 14.00f * k, 9.55f * k, 14.00f * k, 9.00f * k);
        p1.lineTo(14.00f * k, 4.00f * k);
        p1.cubicTo(14.00f * k, 3.45f * k, 14.45f * k, 3.00f * k, 15.00f * k, 3.00f * k);
        p1.close();
        Path p2 = new Path();
        p2.moveTo(15.00f * k, 14.00f * k);
        p2.lineTo(20.00f * k, 14.00f * k);
        p2.cubicTo(20.55f * k, 14.00f * k, 21.00f * k, 14.45f * k, 21.00f * k, 15.00f * k);
        p2.lineTo(21.00f * k, 20.00f * k);
        p2.cubicTo(21.00f * k, 20.55f * k, 20.55f * k, 21.00f * k, 20.00f * k, 21.00f * k);
        p2.lineTo(15.00f * k, 21.00f * k);
        p2.cubicTo(14.45f * k, 21.00f * k, 14.00f * k, 20.55f * k, 14.00f * k, 20.00f * k);
        p2.lineTo(14.00f * k, 15.00f * k);
        p2.cubicTo(14.00f * k, 14.45f * k, 14.45f * k, 14.00f * k, 15.00f * k, 14.00f * k);
        p2.close();
        Path p3 = new Path();
        p3.moveTo(4.00f * k, 14.00f * k);
        p3.lineTo(9.00f * k, 14.00f * k);
        p3.cubicTo(9.55f * k, 14.00f * k, 10.00f * k, 14.45f * k, 10.00f * k, 15.00f * k);
        p3.lineTo(10.00f * k, 20.00f * k);
        p3.cubicTo(10.00f * k, 20.55f * k, 9.55f * k, 21.00f * k, 9.00f * k, 21.00f * k);
        p3.lineTo(4.00f * k, 21.00f * k);
        p3.cubicTo(3.45f * k, 21.00f * k, 3.00f * k, 20.55f * k, 3.00f * k, 20.00f * k);
        p3.lineTo(3.00f * k, 15.00f * k);
        p3.cubicTo(3.00f * k, 14.45f * k, 3.45f * k, 14.00f * k, 4.00f * k, 14.00f * k);
        p3.close();
        if (filled) {
            c.drawPath(p0, filler(p));
            c.drawPath(p1, filler(p));
            c.drawPath(p2, filler(p));
            c.drawPath(p3, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
            c.drawPath(p2, s);
            c.drawPath(p3, s);
        }
    }


    static void game(Canvas c, Paint p, float k, boolean filled) {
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
            c.drawPath(g, filler(p));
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
            Paint s = stroker(p, k);
            c.drawPath(l0, s);
            c.drawPath(l1, s);
            c.drawPath(l2, s);
            c.drawPath(l3, s);
            c.drawPath(l4, s);
        }
    }





    // ---- 共享笔刷（自 HostIcons 迁入，各家 Glyphs 共用） ----

    public static Paint stroker(float k) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(STROKE * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }


    public static Paint filler() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    public static void cutFace(Canvas c, Path path) {
        if (path == null) return;
        Paint cl = clear();
        cl.setStyle(Paint.Style.FILL);
        c.drawPath(path, cl);
    }

    public static void cutEdge(Canvas c, float k, Path path) {
        if (path == null) return;
        Paint cl = clear();
        cl.setStyle(Paint.Style.STROKE);
        cl.setStrokeWidth(STROKE * k);
        c.drawPath(path, cl);
    }

    public static void part(Canvas c, float k, boolean filled, Path path) {
        if (path == null) return;
        c.drawPath(path, filled ? filler() : stroker(k));
    }


    public static Paint clear() {
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        clear.setStrokeCap(Paint.Cap.ROUND);
        clear.setStrokeJoin(Paint.Join.ROUND);
        return clear;
    }

    public static Paint dotPaint(Paint src) {
        Paint d = new Paint(src);
        d.setStyle(Paint.Style.FILL);
        return d;
    }

}
