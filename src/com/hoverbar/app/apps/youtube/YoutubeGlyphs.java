package com.hoverbar.app.apps.youtube;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * youtube 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 底栏五格（ytHome/ytShorts/ytPlus/ytSubs/ytLib）为官方包 21.18.164
 * experimental vector drawable 真矢量两态（yt_outline/fill_experimental_*_vd_theme_24，
 * 用户 2026-12-19 看过对照后定「YouTube就用真矢量」；原生 cairo 只有 PNG、
 * experimental 线框比 cairo 粗一圈，如实保留官方形态），路径原值转换、
 * 统一 0.9 缩放绕中心对齐换前视觉大小（＋为圆形版 add_circle，
 * 外径 19.8 与订阅格同宽、和其它四格一样大小，官方只有一态两态同图），
 * 你格为头像兜底 person。共享笔刷在 NativeGlyphs；本文件只放本家形状。
 */
public final class YoutubeGlyphs {


    /** 选中（实心）填充YouTube 红 #FF0033：官方路径只换填充色，形状/分辨率/alpha边缘全不动，清晰度与原图一致；未选中线框不走这里。 */
    private static Paint selectedPaint(Paint p, boolean filled) {
        if (!filled) return p;
        Paint r = new Paint(p);
        r.setColor(0xFFFF0033);
        return r;
    }

    public static void shorts(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        // YouTube Shorts：竖着的一颗播放键。
        RectF box = new RectF(6.0f * k, 2.8f * k, 18.0f * k, 21.2f * k);
        float r = 5.4f * k;
        c.drawRoundRect(box, r, r, p);
        Path tri = new Path();
        tri.moveTo(10.4f * k, 8.2f * k);
        tri.lineTo(15.2f * k, 12.0f * k);
        tri.lineTo(10.4f * k, 15.8f * k);
        tri.close();
        if (filled) {
            Paint cl = YoutubeNativeGlyphs.clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawPath(tri, cl);
        } else {
            c.drawPath(tri, p);
        }
    }

    public static void subscribe(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        RectF box = new RectF(3.4f * k, 6.8f * k, 20.6f * k, 19.2f * k);
        float r = 2.6f * k;
        c.drawRoundRect(box, r, r, p);
        Path tri = new Path();
        tri.moveTo(9.8f * k, 10.6f * k);
        tri.lineTo(15.4f * k, 13.0f * k);
        tri.lineTo(9.8f * k, 15.4f * k);
        tri.close();
        if (filled) {
            Paint cl = YoutubeNativeGlyphs.clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawPath(tri, cl);
            Paint s = new Paint(p);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(YoutubeNativeGlyphs.STROKE * k);
            c.drawLine(6.4f * k, 4.6f * k, 17.6f * k, 4.6f * k, s);
        } else {
            c.drawPath(tri, p);
            c.drawLine(6.4f * k, 4.6f * k, 17.6f * k, 4.6f * k, p);
        }
    }

    public static void library(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        RectF back = new RectF(8.0f * k, 3.4f * k, 20.8f * k, 14.6f * k);
        RectF front = new RectF(3.2f * k, 7.4f * k, 16.4f * k, 20.6f * k);
        float r = 2.4f * k;
        if (filled) {
            // 先都填实，最后用 CLEAR 沿前面那个的轮廓挖一圈 —— 缝在填色之后挖，才看得见。
            // 以前先挖缝再填色，缝被后画的那块盖掉，点开就是一块糊在一起的黑。
            c.drawRoundRect(back, r, r, p);
            Paint gap = YoutubeNativeGlyphs.clear();
            gap.setStyle(Paint.Style.FILL);
            float g = 1.25f * k;
            RectF hole = new RectF(front.left - g, front.top - g,
                    front.right + g, front.bottom + g);
            c.drawRoundRect(hole, r + g, r + g, gap);
            c.drawRoundRect(front, r, r, p);
            Path tri = new Path();
            tri.moveTo(7.4f * k, 11.4f * k);
            tri.lineTo(12.6f * k, 14.0f * k);
            tri.lineTo(7.4f * k, 16.6f * k);
            tri.close();
            Paint cl = YoutubeNativeGlyphs.clear();
            cl.setStyle(Paint.Style.FILL);
            c.drawPath(tri, cl);
        } else {
            c.drawRoundRect(back, r, r, p);
            c.drawRoundRect(front, r, r, p);
            Path tri = new Path();
            tri.moveTo(7.4f * k, 11.4f * k);
            tri.lineTo(12.6f * k, 14.0f * k);
            tri.lineTo(7.4f * k, 16.6f * k);
            tri.close();
            c.drawPath(tri, p);
        }
    }

    // 首页 yt_outline/fill_experimental_home_vd_theme_24
    public static void ytHome(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(11.5365f*k, 3.1287f*k);
            q.lineTo(4.3365f*k, 7.4487f*k);
            q.lineTo(2.5365f*k, 8.5287f*k);
            q.cubicTo(2.1205f*k, 8.789f*k, 1.9897f*k, 9.3346f*k, 2.2425f*k, 9.7552f*k);
            q.cubicTo(2.4953f*k, 10.1758f*k, 3.0384f*k, 10.3164f*k, 3.4635f*k, 10.0713f*k);
            q.lineTo(3.9f*k, 9.8103f*k);
            q.lineTo(3.9f*k, 19.2f*k);
            q.cubicTo(3.9f*k, 20.1941f*k, 4.7059f*k, 21f*k, 5.7f*k, 21f*k);
            q.lineTo(10.2f*k, 21f*k);
            q.lineTo(10.2f*k, 13.8f*k);
            q.lineTo(13.8f*k, 13.8f*k);
            q.lineTo(13.8f*k, 21f*k);
            q.lineTo(18.3f*k, 21f*k);
            q.cubicTo(19.2941f*k, 21f*k, 20.1f*k, 20.1941f*k, 20.1f*k, 19.2f*k);
            q.lineTo(20.1f*k, 9.8103f*k);
            q.lineTo(20.5365f*k, 10.0713f*k);
            q.cubicTo(20.9616f*k, 10.3164f*k, 21.5047f*k, 10.1758f*k, 21.7575f*k, 9.7552f*k);
            q.cubicTo(22.0103f*k, 9.3346f*k, 21.8795f*k, 8.789f*k, 21.4635f*k, 8.5287f*k);
            q.lineTo(19.6635f*k, 7.4487f*k);
            q.lineTo(12.4635f*k, 3.1287f*k);
            q.cubicTo(12.1783f*k, 2.9573f*k, 11.8217f*k, 2.9573f*k, 11.5365f*k, 3.1287f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        } else {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(11.5365f*k, 3.1287f*k);
            q.lineTo(4.3365f*k, 7.4487f*k);
            q.lineTo(2.5365f*k, 8.5287f*k);
            q.cubicTo(2.1205f*k, 8.789f*k, 1.9897f*k, 9.3346f*k, 2.2425f*k, 9.7552f*k);
            q.cubicTo(2.4953f*k, 10.1758f*k, 3.0384f*k, 10.3164f*k, 3.4635f*k, 10.0713f*k);
            q.lineTo(3.9f*k, 9.8103f*k);
            q.lineTo(3.9f*k, 19.2f*k);
            q.cubicTo(3.9f*k, 20.1941f*k, 4.7059f*k, 21f*k, 5.7f*k, 21f*k);
            q.lineTo(11.1f*k, 21f*k);
            q.lineTo(11.1f*k, 14.7f*k);
            q.lineTo(12.9f*k, 14.7f*k);
            q.lineTo(12.9f*k, 21f*k);
            q.lineTo(18.3f*k, 21f*k);
            q.cubicTo(19.2941f*k, 21f*k, 20.1f*k, 20.1941f*k, 20.1f*k, 19.2f*k);
            q.lineTo(20.1f*k, 9.8103f*k);
            q.lineTo(20.5365f*k, 10.0713f*k);
            q.cubicTo(20.9616f*k, 10.3164f*k, 21.5047f*k, 10.1758f*k, 21.7575f*k, 9.7552f*k);
            q.cubicTo(22.0103f*k, 9.3346f*k, 21.8795f*k, 8.789f*k, 21.4635f*k, 8.5287f*k);
            q.lineTo(19.6635f*k, 7.4487f*k);
            q.lineTo(12.4635f*k, 3.1287f*k);
            q.cubicTo(12.1783f*k, 2.9573f*k, 11.8217f*k, 2.9573f*k, 11.5365f*k, 3.1287f*k);
            q.close();
            q.moveTo(5.7f*k, 8.7294f*k);
            q.lineTo(12f*k, 4.9494f*k);
            q.lineTo(18.3f*k, 8.7294f*k);
            q.lineTo(18.3f*k, 19.2f*k);
            q.lineTo(14.7f*k, 19.2f*k);
            q.lineTo(14.7f*k, 14.25f*k);
            q.cubicTo(14.7f*k, 13.5044f*k, 14.0956f*k, 12.9f*k, 13.35f*k, 12.9f*k);
            q.lineTo(10.65f*k, 12.9f*k);
            q.cubicTo(9.9044f*k, 12.9f*k, 9.3f*k, 13.5044f*k, 9.3f*k, 14.25f*k);
            q.lineTo(9.3f*k, 19.2f*k);
            q.lineTo(5.7f*k, 19.2f*k);
            q.lineTo(5.7f*k, 8.7294f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        }
    }

    // Shorts yt_outline/fill_experimental_shorts_vd_theme_24
    public static void ytShorts(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(13.7766f*k, 3.0468f*k);
            q.lineTo(6.5766f*k, 7.2768f*k);
            q.cubicTo(5.4156f*k, 7.9587f*k, 4.7322f*k, 9.2315f*k, 4.8052f*k, 10.5759f*k);
            q.cubicTo(4.8781f*k, 11.9204f*k, 5.6952f*k, 13.1118f*k, 6.9231f*k, 13.6641f*k);
            q.lineTo(7.7709f*k, 14.0448f*k);
            q.lineTo(6.5766f*k, 14.7468f*k);
            q.cubicTo(4.8936f*k, 15.7677f*k, 4.3426f*k, 17.9511f*k, 5.3397f*k, 19.6484f*k);
            q.cubicTo(6.3369f*k, 21.3456f*k, 8.5123f*k, 21.9272f*k, 10.2234f*k, 20.9541f*k);
            q.lineTo(17.4234f*k, 16.7241f*k);
            q.cubicTo(18.5834f*k, 16.0418f*k, 19.2661f*k, 14.7696f*k, 19.1933f*k, 13.4258f*k);
            q.cubicTo(19.1206f*k, 12.082f*k, 18.3046f*k, 10.8909f*k, 17.0778f*k, 10.3377f*k);
            q.lineTo(16.23f*k, 9.957f*k);
            q.lineTo(17.4234f*k, 9.255f*k);
            q.cubicTo(18.5519f*k, 8.6132f*k, 19.2474f*k, 7.4135f*k, 19.2437f*k, 6.1153f*k);
            q.cubicTo(19.2399f*k, 4.8171f*k, 18.5375f*k, 3.6214f*k, 17.4053f*k, 2.9861f*k);
            q.cubicTo(16.2731f*k, 2.3509f*k, 14.8866f*k, 2.3744f*k, 13.7766f*k, 3.0477f*k);
            q.close();
            q.moveTo(10.2f*k, 14.7f*k);
            q.lineTo(10.2f*k, 9.3f*k);
            q.lineTo(14.7f*k, 12f*k);
            q.lineTo(10.2f*k, 14.7f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        } else {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(13.3203f*k, 2.271f*k);
            q.lineTo(6.1203f*k, 6.501f*k);
            q.cubicTo(4.787f*k, 7.2849f*k, 3.9497f*k, 8.6986f*k, 3.9031f*k, 10.2446f*k);
            q.cubicTo(3.8565f*k, 11.7906f*k, 4.6071f*k, 13.2522f*k, 5.8908f*k, 14.115f*k);
            q.cubicTo(3.8721f*k, 15.4714f*k, 3.2963f*k, 18.1863f*k, 4.5908f*k, 20.2453f*k);
            q.cubicTo(5.8853f*k, 22.3043f*k, 8.5815f*k, 22.9622f*k, 10.6788f*k, 21.7308f*k);
            q.lineTo(17.8788f*k, 17.5008f*k);
            q.cubicTo(19.2132f*k, 16.7176f*k, 20.0517f*k, 15.3037f*k, 20.0988f*k, 13.757f*k);
            q.cubicTo(20.146f*k, 12.2104f*k, 19.3952f*k, 10.7481f*k, 18.111f*k, 9.885f*k);
            q.cubicTo(20.0135f*k, 8.6053f*k, 20.6496f*k, 6.0997f*k, 19.5879f*k, 4.0674f*k);
            q.lineTo(19.4799f*k, 3.8721f*k);
            q.cubicTo(18.8756f*k, 2.8428f*k, 17.8871f*k, 2.0957f*k, 16.7319f*k, 1.7952f*k);
            q.cubicTo(15.5767f*k, 1.4948f*k, 14.3495f*k, 1.6656f*k, 13.3203f*k, 2.2701f*k);
            q.moveTo(17.9283f*k, 4.7811f*k);
            q.cubicTo(18.2915f*k, 5.3985f*k, 18.3943f*k, 6.135f*k, 18.2142f*k, 6.8283f*k);
            q.cubicTo(18.0341f*k, 7.5216f*k, 17.5858f*k, 8.1148f*k, 16.968f*k, 8.4774f*k);
            q.lineTo(15.7737f*k, 9.1794f*k);
            q.cubicTo(15.4831f*k, 9.3497f*k, 15.3119f*k, 9.6681f*k, 15.3301f*k, 10.0045f*k);
            q.cubicTo(15.3483f*k, 10.3409f*k, 15.5528f*k, 10.6389f*k, 15.8601f*k, 10.7769f*k);
            q.lineTo(16.7088f*k, 11.1576f*k);
            q.cubicTo(17.6298f*k, 11.5719f*k, 18.2426f*k, 12.4656f*k, 18.2971f*k, 13.474f*k);
            q.cubicTo(18.3517f*k, 14.4824f*k, 17.8389f*k, 15.437f*k, 16.968f*k, 15.9483f*k);
            q.lineTo(9.768f*k, 20.1783f*k);
            q.cubicTo(8.4841f*k, 20.9132f*k, 6.848f*k, 20.4782f*k, 6.0986f*k, 19.2027f*k);
            q.cubicTo(5.3493f*k, 17.9272f*k, 5.7659f*k, 16.2862f*k, 7.0329f*k, 15.5226f*k);
            q.lineTo(8.2272f*k, 14.8206f*k);
            q.cubicTo(8.5178f*k, 14.6501f*k, 8.6888f*k, 14.3316f*k, 8.6704f*k, 13.9952f*k);
            q.cubicTo(8.652f*k, 13.6589f*k, 8.4473f*k, 13.3609f*k, 8.1399f*k, 13.2231f*k);
            q.lineTo(7.2921f*k, 12.8424f*k);
            q.cubicTo(6.3711f*k, 12.4281f*k, 5.7583f*k, 11.5344f*k, 5.7038f*k, 10.526f*k);
            q.cubicTo(5.6492f*k, 9.5176f*k, 6.162f*k, 8.563f*k, 7.0329f*k, 8.0517f*k);
            q.lineTo(14.2329f*k, 3.8217f*k);
            q.cubicTo(15.5183f*k, 3.0664f*k, 17.1727f*k, 3.4959f*k, 17.9283f*k, 4.7811f*k);
            q.close();
            q.moveTo(14.7f*k, 12f*k);
            q.lineTo(10.2f*k, 9.3f*k);
            q.lineTo(10.2f*k, 14.7f*k);
            q.lineTo(14.7f*k, 12f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        }
    }

    // ＋ yt_outline_experimental_add_circle_vd_theme_24（圆形版，用户 2026-12-19
    // 指出原生＋是圆形的、上一版无圆圈十字找错了；24 版与 36 版等比，取 24 版
    // 同其它四格统一 0.9 缩放，外径 2.1–21.9 与订阅格同宽一样大小；
    // 官方只有一态，两态同图）
    public static void ytPlus(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
        q.moveTo(12f*k, 2.1f*k);
        q.cubicTo(6.5325f*k, 2.1f*k, 2.1f*k, 6.5325f*k, 2.1f*k, 12f*k);
        q.cubicTo(2.1f*k, 17.4675f*k, 6.5325f*k, 21.9f*k, 12f*k, 21.9f*k);
        q.cubicTo(17.4675f*k, 21.9f*k, 21.9f*k, 17.4675f*k, 21.9f*k, 12f*k);
        q.cubicTo(21.9f*k, 6.5325f*k, 17.4675f*k, 2.1f*k, 12f*k, 2.1f*k);
        q.close();
        q.moveTo(12f*k, 3.9f*k);
        q.cubicTo(16.4735f*k, 3.9f*k, 20.1f*k, 7.5265f*k, 20.1f*k, 12f*k);
        q.cubicTo(20.1f*k, 16.4735f*k, 16.4735f*k, 20.1f*k, 12f*k, 20.1f*k);
        q.cubicTo(7.5265f*k, 20.1f*k, 3.9f*k, 16.4735f*k, 3.9f*k, 12f*k);
        q.cubicTo(3.9f*k, 7.5265f*k, 7.5265f*k, 3.9f*k, 12f*k, 3.9f*k);
        q.close();
        q.moveTo(12f*k, 7.5f*k);
        q.cubicTo(11.5029f*k, 7.5f*k, 11.1f*k, 7.9029f*k, 11.1f*k, 8.4f*k);
        q.lineTo(11.1f*k, 11.1f*k);
        q.lineTo(8.4f*k, 11.1f*k);
        q.cubicTo(7.9029f*k, 11.1f*k, 7.5f*k, 11.5029f*k, 7.5f*k, 12f*k);
        q.cubicTo(7.5f*k, 12.4971f*k, 7.9029f*k, 12.9f*k, 8.4f*k, 12.9f*k);
        q.lineTo(11.1f*k, 12.9f*k);
        q.lineTo(11.1f*k, 15.6f*k);
        q.cubicTo(11.1f*k, 16.0971f*k, 11.5029f*k, 16.5f*k, 12f*k, 16.5f*k);
        q.cubicTo(12.4971f*k, 16.5f*k, 12.9f*k, 16.0971f*k, 12.9f*k, 15.6f*k);
        q.lineTo(12.9f*k, 12.9f*k);
        q.lineTo(15.6f*k, 12.9f*k);
        q.cubicTo(16.0971f*k, 12.9f*k, 16.5f*k, 12.4971f*k, 16.5f*k, 12f*k);
        q.cubicTo(16.5f*k, 11.5029f*k, 16.0971f*k, 11.1f*k, 15.6f*k, 11.1f*k);
        q.lineTo(12.9f*k, 11.1f*k);
        q.lineTo(12.9f*k, 8.4f*k);
        q.cubicTo(12.9f*k, 7.9029f*k, 12.4971f*k, 7.5f*k, 12f*k, 7.5f*k);
        q.close();
        c.drawPath(q, YoutubeNativeGlyphs.filler(p));
    }

    // 订阅 yt_outline/fill_experimental_subscriptions_vd_theme_24
    public static void ytSubs(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(6.6f*k, 2.1f*k);
            q.cubicTo(5.6059f*k, 2.1f*k, 4.8f*k, 2.9059f*k, 4.8f*k, 3.9f*k);
            q.lineTo(19.2f*k, 3.9f*k);
            q.cubicTo(19.2f*k, 2.9059f*k, 18.3941f*k, 2.1f*k, 17.4f*k, 2.1f*k);
            q.lineTo(6.6f*k, 2.1f*k);
            q.close();
            q.moveTo(2.1f*k, 7.5f*k);
            q.lineTo(2.1f*k, 19.2f*k);
            q.cubicTo(2.1f*k, 20.1941f*k, 2.9059f*k, 21f*k, 3.9f*k, 21f*k);
            q.lineTo(20.1f*k, 21f*k);
            q.cubicTo(21.0941f*k, 21f*k, 21.9f*k, 20.1941f*k, 21.9f*k, 19.2f*k);
            q.lineTo(21.9f*k, 7.5f*k);
            q.cubicTo(21.9f*k, 6.5059f*k, 21.0941f*k, 5.7f*k, 20.1f*k, 5.7f*k);
            q.lineTo(3.9f*k, 5.7f*k);
            q.cubicTo(2.9059f*k, 5.7f*k, 2.1f*k, 6.5059f*k, 2.1f*k, 7.5f*k);
            q.close();
            q.moveTo(10.2f*k, 16.5f*k);
            q.lineTo(10.2f*k, 10.2f*k);
            q.lineTo(15.6f*k, 13.35f*k);
            q.lineTo(10.2f*k, 16.5f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        } else {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(17.4f*k, 2.1f*k);
            q.lineTo(6.6f*k, 2.1f*k);
            q.cubicTo(5.6059f*k, 2.1f*k, 4.8f*k, 2.9059f*k, 4.8f*k, 3.9f*k);
            q.lineTo(19.2f*k, 3.9f*k);
            q.cubicTo(19.2f*k, 2.9059f*k, 18.3941f*k, 2.1f*k, 17.4f*k, 2.1f*k);
            q.close();
            q.moveTo(20.1f*k, 5.7f*k);
            q.lineTo(3.9f*k, 5.7f*k);
            q.cubicTo(2.9059f*k, 5.7f*k, 2.1f*k, 6.5059f*k, 2.1f*k, 7.5f*k);
            q.lineTo(2.1f*k, 19.2f*k);
            q.cubicTo(2.1f*k, 20.1941f*k, 2.9059f*k, 21f*k, 3.9f*k, 21f*k);
            q.lineTo(20.1f*k, 21f*k);
            q.cubicTo(21.0941f*k, 21f*k, 21.9f*k, 20.1941f*k, 21.9f*k, 19.2f*k);
            q.lineTo(21.9f*k, 7.5f*k);
            q.cubicTo(21.9f*k, 6.5059f*k, 21.0941f*k, 5.7f*k, 20.1f*k, 5.7f*k);
            q.close();
            q.moveTo(3.9f*k, 19.2f*k);
            q.lineTo(3.9f*k, 7.5f*k);
            q.lineTo(20.1f*k, 7.5f*k);
            q.lineTo(20.1f*k, 19.2f*k);
            q.lineTo(3.9f*k, 19.2f*k);
            q.close();
            q.moveTo(15.6f*k, 13.35f*k);
            q.lineTo(10.2f*k, 10.2f*k);
            q.lineTo(10.2f*k, 16.5f*k);
            q.lineTo(15.6f*k, 13.35f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        }
    }

    // 你（头像兜底） yt_outline/fill_experimental_person_vd_theme_24
    public static void ytLib(Canvas c, Paint p, float k, boolean filled) {
        p = selectedPaint(p, filled);
        if (filled) {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(12f*k, 3f*k);
            q.cubicTo(9.5147f*k, 3f*k, 7.5f*k, 5.0147f*k, 7.5f*k, 7.5f*k);
            q.cubicTo(7.5f*k, 9.9853f*k, 9.5147f*k, 12f*k, 12f*k, 12f*k);
            q.cubicTo(14.4853f*k, 12f*k, 16.5f*k, 9.9853f*k, 16.5f*k, 7.5f*k);
            q.cubicTo(16.5f*k, 5.0147f*k, 14.4853f*k, 3f*k, 12f*k, 3f*k);
            q.close();
            q.moveTo(12f*k, 12.9f*k);
            q.cubicTo(8.0235f*k, 12.9f*k, 4.8f*k, 16.1235f*k, 4.8f*k, 20.1f*k);
            q.cubicTo(4.8f*k, 20.5971f*k, 5.2029f*k, 21f*k, 5.7f*k, 21f*k);
            q.lineTo(18.3f*k, 21f*k);
            q.lineTo(18.3918f*k, 20.9955f*k);
            q.cubicTo(18.851f*k, 20.9484f*k, 19.2001f*k, 20.5616f*k, 19.2f*k, 20.1f*k);
            q.cubicTo(19.2f*k, 16.1235f*k, 15.9765f*k, 12.9f*k, 12f*k, 12.9f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        } else {
            Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
            q.moveTo(12f*k, 3f*k);
            q.cubicTo(9.5147f*k, 3f*k, 7.5f*k, 5.0147f*k, 7.5f*k, 7.5f*k);
            q.cubicTo(7.5f*k, 9.9853f*k, 9.5147f*k, 12f*k, 12f*k, 12f*k);
            q.cubicTo(14.4853f*k, 12f*k, 16.5f*k, 9.9853f*k, 16.5f*k, 7.5f*k);
            q.cubicTo(16.5f*k, 5.0147f*k, 14.4853f*k, 3f*k, 12f*k, 3f*k);
            q.close();
            q.moveTo(12f*k, 4.8f*k);
            q.cubicTo(13.4912f*k, 4.8f*k, 14.7f*k, 6.0088f*k, 14.7f*k, 7.5f*k);
            q.cubicTo(14.7f*k, 8.9912f*k, 13.4912f*k, 10.2f*k, 12f*k, 10.2f*k);
            q.cubicTo(10.5088f*k, 10.2f*k, 9.3f*k, 8.9912f*k, 9.3f*k, 7.5f*k);
            q.cubicTo(9.3f*k, 6.0088f*k, 10.5088f*k, 4.8f*k, 12f*k, 4.8f*k);
            q.close();
            q.moveTo(12f*k, 12.9f*k);
            q.cubicTo(8.0235f*k, 12.9f*k, 4.8f*k, 16.1235f*k, 4.8f*k, 20.1f*k);
            q.cubicTo(4.8f*k, 20.5971f*k, 5.2029f*k, 21f*k, 5.7f*k, 21f*k);
            q.cubicTo(6.1971f*k, 21f*k, 6.6f*k, 20.5971f*k, 6.6f*k, 20.1f*k);
            q.cubicTo(6.6f*k, 17.1177f*k, 9.0177f*k, 14.7f*k, 12f*k, 14.7f*k);
            q.cubicTo(14.9823f*k, 14.7f*k, 17.4f*k, 17.1177f*k, 17.4f*k, 20.1f*k);
            q.cubicTo(17.4f*k, 20.5971f*k, 17.8029f*k, 21f*k, 18.3f*k, 21f*k);
            q.cubicTo(18.7971f*k, 21f*k, 19.2f*k, 20.5971f*k, 19.2f*k, 20.1f*k);
            q.cubicTo(19.2f*k, 16.1235f*k, 15.9765f*k, 12.9f*k, 12f*k, 12.9f*k);
            q.close();
            c.drawPath(q, YoutubeNativeGlyphs.filler(p));
        }
    }
    private YoutubeGlyphs() {
    }
}
