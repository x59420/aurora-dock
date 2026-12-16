package com.aurora.dock.apps.momo;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import com.aurora.dock.NativeGlyphs;

/**
 * 陌陌专属图标字形，全部取自官方包：
 * 未选中 = vector drawable ic_tab_* 线框路径（64 视口按 24/64 缩到 24 网格）；
 * 选中 = assets/svga/home_tab_*.svga 里的彩色矢量剪影（官方 fill/stroke 色与路径原值）
 * 垫底 + 同一线框深色描边，和原生选中动画定格一致。
 */
public final class MomoGlyphs {

    // 「首页」ic_tab_home + home_tab_nearby.svga
    public static void mmHome(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path v0 = new Path();
            v0.moveTo(10.703f*k, 12.926f*k);
            v0.cubicTo(10.703f*k, 12.926f*k, 10.909f*k, 12.739f*k, 10.909f*k, 12.739f*k);
            v0.cubicTo(11.723f*k, 11.996f*k, 12.975f*k, 12.019f*k, 13.762f*k, 12.791f*k);
            v0.cubicTo(14.493f*k, 13.507f*k, 14.527f*k, 14.666f*k, 13.856f*k, 15.424f*k);
            v0.cubicTo(13.856f*k, 15.424f*k, 13.773f*k, 15.510f*k, 13.773f*k, 15.510f*k);
            v0.cubicTo(13.773f*k, 15.510f*k, 10.931f*k, 18.266f*k, 10.931f*k, 18.266f*k);
            v0.cubicTo(10.613f*k, 18.577f*k, 10.185f*k, 18.750f*k, 9.739f*k, 18.750f*k);
            v0.cubicTo(9.739f*k, 18.750f*k, 6.086f*k, 18.750f*k, 6.086f*k, 18.750f*k);
            v0.cubicTo(5.629f*k, 18.750f*k, 5.254f*k, 18.394f*k, 5.228f*k, 17.940f*k);
            v0.cubicTo(5.228f*k, 17.940f*k, 4.879f*k, 11.524f*k, 4.879f*k, 11.524f*k);
            v0.cubicTo(4.856f*k, 11.122f*k, 5.021f*k, 10.737f*k, 5.325f*k, 10.478f*k);
            v0.cubicTo(5.325f*k, 10.478f*k, 11.629f*k, 5.082f*k, 11.629f*k, 5.082f*k);
            v0.cubicTo(11.951f*k, 4.808f*k, 12.427f*k, 4.808f*k, 12.750f*k, 5.082f*k);
            v0.cubicTo(12.750f*k, 5.082f*k, 19.050f*k, 10.470f*k, 19.050f*k, 10.470f*k);
            v0.cubicTo(19.358f*k, 10.737f*k, 19.523f*k, 11.126f*k, 19.496f*k, 11.531f*k);
            v0.cubicTo(19.496f*k, 11.531f*k, 19.087f*k, 17.947f*k, 19.087f*k, 17.947f*k);
            v0.cubicTo(19.057f*k, 18.397f*k, 18.683f*k, 18.750f*k, 18.229f*k, 18.750f*k);
            v0.cubicTo(18.229f*k, 18.750f*k, 14.647f*k, 18.750f*k, 14.647f*k, 18.750f*k);
            v0.cubicTo(14.231f*k, 18.750f*k, 13.833f*k, 18.600f*k, 13.522f*k, 18.330f*k);
            v0.cubicTo(13.522f*k, 18.330f*k, 10.737f*k, 15.907f*k, 10.737f*k, 15.907f*k);
            v0.cubicTo(9.904f*k, 15.184f*k, 9.818f*k, 13.924f*k, 10.538f*k, 13.095f*k);
            v0.cubicTo(10.590f*k, 13.035f*k, 10.643f*k, 12.979f*k, 10.703f*k, 12.926f*k);
            v0.close();
            Paint v0p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v0p.setStyle(Paint.Style.FILL);
            v0p.setColor(0xFF6AEFFF);
            c.drawPath(v0, v0p);
            v0p.setStyle(Paint.Style.STROKE);
            v0p.setColor(0xFF6AEFFF);
            v0p.setStrokeWidth(3.375f * k);
            v0p.setStrokeJoin(Paint.Join.ROUND);
            v0p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v0, v0p);
            p = new Paint(p); p.setColor(0xFF1A1A1A);
        }
        Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
        q0.moveTo(10.992f*k, 16.130f*k);
        q0.cubicTo(9.955f*k, 15.228f*k, 9.946f*k, 13.614f*k, 10.963f*k, 12.689f*k);
        q0.lineTo(10.963f*k, 12.689f*k);
        q0.cubicTo(11.743f*k, 11.979f*k, 12.948f*k, 11.995f*k, 13.703f*k, 12.733f*k);
        q0.lineTo(13.703f*k, 12.733f*k);
        q0.cubicTo(14.504f*k, 13.516f*k, 14.501f*k, 14.806f*k, 13.696f*k, 15.586f*k);
        q0.lineTo(10.561f*k, 18.626f*k);
        q0.cubicTo(10.479f*k, 18.706f*k, 10.370f*k, 18.750f*k, 10.256f*k, 18.750f*k);
        q0.lineTo(6.087f*k, 18.750f*k);
        q0.cubicTo(5.630f*k, 18.750f*k, 5.253f*k, 18.394f*k, 5.228f*k, 17.939f*k);
        q0.lineTo(4.877f*k, 11.523f*k);
        q0.cubicTo(4.855f*k, 11.124f*k, 5.021f*k, 10.737f*k, 5.325f*k, 10.477f*k);
        q0.lineTo(11.630f*k, 5.082f*k);
        q0.cubicTo(11.952f*k, 4.806f*k, 12.428f*k, 4.806f*k, 12.751f*k, 5.082f*k);
        q0.lineTo(19.050f*k, 10.472f*k);
        q0.cubicTo(19.358f*k, 10.735f*k, 19.523f*k, 11.127f*k, 19.497f*k, 11.530f*k);
        q0.lineTo(19.086f*k, 17.947f*k);
        q0.cubicTo(19.057f*k, 18.399f*k, 18.682f*k, 18.750f*k, 18.228f*k, 18.750f*k);
        q0.lineTo(14.137f*k, 18.750f*k);
        q0.cubicTo(14.052f*k, 18.750f*k, 13.969f*k, 18.719f*k, 13.905f*k, 18.663f*k);
        q0.lineTo(10.992f*k, 16.130f*k);
        q0.close();
        Paint s0 = new Paint(Paint.ANTI_ALIAS_FLAG);
        s0.setStyle(Paint.Style.STROKE);
        s0.setColor(p.getColor());
        s0.setStrokeWidth(1.125f * k);
        s0.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(q0, s0);
    }

    // 「关注」ic_tab_follow + home_tab_follow.svga
    public static void mmFollow(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path v0 = new Path();
            v0.moveTo(12.000f*k, 19.125f*k);
            v0.cubicTo(17.148f*k, 19.125f*k, 20.250f*k, 12.000f*k, 20.250f*k, 12.000f*k);
            v0.cubicTo(20.250f*k, 12.000f*k, 17.055f*k, 4.875f*k, 12.000f*k, 4.875f*k);
            v0.cubicTo(6.945f*k, 4.875f*k, 3.750f*k, 12.000f*k, 3.750f*k, 12.000f*k);
            v0.cubicTo(3.750f*k, 12.000f*k, 6.852f*k, 19.125f*k, 12.000f*k, 19.125f*k);
            v0.close();
            Paint v0p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v0p.setStyle(Paint.Style.FILL);
            v0p.setColor(0xFFFFD74E);
            c.drawPath(v0, v0p);
            v0p.setStyle(Paint.Style.STROKE);
            v0p.setColor(0xFFFFD74E);
            v0p.setStrokeWidth(3.375f * k);
            v0p.setStrokeJoin(Paint.Join.ROUND);
            v0p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v0, v0p);
            p = new Paint(p); p.setColor(0xFF1A1A1A);
        }
        Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
        q0.moveTo(10.016f*k, 9.936f*k);
        q0.cubicTo(8.660f*k, 11.256f*k, 8.391f*k, 13.257f*k, 9.506f*k, 14.421f*k);
        q0.cubicTo(10.625f*k, 15.589f*k, 12.625f*k, 15.387f*k, 13.984f*k, 14.064f*k);
        q0.cubicTo(15.340f*k, 12.744f*k, 15.609f*k, 10.743f*k, 14.494f*k, 9.579f*k);
        q0.cubicTo(13.375f*k, 8.411f*k, 11.375f*k, 8.613f*k, 10.016f*k, 9.936f*k);
        q0.close();
        q0.moveTo(13.681f*k, 10.357f*k);
        q0.cubicTo(14.324f*k, 11.028f*k, 14.148f*k, 12.334f*k, 13.199f*k, 13.258f*k);
        q0.cubicTo(12.252f*k, 14.181f*k, 10.958f*k, 14.311f*k, 10.319f*k, 13.643f*k);
        q0.cubicTo(9.676f*k, 12.972f*k, 9.852f*k, 11.666f*k, 10.801f*k, 10.742f*k);
        q0.cubicTo(11.748f*k, 9.819f*k, 13.042f*k, 9.689f*k, 13.681f*k, 10.357f*k);
        q0.close();
        c.drawPath(q0, NativeGlyphs.filler(p));
        Path q1 = new Path(); q1.setFillType(Path.FillType.WINDING);
        q1.moveTo(12.000f*k, 4.312f*k);
        q1.cubicTo(8.419f*k, 4.312f*k, 5.524f*k, 6.773f*k, 3.323f*k, 11.579f*k);
        q1.lineTo(3.135f*k, 11.997f*k);
        q1.lineTo(3.234f*k, 12.224f*k);
        q1.cubicTo(5.382f*k, 17.160f*k, 8.308f*k, 19.688f*k, 12.000f*k, 19.688f*k);
        q1.cubicTo(15.692f*k, 19.688f*k, 18.618f*k, 17.160f*k, 20.766f*k, 12.224f*k);
        q1.lineTo(20.865f*k, 11.997f*k);
        q1.lineTo(20.763f*k, 11.770f*k);
        q1.cubicTo(18.552f*k, 6.838f*k, 15.628f*k, 4.312f*k, 12.000f*k, 4.312f*k);
        q1.close();
        q1.moveTo(12.131f*k, 5.439f*k);
        q1.cubicTo(15.098f*k, 5.499f*k, 17.573f*k, 7.601f*k, 19.562f*k, 11.850f*k);
        q1.lineTo(19.634f*k, 12.003f*k);
        q1.lineTo(19.565f*k, 12.156f*k);
        q1.cubicTo(17.603f*k, 16.464f*k, 15.085f*k, 18.562f*k, 12.000f*k, 18.562f*k);
        q1.lineTo(11.866f*k, 18.561f*k);
        q1.cubicTo(8.842f*k, 18.501f*k, 6.369f*k, 16.401f*k, 4.435f*k, 12.156f*k);
        q1.lineTo(4.366f*k, 12.003f*k);
        q1.lineTo(4.438f*k, 11.850f*k);
        q1.lineTo(4.527f*k, 11.661f*k);
        q1.lineTo(4.708f*k, 11.292f*k);
        q1.cubicTo(6.680f*k, 7.357f*k, 9.108f*k, 5.438f*k, 12.000f*k, 5.438f*k);
        q1.lineTo(12.131f*k, 5.439f*k);
        q1.close();
        c.drawPath(q1, NativeGlyphs.filler(p));
    }

    // 「直播」ic_tab_live + home_tab_live.svga
    public static void mmLive(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path v0 = new Path();
            v0.moveTo(6.188f*k, 18.375f*k);
            v0.cubicTo(6.188f*k, 18.375f*k, 14.438f*k, 18.375f*k, 14.438f*k, 18.375f*k);
            v0.cubicTo(15.060f*k, 18.375f*k, 15.562f*k, 17.872f*k, 15.562f*k, 17.250f*k);
            v0.cubicTo(15.562f*k, 17.250f*k, 15.562f*k, 12.982f*k, 15.562f*k, 12.982f*k);
            v0.cubicTo(15.562f*k, 12.776f*k, 15.731f*k, 12.607f*k, 15.938f*k, 12.607f*k);
            v0.cubicTo(16.023f*k, 12.607f*k, 16.110f*k, 12.638f*k, 16.177f*k, 12.694f*k);
            v0.cubicTo(16.177f*k, 12.694f*k, 19.567f*k, 15.495f*k, 19.567f*k, 15.495f*k);
            v0.cubicTo(19.646f*k, 15.562f*k, 19.766f*k, 15.551f*k, 19.833f*k, 15.472f*k);
            v0.cubicTo(19.860f*k, 15.438f*k, 19.875f*k, 15.394f*k, 19.875f*k, 15.352f*k);
            v0.cubicTo(19.875f*k, 15.352f*k, 19.875f*k, 8.648f*k, 19.875f*k, 8.648f*k);
            v0.cubicTo(19.875f*k, 8.546f*k, 19.792f*k, 8.460f*k, 19.688f*k, 8.460f*k);
            v0.cubicTo(19.642f*k, 8.460f*k, 19.601f*k, 8.475f*k, 19.567f*k, 8.505f*k);
            v0.cubicTo(19.567f*k, 8.505f*k, 16.177f*k, 11.306f*k, 16.177f*k, 11.306f*k);
            v0.cubicTo(16.016f*k, 11.438f*k, 15.780f*k, 11.415f*k, 15.648f*k, 11.254f*k);
            v0.cubicTo(15.592f*k, 11.187f*k, 15.562f*k, 11.104f*k, 15.562f*k, 11.018f*k);
            v0.cubicTo(15.562f*k, 11.018f*k, 15.562f*k, 6.750f*k, 15.562f*k, 6.750f*k);
            v0.cubicTo(15.562f*k, 6.127f*k, 15.060f*k, 5.625f*k, 14.438f*k, 5.625f*k);
            v0.cubicTo(14.438f*k, 5.625f*k, 6.188f*k, 5.625f*k, 6.188f*k, 5.625f*k);
            v0.cubicTo(5.565f*k, 5.625f*k, 5.062f*k, 6.127f*k, 5.062f*k, 6.750f*k);
            v0.cubicTo(5.062f*k, 6.750f*k, 5.062f*k, 17.250f*k, 5.062f*k, 17.250f*k);
            v0.cubicTo(5.062f*k, 17.872f*k, 5.565f*k, 18.375f*k, 6.188f*k, 18.375f*k);
            v0.close();
            Paint v0p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v0p.setStyle(Paint.Style.FILL);
            v0p.setColor(0xFFFF82E0);
            c.drawPath(v0, v0p);
            v0p.setStyle(Paint.Style.STROKE);
            v0p.setColor(0xFFFF82E0);
            v0p.setStrokeWidth(3.375f * k);
            v0p.setStrokeJoin(Paint.Join.ROUND);
            v0p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v0, v0p);
            p = new Paint(p); p.setColor(0xFF1A1A1A);
        }
        Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
        q0.moveTo(14.450f*k, 4.875f*k);
        q0.cubicTo(15.375f*k, 4.875f*k, 16.125f*k, 5.625f*k, 16.125f*k, 6.550f*k);
        q0.lineTo(16.125f*k, 10.471f*k);
        q0.lineTo(19.079f*k, 7.564f*k);
        q0.cubicTo(19.409f*k, 7.239f*k, 19.939f*k, 7.243f*k, 20.264f*k, 7.573f*k);
        q0.cubicTo(20.418f*k, 7.730f*k, 20.504f*k, 7.941f*k, 20.504f*k, 8.160f*k);
        q0.lineTo(20.504f*k, 15.044f*k);
        q0.cubicTo(20.504f*k, 15.507f*k, 20.129f*k, 15.882f*k, 19.667f*k, 15.882f*k);
        q0.cubicTo(19.458f*k, 15.882f*k, 19.256f*k, 15.803f*k, 19.102f*k, 15.662f*k);
        q0.lineTo(16.125f*k, 12.942f*k);
        q0.lineTo(16.125f*k, 17.075f*k);
        q0.cubicTo(16.125f*k, 18.000f*k, 15.375f*k, 18.750f*k, 14.450f*k, 18.750f*k);
        q0.lineTo(6.175f*k, 18.750f*k);
        q0.cubicTo(5.250f*k, 18.750f*k, 4.500f*k, 18.000f*k, 4.500f*k, 17.075f*k);
        q0.lineTo(4.500f*k, 6.550f*k);
        q0.cubicTo(4.500f*k, 5.625f*k, 5.250f*k, 4.875f*k, 6.175f*k, 4.875f*k);
        q0.lineTo(14.450f*k, 4.875f*k);
        q0.close();
        q0.moveTo(14.450f*k, 6.000f*k);
        q0.lineTo(6.175f*k, 6.000f*k);
        q0.cubicTo(5.889f*k, 6.000f*k, 5.654f*k, 6.218f*k, 5.628f*k, 6.497f*k);
        q0.lineTo(5.625f*k, 6.550f*k);
        q0.lineTo(5.625f*k, 17.075f*k);
        q0.cubicTo(5.625f*k, 17.361f*k, 5.843f*k, 17.596f*k, 6.122f*k, 17.622f*k);
        q0.lineTo(6.175f*k, 17.625f*k);
        q0.lineTo(14.450f*k, 17.625f*k);
        q0.cubicTo(14.736f*k, 17.625f*k, 14.971f*k, 17.407f*k, 14.997f*k, 17.128f*k);
        q0.lineTo(15.000f*k, 17.075f*k);
        q0.lineTo(15.000f*k, 12.942f*k);
        q0.cubicTo(15.000f*k, 11.985f*k, 16.112f*k, 11.474f*k, 16.836f*k, 12.070f*k);
        q0.lineTo(16.884f*k, 12.112f*k);
        q0.lineTo(19.379f*k, 14.391f*k);
        q0.lineTo(19.379f*k, 8.847f*k);
        q0.lineTo(16.914f*k, 11.273f*k);
        q0.cubicTo(16.218f*k, 11.958f*k, 15.052f*k, 11.491f*k, 15.002f*k, 10.536f*k);
        q0.lineTo(15.000f*k, 10.471f*k);
        q0.lineTo(15.000f*k, 6.550f*k);
        q0.cubicTo(15.000f*k, 6.264f*k, 14.782f*k, 6.029f*k, 14.503f*k, 6.003f*k);
        q0.lineTo(14.450f*k, 6.000f*k);
        q0.close();
        c.drawPath(q0, NativeGlyphs.filler(p));
    }

    // 「消息」ic_tab_chat + home_tab_session.svga
    public static void mmChat(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path v0 = new Path();
            v0.moveTo(6.353f*k, 17.085f*k);
            v0.cubicTo(8.201f*k, 19.050f*k, 11.198f*k, 19.241f*k, 13.856f*k, 17.793f*k);
            v0.cubicTo(14.227f*k, 17.591f*k, 14.542f*k, 17.591f*k, 14.809f*k, 17.793f*k);
            v0.cubicTo(16.526f*k, 19.102f*k, 18.142f*k, 18.859f*k, 18.142f*k, 18.300f*k);
            v0.cubicTo(18.142f*k, 17.966f*k, 17.936f*k, 17.644f*k, 17.688f*k, 17.313f*k);
            v0.cubicTo(17.688f*k, 17.313f*k, 17.366f*k, 16.901f*k, 17.366f*k, 16.901f*k);
            v0.cubicTo(17.299f*k, 16.819f*k, 17.239f*k, 16.736f*k, 17.178f*k, 16.650f*k);
            v0.cubicTo(16.972f*k, 16.357f*k, 16.852f*k, 16.042f*k, 16.819f*k, 15.708f*k);
            v0.cubicTo(19.567f*k, 12.690f*k, 19.151f*k, 8.790f*k, 17.021f*k, 6.529f*k);
            v0.cubicTo(14.681f*k, 4.047f*k, 10.399f*k, 4.399f*k, 7.451f*k, 7.312f*k);
            v0.cubicTo(4.504f*k, 10.230f*k, 4.012f*k, 14.602f*k, 6.353f*k, 17.085f*k);
            v0.close();
            Paint v0p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v0p.setStyle(Paint.Style.FILL);
            v0p.setColor(0xFFFFB057);
            c.drawPath(v0, v0p);
            v0p.setStyle(Paint.Style.STROKE);
            v0p.setColor(0xFFFFB057);
            v0p.setStrokeWidth(3.375f * k);
            v0p.setStrokeJoin(Paint.Join.ROUND);
            v0p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v0, v0p);
            p = new Paint(p); p.setColor(0xFF1A1A1A);
        }
        Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
        q0.moveTo(7.056f*k, 6.914f*k);
        q0.cubicTo(3.907f*k, 10.029f*k, 3.377f*k, 14.749f*k, 5.943f*k, 17.472f*k);
        q0.cubicTo(7.948f*k, 19.599f*k, 11.203f*k, 19.877f*k, 14.125f*k, 18.286f*k);
        q0.cubicTo(14.313f*k, 18.184f*k, 14.394f*k, 18.184f*k, 14.466f*k, 18.240f*k);
        q0.cubicTo(16.251f*k, 19.601f*k, 18.706f*k, 19.731f*k, 18.706f*k, 18.300f*k);
        q0.cubicTo(18.706f*k, 17.954f*k, 18.583f*k, 17.635f*k, 18.360f*k, 17.291f*k);
        q0.lineTo(18.293f*k, 17.188f*k);
        q0.lineTo(18.222f*k, 17.089f*k);
        q0.lineTo(18.167f*k, 17.015f*k);
        q0.lineTo(18.018f*k, 16.823f*k);
        q0.lineTo(17.827f*k, 16.581f*k);
        q0.lineTo(17.723f*k, 16.445f*k);
        q0.lineTo(17.639f*k, 16.328f*k);
        q0.lineTo(17.586f*k, 16.247f*k);
        q0.cubicTo(17.519f*k, 16.138f*k, 17.467f*k, 16.026f*k, 17.431f*k, 15.911f*k);
        q0.lineTo(17.421f*k, 15.874f*k);
        q0.lineTo(17.431f*k, 15.862f*k);
        q0.cubicTo(20.004f*k, 12.834f*k, 19.879f*k, 8.742f*k, 17.430f*k, 6.143f*k);
        q0.cubicTo(14.884f*k, 3.442f*k, 10.315f*k, 3.784f*k, 7.162f*k, 6.809f*k);
        q0.lineTo(7.056f*k, 6.914f*k);
        q0.close();
        q0.moveTo(16.612f*k, 6.915f*k);
        q0.cubicTo(18.721f*k, 9.153f*k, 18.779f*k, 12.719f*k, 16.401f*k, 15.330f*k);
        q0.lineTo(16.230f*k, 15.518f*k);
        q0.lineTo(16.258f*k, 15.771f*k);
        q0.cubicTo(16.305f*k, 16.200f*k, 16.460f*k, 16.603f*k, 16.716f*k, 16.971f*k);
        q0.lineTo(16.817f*k, 17.111f*k);
        q0.lineTo(16.982f*k, 17.326f*k);
        q0.lineTo(17.257f*k, 17.678f*k);
        q0.lineTo(17.326f*k, 17.770f*k);
        q0.lineTo(17.363f*k, 17.823f*k);
        q0.lineTo(17.416f*k, 17.902f*k);
        q0.lineTo(17.452f*k, 17.959f*k);
        q0.cubicTo(17.497f*k, 18.034f*k, 17.529f*k, 18.099f*k, 17.550f*k, 18.155f*k);
        q0.lineTo(17.546f*k, 18.156f*k);
        q0.cubicTo(17.448f*k, 18.181f*k, 17.311f*k, 18.193f*k, 17.149f*k, 18.185f*k);
        q0.cubicTo(16.561f*k, 18.154f*k, 15.844f*k, 17.875f*k, 15.149f*k, 17.345f*k);
        q0.cubicTo(14.694f*k, 16.998f*k, 14.140f*k, 16.998f*k, 13.587f*k, 17.298f*k);
        q0.cubicTo(11.087f*k, 18.659f*k, 8.390f*k, 18.429f*k, 6.762f*k, 16.701f*k);
        q0.cubicTo(4.650f*k, 14.459f*k, 5.103f*k, 10.428f*k, 7.847f*k, 7.713f*k);
        q0.cubicTo(10.584f*k, 5.005f*k, 14.508f*k, 4.683f*k, 16.612f*k, 6.915f*k);
        q0.close();
        c.drawPath(q0, NativeGlyphs.filler(p));
    }

    // 「小宇宙」ic_tab_universe + home_tab_universe.svga
    public static void mmUniverse(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Paint v0p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v0p.setStyle(Paint.Style.FILL);
            v0p.setColor(0xFFFFD4A9);
            c.drawCircle(12.000f*k, 12.000f*k, 6.750f*k, v0p);
            v0p.setStyle(Paint.Style.STROKE);
            v0p.setStrokeWidth(3.375f * k);
            c.drawCircle(12.000f*k, 12.000f*k, 6.750f*k, v0p);
            Path v1 = new Path();
            v1.moveTo(5.610f*k, 12.082f*k);
            v1.cubicTo(3.416f*k, 13.057f*k, 2.096f*k, 14.009f*k, 2.265f*k, 14.639f*k);
            v1.cubicTo(2.558f*k, 15.727f*k, 7.200f*k, 15.427f*k, 12.641f*k, 13.968f*k);
            v1.cubicTo(18.079f*k, 12.513f*k, 22.252f*k, 10.451f*k, 21.960f*k, 9.360f*k);
            v1.cubicTo(21.787f*k, 8.722f*k, 20.107f*k, 8.561f*k, 17.647f*k, 8.835f*k);
            Paint v1p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v1p.setStyle(Paint.Style.STROKE);
            v1p.setColor(0xFFFFD4A9);
            v1p.setStrokeWidth(3.375f * k);
            v1p.setStrokeJoin(Paint.Join.ROUND);
            v1p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v1, v1p);
            p = new Paint(p); p.setColor(0xFF1A1A1A);
        }
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setStyle(Paint.Style.STROKE);
        s.setColor(p.getColor());
        s.setStrokeWidth(1.125f * k);
        s.setStrokeJoin(Paint.Join.ROUND);
        c.drawCircle(12.000f*k, 12.000f*k, 6.750f*k, s);
        Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
        q0.moveTo(5.610f*k, 12.083f*k);
        q0.cubicTo(3.417f*k, 13.057f*k, 2.096f*k, 14.011f*k, 2.264f*k, 14.639f*k);
        q0.cubicTo(2.556f*k, 15.727f*k, 7.201f*k, 15.427f*k, 12.640f*k, 13.970f*k);
        q0.cubicTo(18.079f*k, 12.512f*k, 22.252f*k, 10.449f*k, 21.960f*k, 9.361f*k);
        q0.cubicTo(21.789f*k, 8.721f*k, 20.109f*k, 8.561f*k, 17.647f*k, 8.835f*k);
        Paint s0 = new Paint(Paint.ANTI_ALIAS_FLAG);
        s0.setStyle(Paint.Style.STROKE);
        s0.setColor(p.getColor());
        s0.setStrokeWidth(1.125f * k);
        s0.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(q0, s0);
    }

    // 「更多」ic_tab_more + home_tab_more.svga
    public static void mmMore(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            Path v0 = new Path();
            v0.moveTo(17.921f*k, 15.952f*k);
            v0.cubicTo(17.921f*k, 15.952f*k, 13.638f*k, 14.119f*k, 13.638f*k, 14.119f*k);
            v0.cubicTo(13.095f*k, 13.882f*k, 12.506f*k, 13.762f*k, 11.910f*k, 13.762f*k);
            v0.cubicTo(11.318f*k, 13.762f*k, 10.729f*k, 13.879f*k, 10.178f*k, 14.107f*k);
            v0.cubicTo(10.178f*k, 14.107f*k, 5.715f*k, 15.952f*k, 5.715f*k, 15.952f*k);
            v0.cubicTo(5.434f*k, 16.069f*k, 5.250f*k, 16.342f*k, 5.250f*k, 16.646f*k);
            v0.cubicTo(5.250f*k, 16.646f*k, 5.250f*k, 18.374f*k, 5.250f*k, 18.374f*k);
            v0.cubicTo(5.250f*k, 18.791f*k, 5.588f*k, 19.124f*k, 6.000f*k, 19.124f*k);
            v0.cubicTo(6.000f*k, 19.124f*k, 17.625f*k, 19.124f*k, 17.625f*k, 19.124f*k);
            v0.cubicTo(18.038f*k, 19.124f*k, 18.375f*k, 18.791f*k, 18.375f*k, 18.374f*k);
            v0.cubicTo(18.375f*k, 18.374f*k, 18.375f*k, 16.638f*k, 18.375f*k, 16.638f*k);
            v0.cubicTo(18.375f*k, 16.339f*k, 18.195f*k, 16.069f*k, 17.921f*k, 15.952f*k);
            v0.close();
            Paint v0p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v0p.setStyle(Paint.Style.FILL);
            v0p.setColor(0xFF51ECA2);
            c.drawPath(v0, v0p);
            v0p.setStyle(Paint.Style.STROKE);
            v0p.setColor(0xFF51ECA2);
            v0p.setStrokeWidth(3.375f * k);
            v0p.setStrokeJoin(Paint.Join.ROUND);
            v0p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v0, v0p);
            Path v1 = new Path();
            v1.moveTo(9.118f*k, 10.884f*k);
            v1.cubicTo(10.419f*k, 12.219f*k, 12.646f*k, 12.095f*k, 14.094f*k, 10.614f*k);
            v1.cubicTo(15.541f*k, 9.133f*k, 15.658f*k, 6.850f*k, 14.356f*k, 5.515f*k);
            v1.cubicTo(13.055f*k, 4.180f*k, 10.828f*k, 4.300f*k, 9.381f*k, 5.785f*k);
            v1.cubicTo(7.933f*k, 7.266f*k, 7.817f*k, 9.549f*k, 9.118f*k, 10.884f*k);
            v1.close();
            Paint v1p = new Paint(Paint.ANTI_ALIAS_FLAG);
            v1p.setStyle(Paint.Style.FILL);
            v1p.setColor(0xFF51ECA2);
            c.drawPath(v1, v1p);
            v1p.setStyle(Paint.Style.STROKE);
            v1p.setColor(0xFF51ECA2);
            v1p.setStrokeWidth(3.375f * k);
            v1p.setStrokeJoin(Paint.Join.ROUND);
            v1p.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(v1, v1p);
            p = new Paint(p); p.setColor(0xFF1A1A1A);
        }
        Path q0 = new Path(); q0.setFillType(Path.FillType.WINDING);
        q0.moveTo(11.911f*k, 13.200f*k);
        q0.cubicTo(12.470f*k, 13.200f*k, 13.024f*k, 13.294f*k, 13.556f*k, 13.481f*k);
        q0.lineTo(13.715f*k, 13.540f*k);
        q0.lineTo(13.862f*k, 13.600f*k);
        q0.lineTo(18.142f*k, 15.433f*k);
        q0.cubicTo(18.567f*k, 15.616f*k, 18.862f*k, 16.007f*k, 18.926f*k, 16.479f*k);
        q0.lineTo(18.935f*k, 16.558f*k);
        q0.lineTo(18.938f*k, 16.640f*k);
        q0.lineTo(18.938f*k, 18.375f*k);
        q0.cubicTo(18.938f*k, 19.040f*k, 18.442f*k, 19.594f*k, 17.774f*k, 19.678f*k);
        q0.lineTo(17.702f*k, 19.685f*k);
        q0.lineTo(17.625f*k, 19.688f*k);
        q0.lineTo(6.000f*k, 19.688f*k);
        q0.cubicTo(5.335f*k, 19.688f*k, 4.781f*k, 19.192f*k, 4.697f*k, 18.524f*k);
        q0.lineTo(4.690f*k, 18.452f*k);
        q0.lineTo(4.688f*k, 18.375f*k);
        q0.lineTo(4.688f*k, 16.647f*k);
        q0.cubicTo(4.688f*k, 16.179f*k, 4.936f*k, 15.750f*k, 5.352f*k, 15.507f*k);
        q0.lineTo(5.423f*k, 15.468f*k);
        q0.lineTo(5.498f*k, 15.434f*k);
        q0.lineTo(9.963f*k, 13.587f*k);
        q0.cubicTo(10.581f*k, 13.331f*k, 11.243f*k, 13.200f*k, 11.911f*k, 13.200f*k);
        q0.close();
        q0.moveTo(11.911f*k, 14.325f*k);
        q0.cubicTo(11.442f*k, 14.325f*k, 10.978f*k, 14.408f*k, 10.538f*k, 14.570f*k);
        q0.lineTo(10.393f*k, 14.626f*k);
        q0.lineTo(5.949f*k, 16.464f*k);
        q0.lineTo(5.914f*k, 16.480f*k);
        q0.cubicTo(5.862f*k, 16.506f*k, 5.826f*k, 16.556f*k, 5.816f*k, 16.612f*k);
        q0.lineTo(5.812f*k, 16.647f*k);
        q0.lineTo(5.812f*k, 18.354f*k);
        q0.lineTo(5.813f*k, 18.390f*k);
        q0.cubicTo(5.819f*k, 18.476f*k, 5.885f*k, 18.545f*k, 5.968f*k, 18.560f*k);
        q0.lineTo(6.000f*k, 18.562f*k);
        q0.lineTo(17.604f*k, 18.563f*k);
        q0.lineTo(17.640f*k, 18.562f*k);
        q0.cubicTo(17.726f*k, 18.556f*k, 17.795f*k, 18.490f*k, 17.810f*k, 18.407f*k);
        q0.lineTo(17.812f*k, 18.375f*k);
        q0.lineTo(17.813f*k, 16.662f*k);
        q0.lineTo(17.812f*k, 16.625f*k);
        q0.cubicTo(17.807f*k, 16.567f*k, 17.776f*k, 16.516f*k, 17.729f*k, 16.484f*k);
        q0.lineTo(17.699f*k, 16.468f*k);
        q0.lineTo(13.427f*k, 14.638f*k);
        q0.lineTo(13.299f*k, 14.585f*k);
        q0.cubicTo(12.857f*k, 14.413f*k, 12.386f*k, 14.325f*k, 11.911f*k, 14.325f*k);
        q0.close();
        q0.moveTo(8.978f*k, 5.391f*k);
        q0.cubicTo(10.636f*k, 3.691f*k, 13.226f*k, 3.551f*k, 14.758f*k, 5.122f*k);
        q0.cubicTo(16.283f*k, 6.685f*k, 16.148f*k, 9.315f*k, 14.496f*k, 11.008f*k);
        q0.cubicTo(12.838f*k, 12.707f*k, 10.248f*k, 12.847f*k, 8.716f*k, 11.276f*k);
        q0.cubicTo(7.191f*k, 9.714f*k, 7.327f*k, 7.083f*k, 8.978f*k, 5.391f*k);
        q0.close();
        q0.moveTo(13.953f*k, 5.908f*k);
        q0.cubicTo(12.882f*k, 4.810f*k, 11.017f*k, 4.911f*k, 9.783f*k, 6.176f*k);
        q0.cubicTo(8.541f*k, 7.449f*k, 8.442f*k, 9.384f*k, 9.521f*k, 10.490f*k);
        q0.cubicTo(10.592f*k, 11.588f*k, 12.457f*k, 11.487f*k, 13.691f*k, 10.222f*k);
        q0.cubicTo(14.933f*k, 8.950f*k, 15.032f*k, 7.014f*k, 13.953f*k, 5.908f*k);
        q0.close();
        c.drawPath(q0, NativeGlyphs.filler(p));
    }

    private MomoGlyphs() {
    }
}
