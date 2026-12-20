package com.hoverbar.app.apps.wechat;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * wechat 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class WechatGlyphs {


    /** 选中（实心）填充微信绿 #07C160：官方路径只换填充色，形状/分辨率/alpha边缘全不动，清晰度与原图一致；未选中线框不走这里。 */
    private static Paint selectedPaint(Paint p, boolean filled) {
        if (!filled) return p;
        Paint r = new Paint(p);
        r.setColor(0xFF07C160);
        return r;
    }

    public static void wechat(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        RectF back = new RectF(2.6f * k, 3.4f * k, 17.2f * k, 14.0f * k);
        RectF front = new RectF(10.0f * k, 10.2f * k, 21.4f * k, 19.4f * k);
        float rBack = 4.6f * k;
        float rFront = 4.0f * k;

        if (filled) {
            c.drawRoundRect(back, rBack, rBack, p);
            // 小尾巴（实心版也要有，否则点开之后图标矮一截）
            Path tail = new Path();
            tail.moveTo(5.4f * k, 13.2f * k);
            tail.lineTo(4.8f * k, 17.4f * k);
            tail.lineTo(9.4f * k, 13.9f * k);
            tail.close();
            c.drawPath(tail, p);
            // 两个气泡之间留一道缝：在后面的气泡上挖一个「比前面那颗大一圈」的洞，
            // 再把前面那颗原尺寸画上去 —— 缝在，前面的气泡也不缩水。
            Paint gap = WechatNativeGlyphs.clear();
            gap.setStyle(Paint.Style.FILL);
            float g = 1.25f * k;
            RectF hole = new RectF(front.left - g, front.top - g,
                    front.right + g, front.bottom + g);
            c.drawRoundRect(hole, rFront + g, rFront + g, gap);
            c.drawRoundRect(front, rFront, rFront, p);
            // 后面的气泡里漏出几个点，实心也不至于糊成一团。
            Paint dot = WechatNativeGlyphs.clear();
            dot.setStyle(Paint.Style.FILL);
            c.drawCircle(5.8f * k, 8.6f * k, 1.0f * k, dot);
            c.drawCircle(9.9f * k, 8.6f * k, 1.0f * k, dot);
            c.drawCircle(14.0f * k, 8.6f * k, 1.0f * k, dot);
        } else {
            c.drawRoundRect(back, rBack, rBack, p);
            // 小尾巴
            Path tail = new Path();
            tail.moveTo(5.6f * k, 13.4f * k);
            tail.lineTo(5.0f * k, 17.4f * k);
            tail.lineTo(9.4f * k, 14.0f * k);
            c.drawPath(tail, p);
            c.drawRoundRect(front, rFront, rFront, p);
            Paint dot = WechatNativeGlyphs.dotPaint(p);
            c.drawCircle(13.4f * k, 14.8f * k, 0.85f * k, dot);
            c.drawCircle(17.6f * k, 14.8f * k, 0.85f * k, dot);
        }
    }


    public static void contacts(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        // 微信「通讯录」：左边一个人像，右边两条横线（联系人列表）。
        // 0.1.27 之前画成「本子 + 人」是错的，对着商店截图核过：原生就是人像 + 两条线。
        if (filled) {
            c.drawCircle(8.0f * k, 8.2f * k, 3.6f * k, p);
            Path body = new Path();
            body.moveTo(2.2f * k, 19.6f * k);
            body.quadTo(3.0f * k, 13.4f * k, 8.0f * k, 13.4f * k);
            body.quadTo(13.0f * k, 13.4f * k, 13.8f * k, 19.6f * k);
            body.close();
            c.drawPath(body, p);
            Paint s = new Paint(p);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(WechatNativeGlyphs.STROKE * k);
            c.drawLine(16.0f * k, 9.4f * k, 21.4f * k, 9.4f * k, s);
            c.drawLine(16.0f * k, 14.6f * k, 21.4f * k, 14.6f * k, s);
        } else {
            c.drawCircle(8.0f * k, 8.2f * k, 3.3f * k, p);
            Path body = new Path();
            body.moveTo(2.8f * k, 19.4f * k);
            body.quadTo(3.4f * k, 13.8f * k, 8.0f * k, 13.8f * k);
            body.quadTo(12.6f * k, 13.8f * k, 13.2f * k, 19.4f * k);
            c.drawPath(body, p);
            c.drawLine(16.0f * k, 9.4f * k, 21.4f * k, 9.4f * k, p);
            c.drawLine(16.0f * k, 14.6f * k, 21.4f * k, 14.6f * k, p);
        }
    }

    // iPhone Duo 适配版「微信」：路径取自官方 iOS 包 wesvg.vmsvg（未选中 bubble_circle_tabbar / 选中 bubble_circle_filled_redesign），坐标为官方 24 网格原值。
    public static void wxChat(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(12.000f*k, 3.000f*k);
            q0.cubicTo(17.523f*k, 3.000f*k, 22.000f*k, 6.806f*k, 22.000f*k, 11.500f*k);
            q0.cubicTo(22.000f*k, 16.194f*k, 17.523f*k, 20.000f*k, 12.000f*k, 20.000f*k);
            q0.cubicTo(10.842f*k, 20.000f*k, 9.730f*k, 19.830f*k, 8.695f*k, 19.522f*k);
            q0.lineTo(6.092f*k, 21.027f*k);
            q0.cubicTo(5.320f*k, 21.473f*k, 4.395f*k, 20.763f*k, 4.626f*k, 19.902f*k);
            q0.lineTo(5.206f*k, 17.735f*k);
            q0.cubicTo(3.235f*k, 16.183f*k, 2.000f*k, 13.964f*k, 2.000f*k, 11.500f*k);
            q0.cubicTo(2.000f*k, 6.806f*k, 6.477f*k, 3.000f*k, 12.000f*k, 3.000f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
        } else {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(20.250f*k, 11.500f*k);
            q0.cubicTo(20.250f*k, 8.028f*k, 16.834f*k, 4.750f*k, 12.000f*k, 4.750f*k);
            q0.cubicTo(7.166f*k, 4.750f*k, 3.750f*k, 8.028f*k, 3.750f*k, 11.500f*k);
            q0.cubicTo(3.750f*k, 13.348f*k, 4.672f*k, 15.087f*k, 6.289f*k, 16.360f*k);
            q0.cubicTo(6.839f*k, 16.793f*k, 7.077f*k, 17.512f*k, 6.896f*k, 18.188f*k);
            q0.lineTo(6.784f*k, 18.605f*k);
            q0.lineTo(7.819f*k, 18.008f*k);
            q0.lineTo(7.979f*k, 17.926f*k);
            q0.cubicTo(8.360f*k, 17.755f*k, 8.791f*k, 17.725f*k, 9.194f*k, 17.845f*k);
            q0.cubicTo(10.069f*k, 18.105f*k, 11.013f*k, 18.250f*k, 12.000f*k, 18.250f*k);
            q0.lineTo(12.000f*k, 20.000f*k);
            q0.cubicTo(10.842f*k, 20.000f*k, 9.730f*k, 19.830f*k, 8.695f*k, 19.522f*k);
            q0.lineTo(6.092f*k, 21.027f*k);
            q0.cubicTo(5.320f*k, 21.473f*k, 4.395f*k, 20.763f*k, 4.626f*k, 19.902f*k);
            q0.lineTo(5.206f*k, 17.735f*k);
            q0.cubicTo(3.235f*k, 16.183f*k, 2.000f*k, 13.964f*k, 2.000f*k, 11.500f*k);
            q0.cubicTo(2.000f*k, 6.806f*k, 6.477f*k, 3.000f*k, 12.000f*k, 3.000f*k);
            q0.cubicTo(17.523f*k, 3.000f*k, 22.000f*k, 6.806f*k, 22.000f*k, 11.500f*k);
            q0.cubicTo(22.000f*k, 16.194f*k, 17.523f*k, 20.000f*k, 12.000f*k, 20.000f*k);
            q0.lineTo(12.000f*k, 18.250f*k);
            q0.cubicTo(16.834f*k, 18.250f*k, 20.250f*k, 14.972f*k, 20.250f*k, 11.500f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
        }
    }

    // iPhone Duo 适配版「通讯录」：路径取自官方 iOS 包 wesvg.vmsvg（未选中 person_list_tabbar / 选中 person_list_filled_redesign），坐标为官方 24 网格原值。
    public static void wxContacts(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(10.249f*k, 13.500f*k);
            q0.cubicTo(15.195f*k, 13.500f*k, 18.708f*k, 16.000f*k, 19.205f*k, 18.500f*k);
            q0.cubicTo(19.231f*k, 18.629f*k, 19.243f*k, 18.825f*k, 19.247f*k, 19.045f*k);
            q0.cubicTo(19.264f*k, 19.912f*k, 18.630f*k, 20.617f*k, 17.767f*k, 20.708f*k);
            q0.cubicTo(16.457f*k, 20.845f*k, 14.122f*k, 21.000f*k, 10.249f*k, 21.000f*k);
            q0.cubicTo(6.377f*k, 21.000f*k, 4.041f*k, 20.845f*k, 2.732f*k, 20.708f*k);
            q0.cubicTo(1.869f*k, 20.617f*k, 1.234f*k, 19.912f*k, 1.251f*k, 19.045f*k);
            q0.cubicTo(1.255f*k, 18.825f*k, 1.267f*k, 18.629f*k, 1.293f*k, 18.500f*k);
            q0.cubicTo(1.789f*k, 16.000f*k, 5.303f*k, 13.500f*k, 10.249f*k, 13.500f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
            Path q1 = new Path(); q1.setFillType(Path.FillType.WINDING);
            q1.moveTo(21.749f*k, 14.000f*k);
            q1.cubicTo(22.302f*k, 14.000f*k, 22.749f*k, 14.448f*k, 22.749f*k, 15.000f*k);
            q1.cubicTo(22.749f*k, 15.552f*k, 22.302f*k, 16.000f*k, 21.749f*k, 16.000f*k);
            q1.lineTo(20.749f*k, 16.000f*k);
            q1.cubicTo(20.197f*k, 16.000f*k, 19.749f*k, 15.552f*k, 19.749f*k, 15.000f*k);
            q1.cubicTo(19.749f*k, 14.448f*k, 20.197f*k, 14.000f*k, 20.749f*k, 14.000f*k);
            q1.lineTo(21.749f*k, 14.000f*k);
            q1.close();
            c.drawPath(q1, WechatNativeGlyphs.filler(p));
            Path q2 = new Path(); q2.setFillType(Path.FillType.WINDING);
            q2.moveTo(21.749f*k, 11.000f*k);
            q2.cubicTo(22.302f*k, 11.000f*k, 22.749f*k, 11.448f*k, 22.749f*k, 12.000f*k);
            q2.cubicTo(22.749f*k, 12.552f*k, 22.302f*k, 13.000f*k, 21.749f*k, 13.000f*k);
            q2.lineTo(18.749f*k, 13.000f*k);
            q2.cubicTo(18.197f*k, 13.000f*k, 17.749f*k, 12.552f*k, 17.749f*k, 12.000f*k);
            q2.cubicTo(17.749f*k, 11.448f*k, 18.197f*k, 11.000f*k, 18.749f*k, 11.000f*k);
            q2.lineTo(21.749f*k, 11.000f*k);
            q2.close();
            c.drawPath(q2, WechatNativeGlyphs.filler(p));
            Path q3 = new Path(); q3.setFillType(Path.FillType.WINDING);
            q3.moveTo(10.249f*k, 3.000f*k);
            q3.cubicTo(12.514f*k, 3.000f*k, 14.349f*k, 5.015f*k, 14.349f*k, 7.500f*k);
            q3.cubicTo(14.349f*k, 9.985f*k, 12.514f*k, 12.000f*k, 10.249f*k, 12.000f*k);
            q3.cubicTo(7.985f*k, 12.000f*k, 6.150f*k, 9.985f*k, 6.150f*k, 7.500f*k);
            q3.cubicTo(6.150f*k, 5.015f*k, 7.985f*k, 3.000f*k, 10.249f*k, 3.000f*k);
            q3.close();
            c.drawPath(q3, WechatNativeGlyphs.filler(p));
            Path q4 = new Path(); q4.setFillType(Path.FillType.WINDING);
            q4.moveTo(21.749f*k, 8.000f*k);
            q4.cubicTo(22.302f*k, 8.000f*k, 22.749f*k, 8.448f*k, 22.749f*k, 9.000f*k);
            q4.cubicTo(22.749f*k, 9.552f*k, 22.302f*k, 10.000f*k, 21.749f*k, 10.000f*k);
            q4.lineTo(16.749f*k, 10.000f*k);
            q4.cubicTo(16.197f*k, 10.000f*k, 15.749f*k, 9.552f*k, 15.749f*k, 9.000f*k);
            q4.cubicTo(15.749f*k, 8.448f*k, 16.197f*k, 8.000f*k, 16.749f*k, 8.000f*k);
            q4.lineTo(21.749f*k, 8.000f*k);
            q4.close();
            c.drawPath(q4, WechatNativeGlyphs.filler(p));
        } else {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(10.249f*k, 13.500f*k);
            q0.cubicTo(15.195f*k, 13.500f*k, 18.708f*k, 16.000f*k, 19.205f*k, 18.500f*k);
            q0.cubicTo(19.231f*k, 18.629f*k, 19.243f*k, 18.825f*k, 19.247f*k, 19.045f*k);
            q0.cubicTo(19.264f*k, 19.912f*k, 18.629f*k, 20.617f*k, 17.767f*k, 20.708f*k);
            q0.cubicTo(16.457f*k, 20.845f*k, 14.121f*k, 21.000f*k, 10.249f*k, 21.000f*k);
            q0.cubicTo(6.377f*k, 21.000f*k, 4.041f*k, 20.845f*k, 2.731f*k, 20.708f*k);
            q0.cubicTo(1.869f*k, 20.617f*k, 1.234f*k, 19.912f*k, 1.251f*k, 19.045f*k);
            q0.cubicTo(1.255f*k, 18.825f*k, 1.267f*k, 18.629f*k, 1.293f*k, 18.500f*k);
            q0.cubicTo(1.789f*k, 16.000f*k, 5.303f*k, 13.500f*k, 10.249f*k, 13.500f*k);
            q0.close();
            q0.moveTo(10.249f*k, 15.250f*k);
            q0.cubicTo(8.064f*k, 15.250f*k, 6.267f*k, 15.804f*k, 5.005f*k, 16.562f*k);
            q0.cubicTo(3.713f*k, 17.340f*k, 3.138f*k, 18.223f*k, 3.013f*k, 18.828f*k);
            q0.cubicTo(3.012f*k, 18.837f*k, 3.011f*k, 18.850f*k, 3.010f*k, 18.866f*k);
            q0.cubicTo(3.008f*k, 18.896f*k, 3.006f*k, 18.933f*k, 3.005f*k, 18.976f*k);
            q0.cubicTo(4.259f*k, 19.103f*k, 6.513f*k, 19.250f*k, 10.249f*k, 19.250f*k);
            q0.cubicTo(13.985f*k, 19.250f*k, 16.239f*k, 19.103f*k, 17.493f*k, 18.976f*k);
            q0.cubicTo(17.492f*k, 18.933f*k, 17.491f*k, 18.896f*k, 17.489f*k, 18.866f*k);
            q0.cubicTo(17.488f*k, 18.847f*k, 17.485f*k, 18.833f*k, 17.484f*k, 18.824f*k);
            q0.cubicTo(17.357f*k, 18.219f*k, 16.782f*k, 17.337f*k, 15.494f*k, 16.562f*k);
            q0.cubicTo(14.232f*k, 15.803f*k, 12.434f*k, 15.250f*k, 10.249f*k, 15.250f*k);
            q0.close();
            q0.moveTo(21.750f*k, 14.125f*k);
            q0.cubicTo(22.302f*k, 14.125f*k, 22.750f*k, 14.517f*k, 22.750f*k, 15.000f*k);
            q0.cubicTo(22.750f*k, 15.483f*k, 22.302f*k, 15.875f*k, 21.750f*k, 15.875f*k);
            q0.lineTo(20.750f*k, 15.875f*k);
            q0.cubicTo(20.198f*k, 15.875f*k, 19.750f*k, 15.483f*k, 19.750f*k, 15.000f*k);
            q0.cubicTo(19.750f*k, 14.517f*k, 20.198f*k, 14.125f*k, 20.750f*k, 14.125f*k);
            q0.lineTo(21.750f*k, 14.125f*k);
            q0.close();
            q0.moveTo(21.749f*k, 11.125f*k);
            q0.cubicTo(22.301f*k, 11.125f*k, 22.749f*k, 11.517f*k, 22.749f*k, 12.000f*k);
            q0.cubicTo(22.749f*k, 12.483f*k, 22.301f*k, 12.875f*k, 21.749f*k, 12.875f*k);
            q0.lineTo(18.749f*k, 12.875f*k);
            q0.cubicTo(18.197f*k, 12.875f*k, 17.749f*k, 12.483f*k, 17.749f*k, 12.000f*k);
            q0.cubicTo(17.749f*k, 11.517f*k, 18.197f*k, 11.125f*k, 18.749f*k, 11.125f*k);
            q0.lineTo(21.749f*k, 11.125f*k);
            q0.close();
            q0.moveTo(10.249f*k, 3.000f*k);
            q0.cubicTo(12.513f*k, 3.000f*k, 14.349f*k, 5.015f*k, 14.349f*k, 7.500f*k);
            q0.cubicTo(14.349f*k, 9.985f*k, 12.513f*k, 12.000f*k, 10.249f*k, 12.000f*k);
            q0.cubicTo(7.985f*k, 12.000f*k, 6.149f*k, 9.985f*k, 6.149f*k, 7.500f*k);
            q0.cubicTo(6.149f*k, 5.015f*k, 7.985f*k, 3.000f*k, 10.249f*k, 3.000f*k);
            q0.close();
            q0.moveTo(10.249f*k, 4.750f*k);
            q0.cubicTo(9.101f*k, 4.750f*k, 7.899f*k, 5.824f*k, 7.899f*k, 7.500f*k);
            q0.cubicTo(7.899f*k, 9.176f*k, 9.101f*k, 10.250f*k, 10.249f*k, 10.250f*k);
            q0.cubicTo(11.397f*k, 10.250f*k, 12.599f*k, 9.176f*k, 12.599f*k, 7.500f*k);
            q0.cubicTo(12.599f*k, 5.824f*k, 11.397f*k, 4.750f*k, 10.249f*k, 4.750f*k);
            q0.close();
            q0.moveTo(21.750f*k, 8.125f*k);
            q0.cubicTo(22.302f*k, 8.125f*k, 22.750f*k, 8.517f*k, 22.750f*k, 9.000f*k);
            q0.cubicTo(22.750f*k, 9.483f*k, 22.302f*k, 9.875f*k, 21.750f*k, 9.875f*k);
            q0.lineTo(16.750f*k, 9.875f*k);
            q0.cubicTo(16.198f*k, 9.875f*k, 15.750f*k, 9.483f*k, 15.750f*k, 9.000f*k);
            q0.cubicTo(15.750f*k, 8.517f*k, 16.198f*k, 8.125f*k, 16.750f*k, 8.125f*k);
            q0.lineTo(21.750f*k, 8.125f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
        }
    }

    // iPhone Duo 适配版「发现」：路径取自官方 iOS 包 wesvg.vmsvg（未选中 discover_tabbar / 选中 discover_filled_redesign），坐标为官方 24 网格原值。
    public static void wxDiscover(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(12.000f*k, 2.000f*k);
            q0.cubicTo(17.523f*k, 2.000f*k, 22.000f*k, 6.477f*k, 22.000f*k, 12.000f*k);
            q0.cubicTo(22.000f*k, 17.523f*k, 17.523f*k, 22.000f*k, 12.000f*k, 22.000f*k);
            q0.cubicTo(6.477f*k, 22.000f*k, 2.000f*k, 17.523f*k, 2.000f*k, 12.000f*k);
            q0.cubicTo(2.000f*k, 6.477f*k, 6.477f*k, 2.000f*k, 12.000f*k, 2.000f*k);
            q0.close();
            q0.moveTo(16.628f*k, 8.058f*k);
            q0.cubicTo(16.895f*k, 7.611f*k, 16.389f*k, 7.105f*k, 15.942f*k, 7.372f*k);
            q0.lineTo(11.443f*k, 10.071f*k);
            q0.cubicTo(10.880f*k, 10.409f*k, 10.409f*k, 10.880f*k, 10.071f*k, 11.443f*k);
            q0.lineTo(7.372f*k, 15.941f*k);
            q0.cubicTo(7.104f*k, 16.388f*k, 7.612f*k, 16.896f*k, 8.059f*k, 16.628f*k);
            q0.lineTo(12.557f*k, 13.929f*k);
            q0.cubicTo(13.120f*k, 13.591f*k, 13.591f*k, 13.120f*k, 13.929f*k, 12.557f*k);
            q0.lineTo(16.628f*k, 8.058f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
        } else {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(12.000f*k, 2.000f*k);
            q0.cubicTo(17.523f*k, 2.000f*k, 22.000f*k, 6.477f*k, 22.000f*k, 12.000f*k);
            q0.cubicTo(22.000f*k, 17.523f*k, 17.523f*k, 22.000f*k, 12.000f*k, 22.000f*k);
            q0.cubicTo(6.477f*k, 22.000f*k, 2.000f*k, 17.523f*k, 2.000f*k, 12.000f*k);
            q0.cubicTo(2.000f*k, 6.477f*k, 6.477f*k, 2.000f*k, 12.000f*k, 2.000f*k);
            q0.close();
            q0.moveTo(12.000f*k, 3.750f*k);
            q0.cubicTo(7.444f*k, 3.750f*k, 3.750f*k, 7.444f*k, 3.750f*k, 12.000f*k);
            q0.cubicTo(3.750f*k, 16.556f*k, 7.444f*k, 20.250f*k, 12.000f*k, 20.250f*k);
            q0.cubicTo(16.556f*k, 20.250f*k, 20.250f*k, 16.556f*k, 20.250f*k, 12.000f*k);
            q0.cubicTo(20.250f*k, 7.444f*k, 16.556f*k, 3.750f*k, 12.000f*k, 3.750f*k);
            q0.close();
            q0.moveTo(16.325f*k, 7.317f*k);
            q0.cubicTo(16.500f*k, 7.363f*k, 16.637f*k, 7.500f*k, 16.683f*k, 7.675f*k);
            q0.cubicTo(16.736f*k, 7.878f*k, 16.494f*k, 8.281f*k, 16.011f*k, 9.087f*k);
            q0.lineTo(14.237f*k, 12.042f*k);
            q0.cubicTo(13.931f*k, 12.553f*k, 13.778f*k, 12.809f*k, 13.591f*k, 13.037f*k);
            q0.cubicTo(13.425f*k, 13.239f*k, 13.239f*k, 13.425f*k, 13.037f*k, 13.591f*k);
            q0.cubicTo(12.809f*k, 13.778f*k, 12.553f*k, 13.931f*k, 12.042f*k, 14.237f*k);
            q0.lineTo(9.087f*k, 16.011f*k);
            q0.cubicTo(8.281f*k, 16.494f*k, 7.878f*k, 16.736f*k, 7.675f*k, 16.683f*k);
            q0.cubicTo(7.500f*k, 16.637f*k, 7.363f*k, 16.500f*k, 7.317f*k, 16.325f*k);
            q0.cubicTo(7.264f*k, 16.122f*k, 7.506f*k, 15.719f*k, 7.989f*k, 14.913f*k);
            q0.lineTo(9.763f*k, 11.958f*k);
            q0.cubicTo(10.069f*k, 11.447f*k, 10.223f*k, 11.191f*k, 10.410f*k, 10.963f*k);
            q0.cubicTo(10.576f*k, 10.761f*k, 10.761f*k, 10.576f*k, 10.963f*k, 10.410f*k);
            q0.cubicTo(11.191f*k, 10.223f*k, 11.447f*k, 10.069f*k, 11.958f*k, 9.763f*k);
            q0.lineTo(14.913f*k, 7.989f*k);
            q0.cubicTo(15.719f*k, 7.506f*k, 16.122f*k, 7.264f*k, 16.325f*k, 7.317f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
        }
    }

    // iPhone Duo 适配版「我」：路径取自官方 iOS 包 wesvg.vmsvg（未选中 person_tabbar / 选中 person_filled_redesign），坐标为官方 24 网格原值。
    public static void wxMe(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(12.000f*k, 13.500f*k);
            q0.cubicTo(16.970f*k, 13.500f*k, 20.500f*k, 16.000f*k, 21.000f*k, 18.500f*k);
            q0.cubicTo(21.025f*k, 18.629f*k, 21.038f*k, 18.824f*k, 21.042f*k, 19.044f*k);
            q0.cubicTo(21.059f*k, 19.912f*k, 20.423f*k, 20.617f*k, 19.559f*k, 20.708f*k);
            q0.cubicTo(18.244f*k, 20.845f*k, 15.897f*k, 21.000f*k, 12.000f*k, 21.000f*k);
            q0.cubicTo(8.103f*k, 21.000f*k, 5.756f*k, 20.845f*k, 4.440f*k, 20.708f*k);
            q0.cubicTo(3.576f*k, 20.617f*k, 2.940f*k, 19.912f*k, 2.957f*k, 19.044f*k);
            q0.cubicTo(2.962f*k, 18.824f*k, 2.974f*k, 18.629f*k, 3.000f*k, 18.500f*k);
            q0.cubicTo(3.499f*k, 16.000f*k, 7.029f*k, 13.500f*k, 12.000f*k, 13.500f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
            Path q1 = new Path(); q1.setFillType(Path.FillType.WINDING);
            q1.moveTo(16.200f*k, 7.500f*k);
            q1.cubicTo(16.200f*k, 9.985f*k, 14.364f*k, 12.000f*k, 12.100f*k, 12.000f*k);
            q1.cubicTo(9.836f*k, 12.000f*k, 8.000f*k, 9.985f*k, 8.000f*k, 7.500f*k);
            q1.cubicTo(8.000f*k, 5.015f*k, 9.836f*k, 3.000f*k, 12.100f*k, 3.000f*k);
            q1.cubicTo(14.364f*k, 3.000f*k, 16.200f*k, 5.015f*k, 16.200f*k, 7.500f*k);
            q1.close();
            c.drawPath(q1, WechatNativeGlyphs.filler(p));
        } else {
            Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
            q0.moveTo(12.000f*k, 13.500f*k);
            q0.cubicTo(16.971f*k, 13.500f*k, 20.500f*k, 16.000f*k, 21.000f*k, 18.500f*k);
            q0.cubicTo(21.026f*k, 18.629f*k, 21.038f*k, 18.825f*k, 21.042f*k, 19.044f*k);
            q0.cubicTo(21.059f*k, 19.912f*k, 20.423f*k, 20.618f*k, 19.560f*k, 20.708f*k);
            q0.lineTo(19.017f*k, 20.760f*k);
            q0.cubicTo(17.633f*k, 20.882f*k, 15.410f*k, 21.000f*k, 12.000f*k, 21.000f*k);
            q0.lineTo(12.000f*k, 19.250f*k);
            q0.cubicTo(15.763f*k, 19.250f*k, 18.029f*k, 19.102f*k, 19.288f*k, 18.975f*k);
            q0.cubicTo(19.287f*k, 18.933f*k, 19.287f*k, 18.897f*k, 19.284f*k, 18.868f*k);
            q0.cubicTo(19.283f*k, 18.851f*k, 19.281f*k, 18.839f*k, 19.280f*k, 18.830f*k);
            q0.cubicTo(19.154f*k, 18.227f*k, 18.578f*k, 17.343f*k, 17.278f*k, 16.565f*k);
            q0.cubicTo(16.007f*k, 15.804f*k, 14.198f*k, 15.250f*k, 12.000f*k, 15.250f*k);
            q0.cubicTo(9.802f*k, 15.250f*k, 7.992f*k, 15.804f*k, 6.722f*k, 16.565f*k);
            q0.cubicTo(5.422f*k, 17.343f*k, 4.845f*k, 18.227f*k, 4.719f*k, 18.829f*k);
            q0.cubicTo(4.718f*k, 18.838f*k, 4.717f*k, 18.851f*k, 4.716f*k, 18.868f*k);
            q0.cubicTo(4.714f*k, 18.897f*k, 4.713f*k, 18.933f*k, 4.711f*k, 18.975f*k);
            q0.cubicTo(5.970f*k, 19.102f*k, 8.237f*k, 19.250f*k, 12.000f*k, 19.250f*k);
            q0.lineTo(12.000f*k, 21.000f*k);
            q0.lineTo(10.611f*k, 20.993f*k);
            q0.cubicTo(7.972f*k, 20.966f*k, 6.169f*k, 20.864f*k, 4.983f*k, 20.760f*k);
            q0.lineTo(4.441f*k, 20.708f*k);
            q0.cubicTo(3.577f*k, 20.618f*k, 2.940f*k, 19.911f*k, 2.957f*k, 19.043f*k);
            q0.cubicTo(2.962f*k, 18.824f*k, 2.975f*k, 18.629f*k, 3.000f*k, 18.500f*k);
            q0.cubicTo(3.499f*k, 16.000f*k, 7.030f*k, 13.500f*k, 12.000f*k, 13.500f*k);
            q0.close();
            q0.moveTo(14.450f*k, 7.500f*k);
            q0.cubicTo(14.450f*k, 5.824f*k, 13.248f*k, 4.750f*k, 12.100f*k, 4.750f*k);
            q0.cubicTo(10.952f*k, 4.750f*k, 9.750f*k, 5.824f*k, 9.750f*k, 7.500f*k);
            q0.cubicTo(9.750f*k, 9.176f*k, 10.952f*k, 10.250f*k, 12.100f*k, 10.250f*k);
            q0.cubicTo(13.248f*k, 10.250f*k, 14.450f*k, 9.176f*k, 14.450f*k, 7.500f*k);
            q0.close();
            q0.moveTo(16.194f*k, 7.731f*k);
            q0.cubicTo(16.085f*k, 10.109f*k, 14.293f*k, 12.000f*k, 12.100f*k, 12.000f*k);
            q0.cubicTo(9.906f*k, 12.000f*k, 8.115f*k, 10.109f*k, 8.005f*k, 7.731f*k);
            q0.lineTo(8.000f*k, 7.500f*k);
            q0.cubicTo(8.000f*k, 5.015f*k, 9.836f*k, 3.000f*k, 12.100f*k, 3.000f*k);
            q0.cubicTo(14.364f*k, 3.000f*k, 16.200f*k, 5.015f*k, 16.200f*k, 7.500f*k);
            q0.lineTo(16.194f*k, 7.731f*k);
            q0.close();
            c.drawPath(q0, WechatNativeGlyphs.filler(p));
        }
    }

    private WechatGlyphs() {
    }
}
