package com.hoverbar.app.apps.qq;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;


/**
 * qq 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 四格底栏图标为官方 Lottie 原始路径（仓库历史 730b251^ 的 ic_qq_*_line/fill.xml 取回，
 * 58 网格含 1.35 视觉缩放，等比对齐现行 24 网格包围盒）；动态未选中星星取选中态白图真路径
 * （旧 line XML 只有弧线）。此前 0.2.15 起是官方 PNG 描摹，2026-12-19 换回真路径。
 */
public final class QqGlyphs {


    public static void star(Canvas c, Paint p, float k, boolean filled) {
        Path s = new Path();
        for (int i = 0; i < 10; i++) {
            float rr = (i % 2 == 0) ? 8.6f : 3.8f;
            double ang = Math.toRadians(-90 + i * 36);
            float x = 12f + (float) (rr * Math.cos(ang));
            float y = 12.2f + (float) (rr * Math.sin(ang));
            if (i == 0) s.moveTo(x * k, y * k);
            else s.lineTo(x * k, y * k);
        }
        s.close();
        c.drawPath(s, p);
    }

    // 消息：官方 Lottie 原始路径（730b251^ 的 ic_qq_message_line/fill.xml 取回，
    // 58 网格含 1.35 视觉缩放，等比对齐现行 24 网格包围盒，造型为真路径非描摹）
    public static void qqMessage(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(3.435f*k, 11.050f*k);
                q.cubicTo(3.435f*k, 7.152f*k, 6.595f*k, 3.992f*k, 10.493f*k, 3.992f*k);
                q.cubicTo(10.493f*k, 3.992f*k, 13.465f*k, 3.992f*k, 13.465f*k, 3.992f*k);
                q.cubicTo(17.362f*k, 3.992f*k, 20.523f*k, 7.152f*k, 20.523f*k, 11.050f*k);
                q.cubicTo(20.523f*k, 14.587f*k, 17.921f*k, 17.517f*k, 14.526f*k, 18.029f*k);
                q.cubicTo(14.526f*k, 18.029f*k, 14.891f*k, 20.352f*k, 14.891f*k, 20.352f*k);
                q.cubicTo(14.935f*k, 20.635f*k, 14.644f*k, 20.852f*k, 14.386f*k, 20.728f*k);
                q.cubicTo(14.386f*k, 20.728f*k, 7.702f*k, 17.535f*k, 7.702f*k, 17.535f*k);
                q.cubicTo(7.535f*k, 17.463f*k, 7.371f*k, 17.384f*k, 7.210f*k, 17.300f*k);
                q.cubicTo(7.210f*k, 17.300f*k, 7.199f*k, 17.295f*k, 7.199f*k, 17.295f*k);
                q.cubicTo(7.199f*k, 17.295f*k, 7.200f*k, 17.295f*k, 7.200f*k, 17.295f*k);
                q.cubicTo(4.961f*k, 16.112f*k, 3.435f*k, 13.759f*k, 3.435f*k, 11.050f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFF0099FF); c.drawPath(q, s); }
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(14.953f*k, 9.228f*k);
                q.cubicTo(15.580f*k, 9.228f*k, 16.090f*k, 9.737f*k, 16.090f*k, 10.364f*k);
                q.cubicTo(16.090f*k, 10.992f*k, 15.580f*k, 11.501f*k, 14.953f*k, 11.501f*k);
                q.cubicTo(14.326f*k, 11.501f*k, 13.816f*k, 10.992f*k, 13.816f*k, 10.364f*k);
                q.cubicTo(13.816f*k, 9.737f*k, 14.326f*k, 9.228f*k, 14.953f*k, 9.228f*k);
                q.close();
                q.moveTo(9.043f*k, 9.228f*k);
                q.cubicTo(9.670f*k, 9.228f*k, 10.179f*k, 9.737f*k, 10.179f*k, 10.364f*k);
                q.cubicTo(10.179f*k, 10.992f*k, 9.670f*k, 11.501f*k, 9.043f*k, 11.501f*k);
                q.cubicTo(8.415f*k, 11.501f*k, 7.906f*k, 10.992f*k, 7.906f*k, 10.364f*k);
                q.cubicTo(7.906f*k, 9.737f*k, 8.415f*k, 9.228f*k, 9.043f*k, 9.228f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFFFFFF); c.drawPath(q, s); }
            }
        } else {
            {
                Path q = new Path();
                q.moveTo(15.976f*k, 5.329f*k);
                q.cubicTo(18.188f*k, 6.339f*k, 19.725f*k, 8.569f*k, 19.725f*k, 11.159f*k);
                q.cubicTo(19.725f*k, 14.369f*k, 17.364f*k, 17.028f*k, 14.283f*k, 17.492f*k);
                q.cubicTo(14.283f*k, 17.492f*k, 14.614f*k, 19.600f*k, 14.614f*k, 19.600f*k);
                q.cubicTo(14.654f*k, 19.857f*k, 14.390f*k, 20.054f*k, 14.156f*k, 19.942f*k);
                q.cubicTo(14.156f*k, 19.942f*k, 8.090f*k, 17.044f*k, 8.090f*k, 17.044f*k);
                q.cubicTo(7.938f*k, 16.978f*k, 7.789f*k, 16.907f*k, 7.644f*k, 16.830f*k);
                q.cubicTo(7.644f*k, 16.830f*k, 7.634f*k, 16.826f*k, 7.634f*k, 16.826f*k);
                q.cubicTo(7.634f*k, 16.826f*k, 7.635f*k, 16.826f*k, 7.635f*k, 16.826f*k);
                q.cubicTo(5.602f*k, 15.752f*k, 4.217f*k, 13.617f*k, 4.217f*k, 11.159f*k);
                q.cubicTo(4.217f*k, 11.159f*k, 4.217f*k, 11.159f*k, 4.217f*k, 11.159f*k);
                q.cubicTo(4.217f*k, 7.621f*k, 7.085f*k, 4.754f*k, 10.623f*k, 4.754f*k);
                q.cubicTo(10.623f*k, 4.754f*k, 13.320f*k, 4.754f*k, 13.320f*k, 4.754f*k);
                q.cubicTo(14.267f*k, 4.754f*k, 15.167f*k, 4.960f*k, 15.976f*k, 5.329f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.650f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
        }
    }

    // 频道：官方 Lottie 原始路径（730b251^ 的 ic_qq_channel_line/fill.xml 取回，
    // 58 网格含 1.35 视觉缩放，等比对齐现行 24 网格包围盒，造型为真路径非描摹）
    public static void qqChannel(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(11.99f*k, 3.545f*k);
                q.cubicTo(16.742f*k, 3.545f*k, 20.599f*k, 7.403f*k, 20.599f*k, 12.154f*k);
                q.cubicTo(20.599f*k, 16.906f*k, 16.742f*k, 20.764f*k, 11.99f*k, 20.764f*k);
                q.cubicTo(7.238f*k, 20.764f*k, 3.381f*k, 16.906f*k, 3.381f*k, 12.154f*k);
                q.cubicTo(3.381f*k, 7.403f*k, 7.238f*k, 3.545f*k, 11.99f*k, 3.545f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFF0099FF); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(14.936f*k, 13.855f*k);
                q.cubicTo(14.936f*k, 13.855f*k, 16.232f*k, 13.850f*k, 16.574f*k, 13.849f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(0xFFFFFFFF);
                  s.setStrokeWidth(1.640f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(7.175f*k, 13.950f*k);
                q.cubicTo(7.175f*k, 13.950f*k, 12.157f*k, 13.943f*k, 12.157f*k, 13.943f*k);
                q.cubicTo(12.157f*k, 13.943f*k, 13.663f*k, 16.092f*k, 13.781f*k, 16.293f*k);
                q.cubicTo(13.900f*k, 16.494f*k, 14.209f*k, 16.573f*k, 14.255f*k, 16.249f*k);
                q.cubicTo(14.312f*k, 15.836f*k, 15.374f*k, 7.623f*k, 15.374f*k, 7.623f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(0xFFFFFFFF);
                  s.setStrokeWidth(1.640f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(8.920f*k, 16.375f*k);
                q.cubicTo(8.920f*k, 16.375f*k, 10.206f*k, 7.613f*k, 10.206f*k, 7.613f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(0xFFFFFFFF);
                  s.setStrokeWidth(1.640f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(7.948f*k, 9.426f*k);
                q.cubicTo(7.948f*k, 9.426f*k, 16.901f*k, 9.425f*k, 16.901f*k, 9.425f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(0xFFFFFFFF);
                  s.setStrokeWidth(1.640f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
        } else {
            {
                Path q = new Path();
                q.moveTo(16.483f*k, 15.368f*k);
                q.cubicTo(16.483f*k, 15.368f*k, 18.569f*k, 15.368f*k, 19.120f*k, 15.368f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.645f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(3.866f*k, 15.361f*k);
                q.cubicTo(3.866f*k, 15.361f*k, 12.277f*k, 15.361f*k, 12.277f*k, 15.361f*k);
                q.cubicTo(12.277f*k, 15.361f*k, 14.784f*k, 19.257f*k, 14.903f*k, 19.458f*k);
                q.cubicTo(15.021f*k, 19.660f*k, 15.330f*k, 19.760f*k, 15.378f*k, 19.414f*k);
                q.cubicTo(15.426f*k, 19.069f*k, 17.292f*k, 4.731f*k, 17.292f*k, 4.731f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.645f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(6.890f*k, 19.676f*k);
                q.cubicTo(6.890f*k, 19.676f*k, 9.154f*k, 4.734f*k, 9.154f*k, 4.734f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.645f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(5.257f*k, 8.337f*k);
                q.cubicTo(5.257f*k, 8.337f*k, 20.193f*k, 8.337f*k, 20.193f*k, 8.337f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.645f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
        }
    }

    // 联系人：官方 Lottie 原始路径（730b251^ 的 ic_qq_contact_line/fill.xml 取回，
    // 58 网格含 1.35 视觉缩放，等比对齐现行 24 网格包围盒，造型为真路径非描摹）
    public static void qqContact(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(10.589f*k, 14.157f*k);
                q.cubicTo(10.643f*k, 14.223f*k, 10.759f*k, 14.345f*k, 10.821f*k, 14.417f*k);
                q.cubicTo(11.250f*k, 14.830f*k, 11.956f*k, 15.703f*k, 12.109f*k, 15.787f*k);
                q.cubicTo(12.263f*k, 15.805f*k, 12.913f*k, 15.021f*k, 13.150f*k, 14.788f*k);
                q.cubicTo(13.293f*k, 14.632f*k, 13.477f*k, 14.411f*k, 13.571f*k, 14.280f*k);
                q.cubicTo(13.656f*k, 14.196f*k, 13.755f*k, 14.029f*k, 13.822f*k, 14.032f*k);
                q.cubicTo(17.242f*k, 14.135f*k, 19.983f*k, 16.871f*k, 19.983f*k, 20.231f*k);
                q.cubicTo(19.983f*k, 20.611f*k, 19.666f*k, 20.92f*k, 19.276f*k, 20.92f*k);
                q.cubicTo(19.276f*k, 20.92f*k, 4.979f*k, 20.92f*k, 4.979f*k, 20.92f*k);
                q.cubicTo(4.589f*k, 20.92f*k, 4.272f*k, 20.611f*k, 4.272f*k, 20.231f*k);
                q.cubicTo(4.272f*k, 16.866f*k, 7.021f*k, 14.127f*k, 10.449f*k, 14.031f*k);
                q.cubicTo(10.501f*k, 14.067f*k, 10.526f*k, 14.103f*k, 10.589f*k, 14.157f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFF0099FF); c.drawPath(q, s); }
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(16.260f*k, 7.814f*k);
                q.cubicTo(16.260f*k, 10.065f*k, 14.436f*k, 11.889f*k, 12.185f*k, 11.889f*k);
                q.cubicTo(9.934f*k, 11.889f*k, 8.109f*k, 10.065f*k, 8.109f*k, 7.814f*k);
                q.cubicTo(8.109f*k, 6.999f*k, 8.349f*k, 6.241f*k, 8.760f*k, 5.604f*k);
                q.cubicTo(9.172f*k, 4.967f*k, 8.711f*k, 4.346f*k, 8.494f*k, 4.007f*k);
                q.cubicTo(8.424f*k, 3.899f*k, 8.265f*k, 3.738f*k, 8.393f*k, 3.738f*k);
                q.cubicTo(8.393f*k, 3.738f*k, 12.185f*k, 3.738f*k, 12.185f*k, 3.738f*k);
                q.cubicTo(14.436f*k, 3.738f*k, 16.260f*k, 5.563f*k, 16.260f*k, 7.814f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFF0099FF); c.drawPath(q, s); }
            }
        } else {
            {
                Path q = new Path();
                q.moveTo(14.819f*k, 11.343f*k);
                q.cubicTo(14.134f*k, 11.957f*k, 13.230f*k, 12.329f*k, 12.239f*k, 12.329f*k);
                q.cubicTo(10.102f*k, 12.329f*k, 8.369f*k, 10.597f*k, 8.369f*k, 8.460f*k);
                q.cubicTo(8.369f*k, 7.687f*k, 8.596f*k, 6.967f*k, 8.987f*k, 6.362f*k);
                q.cubicTo(9.378f*k, 5.758f*k, 8.940f*k, 5.168f*k, 8.734f*k, 4.846f*k);
                q.cubicTo(8.668f*k, 4.743f*k, 8.516f*k, 4.591f*k, 8.638f*k, 4.591f*k);
                q.cubicTo(8.638f*k, 4.591f*k, 12.239f*k, 4.591f*k, 12.239f*k, 4.591f*k);
                q.cubicTo(14.376f*k, 4.591f*k, 16.107f*k, 6.323f*k, 16.107f*k, 8.460f*k);
                q.cubicTo(16.107f*k, 8.460f*k, 16.107f*k, 8.460f*k, 16.107f*k, 8.460f*k);
                q.cubicTo(16.107f*k, 9.606f*k, 15.610f*k, 10.635f*k, 14.819f*k, 11.343f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.651f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path();
                q.moveTo(14.487f*k, 15.164f*k);
                q.cubicTo(14.301f*k, 15.142f*k, 14.113f*k, 15.131f*k, 13.922f*k, 15.131f*k);
                q.cubicTo(13.000f*k, 15.131f*k, 11.417f*k, 15.131f*k, 10.496f*k, 15.131f*k);
                q.cubicTo(10.496f*k, 15.131f*k, 10.496f*k, 15.131f*k, 10.496f*k, 15.131f*k);
                q.cubicTo(7.821f*k, 15.131f*k, 5.653f*k, 17.300f*k, 5.653f*k, 19.974f*k);
                q.cubicTo(5.653f*k, 20.063f*k, 5.725f*k, 20.136f*k, 5.814f*k, 20.136f*k);
                q.cubicTo(5.814f*k, 20.136f*k, 18.603f*k, 20.136f*k, 18.603f*k, 20.136f*k);
                q.cubicTo(18.692f*k, 20.136f*k, 18.765f*k, 20.063f*k, 18.765f*k, 19.974f*k);
                q.cubicTo(18.765f*k, 17.491f*k, 16.895f*k, 15.444f*k, 14.487f*k, 15.164f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.651f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
        }
    }

    // 动态：官方 Lottie 原始路径（730b251^ 的 ic_qq_activity_line/fill.xml 取回，
    // 58 网格含 1.35 视觉缩放，等比对齐现行 24 网格包围盒，造型为真路径非描摹）
    public static void qqActivity(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(12.208f*k, 3.766f*k);
                q.cubicTo(16.794f*k, 3.766f*k, 20.518f*k, 7.490f*k, 20.518f*k, 12.076f*k);
                q.cubicTo(20.518f*k, 16.662f*k, 16.794f*k, 20.385f*k, 12.208f*k, 20.385f*k);
                q.cubicTo(7.622f*k, 20.385f*k, 3.899f*k, 16.662f*k, 3.899f*k, 12.076f*k);
                q.cubicTo(3.899f*k, 7.490f*k, 7.622f*k, 3.766f*k, 12.208f*k, 3.766f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFF0099FF); c.drawPath(q, s); }
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(14.388f*k, 12.170f*k);
                q.cubicTo(14.641f*k, 12.055f*k, 16.411f*k, 11.278f*k, 16.411f*k, 11.278f*k);
                q.cubicTo(16.411f*k, 11.278f*k, 18.056f*k, 12.023f*k, 18.392f*k, 12.173f*k);
                q.cubicTo(18.729f*k, 12.322f*k, 18.912f*k, 12.085f*k, 18.820f*k, 11.872f*k);
                q.cubicTo(18.729f*k, 11.660f*k, 17.891f*k, 9.803f*k, 17.891f*k, 9.803f*k);
                q.cubicTo(17.891f*k, 9.803f*k, 18.678f*k, 8.049f*k, 18.805f*k, 7.759f*k);
                q.cubicTo(18.933f*k, 7.468f*k, 18.650f*k, 7.335f*k, 18.433f*k, 7.431f*k);
                q.cubicTo(18.215f*k, 7.528f*k, 16.411f*k, 8.327f*k, 16.411f*k, 8.327f*k);
                q.cubicTo(16.411f*k, 8.327f*k, 14.617f*k, 7.523f*k, 14.378f*k, 7.420f*k);
                q.cubicTo(14.062f*k, 7.270f*k, 13.905f*k, 7.522f*k, 14.006f*k, 7.746f*k);
                q.cubicTo(14.107f*k, 7.970f*k, 14.931f*k, 9.803f*k, 14.931f*k, 9.803f*k);
                q.cubicTo(14.931f*k, 9.803f*k, 14.187f*k, 11.500f*k, 14.085f*k, 11.732f*k);
                q.cubicTo(13.932f*k, 12.084f*k, 14.135f*k, 12.285f*k, 14.388f*k, 12.170f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFFFFFF); c.drawPath(q, s); }
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(14.245f*k, 11.645f*k);
                q.cubicTo(14.245f*k, 11.645f*k, 14.245f*k, 11.645f*k, 14.245f*k, 11.645f*k);
                q.cubicTo(14.245f*k, 11.645f*k, 14.245f*k, 11.645f*k, 14.245f*k, 11.645f*k);
                q.cubicTo(14.245f*k, 11.645f*k, 14.245f*k, 11.645f*k, 14.245f*k, 11.645f*k);
                q.cubicTo(15.143f*k, 10.677f*k, 15.598f*k, 11.335f*k, 14.979f*k, 12.005f*k);
                q.cubicTo(14.979f*k, 12.005f*k, 14.979f*k, 12.005f*k, 14.979f*k, 12.005f*k);
                q.cubicTo(14.979f*k, 12.005f*k, 14.979f*k, 12.005f*k, 14.979f*k, 12.005f*k);
                q.cubicTo(14.979f*k, 12.005f*k, 14.979f*k, 12.005f*k, 14.979f*k, 12.005f*k);
                q.cubicTo(15.598f*k, 11.335f*k, 15.143f*k, 10.677f*k, 14.245f*k, 11.645f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFFFFFF); c.drawPath(q, s); }
            }
        } else {
            {
                Path q = new Path();
                q.moveTo(19.544f*k, 12.634f*k);
                q.cubicTo(19.296f*k, 16.465f*k, 16.111f*k, 19.495f*k, 12.218f*k, 19.495f*k);
                q.cubicTo(10.073f*k, 19.495f*k, 8.143f*k, 18.576f*k, 6.801f*k, 17.110f*k);
                q.cubicTo(6.171f*k, 16.422f*k, 5.671f*k, 15.614f*k, 5.338f*k, 14.724f*k);
                q.cubicTo(5.039f*k, 13.924f*k, 4.876f*k, 13.058f*k, 4.876f*k, 12.154f*k);
                q.cubicTo(4.876f*k, 8.099f*k, 8.163f*k, 4.812f*k, 12.218f*k, 4.812f*k);
                q.moveTo(19.559f*k, 12.154f*k);
                q.cubicTo(19.559f*k, 12.315f*k, 19.554f*k, 12.475f*k, 19.544f*k, 12.634f*k);
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.STROKE); s.setColor(p.getColor());
                  s.setStrokeWidth(1.637f*k); s.setStrokeCap(Paint.Cap.ROUND); s.setStrokeJoin(Paint.Join.ROUND); c.drawPath(q, s); }
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(14.388f*k, 12.170f*k);
                q.cubicTo(14.641f*k, 12.055f*k, 16.411f*k, 11.278f*k, 16.411f*k, 11.278f*k);
                q.cubicTo(16.411f*k, 11.278f*k, 18.056f*k, 12.023f*k, 18.392f*k, 12.173f*k);
                q.cubicTo(18.729f*k, 12.322f*k, 18.912f*k, 12.085f*k, 18.820f*k, 11.872f*k);
                q.cubicTo(18.729f*k, 11.660f*k, 17.891f*k, 9.803f*k, 17.891f*k, 9.803f*k);
                q.cubicTo(17.891f*k, 9.803f*k, 18.678f*k, 8.049f*k, 18.805f*k, 7.759f*k);
                q.cubicTo(18.933f*k, 7.468f*k, 18.650f*k, 7.335f*k, 18.433f*k, 7.431f*k);
                q.cubicTo(18.215f*k, 7.528f*k, 16.411f*k, 8.327f*k, 16.411f*k, 8.327f*k);
                q.cubicTo(16.411f*k, 8.327f*k, 14.617f*k, 7.523f*k, 14.378f*k, 7.420f*k);
                q.cubicTo(14.062f*k, 7.270f*k, 13.905f*k, 7.522f*k, 14.006f*k, 7.746f*k);
                q.cubicTo(14.107f*k, 7.970f*k, 14.931f*k, 9.803f*k, 14.931f*k, 9.803f*k);
                q.cubicTo(14.931f*k, 9.803f*k, 14.187f*k, 11.500f*k, 14.085f*k, 11.732f*k);
                q.cubicTo(13.932f*k, 12.084f*k, 14.135f*k, 12.285f*k, 14.388f*k, 12.170f*k);
                q.close();
                { Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(p.getColor()); c.drawPath(q, s); }
            }
        }
    }
    private QqGlyphs() {
    }
}
