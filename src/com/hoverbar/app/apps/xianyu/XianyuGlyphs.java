package com.hoverbar.app.apps.xianyu;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * xianyu 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class XianyuGlyphs {

    public static void city(Canvas c, float k, boolean filled) {
        Path pin = new Path();
        pin.moveTo(12f * k, 3.2f * k);
        pin.cubicTo(8.05f * k, 3.2f * k, 5.0f * k, 6.2f * k, 5.0f * k, 9.95f * k);
        pin.cubicTo(5.0f * k, 14.3f * k, 9.5f * k, 18.75f * k, 11.3f * k, 20.35f * k);
        pin.cubicTo(11.72f * k, 20.73f * k, 12.28f * k, 20.73f * k, 12.7f * k, 20.35f * k);
        pin.cubicTo(14.5f * k, 18.75f * k, 19.0f * k, 14.3f * k, 19.0f * k, 9.95f * k);
        pin.cubicTo(19.0f * k, 6.2f * k, 15.95f * k, 3.2f * k, 12f * k, 3.2f * k);
        pin.close();
        if (filled) {
            c.drawPath(pin, XianyuNativeGlyphs.filler());
            Paint cl = XianyuNativeGlyphs.clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawCircle(12f * k, 9.9f * k, 2.4f * k, cl);
        } else {
            Paint s = XianyuNativeGlyphs.stroker(k);
            c.drawPath(pin, s);
            // 原生那颗中心是实心点，不是小圆圈。
            c.drawCircle(12f * k, 9.9f * k, 2.15f * k, XianyuNativeGlyphs.filler());
        }
    }

    public static void sell(Canvas c, float k, boolean filled) {
        xySell(c, null, k, filled);
    }

    public static void xyHome(Canvas c, float k, boolean filled) {
        XianyuOfficialBitmaps.draw(c, null, k, 0, filled);
    }

    public static void bubble(Canvas c, float k, boolean filled) {
        Path body = new Path();
        RectF box = new RectF(4.9f * k, 4.3f * k, 19.1f * k, 15.9f * k);
        float r = 3.6f * k;
        body.addRoundRect(box, r, r, Path.Direction.CW);
        Path tail = new Path();
        tail.moveTo(8.6f * k, 14.6f * k);
        tail.lineTo(6.3f * k, 18.9f * k);
        tail.lineTo(11.4f * k, 15.4f * k);
        tail.close();
        // 尾巴并进气泡，避免描边在接缝处留下一道内部线。
        body.op(tail, Path.Op.UNION);
        if (filled) {
            c.drawPath(body, XianyuNativeGlyphs.filler());
            Paint cl = XianyuNativeGlyphs.clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawCircle(9.55f * k, 10.1f * k, 1.0f * k, cl);
            c.drawCircle(14.45f * k, 10.1f * k, 1.0f * k, cl);
        } else {
            Paint s = XianyuNativeGlyphs.stroker(k);
            c.drawPath(body, s);
            c.drawCircle(9.55f * k, 10.1f * k, 1.0f * k, XianyuNativeGlyphs.filler());
            c.drawCircle(14.45f * k, 10.1f * k, 1.0f * k, XianyuNativeGlyphs.filler());
        }
    }


    public static void face(Canvas c, float k, boolean filled) {
        if (filled) {
            c.drawCircle(12f * k, 12f * k, 8.7f * k, XianyuNativeGlyphs.filler());
            Paint cl = XianyuNativeGlyphs.clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.9f * k);
            cl.setStrokeCap(Paint.Cap.ROUND);
            Path smile = new Path();
            smile.moveTo(8.6f * k, 11.2f * k);
            smile.quadTo(12f * k, 14.6f * k, 15.4f * k, 11.2f * k);
            c.drawPath(smile, cl);
        } else {
            Paint s = XianyuNativeGlyphs.stroker(k);
            c.drawCircle(12f * k, 12f * k, 8.7f * k, s);
            Path smile = new Path();
            smile.moveTo(8.6f * k, 11.2f * k);
            smile.quadTo(12f * k, 14.6f * k, 15.4f * k, 11.2f * k);
            c.drawPath(smile, s);
        }
    }

    // 闲鱼官方位图原图（ic_tabbar_* PNG，用户2026-12-19定四格换官方位图、中间卖闲置不换）
    public static void xyHome(Canvas c, Paint p, float k, boolean filled) {
        XianyuOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    public static void xyCity(Canvas c, Paint p, float k, boolean filled) {
        XianyuOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    // 下方黑字路径由该官方 PNG 的 alpha 轮廓追踪转出（画布映射到黄圆外接框），非手绘。
    public static void xySell(Canvas c, Paint p, float k, boolean filled) {
        Paint disc = new Paint(p);
        disc.setStyle(Paint.Style.FILL);
        disc.setColor(0xFFFFE60F);
        c.drawCircle(12f*k, 12f*k, 10.8f*k, disc);
        Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
        q.moveTo(10.26f*k, 14.62f*k);
        q.lineTo(10.17f*k, 14.99f*k);
        q.lineTo(10.41f*k, 15.45f*k);
        q.lineTo(11.60f*k, 15.97f*k);
        q.lineTo(12.64f*k, 16.64f*k);
        q.lineTo(13.01f*k, 16.64f*k);
        q.lineTo(13.34f*k, 16.36f*k);
        q.lineTo(13.49f*k, 15.69f*k);
        q.lineTo(13.43f*k, 15.54f*k);
        q.lineTo(12.95f*k, 15.14f*k);
        q.lineTo(11.97f*k, 14.65f*k);
        q.lineTo(10.99f*k, 14.32f*k);
        q.lineTo(10.63f*k, 14.35f*k);
        q.close();
        q.moveTo(15.05f*k, 13.19f*k);
        q.lineTo(14.87f*k, 13.59f*k);
        q.lineTo(14.99f*k, 13.92f*k);
        q.lineTo(16.00f*k, 13.98f*k);
        q.lineTo(16.06f*k, 14.11f*k);
        q.lineTo(14.81f*k, 14.17f*k);
        q.lineTo(14.65f*k, 14.29f*k);
        q.lineTo(14.65f*k, 14.41f*k);
        q.lineTo(15.97f*k, 14.47f*k);
        q.lineTo(16.03f*k, 14.59f*k);
        q.lineTo(15.20f*k, 14.65f*k);
        q.lineTo(15.02f*k, 14.81f*k);
        q.lineTo(14.78f*k, 16.15f*k);
        q.lineTo(14.68f*k, 16.27f*k);
        q.lineTo(14.32f*k, 16.30f*k);
        q.lineTo(14.26f*k, 16.55f*k);
        q.lineTo(17.43f*k, 16.64f*k);
        q.lineTo(17.64f*k, 16.58f*k);
        q.lineTo(17.67f*k, 16.33f*k);
        q.lineTo(17.28f*k, 16.21f*k);
        q.lineTo(17.40f*k, 14.75f*k);
        q.lineTo(17.19f*k, 14.62f*k);
        q.lineTo(16.48f*k, 14.62f*k);
        q.lineTo(16.42f*k, 14.53f*k);
        q.lineTo(17.89f*k, 14.44f*k);
        q.lineTo(17.95f*k, 14.26f*k);
        q.lineTo(17.83f*k, 14.17f*k);
        q.lineTo(16.70f*k, 14.14f*k);
        q.lineTo(16.67f*k, 14.04f*k);
        q.lineTo(17.71f*k, 13.92f*k);
        q.lineTo(17.92f*k, 13.59f*k);
        q.lineTo(17.92f*k, 13.22f*k);
        q.lineTo(17.43f*k, 13.10f*k);
        q.lineTo(15.54f*k, 13.10f*k);
        q.close();
        q.moveTo(15.20f*k, 16.15f*k);
        q.lineTo(16.73f*k, 16.09f*k);
        q.lineTo(16.79f*k, 16.18f*k);
        q.lineTo(16.61f*k, 16.27f*k);
        q.lineTo(15.36f*k, 16.27f*k);
        q.close();
        q.moveTo(15.23f*k, 15.78f*k);
        q.lineTo(15.42f*k, 15.69f*k);
        q.lineTo(16.73f*k, 15.69f*k);
        q.lineTo(16.91f*k, 15.78f*k);
        q.close();
        q.moveTo(15.36f*k, 15.39f*k);
        q.lineTo(16.85f*k, 15.33f*k);
        q.lineTo(16.94f*k, 15.42f*k);
        q.lineTo(15.45f*k, 15.48f*k);
        q.close();
        q.moveTo(15.45f*k, 14.93f*k);
        q.lineTo(16.97f*k, 14.87f*k);
        q.lineTo(17.00f*k, 14.99f*k);
        q.lineTo(15.54f*k, 15.05f*k);
        q.close();
        q.moveTo(17.06f*k, 13.49f*k);
        q.lineTo(17.16f*k, 13.40f*k);
        q.lineTo(17.40f*k, 13.40f*k);
        q.lineTo(17.49f*k, 13.56f*k);
        q.lineTo(17.40f*k, 13.65f*k);
        q.lineTo(17.13f*k, 13.65f*k);
        q.close();
        q.moveTo(16.18f*k, 13.49f*k);
        q.lineTo(16.27f*k, 13.40f*k);
        q.lineTo(16.55f*k, 13.40f*k);
        q.lineTo(16.64f*k, 13.56f*k);
        q.lineTo(16.55f*k, 13.65f*k);
        q.lineTo(16.27f*k, 13.65f*k);
        q.close();
        q.moveTo(15.39f*k, 13.49f*k);
        q.lineTo(15.75f*k, 13.40f*k);
        q.lineTo(15.81f*k, 13.56f*k);
        q.lineTo(15.72f*k, 13.65f*k);
        q.lineTo(15.48f*k, 13.65f*k);
        q.close();
        q.moveTo(14.17f*k, 13.16f*k);
        q.lineTo(13.80f*k, 12.85f*k);
        q.lineTo(11.15f*k, 12.79f*k);
        q.lineTo(11.18f*k, 12.37f*k);
        q.lineTo(11.60f*k, 10.78f*k);
        q.lineTo(11.57f*k, 10.26f*k);
        q.lineTo(11.33f*k, 10.08f*k);
        q.lineTo(10.66f*k, 10.20f*k);
        q.lineTo(10.38f*k, 10.54f*k);
        q.lineTo(9.99f*k, 12.24f*k);
        q.lineTo(9.80f*k, 12.73f*k);
        q.lineTo(9.65f*k, 12.85f*k);
        q.lineTo(7.88f*k, 12.82f*k);
        q.lineTo(7.88f*k, 12.70f*k);
        q.lineTo(8.19f*k, 12.34f*k);
        q.lineTo(8.19f*k, 11.85f*k);
        q.lineTo(7.33f*k, 10.99f*k);
        q.lineTo(6.69f*k, 10.96f*k);
        q.lineTo(6.39f*k, 11.27f*k);
        q.lineTo(6.33f*k, 11.66f*k);
        q.lineTo(7.18f*k, 12.52f*k);
        q.lineTo(7.33f*k, 12.79f*k);
        q.lineTo(5.50f*k, 12.88f*k);
        q.lineTo(5.14f*k, 13.34f*k);
        q.lineTo(5.11f*k, 13.65f*k);
        q.lineTo(5.20f*k, 13.86f*k);
        q.lineTo(5.50f*k, 14.07f*k);
        q.lineTo(8.71f*k, 14.07f*k);
        q.lineTo(8.77f*k, 14.20f*k);
        q.lineTo(7.30f*k, 15.05f*k);
        q.lineTo(5.29f*k, 15.57f*k);
        q.lineTo(5.11f*k, 15.81f*k);
        q.lineTo(5.11f*k, 16.64f*k);
        q.lineTo(5.29f*k, 16.73f*k);
        q.lineTo(6.23f*k, 16.67f*k);
        q.lineTo(8.43f*k, 15.81f*k);
        q.lineTo(9.28f*k, 15.29f*k);
        q.lineTo(10.51f*k, 14.07f*k);
        q.lineTo(13.65f*k, 14.04f*k);
        q.lineTo(13.92f*k, 13.86f*k);
        q.lineTo(14.14f*k, 13.56f*k);
        q.close();
        q.moveTo(18.62f*k, 9.04f*k);
        q.lineTo(18.50f*k, 8.95f*k);
        q.lineTo(17.03f*k, 8.92f*k);
        q.lineTo(16.76f*k, 9.10f*k);
        q.lineTo(16.85f*k, 9.32f*k);
        q.lineTo(18.13f*k, 9.35f*k);
        q.lineTo(18.25f*k, 9.44f*k);
        q.lineTo(18.10f*k, 10.60f*k);
        q.lineTo(17.89f*k, 11.24f*k);
        q.lineTo(17.46f*k, 10.72f*k);
        q.lineTo(17.19f*k, 10.72f*k);
        q.lineTo(17.16f*k, 10.51f*k);
        q.lineTo(17.28f*k, 10.41f*k);
        q.lineTo(17.86f*k, 10.41f*k);
        q.lineTo(17.95f*k, 10.32f*k);
        q.lineTo(17.95f*k, 10.11f*k);
        q.lineTo(17.71f*k, 9.99f*k);
        q.lineTo(17.31f*k, 9.99f*k);
        q.lineTo(17.25f*k, 9.56f*k);
        q.lineTo(17.06f*k, 9.53f*k);
        q.lineTo(16.73f*k, 9.99f*k);
        q.lineTo(16.21f*k, 9.99f*k);
        q.lineTo(16.03f*k, 10.11f*k);
        q.lineTo(16.00f*k, 10.38f*k);
        q.lineTo(16.48f*k, 10.41f*k);
        q.lineTo(16.64f*k, 10.60f*k);
        q.lineTo(15.75f*k, 11.42f*k);
        q.lineTo(15.66f*k, 11.18f*k);
        q.lineTo(15.91f*k, 9.65f*k);
        q.lineTo(15.57f*k, 9.62f*k);
        q.lineTo(15.26f*k, 10.90f*k);
        q.lineTo(15.11f*k, 12.34f*k);
        q.lineTo(15.42f*k, 12.34f*k);
        q.lineTo(15.66f*k, 11.69f*k);
        q.lineTo(15.94f*k, 11.76f*k);
        q.lineTo(16.48f*k, 11.30f*k);
        q.lineTo(16.58f*k, 11.39f*k);
        q.lineTo(16.48f*k, 12.12f*k);
        q.lineTo(16.85f*k, 12.12f*k);
        q.lineTo(17.13f*k, 10.99f*k);
        q.lineTo(17.52f*k, 11.57f*k);
        q.lineTo(17.83f*k, 11.54f*k);
        q.lineTo(17.89f*k, 11.63f*k);
        q.lineTo(17.83f*k, 11.94f*k);
        q.lineTo(17.43f*k, 12.09f*k);
        q.lineTo(17.43f*k, 12.37f*k);
        q.lineTo(18.07f*k, 12.37f*k);
        q.lineTo(18.22f*k, 12.18f*k);
        q.lineTo(18.62f*k, 9.86f*k);
        q.close();
        q.moveTo(16.06f*k, 8.77f*k);
        q.lineTo(15.94f*k, 8.89f*k);
        q.lineTo(15.94f*k, 9.13f*k);
        q.lineTo(16.18f*k, 9.47f*k);
        q.lineTo(16.33f*k, 9.47f*k);
        q.lineTo(16.45f*k, 9.35f*k);
        q.lineTo(16.45f*k, 9.10f*k);
        q.lineTo(16.18f*k, 8.77f*k);
        q.close();
        q.moveTo(6.84f*k, 7.12f*k);
        q.lineTo(6.75f*k, 7.67f*k);
        q.lineTo(7.00f*k, 7.97f*k);
        q.lineTo(9.83f*k, 8.00f*k);
        q.lineTo(9.93f*k, 8.09f*k);
        q.lineTo(9.77f*k, 8.61f*k);
        q.lineTo(6.51f*k, 8.61f*k);
        q.lineTo(6.14f*k, 8.80f*k);
        q.lineTo(5.99f*k, 9.07f*k);
        q.lineTo(5.96f*k, 9.50f*k);
        q.lineTo(6.17f*k, 9.71f*k);
        q.lineTo(7.91f*k, 9.74f*k);
        q.lineTo(7.97f*k, 9.80f*k);
        q.lineTo(7.67f*k, 10.17f*k);
        q.lineTo(7.61f*k, 10.51f*k);
        q.lineTo(8.58f*k, 11.48f*k);
        q.lineTo(8.92f*k, 11.54f*k);
        q.lineTo(9.16f*k, 11.45f*k);
        q.lineTo(9.53f*k, 10.99f*k);
        q.lineTo(9.53f*k, 10.75f*k);
        q.lineTo(8.58f*k, 9.80f*k);
        q.lineTo(8.61f*k, 9.74f*k);
        q.lineTo(13.01f*k, 9.77f*k);
        q.lineTo(13.10f*k, 9.99f*k);
        q.lineTo(12.58f*k, 11.08f*k);
        q.lineTo(12.73f*k, 11.36f*k);
        q.lineTo(13.07f*k, 11.48f*k);
        q.lineTo(13.43f*k, 11.45f*k);
        q.lineTo(13.62f*k, 11.33f*k);
        q.lineTo(14.14f*k, 10.66f*k);
        q.lineTo(14.65f*k, 9.44f*k);
        q.lineTo(14.56f*k, 8.83f*k);
        q.lineTo(14.35f*k, 8.71f*k);
        q.lineTo(13.80f*k, 8.61f*k);
        q.lineTo(11.24f*k, 8.61f*k);
        q.lineTo(11.15f*k, 8.52f*k);
        q.lineTo(11.18f*k, 8.13f*k);
        q.lineTo(11.27f*k, 8.00f*k);
        q.lineTo(14.11f*k, 7.94f*k);
        q.lineTo(14.47f*k, 7.42f*k);
        q.lineTo(14.47f*k, 7.15f*k);
        q.lineTo(14.23f*k, 6.91f*k);
        q.lineTo(11.51f*k, 6.84f*k);
        q.lineTo(11.42f*k, 6.75f*k);
        q.lineTo(11.39f*k, 6.17f*k);
        q.lineTo(11.12f*k, 5.99f*k);
        q.lineTo(10.78f*k, 5.96f*k);
        q.lineTo(10.26f*k, 6.23f*k);
        q.lineTo(10.14f*k, 6.72f*k);
        q.lineTo(9.99f*k, 6.87f*k);
        q.lineTo(7.42f*k, 6.84f*k);
        q.close();
        Paint t = new Paint(p);
        t.setStyle(Paint.Style.FILL);
        t.setColor(0xFF000000);
        c.drawPath(q, t);
    }

    public static void xyMsg(Canvas c, Paint p, float k, boolean filled) {
        XianyuOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    public static void xyMine(Canvas c, Paint p, float k, boolean filled) {
        XianyuOfficialBitmaps.draw(c, p, k, 3, filled);
    }


    private XianyuGlyphs() {
    }
}
