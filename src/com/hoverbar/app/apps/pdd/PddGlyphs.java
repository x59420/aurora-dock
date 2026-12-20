package com.hoverbar.app.apps.pdd;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * pdd 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class PddGlyphs {


    public static void ticket(Canvas c, Paint p, float k, boolean filled) {
        RectF box = new RectF(2.8f * k, 5.8f * k, 21.2f * k, 18.2f * k);
        float r = 3.0f * k;
        c.drawRoundRect(box, r, r, p);
        if (filled) {
            Paint cl = PddNativeGlyphs.clear();
            cl.setStyle(Paint.Style.STROKE);
            cl.setStrokeWidth(1.7f * k);
            Path dash = new Path();
            dash.moveTo(14.4f * k, 5.8f * k);
            dash.lineTo(14.4f * k, 18.2f * k);
            dash.moveTo(7.6f * k, 9.4f * k);
            dash.lineTo(10.4f * k, 9.4f * k);
            dash.moveTo(7.6f * k, 12f * k);
            dash.lineTo(10.4f * k, 12f * k);
            dash.moveTo(7.6f * k, 14.6f * k);
            dash.lineTo(10.4f * k, 14.6f * k);
            c.drawPath(dash, cl);
        } else {
            Path ph = new Path();
            ph.moveTo(14.4f * k, 5.8f * k);
            ph.lineTo(14.4f * k, 18.2f * k);
            c.drawPath(ph, p);
            Path dash = new Path();
            dash.moveTo(7.6f * k, 9.4f * k);
            dash.lineTo(10.4f * k, 9.4f * k);
            dash.moveTo(7.6f * k, 12f * k);
            dash.lineTo(10.4f * k, 12f * k);
            dash.moveTo(7.6f * k, 14.6f * k);
            dash.lineTo(10.4f * k, 14.6f * k);
            c.drawPath(dash, p);
        }
    }

    // 官方位图原图（用户2026-12-19定四格换官方位图）：首页 r/e0.webp 线框 / r/e1.webp 实心，见 PddOfficialBitmaps
    public static void pdHome(Canvas c, Paint p, float k, boolean filled) {
        PddOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    // 官方位图原图（用户2026-12-19定四格换官方位图）：多多视频 r/e6.webp 线框 / r/e7.webp 实心，见 PddOfficialBitmaps
    public static void pdTvplay(Canvas c, Paint p, float k, boolean filled) {
        PddOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    // 「点我领券」：服务端下发的底栏活动格，官方包内无此图标（已全包核查），
    // 用户选定 Lucide ticket 细线版（2026-12-16，线宽 1.3 与其余四格对齐）；
    // Lucide 无实心套，选中态为红填充+白色虚线（预览合成版，用户已确认）。
    public static void pdTicket(Canvas c, Paint p, float k, boolean filled) {
        // Lucide ticket 原路径（24 网格）：M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16
        // a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z
        Path q = new Path();
        q.moveTo(2f*k, 9f*k);
        q.arcTo(new RectF(-1f*k, 9f*k, 5f*k, 15f*k), -90f, 180f);
        q.lineTo(2f*k, 17f*k);
        q.arcTo(new RectF(2f*k, 15f*k, 6f*k, 19f*k), 180f, -90f);
        q.lineTo(20f*k, 19f*k);
        q.arcTo(new RectF(18f*k, 15f*k, 22f*k, 19f*k), 90f, -90f);
        q.lineTo(22f*k, 15f*k);
        q.arcTo(new RectF(19f*k, 9f*k, 25f*k, 15f*k), 90f, 180f);
        q.lineTo(22f*k, 7f*k);
        q.arcTo(new RectF(18f*k, 5f*k, 22f*k, 9f*k), 0f, -90f);
        q.lineTo(4f*k, 5f*k);
        q.arcTo(new RectF(2f*k, 5f*k, 6f*k, 9f*k), -90f, -90f);
        q.close();
        Path dash = new Path();
        dash.moveTo(13f*k, 5f*k); dash.lineTo(13f*k, 7f*k);
        dash.moveTo(13f*k, 11f*k); dash.lineTo(13f*k, 13f*k);
        dash.moveTo(13f*k, 17f*k); dash.lineTo(13f*k, 19f*k);
        if (filled) {
            Paint b = new Paint(Paint.ANTI_ALIAS_FLAG);
            b.setStyle(Paint.Style.FILL);
            b.setColor(0xFFE02E24);
            c.drawPath(q, b);
            Paint w = new Paint(Paint.ANTI_ALIAS_FLAG);
            w.setStyle(Paint.Style.STROKE);
            w.setStrokeWidth(1.3f*k);
            w.setStrokeCap(Paint.Cap.ROUND);
            w.setColor(0xFFFFFFFF);
            c.drawPath(dash, w);
        } else {
            Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(1.3f*k);
            s.setStrokeCap(Paint.Cap.ROUND);
            s.setStrokeJoin(Paint.Join.ROUND);
            s.setColor(p.getColor());
            c.drawPath(q, s);
            c.drawPath(dash, s);
        }
    }

    // 官方位图原图（用户2026-12-19定四格换官方位图）：聊天 r/eW.webp 线框 / r/eX.webp 实心，见 PddOfficialBitmaps
    public static void pdChat(Canvas c, Paint p, float k, boolean filled) {
        PddOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    // 官方位图原图（用户2026-12-19定四格换官方位图）：个人中心 r/e4.webp 线框 / r/e5.webp 实心，见 PddOfficialBitmaps
    public static void pdMine(Canvas c, Paint p, float k, boolean filled) {
        PddOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    private PddGlyphs() {
    }
}
