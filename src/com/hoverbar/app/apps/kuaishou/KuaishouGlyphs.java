package com.hoverbar.app.apps.kuaishou;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * 快手中间「＋」：官方造型 —— 品牌橙（#FF4906，accent 同色）圆角块，
 * 中间白十字。原生那颗在底栏正中间（发布键），两态同形同色，
 * 靠原色显示（keepsCenterIcon 只管中间格），渲染层不许再着色。
 * 其余四格 Remix Icon A 套（用户选定，2026-12-16；精选 sparkling-2），线框/实心两态。
 * 24 网格：块 3–21（18×18）、圆角 5，十字圆头短棒居中。
 */
public final class KuaishouGlyphs {

    private KuaishouGlyphs() {}

    /** 选中（实心）填充快手橙 #FF4906（用户2026-12-20定）：Remix 路径只换填充色，
     * 形状/分辨率/alpha边缘全不动，清晰度与原图一致；未选中线框不走这里。 */
    private static Paint selectedOrangeFiller(Paint p) {
        Paint r = new Paint(p);
        r.setColor(0xFFFF4906);
        return KuaishouNativeGlyphs.filler(r);
    }

    /** 首页：Remix Icon home-5 线框/实心两态（用户选 A 套）。 */
    public static void ksHome(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(21.000f*k, 20.000f*k);
            q.cubicTo(21.000f*k, 20.552f*k, 20.552f*k, 21.000f*k, 20.000f*k, 21.000f*k);
            q.lineTo(4.000f*k, 21.000f*k);
            q.cubicTo(3.448f*k, 21.000f*k, 3.000f*k, 20.552f*k, 3.000f*k, 20.000f*k);
            q.lineTo(3.000f*k, 9.489f*k);
            q.cubicTo(3.000f*k, 9.180f*k, 3.142f*k, 8.889f*k, 3.386f*k, 8.700f*k);
            q.lineTo(11.386f*k, 2.477f*k);
            q.cubicTo(11.747f*k, 2.197f*k, 12.253f*k, 2.197f*k, 12.614f*k, 2.477f*k);
            q.lineTo(20.614f*k, 8.700f*k);
            q.cubicTo(20.858f*k, 8.889f*k, 21.000f*k, 9.180f*k, 21.000f*k, 9.489f*k);
            q.lineTo(21.000f*k, 20.000f*k);
            q.close();
            q.moveTo(11.000f*k, 13.000f*k);
            q.lineTo(11.000f*k, 19.000f*k);
            q.lineTo(13.000f*k, 19.000f*k);
            q.lineTo(13.000f*k, 13.000f*k);
            q.lineTo(11.000f*k, 13.000f*k);
            q.close();
        } else {
            q.moveTo(13.000f*k, 19.000f*k);
            q.lineTo(19.000f*k, 19.000f*k);
            q.lineTo(19.000f*k, 9.978f*k);
            q.lineTo(12.000f*k, 4.534f*k);
            q.lineTo(5.000f*k, 9.978f*k);
            q.lineTo(5.000f*k, 19.000f*k);
            q.lineTo(11.000f*k, 19.000f*k);
            q.lineTo(11.000f*k, 13.000f*k);
            q.lineTo(13.000f*k, 13.000f*k);
            q.lineTo(13.000f*k, 19.000f*k);
            q.close();
            q.moveTo(21.000f*k, 20.000f*k);
            q.cubicTo(21.000f*k, 20.552f*k, 20.552f*k, 21.000f*k, 20.000f*k, 21.000f*k);
            q.lineTo(4.000f*k, 21.000f*k);
            q.cubicTo(3.448f*k, 21.000f*k, 3.000f*k, 20.552f*k, 3.000f*k, 20.000f*k);
            q.lineTo(3.000f*k, 9.489f*k);
            q.cubicTo(3.000f*k, 9.180f*k, 3.142f*k, 8.889f*k, 3.386f*k, 8.700f*k);
            q.lineTo(11.386f*k, 2.477f*k);
            q.cubicTo(11.747f*k, 2.197f*k, 12.253f*k, 2.197f*k, 12.614f*k, 2.477f*k);
            q.lineTo(20.614f*k, 8.700f*k);
            q.cubicTo(20.858f*k, 8.889f*k, 21.000f*k, 9.180f*k, 21.000f*k, 9.489f*k);
            q.lineTo(21.000f*k, 20.000f*k);
            q.close();
        }
        c.drawPath(q, filled ? selectedOrangeFiller(p) : KuaishouNativeGlyphs.filler(p));
    }

    /** 精选：Remix Icon sparkling-2 线框/实心两态（用户选 A 套）。 */
    public static void ksFeatured(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(17.001f*k, 1.208f*k);
            q.lineTo(18.320f*k, 3.681f*k);
            q.lineTo(20.792f*k, 5.000f*k);
            q.lineTo(18.320f*k, 6.319f*k);
            q.lineTo(17.001f*k, 8.792f*k);
            q.lineTo(15.682f*k, 6.319f*k);
            q.lineTo(13.209f*k, 5.000f*k);
            q.lineTo(15.682f*k, 3.681f*k);
            q.lineTo(17.001f*k, 1.208f*k);
            q.close();
            q.moveTo(8.001f*k, 4.333f*k);
            q.lineTo(10.667f*k, 9.333f*k);
            q.lineTo(15.667f*k, 12.000f*k);
            q.lineTo(10.667f*k, 14.667f*k);
            q.lineTo(8.001f*k, 19.667f*k);
            q.lineTo(5.334f*k, 14.667f*k);
            q.lineTo(0.334f*k, 12.000f*k);
            q.lineTo(5.334f*k, 9.333f*k);
            q.lineTo(8.001f*k, 4.333f*k);
            q.close();
            q.moveTo(19.667f*k, 16.333f*k);
            q.lineTo(18.001f*k, 13.208f*k);
            q.lineTo(16.334f*k, 16.333f*k);
            q.lineTo(13.209f*k, 18.000f*k);
            q.lineTo(16.334f*k, 19.667f*k);
            q.lineTo(18.001f*k, 22.792f*k);
            q.lineTo(19.667f*k, 19.667f*k);
            q.lineTo(22.792f*k, 18.000f*k);
            q.lineTo(19.667f*k, 16.333f*k);
            q.close();
        } else {
            q.moveTo(17.001f*k, 1.208f*k);
            q.lineTo(18.320f*k, 3.681f*k);
            q.lineTo(20.792f*k, 5.000f*k);
            q.lineTo(18.320f*k, 6.319f*k);
            q.lineTo(17.001f*k, 8.792f*k);
            q.lineTo(15.682f*k, 6.319f*k);
            q.lineTo(13.209f*k, 5.000f*k);
            q.lineTo(15.682f*k, 3.681f*k);
            q.lineTo(17.001f*k, 1.208f*k);
            q.close();
            q.moveTo(10.667f*k, 9.333f*k);
            q.lineTo(15.667f*k, 12.000f*k);
            q.lineTo(10.667f*k, 14.667f*k);
            q.lineTo(8.001f*k, 19.667f*k);
            q.lineTo(5.334f*k, 14.667f*k);
            q.lineTo(0.334f*k, 12.000f*k);
            q.lineTo(5.334f*k, 9.333f*k);
            q.lineTo(8.001f*k, 4.333f*k);
            q.lineTo(10.667f*k, 9.333f*k);
            q.close();
            q.moveTo(11.417f*k, 12.000f*k);
            q.lineTo(9.189f*k, 10.812f*k);
            q.lineTo(8.001f*k, 8.583f*k);
            q.lineTo(6.812f*k, 10.812f*k);
            q.lineTo(4.584f*k, 12.000f*k);
            q.lineTo(6.812f*k, 13.188f*k);
            q.lineTo(8.001f*k, 15.417f*k);
            q.lineTo(9.189f*k, 13.188f*k);
            q.lineTo(11.417f*k, 12.000f*k);
            q.close();
            q.moveTo(19.667f*k, 16.333f*k);
            q.lineTo(18.001f*k, 13.208f*k);
            q.lineTo(16.334f*k, 16.333f*k);
            q.lineTo(13.209f*k, 18.000f*k);
            q.lineTo(16.334f*k, 19.667f*k);
            q.lineTo(18.001f*k, 22.792f*k);
            q.lineTo(19.667f*k, 19.667f*k);
            q.lineTo(22.792f*k, 18.000f*k);
            q.lineTo(19.667f*k, 16.333f*k);
            q.close();
        }
        c.drawPath(q, filled ? selectedOrangeFiller(p) : KuaishouNativeGlyphs.filler(p));
    }

    /** 消息：Remix Icon message-3 线框/实心两态（用户选 A 套）。 */
    public static void ksMsg(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(2.000f*k, 8.994f*k);
            q.cubicTo(2.000f*k, 5.683f*k, 4.677f*k, 3.000f*k, 8.001f*k, 3.000f*k);
            q.lineTo(15.999f*k, 3.000f*k);
            q.cubicTo(19.313f*k, 3.000f*k, 22.000f*k, 5.695f*k, 22.000f*k, 8.994f*k);
            q.lineTo(22.000f*k, 21.000f*k);
            q.lineTo(8.001f*k, 21.000f*k);
            q.cubicTo(4.687f*k, 21.000f*k, 2.000f*k, 18.305f*k, 2.000f*k, 15.006f*k);
            q.lineTo(2.000f*k, 8.994f*k);
            q.close();
            q.moveTo(14.000f*k, 11.000f*k);
            q.lineTo(14.000f*k, 13.000f*k);
            q.lineTo(16.000f*k, 13.000f*k);
            q.lineTo(16.000f*k, 11.000f*k);
            q.lineTo(14.000f*k, 11.000f*k);
            q.close();
            q.moveTo(8.000f*k, 11.000f*k);
            q.lineTo(8.000f*k, 13.000f*k);
            q.lineTo(10.000f*k, 13.000f*k);
            q.lineTo(10.000f*k, 11.000f*k);
            q.lineTo(8.000f*k, 11.000f*k);
            q.close();
        } else {
            q.moveTo(2.000f*k, 8.994f*k);
            q.cubicTo(2.000f*k, 5.683f*k, 4.677f*k, 3.000f*k, 8.001f*k, 3.000f*k);
            q.lineTo(15.999f*k, 3.000f*k);
            q.cubicTo(19.313f*k, 3.000f*k, 22.000f*k, 5.695f*k, 22.000f*k, 8.994f*k);
            q.lineTo(22.000f*k, 21.000f*k);
            q.lineTo(8.001f*k, 21.000f*k);
            q.cubicTo(4.687f*k, 21.000f*k, 2.000f*k, 18.305f*k, 2.000f*k, 15.006f*k);
            q.lineTo(2.000f*k, 8.994f*k);
            q.close();
            q.moveTo(20.000f*k, 19.000f*k);
            q.lineTo(20.000f*k, 8.994f*k);
            q.cubicTo(20.000f*k, 6.795f*k, 18.205f*k, 5.000f*k, 15.999f*k, 5.000f*k);
            q.lineTo(8.001f*k, 5.000f*k);
            q.cubicTo(5.785f*k, 5.000f*k, 4.000f*k, 6.785f*k, 4.000f*k, 8.994f*k);
            q.lineTo(4.000f*k, 15.006f*k);
            q.cubicTo(4.000f*k, 17.205f*k, 5.795f*k, 19.000f*k, 8.001f*k, 19.000f*k);
            q.lineTo(20.000f*k, 19.000f*k);
            q.close();
            q.moveTo(14.000f*k, 11.000f*k);
            q.lineTo(16.000f*k, 11.000f*k);
            q.lineTo(16.000f*k, 13.000f*k);
            q.lineTo(14.000f*k, 13.000f*k);
            q.lineTo(14.000f*k, 11.000f*k);
            q.close();
            q.moveTo(8.000f*k, 11.000f*k);
            q.lineTo(10.000f*k, 11.000f*k);
            q.lineTo(10.000f*k, 13.000f*k);
            q.lineTo(8.000f*k, 13.000f*k);
            q.lineTo(8.000f*k, 11.000f*k);
            q.close();
        }
        c.drawPath(q, filled ? selectedOrangeFiller(p) : KuaishouNativeGlyphs.filler(p));
    }

    /** 我：Remix Icon user-3 线框/实心两态（用户选 A 套）。 */
    public static void ksMine(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(20.000f*k, 22.000f*k);
            q.lineTo(4.000f*k, 22.000f*k);
            q.lineTo(4.000f*k, 20.000f*k);
            q.cubicTo(4.000f*k, 17.239f*k, 6.239f*k, 15.000f*k, 9.000f*k, 15.000f*k);
            q.lineTo(15.000f*k, 15.000f*k);
            q.cubicTo(17.761f*k, 15.000f*k, 20.000f*k, 17.239f*k, 20.000f*k, 20.000f*k);
            q.lineTo(20.000f*k, 22.000f*k);
            q.close();
            q.moveTo(12.000f*k, 13.000f*k);
            q.cubicTo(8.686f*k, 13.000f*k, 6.000f*k, 10.314f*k, 6.000f*k, 7.000f*k);
            q.cubicTo(6.000f*k, 3.686f*k, 8.686f*k, 1.000f*k, 12.000f*k, 1.000f*k);
            q.cubicTo(15.314f*k, 1.000f*k, 18.000f*k, 3.686f*k, 18.000f*k, 7.000f*k);
            q.cubicTo(18.000f*k, 10.314f*k, 15.314f*k, 13.000f*k, 12.000f*k, 13.000f*k);
            q.close();
        } else {
            q.moveTo(20.000f*k, 22.000f*k);
            q.lineTo(18.000f*k, 22.000f*k);
            q.lineTo(18.000f*k, 20.000f*k);
            q.cubicTo(18.000f*k, 18.343f*k, 16.657f*k, 17.000f*k, 15.000f*k, 17.000f*k);
            q.lineTo(9.000f*k, 17.000f*k);
            q.cubicTo(7.343f*k, 17.000f*k, 6.000f*k, 18.343f*k, 6.000f*k, 20.000f*k);
            q.lineTo(6.000f*k, 22.000f*k);
            q.lineTo(4.000f*k, 22.000f*k);
            q.lineTo(4.000f*k, 20.000f*k);
            q.cubicTo(4.000f*k, 17.239f*k, 6.239f*k, 15.000f*k, 9.000f*k, 15.000f*k);
            q.lineTo(15.000f*k, 15.000f*k);
            q.cubicTo(17.761f*k, 15.000f*k, 20.000f*k, 17.239f*k, 20.000f*k, 20.000f*k);
            q.lineTo(20.000f*k, 22.000f*k);
            q.close();
            q.moveTo(12.000f*k, 13.000f*k);
            q.cubicTo(8.686f*k, 13.000f*k, 6.000f*k, 10.314f*k, 6.000f*k, 7.000f*k);
            q.cubicTo(6.000f*k, 3.686f*k, 8.686f*k, 1.000f*k, 12.000f*k, 1.000f*k);
            q.cubicTo(15.314f*k, 1.000f*k, 18.000f*k, 3.686f*k, 18.000f*k, 7.000f*k);
            q.cubicTo(18.000f*k, 10.314f*k, 15.314f*k, 13.000f*k, 12.000f*k, 13.000f*k);
            q.close();
            q.moveTo(12.000f*k, 11.000f*k);
            q.cubicTo(14.209f*k, 11.000f*k, 16.000f*k, 9.209f*k, 16.000f*k, 7.000f*k);
            q.cubicTo(16.000f*k, 4.791f*k, 14.209f*k, 3.000f*k, 12.000f*k, 3.000f*k);
            q.cubicTo(9.791f*k, 3.000f*k, 8.000f*k, 4.791f*k, 8.000f*k, 7.000f*k);
            q.cubicTo(8.000f*k, 9.209f*k, 9.791f*k, 11.000f*k, 12.000f*k, 11.000f*k);
            q.close();
        }
        c.drawPath(q, filled ? selectedOrangeFiller(p) : KuaishouNativeGlyphs.filler(p));
    }

    public static void ksPlus(Canvas c, float k, boolean filled) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFF4906);
        p.setStyle(Paint.Style.FILL);
        Path path = new Path();
        path.addRoundRect(new RectF(1f * k, 1f * k, 23f * k, 23f * k),
                6f * k, 6f * k, Path.Direction.CW);
        c.drawPath(path, p);
        // 白十字：圆头短棒，中心即整形中心 (12, 12)。
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.6f * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(7f * k, 12f * k, 17f * k, 12f * k, p);
        c.drawLine(12f * k, 7f * k, 12f * k, 17f * k, p);
    }
}
