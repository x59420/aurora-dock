package com.hoverbar.app.apps.douyin;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * 抖音中间「＋」：官方造型 —— 白色圆角块，左后青色、右后红色错位影，
 * 中间黑十字（品牌双色 #25F4EE / #FE2C55，红色已在官方包资源表核实）。
 * 原生那颗是宽形（宽约 1.4×高），不是方块也不是圆；两态同形同色，
 * 靠原色显示（keepsCenterIcon 只管中间格），渲染层不许再着色。
 * 其余四格 Remix Icon A 套（用户选定，2026-12-16），线框/实心两态。
 * 24 网格：整形宽 21（1.5–22.5）、高 15（4.5–19.5），三块同尺寸横向错开 2.2。
 */
public final class DouyinGlyphs {

    private DouyinGlyphs() {}

    /** 选中（实心）填充抖音红 #FE2C55（用户2026-12-20同意改红色）：Remix 路径只换填充色，
     * 形状/分辨率/alpha边缘全不动，清晰度与原图一致；未选中线框不走这里，中间＋不变。 */
    private static Paint selectedRedFiller(Paint p) {
        Paint r = new Paint(p);
        r.setColor(0xFFFE2C55);
        return filler(r);
    }

    /** 首页：Remix Icon home-5 线框/实心两态（用户选 A 套）。 */
    public static void dyHome(Canvas c, Paint p, float k, boolean filled) {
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
        c.drawPath(q, filled ? selectedRedFiller(p) : filler(p));
    }

    /** 朋友：Remix Icon group 线框/实心两态（用户选 A 套）。 */
    public static void dyFriends(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(2.000f*k, 22.000f*k);
            q.cubicTo(2.000f*k, 17.582f*k, 5.582f*k, 14.000f*k, 10.000f*k, 14.000f*k);
            q.cubicTo(14.418f*k, 14.000f*k, 18.000f*k, 17.582f*k, 18.000f*k, 22.000f*k);
            q.lineTo(2.000f*k, 22.000f*k);
            q.close();
            q.moveTo(10.000f*k, 13.000f*k);
            q.cubicTo(6.685f*k, 13.000f*k, 4.000f*k, 10.315f*k, 4.000f*k, 7.000f*k);
            q.cubicTo(4.000f*k, 3.685f*k, 6.685f*k, 1.000f*k, 10.000f*k, 1.000f*k);
            q.cubicTo(13.315f*k, 1.000f*k, 16.000f*k, 3.685f*k, 16.000f*k, 7.000f*k);
            q.cubicTo(16.000f*k, 10.315f*k, 13.315f*k, 13.000f*k, 10.000f*k, 13.000f*k);
            q.close();
            q.moveTo(17.363f*k, 15.233f*k);
            q.cubicTo(20.448f*k, 16.022f*k, 22.768f*k, 18.724f*k, 22.984f*k, 22.000f*k);
            q.lineTo(20.000f*k, 22.000f*k);
            q.cubicTo(20.000f*k, 19.390f*k, 19.000f*k, 17.014f*k, 17.363f*k, 15.233f*k);
            q.close();
            q.moveTo(15.340f*k, 12.957f*k);
            q.cubicTo(16.973f*k, 11.492f*k, 18.000f*k, 9.366f*k, 18.000f*k, 7.000f*k);
            q.cubicTo(18.000f*k, 5.583f*k, 17.631f*k, 4.251f*k, 16.985f*k, 3.097f*k);
            q.cubicTo(19.275f*k, 3.554f*k, 21.000f*k, 5.575f*k, 21.000f*k, 8.000f*k);
            q.cubicTo(21.000f*k, 10.762f*k, 18.762f*k, 13.000f*k, 16.000f*k, 13.000f*k);
            q.cubicTo(15.776f*k, 13.000f*k, 15.556f*k, 12.985f*k, 15.340f*k, 12.957f*k);
            q.close();
        } else {
            q.moveTo(2.000f*k, 22.000f*k);
            q.cubicTo(2.000f*k, 17.582f*k, 5.582f*k, 14.000f*k, 10.000f*k, 14.000f*k);
            q.cubicTo(14.418f*k, 14.000f*k, 18.000f*k, 17.582f*k, 18.000f*k, 22.000f*k);
            q.lineTo(16.000f*k, 22.000f*k);
            q.cubicTo(16.000f*k, 18.686f*k, 13.314f*k, 16.000f*k, 10.000f*k, 16.000f*k);
            q.cubicTo(6.686f*k, 16.000f*k, 4.000f*k, 18.686f*k, 4.000f*k, 22.000f*k);
            q.lineTo(2.000f*k, 22.000f*k);
            q.close();
            q.moveTo(10.000f*k, 13.000f*k);
            q.cubicTo(6.685f*k, 13.000f*k, 4.000f*k, 10.315f*k, 4.000f*k, 7.000f*k);
            q.cubicTo(4.000f*k, 3.685f*k, 6.685f*k, 1.000f*k, 10.000f*k, 1.000f*k);
            q.cubicTo(13.315f*k, 1.000f*k, 16.000f*k, 3.685f*k, 16.000f*k, 7.000f*k);
            q.cubicTo(16.000f*k, 10.315f*k, 13.315f*k, 13.000f*k, 10.000f*k, 13.000f*k);
            q.close();
            q.moveTo(10.000f*k, 11.000f*k);
            q.cubicTo(12.210f*k, 11.000f*k, 14.000f*k, 9.210f*k, 14.000f*k, 7.000f*k);
            q.cubicTo(14.000f*k, 4.790f*k, 12.210f*k, 3.000f*k, 10.000f*k, 3.000f*k);
            q.cubicTo(7.790f*k, 3.000f*k, 6.000f*k, 4.790f*k, 6.000f*k, 7.000f*k);
            q.cubicTo(6.000f*k, 9.210f*k, 7.790f*k, 11.000f*k, 10.000f*k, 11.000f*k);
            q.close();
            q.moveTo(18.284f*k, 14.703f*k);
            q.cubicTo(21.064f*k, 15.956f*k, 23.000f*k, 18.752f*k, 23.000f*k, 22.000f*k);
            q.lineTo(21.000f*k, 22.000f*k);
            q.cubicTo(21.000f*k, 19.564f*k, 19.548f*k, 17.467f*k, 17.463f*k, 16.527f*k);
            q.lineTo(18.284f*k, 14.703f*k);
            q.close();
            q.moveTo(17.596f*k, 3.413f*k);
            q.cubicTo(19.594f*k, 4.237f*k, 21.000f*k, 6.204f*k, 21.000f*k, 8.500f*k);
            q.cubicTo(21.000f*k, 11.370f*k, 18.804f*k, 13.725f*k, 16.000f*k, 13.978f*k);
            q.lineTo(16.000f*k, 11.965f*k);
            q.cubicTo(17.697f*k, 11.722f*k, 19.000f*k, 10.264f*k, 19.000f*k, 8.500f*k);
            q.cubicTo(19.000f*k, 7.119f*k, 18.202f*k, 5.926f*k, 17.041f*k, 5.356f*k);
            q.lineTo(17.596f*k, 3.413f*k);
            q.close();
        }
        c.drawPath(q, filled ? selectedRedFiller(p) : filler(p));
    }

    /** 消息：Remix Icon message-3 线框/实心两态（用户选 A 套）。 */
    public static void dyMsg(Canvas c, Paint p, float k, boolean filled) {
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
        c.drawPath(q, filled ? selectedRedFiller(p) : filler(p));
    }

    /** 我：Remix Icon user-3 线框/实心两态（用户选 A 套）。 */
    public static void dyMine(Canvas c, Paint p, float k, boolean filled) {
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
        c.drawPath(q, filled ? selectedRedFiller(p) : filler(p));
    }

    private static Paint filler(Paint src) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(src.getColor());
        return p;
    }

    public static void dyPlus(Canvas c, float k, boolean filled) {
        // 青影（左后）→ 红影（右后）→ 白块（正中），官方叠放次序。
        block(c, k, 1.5f, 0xFF25F4EE);
        block(c, k, 5.9f, 0xFFFE2C55);
        block(c, k, 3.7f, 0xFFFFFFFF);
        // 黑十字：圆头短棒，中心即整形中心 (12, 12)。
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF000000);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.1f * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(8.6f * k, 12f * k, 15.4f * k, 12f * k, p);
        c.drawLine(12f * k, 8.6f * k, 12f * k, 15.4f * k, p);
    }

    private static void block(Canvas c, float k, float left, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        Path path = new Path();
        path.addRoundRect(new RectF(left * k, 4.5f * k, (left + 16.6f) * k, 19.5f * k),
                4.6f * k, 4.6f * k, Path.Direction.CW);
        c.drawPath(path, p);
    }
}
