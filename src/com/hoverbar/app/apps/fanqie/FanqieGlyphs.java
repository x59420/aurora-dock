package com.hoverbar.app.apps.fanqie;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;


/**
 * 番茄专属图标字形：底栏五格 Remix Icon A 套（用户选定，2026-12-16），
 * 线框/实心两态同形；book/shelf/drama 是通用兜底字形。共享笔刷在 NativeGlyphs。
 */
public final class FanqieGlyphs {

    public static void book(Canvas c, Paint p, float k, boolean filled) {
        RectF a = new RectF(3.2f * k, 5.0f * k, 8.6f * k, 19.6f * k);
        RectF b = new RectF(9.4f * k, 3.4f * k, 14.8f * k, 19.6f * k);
        Path lean = new Path();
        lean.moveTo(15.6f * k, 5.6f * k);
        lean.lineTo(20.6f * k, 4.2f * k);
        lean.lineTo(22.4f * k, 18.0f * k);
        lean.lineTo(17.4f * k, 19.4f * k);
        lean.close();
        float r = 1.4f * k;
        if (filled) {
            c.drawRoundRect(a, r, r, FanqieNativeGlyphs.filler());
            c.drawRoundRect(b, r, r, FanqieNativeGlyphs.filler());
            c.drawPath(lean, FanqieNativeGlyphs.filler());
            // 书脊 / 书页的细节在实心版里挖出来：两套一眼是同一叠书。
            Path cut = new Path();
            cut.moveTo(5.9f * k, 6.2f * k);
            cut.lineTo(5.9f * k, 18.4f * k);
            cut.moveTo(12.1f * k, 4.6f * k);
            cut.lineTo(12.1f * k, 18.4f * k);
            cut.moveTo(16.6f * k, 7.0f * k);
            cut.lineTo(21.2f * k, 5.7f * k);
            FanqieNativeGlyphs.cutEdge(c, k, cut);
        } else {
            Paint s = FanqieNativeGlyphs.stroker(k);
            c.drawRoundRect(a, r, r, s);
            c.drawRoundRect(b, r, r, s);
            c.drawPath(lean, s);
            Paint s2 = FanqieNativeGlyphs.stroker(k);
            s2.setStrokeWidth(1.2f * k);
            c.drawLine(5.9f * k, 6.2f * k, 5.9f * k, 18.4f * k, s2);
            c.drawLine(12.1f * k, 4.6f * k, 12.1f * k, 18.4f * k, s2);
        }
    }

    public static void shelf(Canvas c, float k, boolean filled) {
        RectF a = new RectF(4.0f * k, 4.6f * k, 7.6f * k, 18.0f * k);
        RectF b = new RectF(8.6f * k, 6.2f * k, 12.2f * k, 18.0f * k);
        RectF d = new RectF(13.4f * k, 3.6f * k, 17.0f * k, 18.0f * k);
        RectF board = new RectF(3.0f * k, 18.4f * k, 21.0f * k, 20.2f * k);
        float r = 1.1f * k;
        if (filled) {
            c.drawRoundRect(a, r, r, FanqieNativeGlyphs.filler());
            c.drawRoundRect(b, r, r, FanqieNativeGlyphs.filler());
            c.drawRoundRect(d, r, r, FanqieNativeGlyphs.filler());
            c.drawRoundRect(board, r, r, FanqieNativeGlyphs.filler());
        } else {
            Paint s = FanqieNativeGlyphs.stroker(k);
            c.drawRoundRect(a, r, r, s);
            c.drawRoundRect(b, r, r, s);
            c.drawRoundRect(d, r, r, s);
            c.drawRoundRect(board, r, r, s);
        }
    }

    public static void drama(Canvas c, float k, boolean filled) {
        RectF screen = new RectF(5.6f * k, 2.8f * k, 18.4f * k, 21.2f * k);
        float r = 3.0f * k;
        Path tri = new Path();
        tri.moveTo(10.4f * k, 8.6f * k);
        tri.lineTo(15.4f * k, 12.0f * k);
        tri.lineTo(10.4f * k, 15.4f * k);
        tri.close();
        if (filled) {
            c.drawRoundRect(screen, r, r, FanqieNativeGlyphs.filler());
            // 三角是有面积的：实心版要整块挖掉，描边清只会留下一圈轮廓。
            FanqieNativeGlyphs.cutFace(c, tri);
        } else {
            Paint s = FanqieNativeGlyphs.stroker(k);
            c.drawRoundRect(screen, r, r, s);
            c.drawPath(tri, FanqieNativeGlyphs.filler());
        }
    }

    /** 书城：Remix Icon book-open 线框/实心两态（用户选 A 套）。 */
    public static void fqMall(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(21.000f*k, 21.000f*k);
            q.lineTo(13.000f*k, 21.000f*k);
            q.lineTo(13.000f*k, 6.000f*k);
            q.cubicTo(13.000f*k, 4.343f*k, 14.343f*k, 3.000f*k, 16.000f*k, 3.000f*k);
            q.lineTo(21.000f*k, 3.000f*k);
            q.cubicTo(21.552f*k, 3.000f*k, 22.000f*k, 3.448f*k, 22.000f*k, 4.000f*k);
            q.lineTo(22.000f*k, 20.000f*k);
            q.cubicTo(22.000f*k, 20.552f*k, 21.552f*k, 21.000f*k, 21.000f*k, 21.000f*k);
            q.close();
            q.moveTo(11.000f*k, 21.000f*k);
            q.lineTo(3.000f*k, 21.000f*k);
            q.cubicTo(2.448f*k, 21.000f*k, 2.000f*k, 20.552f*k, 2.000f*k, 20.000f*k);
            q.lineTo(2.000f*k, 4.000f*k);
            q.cubicTo(2.000f*k, 3.448f*k, 2.448f*k, 3.000f*k, 3.000f*k, 3.000f*k);
            q.lineTo(8.000f*k, 3.000f*k);
            q.cubicTo(9.657f*k, 3.000f*k, 11.000f*k, 4.343f*k, 11.000f*k, 6.000f*k);
            q.lineTo(11.000f*k, 21.000f*k);
            q.close();
            q.moveTo(11.000f*k, 21.000f*k);
            q.lineTo(13.000f*k, 21.000f*k);
            q.lineTo(13.000f*k, 23.000f*k);
            q.lineTo(11.000f*k, 23.000f*k);
            q.lineTo(11.000f*k, 21.000f*k);
            q.close();
        } else {
            q.moveTo(13.000f*k, 21.000f*k);
            q.lineTo(13.000f*k, 23.000f*k);
            q.lineTo(11.000f*k, 23.000f*k);
            q.lineTo(11.000f*k, 21.000f*k);
            q.lineTo(3.000f*k, 21.000f*k);
            q.cubicTo(2.448f*k, 21.000f*k, 2.000f*k, 20.552f*k, 2.000f*k, 20.000f*k);
            q.lineTo(2.000f*k, 4.000f*k);
            q.cubicTo(2.000f*k, 3.448f*k, 2.448f*k, 3.000f*k, 3.000f*k, 3.000f*k);
            q.lineTo(9.000f*k, 3.000f*k);
            q.cubicTo(10.195f*k, 3.000f*k, 11.267f*k, 3.524f*k, 12.000f*k, 4.354f*k);
            q.cubicTo(12.733f*k, 3.524f*k, 13.805f*k, 3.000f*k, 15.000f*k, 3.000f*k);
            q.lineTo(21.000f*k, 3.000f*k);
            q.cubicTo(21.552f*k, 3.000f*k, 22.000f*k, 3.448f*k, 22.000f*k, 4.000f*k);
            q.lineTo(22.000f*k, 20.000f*k);
            q.cubicTo(22.000f*k, 20.552f*k, 21.552f*k, 21.000f*k, 21.000f*k, 21.000f*k);
            q.lineTo(13.000f*k, 21.000f*k);
            q.close();
            q.moveTo(20.000f*k, 19.000f*k);
            q.lineTo(20.000f*k, 5.000f*k);
            q.lineTo(15.000f*k, 5.000f*k);
            q.cubicTo(13.895f*k, 5.000f*k, 13.000f*k, 5.895f*k, 13.000f*k, 7.000f*k);
            q.lineTo(13.000f*k, 19.000f*k);
            q.lineTo(20.000f*k, 19.000f*k);
            q.close();
            q.moveTo(11.000f*k, 19.000f*k);
            q.lineTo(11.000f*k, 7.000f*k);
            q.cubicTo(11.000f*k, 5.895f*k, 10.105f*k, 5.000f*k, 9.000f*k, 5.000f*k);
            q.lineTo(4.000f*k, 5.000f*k);
            q.lineTo(4.000f*k, 19.000f*k);
            q.lineTo(11.000f*k, 19.000f*k);
            q.close();
        }
        c.drawPath(q, FanqieNativeGlyphs.filler(p));
    }

    /** 短剧：Remix Icon play-circle 线框/实心两态（用户选 A 套）。 */
    public static void fqDrama(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(12.000f*k, 22.000f*k);
            q.cubicTo(6.477f*k, 22.000f*k, 2.000f*k, 17.523f*k, 2.000f*k, 12.000f*k);
            q.cubicTo(2.000f*k, 6.477f*k, 6.477f*k, 2.000f*k, 12.000f*k, 2.000f*k);
            q.cubicTo(17.523f*k, 2.000f*k, 22.000f*k, 6.477f*k, 22.000f*k, 12.000f*k);
            q.cubicTo(22.000f*k, 17.523f*k, 17.523f*k, 22.000f*k, 12.000f*k, 22.000f*k);
            q.close();
            q.moveTo(10.622f*k, 8.415f*k);
            q.cubicTo(10.556f*k, 8.371f*k, 10.479f*k, 8.347f*k, 10.400f*k, 8.347f*k);
            q.cubicTo(10.179f*k, 8.347f*k, 10.000f*k, 8.526f*k, 10.000f*k, 8.747f*k);
            q.lineTo(10.000f*k, 15.253f*k);
            q.cubicTo(10.000f*k, 15.332f*k, 10.023f*k, 15.409f*k, 10.067f*k, 15.475f*k);
            q.cubicTo(10.190f*k, 15.658f*k, 10.438f*k, 15.708f*k, 10.622f*k, 15.585f*k);
            q.lineTo(15.501f*k, 12.333f*k);
            q.cubicTo(15.545f*k, 12.303f*k, 15.582f*k, 12.266f*k, 15.612f*k, 12.222f*k);
            q.cubicTo(15.734f*k, 12.038f*k, 15.685f*k, 11.790f*k, 15.501f*k, 11.667f*k);
            q.lineTo(10.622f*k, 8.415f*k);
            q.close();
        } else {
            q.moveTo(12.000f*k, 22.000f*k);
            q.cubicTo(6.477f*k, 22.000f*k, 2.000f*k, 17.523f*k, 2.000f*k, 12.000f*k);
            q.cubicTo(2.000f*k, 6.477f*k, 6.477f*k, 2.000f*k, 12.000f*k, 2.000f*k);
            q.cubicTo(17.523f*k, 2.000f*k, 22.000f*k, 6.477f*k, 22.000f*k, 12.000f*k);
            q.cubicTo(22.000f*k, 17.523f*k, 17.523f*k, 22.000f*k, 12.000f*k, 22.000f*k);
            q.close();
            q.moveTo(12.000f*k, 20.000f*k);
            q.cubicTo(16.418f*k, 20.000f*k, 20.000f*k, 16.418f*k, 20.000f*k, 12.000f*k);
            q.cubicTo(20.000f*k, 7.582f*k, 16.418f*k, 4.000f*k, 12.000f*k, 4.000f*k);
            q.cubicTo(7.582f*k, 4.000f*k, 4.000f*k, 7.582f*k, 4.000f*k, 12.000f*k);
            q.cubicTo(4.000f*k, 16.418f*k, 7.582f*k, 20.000f*k, 12.000f*k, 20.000f*k);
            q.close();
            q.moveTo(10.622f*k, 8.415f*k);
            q.lineTo(15.501f*k, 11.667f*k);
            q.cubicTo(15.685f*k, 11.790f*k, 15.734f*k, 12.038f*k, 15.612f*k, 12.222f*k);
            q.cubicTo(15.582f*k, 12.266f*k, 15.545f*k, 12.303f*k, 15.501f*k, 12.333f*k);
            q.lineTo(10.622f*k, 15.585f*k);
            q.cubicTo(10.438f*k, 15.708f*k, 10.190f*k, 15.658f*k, 10.067f*k, 15.475f*k);
            q.cubicTo(10.023f*k, 15.409f*k, 10.000f*k, 15.332f*k, 10.000f*k, 15.253f*k);
            q.lineTo(10.000f*k, 8.747f*k);
            q.cubicTo(10.000f*k, 8.526f*k, 10.179f*k, 8.347f*k, 10.400f*k, 8.347f*k);
            q.cubicTo(10.479f*k, 8.347f*k, 10.556f*k, 8.371f*k, 10.622f*k, 8.415f*k);
            q.close();
        }
        c.drawPath(q, FanqieNativeGlyphs.filler(p));
    }

    /** 赚钱：Remix Icon money-cny-circle 线框/实心两态（用户选 A 套）。 */
    public static void fqMoney(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(12.005f*k, 22.003f*k);
            q.cubicTo(6.482f*k, 22.003f*k, 2.005f*k, 17.526f*k, 2.005f*k, 12.003f*k);
            q.cubicTo(2.005f*k, 6.480f*k, 6.482f*k, 2.003f*k, 12.005f*k, 2.003f*k);
            q.cubicTo(17.528f*k, 2.003f*k, 22.005f*k, 6.480f*k, 22.005f*k, 12.003f*k);
            q.cubicTo(22.005f*k, 17.526f*k, 17.528f*k, 22.003f*k, 12.005f*k, 22.003f*k);
            q.close();
            q.moveTo(13.005f*k, 13.003f*k);
            q.lineTo(13.005f*k, 12.003f*k);
            q.lineTo(16.005f*k, 12.003f*k);
            q.lineTo(16.005f*k, 10.003f*k);
            q.lineTo(13.419f*k, 10.003f*k);
            q.lineTo(15.540f*k, 7.881f*k);
            q.lineTo(14.126f*k, 6.467f*k);
            q.lineTo(12.005f*k, 8.589f*k);
            q.lineTo(9.884f*k, 6.467f*k);
            q.lineTo(8.469f*k, 7.881f*k);
            q.lineTo(10.591f*k, 10.003f*k);
            q.lineTo(8.005f*k, 10.003f*k);
            q.lineTo(8.005f*k, 12.003f*k);
            q.lineTo(11.005f*k, 12.003f*k);
            q.lineTo(11.005f*k, 13.003f*k);
            q.lineTo(8.005f*k, 13.003f*k);
            q.lineTo(8.005f*k, 15.003f*k);
            q.lineTo(11.005f*k, 15.003f*k);
            q.lineTo(11.005f*k, 17.003f*k);
            q.lineTo(13.005f*k, 17.003f*k);
            q.lineTo(13.005f*k, 15.003f*k);
            q.lineTo(16.005f*k, 15.003f*k);
            q.lineTo(16.005f*k, 13.003f*k);
            q.lineTo(13.005f*k, 13.003f*k);
            q.close();
        } else {
            q.moveTo(12.005f*k, 22.003f*k);
            q.cubicTo(6.482f*k, 22.003f*k, 2.005f*k, 17.526f*k, 2.005f*k, 12.003f*k);
            q.cubicTo(2.005f*k, 6.480f*k, 6.482f*k, 2.003f*k, 12.005f*k, 2.003f*k);
            q.cubicTo(17.528f*k, 2.003f*k, 22.005f*k, 6.480f*k, 22.005f*k, 12.003f*k);
            q.cubicTo(22.005f*k, 17.526f*k, 17.528f*k, 22.003f*k, 12.005f*k, 22.003f*k);
            q.close();
            q.moveTo(12.005f*k, 20.003f*k);
            q.cubicTo(16.423f*k, 20.003f*k, 20.005f*k, 16.421f*k, 20.005f*k, 12.003f*k);
            q.cubicTo(20.005f*k, 7.584f*k, 16.423f*k, 4.003f*k, 12.005f*k, 4.003f*k);
            q.cubicTo(7.587f*k, 4.003f*k, 4.005f*k, 7.584f*k, 4.005f*k, 12.003f*k);
            q.cubicTo(4.005f*k, 16.421f*k, 7.587f*k, 20.003f*k, 12.005f*k, 20.003f*k);
            q.close();
            q.moveTo(13.005f*k, 13.003f*k);
            q.lineTo(16.005f*k, 13.003f*k);
            q.lineTo(16.005f*k, 15.003f*k);
            q.lineTo(13.005f*k, 15.003f*k);
            q.lineTo(13.005f*k, 17.003f*k);
            q.lineTo(11.005f*k, 17.003f*k);
            q.lineTo(11.005f*k, 15.003f*k);
            q.lineTo(8.005f*k, 15.003f*k);
            q.lineTo(8.005f*k, 13.003f*k);
            q.lineTo(11.005f*k, 13.003f*k);
            q.lineTo(11.005f*k, 12.003f*k);
            q.lineTo(8.005f*k, 12.003f*k);
            q.lineTo(8.005f*k, 10.003f*k);
            q.lineTo(10.591f*k, 10.003f*k);
            q.lineTo(8.469f*k, 7.881f*k);
            q.lineTo(9.884f*k, 6.467f*k);
            q.lineTo(12.005f*k, 8.589f*k);
            q.lineTo(14.126f*k, 6.467f*k);
            q.lineTo(15.540f*k, 7.881f*k);
            q.lineTo(13.419f*k, 10.003f*k);
            q.lineTo(16.005f*k, 10.003f*k);
            q.lineTo(16.005f*k, 12.003f*k);
            q.lineTo(13.005f*k, 12.003f*k);
            q.lineTo(13.005f*k, 13.003f*k);
            q.close();
        }
        c.drawPath(q, FanqieNativeGlyphs.filler(p));
    }

    /** 书架：Remix Icon book-2 线框/实心两态（用户选 A 套）。 */
    public static void fqShelf(Canvas c, Paint p, float k, boolean filled) {
        Path q = new Path();
        if (filled) {
            q.moveTo(21.000f*k, 18.000f*k);
            q.lineTo(6.000f*k, 18.000f*k);
            q.cubicTo(5.448f*k, 18.000f*k, 5.000f*k, 18.448f*k, 5.000f*k, 19.000f*k);
            q.cubicTo(5.000f*k, 19.552f*k, 5.448f*k, 20.000f*k, 6.000f*k, 20.000f*k);
            q.lineTo(21.000f*k, 20.000f*k);
            q.lineTo(21.000f*k, 22.000f*k);
            q.lineTo(6.000f*k, 22.000f*k);
            q.cubicTo(4.343f*k, 22.000f*k, 3.000f*k, 20.657f*k, 3.000f*k, 19.000f*k);
            q.lineTo(3.000f*k, 4.000f*k);
            q.cubicTo(3.000f*k, 2.895f*k, 3.895f*k, 2.000f*k, 5.000f*k, 2.000f*k);
            q.lineTo(21.000f*k, 2.000f*k);
            q.lineTo(21.000f*k, 18.000f*k);
            q.close();
            q.moveTo(16.000f*k, 9.000f*k);
            q.lineTo(16.000f*k, 7.000f*k);
            q.lineTo(8.000f*k, 7.000f*k);
            q.lineTo(8.000f*k, 9.000f*k);
            q.lineTo(16.000f*k, 9.000f*k);
            q.close();
        } else {
            q.moveTo(21.000f*k, 18.000f*k);
            q.lineTo(6.000f*k, 18.000f*k);
            q.cubicTo(5.448f*k, 18.000f*k, 5.000f*k, 18.448f*k, 5.000f*k, 19.000f*k);
            q.cubicTo(5.000f*k, 19.552f*k, 5.448f*k, 20.000f*k, 6.000f*k, 20.000f*k);
            q.lineTo(21.000f*k, 20.000f*k);
            q.lineTo(21.000f*k, 22.000f*k);
            q.lineTo(6.000f*k, 22.000f*k);
            q.cubicTo(4.343f*k, 22.000f*k, 3.000f*k, 20.657f*k, 3.000f*k, 19.000f*k);
            q.lineTo(3.000f*k, 4.000f*k);
            q.cubicTo(3.000f*k, 2.895f*k, 3.895f*k, 2.000f*k, 5.000f*k, 2.000f*k);
            q.lineTo(21.000f*k, 2.000f*k);
            q.lineTo(21.000f*k, 18.000f*k);
            q.close();
            q.moveTo(5.000f*k, 16.050f*k);
            q.cubicTo(5.162f*k, 16.017f*k, 5.329f*k, 16.000f*k, 5.500f*k, 16.000f*k);
            q.lineTo(19.000f*k, 16.000f*k);
            q.lineTo(19.000f*k, 4.000f*k);
            q.lineTo(5.000f*k, 4.000f*k);
            q.lineTo(5.000f*k, 16.050f*k);
            q.close();
            q.moveTo(16.000f*k, 9.000f*k);
            q.lineTo(8.000f*k, 9.000f*k);
            q.lineTo(8.000f*k, 7.000f*k);
            q.lineTo(16.000f*k, 7.000f*k);
            q.lineTo(16.000f*k, 9.000f*k);
            q.close();
        }
        c.drawPath(q, FanqieNativeGlyphs.filler(p));
    }

    /** 我的：Remix Icon user-3 线框/实心两态（用户选 A 套）。 */
    public static void fqMine(Canvas c, Paint p, float k, boolean filled) {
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
        c.drawPath(q, FanqieNativeGlyphs.filler(p));
    }

    private FanqieGlyphs() {
    }
}
