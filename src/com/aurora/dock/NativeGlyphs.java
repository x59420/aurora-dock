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
 * Simple Icons 的 Spotify 标志（CC0）。坐标统一到 24 网格，k 为缩放系数。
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

    static void homeSoft(Canvas c, Paint p, float k, boolean filled) {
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
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p1, s);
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

    static void heart(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(2.00f * k, 9.50f * k);
        p0.cubicTo(2.00f * k, 7.23f * k, 3.41f * k, 5.18f * k, 5.53f * k, 4.36f * k);
        p0.cubicTo(7.65f * k, 3.55f * k, 10.07f * k, 4.13f * k, 11.59f * k, 5.82f * k);
        p0.cubicTo(11.70f * k, 5.94f * k, 11.85f * k, 6.00f * k, 12.00f * k, 6.00f * k);
        p0.cubicTo(12.15f * k, 6.00f * k, 12.30f * k, 5.94f * k, 12.41f * k, 5.82f * k);
        p0.cubicTo(13.92f * k, 4.12f * k, 16.35f * k, 3.53f * k, 18.47f * k, 4.35f * k);
        p0.cubicTo(20.60f * k, 5.16f * k, 22.01f * k, 7.22f * k, 22.00f * k, 9.50f * k);
        p0.cubicTo(22.00f * k, 11.79f * k, 20.50f * k, 13.50f * k, 19.00f * k, 15.00f * k);
        p0.lineTo(13.51f * k, 20.31f * k);
        p0.cubicTo(13.13f * k, 20.75f * k, 12.59f * k, 21.00f * k, 12.01f * k, 21.00f * k);
        p0.cubicTo(11.44f * k, 21.00f * k, 10.89f * k, 20.76f * k, 10.51f * k, 20.33f * k);
        p0.lineTo(5.00f * k, 15.00f * k);
        p0.cubicTo(3.50f * k, 13.50f * k, 2.00f * k, 11.80f * k, 2.00f * k, 9.50f * k);
        if (filled) {
            c.drawPath(p0, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
        }
    }

    static void send(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(10.03f * k, 15.76f * k);
        p0.cubicTo(9.73f * k, 14.92f * k, 9.07f * k, 14.26f * k, 8.23f * k, 13.96f * k);
        p0.lineTo(2.52f * k, 11.88f * k);
        p0.cubicTo(2.18f * k, 11.69f * k, 1.98f * k, 11.33f * k, 2.00f * k, 10.95f * k);
        p0.cubicTo(2.03f * k, 10.57f * k, 2.27f * k, 10.23f * k, 2.62f * k, 10.08f * k);
        p0.lineTo(19.62f * k, 3.08f * k);
        p0.cubicTo(19.99f * k, 2.93f * k, 20.42f * k, 3.02f * k, 20.70f * k, 3.30f * k);
        p0.cubicTo(20.98f * k, 3.58f * k, 21.07f * k, 4.01f * k, 20.92f * k, 4.38f * k);
        p0.lineTo(13.92f * k, 21.38f * k);
        p0.cubicTo(13.76f * k, 21.76f * k, 13.39f * k, 22.00f * k, 12.98f * k, 21.99f * k);
        p0.cubicTo(12.57f * k, 21.98f * k, 12.20f * k, 21.72f * k, 12.06f * k, 21.34f * k);
        p0.close();
        Path p1 = new Path();
        p1.moveTo(20.70f * k, 3.30f * k);
        p1.lineTo(9.34f * k, 14.66f * k);
        if (filled) {
            c.drawPath(p0, filler(p));
            c.drawPath(p1, clearStroke(k, 2.1f));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
        }
    }

    static void plusPlain(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(5.00f * k, 12.00f * k);
        p0.lineTo(19.00f * k, 12.00f * k);
        Path p1 = new Path();
        p1.moveTo(12.00f * k, 5.00f * k);
        p1.lineTo(12.00f * k, 19.00f * k);
        if (filled) {
            c.drawPath(p0, clearStroke(k, 2.1f));
            c.drawPath(p1, clearStroke(k, 2.1f));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
        }
    }

    static void bulb(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(15.00f * k, 14.00f * k);
        p0.cubicTo(15.20f * k, 13.00f * k, 15.70f * k, 12.30f * k, 16.50f * k, 11.50f * k);
        p0.cubicTo(17.50f * k, 10.60f * k, 18.00f * k, 9.30f * k, 18.00f * k, 8.00f * k);
        p0.cubicTo(18.00f * k, 4.71f * k, 15.29f * k, 2.00f * k, 12.00f * k, 2.00f * k);
        p0.cubicTo(8.71f * k, 2.00f * k, 6.00f * k, 4.71f * k, 6.00f * k, 8.00f * k);
        p0.cubicTo(6.00f * k, 9.00f * k, 6.20f * k, 10.20f * k, 7.50f * k, 11.50f * k);
        p0.cubicTo(8.20f * k, 12.20f * k, 8.80f * k, 13.00f * k, 9.00f * k, 14.00f * k);
        Path p1 = new Path();
        p1.moveTo(9.00f * k, 18.00f * k);
        p1.lineTo(15.00f * k, 18.00f * k);
        Path p2 = new Path();
        p2.moveTo(10.00f * k, 22.00f * k);
        p2.lineTo(14.00f * k, 22.00f * k);
        if (filled) {
            c.drawPath(p0, filler(p));
            c.drawPath(p1, clearStroke(k, 2.1f));
            c.drawPath(p2, clearStroke(k, 2.1f));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
            c.drawPath(p2, s);
        }
    }

    static void checkbox(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(21.00f * k, 10.66f * k);
        p0.lineTo(21.00f * k, 19.00f * k);
        p0.cubicTo(21.00f * k, 20.10f * k, 20.10f * k, 21.00f * k, 19.00f * k, 21.00f * k);
        p0.lineTo(5.00f * k, 21.00f * k);
        p0.cubicTo(3.90f * k, 21.00f * k, 3.00f * k, 20.10f * k, 3.00f * k, 19.00f * k);
        p0.lineTo(3.00f * k, 5.00f * k);
        p0.cubicTo(3.00f * k, 3.90f * k, 3.90f * k, 3.00f * k, 5.00f * k, 3.00f * k);
        p0.lineTo(17.34f * k, 3.00f * k);
        Path p1 = new Path();
        p1.moveTo(9.00f * k, 11.00f * k);
        p1.lineTo(12.00f * k, 14.00f * k);
        p1.lineTo(22.00f * k, 4.00f * k);
        if (filled) {
            c.drawPath(p1, filler(p));
            c.drawPath(p0, clearStroke(k, 2.1f));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p1, s);
            c.drawPath(p0, s);
        }
    }

    static void feed(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(15.00f * k, 2.00f * k);
        p0.lineTo(11.00f * k, 2.00f * k);
        p0.cubicTo(9.90f * k, 2.00f * k, 9.00f * k, 2.90f * k, 9.00f * k, 4.00f * k);
        p0.lineTo(9.00f * k, 15.00f * k);
        p0.cubicTo(9.00f * k, 16.10f * k, 9.90f * k, 17.00f * k, 11.00f * k, 17.00f * k);
        p0.lineTo(19.00f * k, 17.00f * k);
        p0.cubicTo(20.10f * k, 17.00f * k, 21.00f * k, 16.10f * k, 21.00f * k, 15.00f * k);
        p0.lineTo(21.00f * k, 8.00f * k);
        Path p1 = new Path();
        p1.moveTo(16.71f * k, 2.71f * k);
        p1.cubicTo(16.25f * k, 2.25f * k, 15.64f * k, 2.00f * k, 15.00f * k, 2.00f * k);
        p1.lineTo(15.00f * k, 7.00f * k);
        p1.cubicTo(15.00f * k, 7.55f * k, 15.45f * k, 8.00f * k, 16.00f * k, 8.00f * k);
        p1.lineTo(21.00f * k, 8.00f * k);
        p1.cubicTo(21.00f * k, 7.36f * k, 20.75f * k, 6.75f * k, 20.29f * k, 6.29f * k);
        p1.close();
        Path p2 = new Path();
        p2.moveTo(5.00f * k, 7.00f * k);
        p2.cubicTo(3.90f * k, 7.00f * k, 3.00f * k, 7.90f * k, 3.00f * k, 9.00f * k);
        p2.lineTo(3.00f * k, 20.00f * k);
        p2.cubicTo(3.00f * k, 21.10f * k, 3.90f * k, 22.00f * k, 5.00f * k, 22.00f * k);
        p2.lineTo(13.00f * k, 22.00f * k);
        p2.cubicTo(13.71f * k, 22.00f * k, 14.38f * k, 21.62f * k, 14.73f * k, 21.00f * k);
        if (filled) {
            c.drawPath(p0, filler(p));
            c.drawPath(p1, filler(p));
            c.drawPath(p2, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
            c.drawPath(p1, s);
            c.drawPath(p2, s);
        }
    }

    static void chatPlain(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(2.99f * k, 16.34f * k);
        p0.cubicTo(3.14f * k, 16.71f * k, 3.17f * k, 17.12f * k, 3.09f * k, 17.51f * k);
        p0.lineTo(2.02f * k, 20.80f * k);
        p0.cubicTo(1.95f * k, 21.14f * k, 2.06f * k, 21.49f * k, 2.31f * k, 21.73f * k);
        p0.cubicTo(2.57f * k, 21.96f * k, 2.92f * k, 22.06f * k, 3.26f * k, 21.97f * k);
        p0.lineTo(6.67f * k, 20.97f * k);
        p0.cubicTo(7.04f * k, 20.90f * k, 7.42f * k, 20.93f * k, 7.77f * k, 21.06f * k);
        p0.cubicTo(12.16f * k, 23.11f * k, 17.44f * k, 21.69f * k, 20.21f * k, 17.71f * k);
        p0.cubicTo(22.98f * k, 13.74f * k, 22.48f * k, 8.29f * k, 19.03f * k, 4.89f * k);
        p0.cubicTo(15.58f * k, 1.48f * k, 10.13f * k, 1.05f * k, 6.19f * k, 3.86f * k);
        p0.cubicTo(2.24f * k, 6.68f * k, 0.89f * k, 11.98f * k, 2.99f * k, 16.34f * k);
        if (filled) {
            c.drawPath(p0, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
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

    static void cloud(Canvas c, Paint p, float k, boolean filled) {
        Path p0 = new Path();
        p0.moveTo(17.50f * k, 19.00f * k);
        p0.lineTo(9.00f * k, 19.00f * k);
        p0.cubicTo(5.41f * k, 19.00f * k, 2.38f * k, 16.24f * k, 2.03f * k, 12.67f * k);
        p0.cubicTo(1.69f * k, 9.10f * k, 4.14f * k, 5.82f * k, 7.66f * k, 5.13f * k);
        p0.cubicTo(11.18f * k, 4.44f * k, 14.69f * k, 6.56f * k, 15.71f * k, 10.00f * k);
        p0.lineTo(17.50f * k, 10.00f * k);
        p0.cubicTo(19.97f * k, 10.00f * k, 22.00f * k, 12.03f * k, 22.00f * k, 14.50f * k);
        p0.cubicTo(22.00f * k, 16.97f * k, 19.97f * k, 19.00f * k, 17.50f * k, 19.00f * k);
        if (filled) {
            c.drawPath(p0, filler(p));
        } else {
            Paint s = stroker(p, k);
            c.drawPath(p0, s);
        }
            // Dots 云朵里面的两道小弧（闭眼）。
        Path eyes = new Path();
        eyes.moveTo(8.20f * k, 12.80f * k);
        eyes.quadTo(9.50f * k, 10.60f * k, 10.80f * k, 12.80f * k);
        eyes.moveTo(13.40f * k, 12.80f * k);
        eyes.quadTo(14.70f * k, 10.60f * k, 16.00f * k, 12.80f * k);
        if (filled) {
            c.drawPath(eyes, clearStroke(k, 1.7f));
        } else {
            c.drawPath(eyes, stroker(p, k));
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

    static void photoStack(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        g.moveTo(0.00f * k, 0.00f * k);
        g.lineTo(24.00f * k, 0.00f * k);
        g.lineTo(24.00f * k, 24.00f * k);
        g.lineTo(0.00f * k, 24.00f * k);
        g.close();
        g.moveTo(22.00f * k, 16.00f * k);
        g.lineTo(22.00f * k, 4.00f * k);
        g.cubicTo(22.00f * k, 2.90f * k, 21.10f * k, 2.00f * k, 20.00f * k, 2.00f * k);
        g.lineTo(8.00f * k, 2.00f * k);
        g.cubicTo(6.90f * k, 2.00f * k, 6.00f * k, 2.90f * k, 6.00f * k, 4.00f * k);
        g.lineTo(6.00f * k, 16.00f * k);
        g.cubicTo(6.00f * k, 17.10f * k, 6.90f * k, 18.00f * k, 8.00f * k, 18.00f * k);
        g.lineTo(20.00f * k, 18.00f * k);
        g.cubicTo(21.10f * k, 18.00f * k, 22.00f * k, 17.10f * k, 22.00f * k, 16.00f * k);
        g.close();
        g.moveTo(11.00f * k, 12.00f * k);
        g.lineTo(13.03f * k, 14.71f * k);
        g.lineTo(16.00f * k, 11.00f * k);
        g.lineTo(20.00f * k, 16.00f * k);
        g.lineTo(8.00f * k, 16.00f * k);
        g.lineTo(11.00f * k, 12.00f * k);
        g.close();
        g.moveTo(2.00f * k, 6.00f * k);
        g.lineTo(2.00f * k, 20.00f * k);
        g.cubicTo(2.00f * k, 21.10f * k, 2.90f * k, 22.00f * k, 4.00f * k, 22.00f * k);
        g.lineTo(18.00f * k, 22.00f * k);
        g.lineTo(18.00f * k, 20.00f * k);
        g.lineTo(4.00f * k, 20.00f * k);
        g.lineTo(4.00f * k, 6.00f * k);
        g.lineTo(2.00f * k, 6.00f * k);
        g.close();
        if (filled) {
            c.drawPath(g, filler(p));
        } else {
            Path l0 = new Path();
            l0.moveTo(22.00f * k, 11.00f * k);
            l0.lineTo(20.70f * k, 9.70f * k);
            l0.cubicTo(20.25f * k, 9.25f * k, 19.64f * k, 8.99f * k, 19.00f * k, 8.99f * k);
            l0.cubicTo(18.36f * k, 8.99f * k, 17.75f * k, 9.25f * k, 17.30f * k, 9.70f * k);
            l0.lineTo(11.00f * k, 16.00f * k);
            Path l1 = new Path();
            l1.moveTo(4.00f * k, 8.00f * k);
            l1.cubicTo(2.90f * k, 8.00f * k, 2.00f * k, 8.90f * k, 2.00f * k, 10.00f * k);
            l1.lineTo(2.00f * k, 20.00f * k);
            l1.cubicTo(2.00f * k, 21.10f * k, 2.90f * k, 22.00f * k, 4.00f * k, 22.00f * k);
            l1.lineTo(14.00f * k, 22.00f * k);
            l1.cubicTo(15.10f * k, 22.00f * k, 16.00f * k, 21.10f * k, 16.00f * k, 20.00f * k);
            Path l2 = new Path();
            l2.moveTo(12.00f * k, 7.00f * k);
            l2.cubicTo(12.00f * k, 6.45f * k, 12.45f * k, 6.00f * k, 13.00f * k, 6.00f * k);
            l2.cubicTo(13.55f * k, 6.00f * k, 14.00f * k, 6.45f * k, 14.00f * k, 7.00f * k);
            l2.cubicTo(14.00f * k, 7.55f * k, 13.55f * k, 8.00f * k, 13.00f * k, 8.00f * k);
            l2.cubicTo(12.45f * k, 8.00f * k, 12.00f * k, 7.55f * k, 12.00f * k, 7.00f * k);
            l2.close();
            Path l3 = new Path();
            l3.moveTo(10.00f * k, 2.00f * k);
            l3.lineTo(20.00f * k, 2.00f * k);
            l3.cubicTo(21.10f * k, 2.00f * k, 22.00f * k, 2.90f * k, 22.00f * k, 4.00f * k);
            l3.lineTo(22.00f * k, 14.00f * k);
            l3.cubicTo(22.00f * k, 15.10f * k, 21.10f * k, 16.00f * k, 20.00f * k, 16.00f * k);
            l3.lineTo(10.00f * k, 16.00f * k);
            l3.cubicTo(8.90f * k, 16.00f * k, 8.00f * k, 15.10f * k, 8.00f * k, 14.00f * k);
            l3.lineTo(8.00f * k, 4.00f * k);
            l3.cubicTo(8.00f * k, 2.90f * k, 8.90f * k, 2.00f * k, 10.00f * k, 2.00f * k);
            l3.close();
            Paint s = stroker(p, k);
            c.drawPath(l0, s);
            c.drawPath(l1, s);
            c.drawPath(l2, s);
            c.drawPath(l3, s);
        }
    }

    static void musicNote(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        g.moveTo(12.00f * k, 0.00f * k);
        g.cubicTo(5.40f * k, 0.00f * k, 0.00f * k, 5.40f * k, 0.00f * k, 12.00f * k);
        g.cubicTo(0.00f * k, 18.60f * k, 5.40f * k, 24.00f * k, 12.00f * k, 24.00f * k);
        g.cubicTo(18.60f * k, 24.00f * k, 24.00f * k, 18.60f * k, 24.00f * k, 12.00f * k);
        g.cubicTo(24.00f * k, 5.40f * k, 18.66f * k, 0.00f * k, 12.00f * k, 0.00f * k);
        g.close();
        g.moveTo(17.52f * k, 17.34f * k);
        g.cubicTo(17.28f * k, 17.70f * k, 16.86f * k, 17.82f * k, 16.50f * k, 17.58f * k);
        g.cubicTo(13.68f * k, 15.84f * k, 10.14f * k, 15.48f * k, 5.94f * k, 16.44f * k);
        g.cubicTo(5.52f * k, 16.56f * k, 5.16f * k, 16.26f * k, 5.04f * k, 15.90f * k);
        g.cubicTo(4.92f * k, 15.48f * k, 5.22f * k, 15.12f * k, 5.58f * k, 15.00f * k);
        g.cubicTo(10.14f * k, 13.98f * k, 14.10f * k, 14.40f * k, 17.22f * k, 16.32f * k);
        g.cubicTo(17.64f * k, 16.50f * k, 17.70f * k, 16.98f * k, 17.52f * k, 17.34f * k);
        g.close();
        g.moveTo(18.96f * k, 14.04f * k);
        g.cubicTo(18.66f * k, 14.46f * k, 18.12f * k, 14.64f * k, 17.70f * k, 14.34f * k);
        g.cubicTo(14.46f * k, 12.36f * k, 9.54f * k, 11.76f * k, 5.76f * k, 12.96f * k);
        g.cubicTo(5.28f * k, 13.08f * k, 4.74f * k, 12.84f * k, 4.62f * k, 12.36f * k);
        g.cubicTo(4.50f * k, 11.88f * k, 4.74f * k, 11.34f * k, 5.22f * k, 11.22f * k);
        g.cubicTo(9.60f * k, 9.90f * k, 15.00f * k, 10.56f * k, 18.72f * k, 12.84f * k);
        g.cubicTo(19.08f * k, 13.02f * k, 19.26f * k, 13.62f * k, 18.96f * k, 14.04f * k);
        g.close();
        g.moveTo(19.08f * k, 10.68f * k);
        g.cubicTo(15.24f * k, 8.40f * k, 8.82f * k, 8.16f * k, 5.16f * k, 9.30f * k);
        g.cubicTo(4.56f * k, 9.48f * k, 3.96f * k, 9.12f * k, 3.78f * k, 8.58f * k);
        g.cubicTo(3.60f * k, 7.98f * k, 3.96f * k, 7.38f * k, 4.50f * k, 7.20f * k);
        g.cubicTo(8.76f * k, 5.94f * k, 15.78f * k, 6.18f * k, 20.22f * k, 8.82f * k);
        g.cubicTo(20.76f * k, 9.12f * k, 20.94f * k, 9.84f * k, 20.64f * k, 10.38f * k);
        g.cubicTo(20.34f * k, 10.80f * k, 19.62f * k, 10.98f * k, 19.08f * k, 10.68f * k);
        g.close();
        c.drawPath(g, filler(p));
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
