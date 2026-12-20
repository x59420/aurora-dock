package com.hoverbar.app.apps.telecom;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * 中国电信底栏图标：首页/我的官方位图原图，看看/逛逛官方旧图兜底
 * （见 TelecomOfficialBitmaps），描摹路径已删除。
 *
 * 14.0.0 五格改名：首页/看看/逛逛/消息/我的。官方包 14.0.0 与
 * 13.3.0 的 ic_main_* 逐字节相同、包内无看看/逛逛/消息新图标资源，
 * 新图标只能是运行时下发到原生底栏 ImageView 的 drawable。故
 * 看看/逛逛/消息三格运行时抓原生 drawable 原图渲染
 * （TelecomChrome.captureTabIcons，抓到优先），失败回落下面兜底。
 */
public final class TelecomGlyphs {

    /** 运行时抓到的原生图标原图 [格][0=未选中 1=选中]，用看看/逛逛/消息。 */
    private static final Bitmap[][] CAPTURED = new Bitmap[5][2];

    public static synchronized void setCaptured(int index, boolean filled, Bitmap b) {
        if (index < 0 || index >= CAPTURED.length || b == null) return;
        CAPTURED[index][filled ? 1 : 0] = b;
    }

    public static synchronized Bitmap captured(int index, boolean filled) {
        if (index < 0 || index >= CAPTURED.length) return null;
        Bitmap b = CAPTURED[index][filled ? 1 : 0];
        return b != null && !b.isRecycled() ? b : null;
    }

    // 「首页」官方 ic_main_home_nor/pre 位图原图
    public static void tcHome(Canvas c, Paint p, float k, boolean filled) {
        TelecomOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    // 「看看」兜底：官方旧 ic_main_service_nor/pre 位图原图（运行时抓优先）
    public static void tcService(Canvas c, Paint p, float k, boolean filled) {
        TelecomOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    // 「逛逛」兜底：官方旧 ic_main_life_nor/pre 位图原图（运行时抓优先）
    public static void tcLife(Canvas c, Paint p, float k, boolean filled) {
        TelecomOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    // 「消息」真机为铃铛（官方包 ic_main_msg_* 是气泡，与真机不一致，按真机形状画铃铛）
    public static void tcMsg(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        q.moveTo(12f*k, 3.2f*k);
        q.cubicTo(8.6f*k, 3.2f*k, 6.2f*k, 5.8f*k, 6.2f*k, 9.4f*k);
        q.lineTo(6.2f*k, 13.6f*k);
        q.cubicTo(6.2f*k, 15.2f*k, 5.4f*k, 16.6f*k, 4.2f*k, 17.8f*k);
        q.cubicTo(3.8f*k, 18.2f*k, 4.1f*k, 18.9f*k, 4.7f*k, 18.9f*k);
        q.lineTo(19.3f*k, 18.9f*k);
        q.cubicTo(19.9f*k, 18.9f*k, 20.2f*k, 18.2f*k, 19.8f*k, 17.8f*k);
        q.cubicTo(18.6f*k, 16.6f*k, 17.8f*k, 15.2f*k, 17.8f*k, 13.6f*k);
        q.lineTo(17.8f*k, 9.4f*k);
        q.cubicTo(17.8f*k, 5.8f*k, 15.4f*k, 3.2f*k, 12f*k, 3.2f*k);
        q.close();
        if (filled) {
            Paint b = new Paint(Paint.ANTI_ALIAS_FLAG);
            b.setStyle(Paint.Style.FILL);
            b.setColor(0xFF2E6BFF);
            c.drawPath(q, b);
            c.drawCircle(12f*k, 20.6f*k, 1.7f*k, b);
        } else {
            c.drawPath(q, TelecomNativeGlyphs.stroker(p, k));
            c.drawCircle(12f*k, 20.6f*k, 1.55f*k, TelecomNativeGlyphs.filler(p));
        }
    }

    // 「我」官方 ic_main_i_nor/pre 位图原图
    public static void tcMine(Canvas c, Paint p, float k, boolean filled) {
        TelecomOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    private TelecomGlyphs() {
    }
}
