package com.aurora.dock.apps.x;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import com.aurora.dock.NativeGlyphs;

/**
 * x 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class XGlyphs {


    public static void xHome(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(10.059f * k, 2.593f * k);
            g.cubicTo(11.234f * k, 1.809f * k, 12.766f * k, 1.809f * k, 13.941f * k, 2.593f * k);
            g.lineTo(20.441f * k, 6.926f * k);
            g.cubicTo(21.415f * k, 7.575f * k, 22.000f * k, 8.668f * k, 22.000f * k, 9.838f * k);
            g.lineTo(22.000f * k, 18.500f * k);
            g.cubicTo(22.000f * k, 20.433f * k, 20.433f * k, 22.000f * k, 18.500f * k, 22.000f * k);
            g.lineTo(14.250f * k, 22.000f * k);
            g.lineTo(14.250f * k, 16.750f * k);
            g.cubicTo(14.250f * k, 15.507f * k, 13.243f * k, 14.500f * k, 12.000f * k, 14.500f * k);
            g.cubicTo(10.757f * k, 14.500f * k, 9.750f * k, 15.507f * k, 9.750f * k, 16.750f * k);
            g.lineTo(9.750f * k, 22.000f * k);
            g.lineTo(5.500f * k, 22.000f * k);
            g.cubicTo(3.567f * k, 22.000f * k, 2.000f * k, 20.433f * k, 2.000f * k, 18.500f * k);
            g.lineTo(2.000f * k, 9.838f * k);
            g.cubicTo(2.000f * k, 8.668f * k, 2.585f * k, 7.575f * k, 3.559f * k, 6.926f * k);
            g.lineTo(10.059f * k, 2.593f * k);
            g.close();
        } else {
            g.moveTo(20.000f * k, 9.838f * k);
            g.cubicTo(20.000f * k, 9.336f * k, 19.749f * k, 8.868f * k, 19.332f * k, 8.590f * k);
            g.lineTo(12.832f * k, 4.257f * k);
            g.cubicTo(12.328f * k, 3.921f * k, 11.672f * k, 3.921f * k, 11.168f * k, 4.257f * k);
            g.lineTo(4.668f * k, 8.590f * k);
            g.cubicTo(4.251f * k, 8.868f * k, 4.000f * k, 9.336f * k, 4.000f * k, 9.838f * k);
            g.lineTo(4.000f * k, 18.500f * k);
            g.cubicTo(4.000f * k, 19.328f * k, 4.672f * k, 20.000f * k, 5.500f * k, 20.000f * k);
            g.lineTo(8.500f * k, 20.000f * k);
            g.lineTo(8.500f * k, 16.500f * k);
            g.cubicTo(8.500f * k, 14.567f * k, 10.067f * k, 13.000f * k, 12.000f * k, 13.000f * k);
            g.cubicTo(13.933f * k, 13.000f * k, 15.500f * k, 14.567f * k, 15.500f * k, 16.500f * k);
            g.lineTo(15.500f * k, 20.000f * k);
            g.lineTo(18.500f * k, 20.000f * k);
            g.cubicTo(19.328f * k, 20.000f * k, 20.000f * k, 19.328f * k, 20.000f * k, 18.500f * k);
            g.lineTo(20.000f * k, 9.838f * k);
            g.close();
            g.moveTo(22.000f * k, 18.500f * k);
            g.cubicTo(22.000f * k, 20.433f * k, 20.433f * k, 22.000f * k, 18.500f * k, 22.000f * k);
            g.lineTo(13.500f * k, 22.000f * k);
            g.lineTo(13.500f * k, 16.500f * k);
            g.cubicTo(13.500f * k, 15.671f * k, 12.828f * k, 15.000f * k, 12.000f * k, 15.000f * k);
            g.cubicTo(11.172f * k, 15.000f * k, 10.500f * k, 15.671f * k, 10.500f * k, 16.500f * k);
            g.lineTo(10.500f * k, 22.000f * k);
            g.lineTo(5.500f * k, 22.000f * k);
            g.cubicTo(3.567f * k, 22.000f * k, 2.000f * k, 20.433f * k, 2.000f * k, 18.500f * k);
            g.lineTo(2.000f * k, 9.838f * k);
            g.cubicTo(2.000f * k, 8.668f * k, 2.585f * k, 7.575f * k, 3.559f * k, 6.926f * k);
            g.lineTo(10.059f * k, 2.593f * k);
            g.cubicTo(11.234f * k, 1.809f * k, 12.766f * k, 1.809f * k, 13.941f * k, 2.593f * k);
            g.lineTo(20.441f * k, 6.926f * k);
            g.cubicTo(21.415f * k, 7.575f * k, 22.000f * k, 8.668f * k, 22.000f * k, 9.838f * k);
            g.lineTo(22.000f * k, 18.500f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void xSearch(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(10.750f * k, 1.500f * k);
            g.cubicTo(15.859f * k, 1.500f * k, 20.000f * k, 5.641f * k, 20.000f * k, 10.750f * k);
            g.cubicTo(20.000f * k, 12.853f * k, 19.295f * k, 14.792f * k, 18.113f * k, 16.346f * k);
            g.lineTo(22.384f * k, 20.616f * k);
            g.lineTo(20.616f * k, 22.384f * k);
            g.lineTo(16.346f * k, 18.113f * k);
            g.cubicTo(14.792f * k, 19.295f * k, 12.853f * k, 20.000f * k, 10.750f * k, 20.000f * k);
            g.cubicTo(5.641f * k, 20.000f * k, 1.500f * k, 15.859f * k, 1.500f * k, 10.750f * k);
            g.cubicTo(1.500f * k, 5.641f * k, 5.641f * k, 1.500f * k, 10.750f * k, 1.500f * k);
            g.close();
            g.moveTo(10.750f * k, 4.000f * k);
            g.cubicTo(7.022f * k, 4.000f * k, 4.000f * k, 7.022f * k, 4.000f * k, 10.750f * k);
            g.cubicTo(4.000f * k, 14.478f * k, 7.022f * k, 17.500f * k, 10.750f * k, 17.500f * k);
            g.cubicTo(12.614f * k, 17.500f * k, 14.301f * k, 16.746f * k, 15.523f * k, 15.523f * k);
            g.cubicTo(16.746f * k, 14.301f * k, 17.500f * k, 12.614f * k, 17.500f * k, 10.750f * k);
            g.cubicTo(17.500f * k, 7.022f * k, 14.478f * k, 4.000f * k, 10.750f * k, 4.000f * k);
            g.close();
        } else {
            g.moveTo(10.750f * k, 1.750f * k);
            g.cubicTo(15.721f * k, 1.750f * k, 19.750f * k, 5.779f * k, 19.750f * k, 10.750f * k);
            g.cubicTo(19.750f * k, 12.874f * k, 19.011f * k, 14.827f * k, 17.780f * k, 16.366f * k);
            g.lineTo(22.207f * k, 20.793f * k);
            g.lineTo(20.793f * k, 22.207f * k);
            g.lineTo(16.366f * k, 17.780f * k);
            g.cubicTo(14.827f * k, 19.011f * k, 12.874f * k, 19.750f * k, 10.750f * k, 19.750f * k);
            g.cubicTo(5.779f * k, 19.750f * k, 1.750f * k, 15.721f * k, 1.750f * k, 10.750f * k);
            g.cubicTo(1.750f * k, 5.779f * k, 5.779f * k, 1.750f * k, 10.750f * k, 1.750f * k);
            g.close();
            g.moveTo(10.750f * k, 3.750f * k);
            g.cubicTo(6.884f * k, 3.750f * k, 3.750f * k, 6.884f * k, 3.750f * k, 10.750f * k);
            g.cubicTo(3.750f * k, 14.616f * k, 6.884f * k, 17.750f * k, 10.750f * k, 17.750f * k);
            g.cubicTo(12.683f * k, 17.750f * k, 14.432f * k, 16.968f * k, 15.700f * k, 15.700f * k);
            g.cubicTo(16.968f * k, 14.432f * k, 17.750f * k, 12.683f * k, 17.750f * k, 10.750f * k);
            g.cubicTo(17.750f * k, 6.884f * k, 14.616f * k, 3.750f * k, 10.750f * k, 3.750f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void xGrok(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(9.269f * k, 15.264f * k);
            g.lineTo(17.248f * k, 9.377f * k);
            g.cubicTo(17.639f * k, 9.088f * k, 18.198f * k, 9.201f * k, 18.385f * k, 9.649f * k);
            g.cubicTo(19.365f * k, 12.013f * k, 18.927f * k, 14.854f * k, 16.976f * k, 16.805f * k);
            g.cubicTo(15.024f * k, 18.756f * k, 12.308f * k, 19.183f * k, 9.826f * k, 18.209f * k);
            g.lineTo(7.115f * k, 19.464f * k);
            g.cubicTo(11.004f * k, 22.121f * k, 15.726f * k, 21.463f * k, 18.677f * k, 18.512f * k);
            g.cubicTo(21.018f * k, 16.172f * k, 21.743f * k, 12.983f * k, 21.065f * k, 10.108f * k);
            g.lineTo(21.071f * k, 10.114f * k);
            g.cubicTo(20.088f * k, 5.889f * k, 21.313f * k, 4.201f * k, 23.822f * k, 0.748f * k);
            g.cubicTo(23.881f * k, 0.666f * k, 23.941f * k, 0.584f * k, 24.000f * k, 0.500f * k);
            g.lineTo(20.699f * k, 3.799f * k);
            g.lineTo(20.699f * k, 3.789f * k);
            g.lineTo(9.267f * k, 15.266f * k);
            g.moveTo(7.622f * k, 16.694f * k);
            g.cubicTo(4.831f * k, 14.029f * k, 5.312f * k, 9.905f * k, 7.694f * k, 7.527f * k);
            g.cubicTo(9.455f * k, 5.766f * k, 12.341f * k, 5.048f * k, 14.860f * k, 6.104f * k);
            g.lineTo(17.565f * k, 4.856f * k);
            g.cubicTo(17.078f * k, 4.504f * k, 16.453f * k, 4.125f * k, 15.736f * k, 3.859f * k);
            g.cubicTo(12.497f * k, 2.526f * k, 8.618f * k, 3.190f * k, 5.984f * k, 5.820f * k);
            g.cubicTo(3.451f * k, 8.352f * k, 2.654f * k, 12.245f * k, 4.022f * k, 15.567f * k);
            g.cubicTo(5.044f * k, 18.049f * k, 3.369f * k, 19.806f * k, 1.681f * k, 21.578f * k);
            g.cubicTo(1.083f * k, 22.206f * k, 0.483f * k, 22.835f * k, 0.000f * k, 23.500f * k);
            g.lineTo(7.620f * k, 16.696f * k);
        } else {
            g.moveTo(9.269f * k, 15.264f * k);
            g.lineTo(17.248f * k, 9.377f * k);
            g.cubicTo(17.639f * k, 9.088f * k, 18.198f * k, 9.201f * k, 18.385f * k, 9.649f * k);
            g.cubicTo(19.365f * k, 12.013f * k, 18.927f * k, 14.854f * k, 16.976f * k, 16.805f * k);
            g.cubicTo(15.024f * k, 18.756f * k, 12.308f * k, 19.183f * k, 9.826f * k, 18.209f * k);
            g.lineTo(7.115f * k, 19.464f * k);
            g.cubicTo(11.004f * k, 22.121f * k, 15.726f * k, 21.463f * k, 18.677f * k, 18.512f * k);
            g.cubicTo(21.018f * k, 16.172f * k, 21.743f * k, 12.983f * k, 21.065f * k, 10.108f * k);
            g.lineTo(21.071f * k, 10.114f * k);
            g.cubicTo(20.088f * k, 5.889f * k, 21.313f * k, 4.201f * k, 23.822f * k, 0.748f * k);
            g.cubicTo(23.881f * k, 0.666f * k, 23.941f * k, 0.584f * k, 24.000f * k, 0.500f * k);
            g.lineTo(20.699f * k, 3.799f * k);
            g.lineTo(20.699f * k, 3.789f * k);
            g.lineTo(9.267f * k, 15.266f * k);
            g.moveTo(7.622f * k, 16.694f * k);
            g.cubicTo(4.831f * k, 14.029f * k, 5.312f * k, 9.905f * k, 7.694f * k, 7.527f * k);
            g.cubicTo(9.455f * k, 5.766f * k, 12.341f * k, 5.048f * k, 14.860f * k, 6.104f * k);
            g.lineTo(17.565f * k, 4.856f * k);
            g.cubicTo(17.078f * k, 4.504f * k, 16.453f * k, 4.125f * k, 15.736f * k, 3.859f * k);
            g.cubicTo(12.497f * k, 2.526f * k, 8.618f * k, 3.190f * k, 5.984f * k, 5.820f * k);
            g.cubicTo(3.451f * k, 8.352f * k, 2.654f * k, 12.245f * k, 4.022f * k, 15.567f * k);
            g.cubicTo(5.044f * k, 18.049f * k, 3.369f * k, 19.806f * k, 1.681f * k, 21.578f * k);
            g.cubicTo(1.083f * k, 22.206f * k, 0.483f * k, 22.835f * k, 0.000f * k, 23.500f * k);
            g.lineTo(7.620f * k, 16.696f * k);
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void xBell(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(15.985f * k, 18.375f * k);
            g.cubicTo(15.796f * k, 20.408f * k, 14.085f * k, 22.000f * k, 12.002f * k, 22.000f * k);
            g.cubicTo(9.920f * k, 22.000f * k, 8.209f * k, 20.408f * k, 8.020f * k, 18.375f * k);
            g.lineTo(15.985f * k, 18.375f * k);
            g.close();
            g.moveTo(11.999f * k, 2.000f * k);
            g.cubicTo(16.058f * k, 2.000f * k, 19.484f * k, 5.017f * k, 19.997f * k, 9.042f * k);
            g.lineTo(21.029f * k, 17.125f * k);
            g.lineTo(2.978f * k, 17.125f * k);
            g.lineTo(3.999f * k, 9.051f * k);
            g.cubicTo(4.509f * k, 5.021f * k, 7.937f * k, 2.000f * k, 11.999f * k, 2.000f * k);
            g.close();
        } else {
            g.moveTo(11.996f * k, 2.000f * k);
            g.cubicTo(16.054f * k, 2.000f * k, 19.480f * k, 5.017f * k, 19.993f * k, 9.042f * k);
            g.lineTo(21.136f * k, 18.000f * k);
            g.lineTo(16.899f * k, 18.000f * k);
            g.cubicTo(16.436f * k, 20.282f * k, 14.419f * k, 22.000f * k, 12.000f * k, 22.000f * k);
            g.cubicTo(9.581f * k, 22.000f * k, 7.564f * k, 20.282f * k, 7.101f * k, 18.000f * k);
            g.lineTo(2.865f * k, 18.000f * k);
            g.lineTo(3.997f * k, 9.051f * k);
            g.cubicTo(4.507f * k, 5.021f * k, 7.934f * k, 2.000f * k, 11.996f * k, 2.000f * k);
            g.close();
            g.moveTo(9.174f * k, 18.000f * k);
            g.cubicTo(9.586f * k, 19.165f * k, 10.694f * k, 20.000f * k, 12.000f * k, 20.000f * k);
            g.cubicTo(13.306f * k, 20.000f * k, 14.414f * k, 19.165f * k, 14.826f * k, 18.000f * k);
            g.lineTo(9.174f * k, 18.000f * k);
            g.close();
            g.moveTo(11.996f * k, 4.000f * k);
            g.cubicTo(8.942f * k, 4.000f * k, 6.365f * k, 6.272f * k, 5.981f * k, 9.302f * k);
            g.lineTo(5.135f * k, 16.000f * k);
            g.lineTo(18.864f * k, 16.000f * k);
            g.lineTo(18.009f * k, 9.295f * k);
            g.cubicTo(17.622f * k, 6.268f * k, 15.047f * k, 4.000f * k, 11.996f * k, 4.000f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void xChat(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(12.001f * k, 1.500f * k);
            g.cubicTo(17.859f * k, 1.500f * k, 22.700f * k, 6.018f * k, 22.700f * k, 11.700f * k);
            g.cubicTo(22.700f * k, 17.383f * k, 17.859f * k, 21.899f * k, 12.001f * k, 21.899f * k);
            g.cubicTo(10.216f * k, 21.899f * k, 9.041f * k, 21.345f * k, 8.052f * k, 20.805f * k);
            g.cubicTo(6.175f * k, 21.573f * k, 4.031f * k, 22.005f * k, 1.806f * k, 20.730f * k);
            g.lineTo(0.921f * k, 20.225f * k);
            g.lineTo(1.444f * k, 19.350f * k);
            g.cubicTo(1.984f * k, 18.446f * k, 2.214f * k, 17.769f * k, 2.293f * k, 17.232f * k);
            g.cubicTo(2.370f * k, 16.706f * k, 2.313f * k, 16.252f * k, 2.184f * k, 15.769f * k);
            g.cubicTo(2.117f * k, 15.519f * k, 2.033f * k, 15.267f * k, 1.936f * k, 14.981f * k);
            g.cubicTo(1.841f * k, 14.704f * k, 1.732f * k, 14.391f * k, 1.635f * k, 14.062f * k);
            g.cubicTo(1.436f * k, 13.387f * k, 1.275f * k, 12.612f * k, 1.303f * k, 11.671f * k);
            g.cubicTo(1.319f * k, 6.002f * k, 6.153f * k, 1.500f * k, 12.001f * k, 1.500f * k);
            g.close();
        } else {
            g.moveTo(20.700f * k, 11.700f * k);
            g.cubicTo(20.700f * k, 7.221f * k, 16.856f * k, 3.500f * k, 12.001f * k, 3.500f * k);
            g.cubicTo(7.147f * k, 3.500f * k, 3.303f * k, 7.221f * k, 3.303f * k, 11.700f * k);
            g.lineTo(3.303f * k, 11.715f * k);
            g.lineTo(3.302f * k, 11.729f * k);
            g.cubicTo(3.282f * k, 12.396f * k, 3.393f * k, 12.954f * k, 3.553f * k, 13.496f * k);
            g.cubicTo(3.635f * k, 13.775f * k, 3.728f * k, 14.041f * k, 3.828f * k, 14.335f * k);
            g.cubicTo(3.926f * k, 14.620f * k, 4.030f * k, 14.930f * k, 4.116f * k, 15.253f * k);
            g.cubicTo(4.293f * k, 15.916f * k, 4.400f * k, 16.654f * k, 4.272f * k, 17.524f * k);
            g.cubicTo(4.186f * k, 18.106f * k, 3.998f * k, 18.715f * k, 3.690f * k, 19.379f * k);
            g.cubicTo(4.954f * k, 19.754f * k, 6.240f * k, 19.432f * k, 7.703f * k, 18.780f * k);
            g.lineTo(8.158f * k, 18.577f * k);
            g.lineTo(8.595f * k, 18.819f * k);
            g.cubicTo(9.664f * k, 19.413f * k, 10.512f * k, 19.899f * k, 12.001f * k, 19.899f * k);
            g.cubicTo(16.856f * k, 19.899f * k, 20.700f * k, 16.180f * k, 20.700f * k, 11.700f * k);
            g.close();
            g.moveTo(22.700f * k, 11.700f * k);
            g.cubicTo(22.700f * k, 17.383f * k, 17.859f * k, 21.899f * k, 12.001f * k, 21.899f * k);
            g.cubicTo(10.216f * k, 21.899f * k, 9.042f * k, 21.345f * k, 8.052f * k, 20.805f * k);
            g.cubicTo(6.175f * k, 21.573f * k, 4.031f * k, 22.005f * k, 1.806f * k, 20.730f * k);
            g.lineTo(0.921f * k, 20.225f * k);
            g.lineTo(1.445f * k, 19.350f * k);
            g.cubicTo(1.985f * k, 18.446f * k, 2.214f * k, 17.769f * k, 2.293f * k, 17.232f * k);
            g.cubicTo(2.371f * k, 16.706f * k, 2.313f * k, 16.252f * k, 2.184f * k, 15.769f * k);
            g.cubicTo(2.117f * k, 15.519f * k, 2.033f * k, 15.267f * k, 1.936f * k, 14.981f * k);
            g.cubicTo(1.841f * k, 14.704f * k, 1.732f * k, 14.391f * k, 1.635f * k, 14.062f * k);
            g.cubicTo(1.436f * k, 13.387f * k, 1.275f * k, 12.612f * k, 1.303f * k, 11.671f * k);
            g.lineTo(1.304f * k, 11.671f * k);
            g.cubicTo(1.321f * k, 6.002f * k, 6.153f * k, 1.500f * k, 12.001f * k, 1.500f * k);
            g.cubicTo(17.860f * k, 1.500f * k, 22.700f * k, 6.018f * k, 22.700f * k, 11.700f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }

    private XGlyphs() {
    }
}
