package com.aurora.dock.apps.spotify;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import com.aurora.dock.NativeGlyphs;

/**
 * spotify 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class SpotifyGlyphs {


    public static void spHome(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(13.500f * k, 1.515f * k);
            g.cubicTo(12.573f * k, 0.980f * k, 11.427f * k, 0.980f * k, 10.500f * k, 1.515f * k);
            g.lineTo(3.000f * k, 5.845f * k);
            g.cubicTo(2.382f * k, 6.202f * k, 2.000f * k, 6.863f * k, 2.000f * k, 7.577f * k);
            g.lineTo(2.000f * k, 21.000f * k);
            g.cubicTo(2.000f * k, 21.549f * k, 2.451f * k, 22.000f * k, 3.000f * k, 22.000f * k);
            g.lineTo(9.000f * k, 22.000f * k);
            g.cubicTo(9.549f * k, 22.000f * k, 10.000f * k, 21.549f * k, 10.000f * k, 21.000f * k);
            g.lineTo(10.000f * k, 15.000f * k);
            g.lineTo(14.000f * k, 15.000f * k);
            g.lineTo(14.000f * k, 21.000f * k);
            g.cubicTo(14.000f * k, 21.549f * k, 14.451f * k, 22.000f * k, 15.000f * k, 22.000f * k);
            g.lineTo(21.000f * k, 22.000f * k);
            g.cubicTo(21.549f * k, 22.000f * k, 22.000f * k, 21.549f * k, 22.000f * k, 21.000f * k);
            g.lineTo(22.000f * k, 7.577f * k);
            g.cubicTo(22.000f * k, 6.863f * k, 21.618f * k, 6.202f * k, 21.000f * k, 5.845f * k);
            g.close();
        } else {
            g.moveTo(12.500f * k, 3.247f * k);
            g.cubicTo(12.191f * k, 3.069f * k, 11.809f * k, 3.069f * k, 11.500f * k, 3.247f * k);
            g.lineTo(4.000f * k, 7.577f * k);
            g.lineTo(4.000f * k, 20.000f * k);
            g.lineTo(8.500f * k, 20.000f * k);
            g.lineTo(8.500f * k, 14.000f * k);
            g.cubicTo(8.500f * k, 13.451f * k, 8.951f * k, 13.000f * k, 9.500f * k, 13.000f * k);
            g.lineTo(14.500f * k, 13.000f * k);
            g.cubicTo(15.049f * k, 13.000f * k, 15.500f * k, 13.451f * k, 15.500f * k, 14.000f * k);
            g.lineTo(15.500f * k, 20.000f * k);
            g.lineTo(20.000f * k, 20.000f * k);
            g.lineTo(20.000f * k, 7.577f * k);
            g.close();
            g.moveTo(10.500f * k, 1.515f * k);
            g.cubicTo(11.427f * k, 0.980f * k, 12.573f * k, 0.980f * k, 13.500f * k, 1.515f * k);
            g.lineTo(21.000f * k, 5.845f * k);
            g.cubicTo(21.618f * k, 6.202f * k, 22.000f * k, 6.863f * k, 22.000f * k, 7.577f * k);
            g.lineTo(22.000f * k, 21.000f * k);
            g.cubicTo(22.000f * k, 21.549f * k, 21.549f * k, 22.000f * k, 21.000f * k, 22.000f * k);
            g.lineTo(14.500f * k, 22.000f * k);
            g.cubicTo(13.951f * k, 22.000f * k, 13.500f * k, 21.549f * k, 13.500f * k, 21.000f * k);
            g.lineTo(13.500f * k, 15.000f * k);
            g.lineTo(10.500f * k, 15.000f * k);
            g.lineTo(10.500f * k, 21.000f * k);
            g.cubicTo(10.500f * k, 21.549f * k, 10.049f * k, 22.000f * k, 9.500f * k, 22.000f * k);
            g.lineTo(3.000f * k, 22.000f * k);
            g.cubicTo(2.451f * k, 22.000f * k, 2.000f * k, 21.549f * k, 2.000f * k, 21.000f * k);
            g.lineTo(2.000f * k, 7.577f * k);
            g.cubicTo(2.000f * k, 6.863f * k, 2.382f * k, 6.202f * k, 3.000f * k, 5.845f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void spSearch(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(15.356f * k, 10.558f * k);
            g.cubicTo(15.356f * k, 13.181f * k, 13.196f * k, 15.308f * k, 10.533f * k, 15.308f * k);
            g.cubicTo(7.870f * k, 15.308f * k, 5.709f * k, 13.181f * k, 5.709f * k, 10.558f * k);
            g.cubicTo(5.709f * k, 7.935f * k, 7.869f * k, 5.808f * k, 10.533f * k, 5.808f * k);
            g.cubicTo(13.197f * k, 5.808f * k, 15.356f * k, 7.935f * k, 15.356f * k, 10.558f * k);
            g.moveTo(1.126f * k, 10.558f * k);
            g.cubicTo(1.126f * k, 5.418f * k, 5.352f * k, 1.278f * k, 10.533f * k, 1.278f * k);
            g.cubicTo(15.713f * k, 1.278f * k, 19.940f * k, 5.418f * k, 19.940f * k, 10.558f * k);
            g.cubicTo(19.942f * k, 12.678f * k, 19.207f * k, 14.735f * k, 17.863f * k, 16.374f * k);
            g.lineTo(22.207f * k, 20.718f * k);
            g.cubicTo(22.584f * k, 21.108f * k, 22.578f * k, 21.737f * k, 22.195f * k, 22.120f * k);
            g.cubicTo(21.812f * k, 22.503f * k, 21.183f * k, 22.509f * k, 20.793f * k, 22.132f * k);
            g.lineTo(16.440f * k, 17.779f * k);
            g.cubicTo(14.762f * k, 19.115f * k, 12.678f * k, 19.841f * k, 10.533f * k, 19.837f * k);
            g.cubicTo(5.353f * k, 19.837f * k, 1.126f * k, 15.697f * k, 1.126f * k, 10.557f * k);
            g.close();
            g.moveTo(10.533f * k, 3.278f * k);
            g.cubicTo(6.428f * k, 3.278f * k, 3.126f * k, 6.552f * k, 3.126f * k, 10.558f * k);
            g.cubicTo(3.126f * k, 14.564f * k, 6.428f * k, 17.837f * k, 10.533f * k, 17.837f * k);
            g.cubicTo(14.638f * k, 17.837f * k, 17.940f * k, 14.564f * k, 17.940f * k, 10.557f * k);
            g.cubicTo(17.940f * k, 6.552f * k, 14.638f * k, 3.279f * k, 10.533f * k, 3.279f * k);
            g.close();
        } else {
            g.moveTo(10.533f * k, 1.279f * k);
            g.cubicTo(5.352f * k, 1.279f * k, 1.126f * k, 5.419f * k, 1.126f * k, 10.558f * k);
            g.cubicTo(1.126f * k, 15.697f * k, 5.352f * k, 19.837f * k, 10.533f * k, 19.837f * k);
            g.cubicTo(12.767f * k, 19.837f * k, 14.823f * k, 19.067f * k, 16.440f * k, 17.779f * k);
            g.lineTo(20.793f * k, 22.132f * k);
            g.cubicTo(21.183f * k, 22.523f * k, 21.817f * k, 22.523f * k, 22.207f * k, 22.132f * k);
            g.cubicTo(22.598f * k, 21.742f * k, 22.598f * k, 21.108f * k, 22.207f * k, 20.718f * k);
            g.lineTo(17.863f * k, 16.374f * k);
            g.cubicTo(19.162f * k, 14.785f * k, 19.940f * k, 12.763f * k, 19.940f * k, 10.558f * k);
            g.cubicTo(19.940f * k, 5.419f * k, 15.714f * k, 1.279f * k, 10.533f * k, 1.279f * k);
            g.close();
            g.moveTo(3.126f * k, 10.558f * k);
            g.cubicTo(3.126f * k, 6.552f * k, 6.428f * k, 3.279f * k, 10.533f * k, 3.279f * k);
            g.cubicTo(14.638f * k, 3.279f * k, 17.940f * k, 6.552f * k, 17.940f * k, 10.558f * k);
            g.cubicTo(17.940f * k, 14.564f * k, 14.638f * k, 17.837f * k, 10.533f * k, 17.837f * k);
            g.cubicTo(6.428f * k, 17.837f * k, 3.126f * k, 14.564f * k, 3.126f * k, 10.558f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void spLibrary(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(3.000f * k, 22.000f * k);
            g.cubicTo(2.451f * k, 22.000f * k, 2.000f * k, 21.549f * k, 2.000f * k, 21.000f * k);
            g.lineTo(2.000f * k, 3.000f * k);
            g.cubicTo(2.000f * k, 2.451f * k, 2.451f * k, 2.000f * k, 3.000f * k, 2.000f * k);
            g.cubicTo(3.549f * k, 2.000f * k, 4.000f * k, 2.451f * k, 4.000f * k, 3.000f * k);
            g.lineTo(4.000f * k, 21.000f * k);
            g.cubicTo(4.000f * k, 21.549f * k, 3.549f * k, 22.000f * k, 3.000f * k, 22.000f * k);
            g.moveTo(15.500f * k, 2.134f * k);
            g.cubicTo(15.191f * k, 1.956f * k, 14.809f * k, 1.956f * k, 14.500f * k, 2.134f * k);
            g.cubicTo(14.191f * k, 2.312f * k, 14.000f * k, 2.643f * k, 14.000f * k, 3.000f * k);
            g.lineTo(14.000f * k, 21.000f * k);
            g.cubicTo(14.000f * k, 21.549f * k, 14.451f * k, 22.000f * k, 15.000f * k, 22.000f * k);
            g.lineTo(21.000f * k, 22.000f * k);
            g.cubicTo(21.549f * k, 22.000f * k, 22.000f * k, 21.549f * k, 22.000f * k, 21.000f * k);
            g.lineTo(22.000f * k, 6.464f * k);
            g.cubicTo(22.000f * k, 6.107f * k, 21.809f * k, 5.776f * k, 21.500f * k, 5.598f * k);
            g.close();
            g.moveTo(9.000f * k, 2.000f * k);
            g.cubicTo(8.451f * k, 2.000f * k, 8.000f * k, 2.451f * k, 8.000f * k, 3.000f * k);
            g.lineTo(8.000f * k, 21.000f * k);
            g.cubicTo(8.000f * k, 21.549f * k, 8.451f * k, 22.000f * k, 9.000f * k, 22.000f * k);
            g.cubicTo(9.549f * k, 22.000f * k, 10.000f * k, 21.549f * k, 10.000f * k, 21.000f * k);
            g.lineTo(10.000f * k, 3.000f * k);
            g.cubicTo(10.000f * k, 2.451f * k, 9.549f * k, 2.000f * k, 9.000f * k, 2.000f * k);
        } else {
            g.moveTo(14.250f * k, 3.121f * k);
            g.cubicTo(14.528f * k, 2.960f * k, 14.871f * k, 2.960f * k, 15.150f * k, 3.121f * k);
            g.lineTo(20.550f * k, 6.238f * k);
            g.cubicTo(20.828f * k, 6.399f * k, 21.000f * k, 6.696f * k, 21.000f * k, 7.018f * k);
            g.lineTo(21.000f * k, 20.100f * k);
            g.cubicTo(21.000f * k, 20.597f * k, 20.597f * k, 21.000f * k, 20.100f * k, 21.000f * k);
            g.lineTo(14.700f * k, 21.000f * k);
            g.cubicTo(14.461f * k, 21.000f * k, 14.232f * k, 20.905f * k, 14.064f * k, 20.736f * k);
            g.cubicTo(13.895f * k, 20.568f * k, 13.800f * k, 20.339f * k, 13.800f * k, 20.100f * k);
            g.lineTo(13.800f * k, 3.900f * k);
            g.cubicTo(13.800f * k, 3.579f * k, 13.972f * k, 3.281f * k, 14.250f * k, 3.121f * k);
            g.close();
            g.moveTo(15.600f * k, 5.459f * k);
            g.lineTo(15.600f * k, 19.200f * k);
            g.lineTo(19.200f * k, 19.200f * k);
            g.lineTo(19.200f * k, 7.537f * k);
            g.lineTo(15.600f * k, 5.459f * k);
            g.close();
            g.moveTo(3.900f * k, 21.000f * k);
            g.cubicTo(3.403f * k, 21.000f * k, 3.000f * k, 20.597f * k, 3.000f * k, 20.100f * k);
            g.lineTo(3.000f * k, 3.900f * k);
            g.cubicTo(3.000f * k, 3.403f * k, 3.403f * k, 3.000f * k, 3.900f * k, 3.000f * k);
            g.lineTo(3.900f * k, 3.000f * k);
            g.cubicTo(4.397f * k, 3.000f * k, 4.800f * k, 3.403f * k, 4.800f * k, 3.900f * k);
            g.lineTo(4.800f * k, 20.100f * k);
            g.cubicTo(4.800f * k, 20.597f * k, 4.397f * k, 21.000f * k, 3.900f * k, 21.000f * k);
            g.lineTo(3.900f * k, 21.000f * k);
            g.close();
            g.moveTo(9.300f * k, 21.000f * k);
            g.cubicTo(8.803f * k, 21.000f * k, 8.400f * k, 20.597f * k, 8.400f * k, 20.100f * k);
            g.lineTo(8.400f * k, 3.900f * k);
            g.cubicTo(8.400f * k, 3.403f * k, 8.803f * k, 3.000f * k, 9.300f * k, 3.000f * k);
            g.lineTo(9.300f * k, 3.000f * k);
            g.cubicTo(9.797f * k, 3.000f * k, 10.200f * k, 3.403f * k, 10.200f * k, 3.900f * k);
            g.lineTo(10.200f * k, 20.100f * k);
            g.cubicTo(10.200f * k, 20.597f * k, 9.797f * k, 21.000f * k, 9.300f * k, 21.000f * k);
            g.lineTo(9.300f * k, 21.000f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void spLogo(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(12.438f * k, 1.009f * k);
            g.cubicTo(6.368f * k, 0.769f * k, 1.251f * k, 5.494f * k, 1.008f * k, 11.565f * k);
            g.cubicTo(0.768f * k, 17.635f * k, 5.493f * k, 22.751f * k, 11.564f * k, 22.991f * k);
            g.cubicTo(17.634f * k, 23.233f * k, 22.749f * k, 18.507f * k, 22.991f * k, 12.437f * k);
            g.cubicTo(23.233f * k, 6.367f * k, 18.507f * k, 1.251f * k, 12.438f * k, 1.009f * k);
            g.moveTo(17.082f * k, 17.123f * k);
            g.cubicTo(16.996f * k, 17.275f * k, 16.853f * k, 17.386f * k, 16.685f * k, 17.432f * k);
            g.cubicTo(16.516f * k, 17.478f * k, 16.336f * k, 17.455f * k, 16.185f * k, 17.369f * k);
            g.cubicTo(14.731f * k, 16.541f * k, 13.132f * k, 15.998f * k, 11.475f * k, 15.767f * k);
            g.cubicTo(9.819f * k, 15.532f * k, 8.133f * k, 15.614f * k, 6.507f * k, 16.009f * k);
            g.cubicTo(6.162f * k, 16.079f * k, 5.820f * k, 15.861f * k, 5.737f * k, 15.519f * k);
            g.cubicTo(5.654f * k, 15.178f * k, 5.859f * k, 14.827f * k, 6.197f * k, 14.731f * k);
            g.cubicTo(7.984f * k, 14.297f * k, 9.837f * k, 14.207f * k, 11.657f * k, 14.466f * k);
            g.cubicTo(13.494f * k, 14.723f * k, 15.236f * k, 15.317f * k, 16.834f * k, 16.226f * k);
            g.cubicTo(17.149f * k, 16.404f * k, 17.259f * k, 16.806f * k, 17.080f * k, 17.122f * k);
            g.close();
            g.moveTo(18.527f * k, 14.236f * k);
            g.cubicTo(18.419f * k, 14.435f * k, 18.237f * k, 14.584f * k, 18.019f * k, 14.648f * k);
            g.cubicTo(17.802f * k, 14.713f * k, 17.568f * k, 14.688f * k, 17.369f * k, 14.580f * k);
            g.cubicTo(15.666f * k, 13.659f * k, 13.812f * k, 13.050f * k, 11.894f * k, 12.783f * k);
            g.cubicTo(9.977f * k, 12.511f * k, 8.027f * k, 12.586f * k, 6.136f * k, 13.002f * k);
            g.cubicTo(5.679f * k, 13.102f * k, 5.219f * k, 12.809f * k, 5.118f * k, 12.352f * k);
            g.cubicTo(5.068f * k, 12.131f * k, 5.109f * k, 11.899f * k, 5.231f * k, 11.707f * k);
            g.cubicTo(5.353f * k, 11.516f * k, 5.546f * k, 11.382f * k, 5.768f * k, 11.334f * k);
            g.cubicTo(7.857f * k, 10.874f * k, 10.012f * k, 10.793f * k, 12.130f * k, 11.093f * k);
            g.cubicTo(14.249f * k, 11.388f * k, 16.298f * k, 12.060f * k, 18.179f * k, 13.078f * k);
            g.cubicTo(18.594f * k, 13.302f * k, 18.749f * k, 13.821f * k, 18.523f * k, 14.236f * k);
            g.close();
            g.moveTo(20.129f * k, 10.981f * k);
            g.cubicTo(20.001f * k, 11.229f * k, 19.779f * k, 11.415f * k, 19.513f * k, 11.499f * k);
            g.cubicTo(19.247f * k, 11.583f * k, 18.958f * k, 11.558f * k, 18.711f * k, 11.429f * k);
            g.cubicTo(16.728f * k, 10.399f * k, 14.583f * k, 9.714f * k, 12.370f * k, 9.404f * k);
            g.cubicTo(10.157f * k, 9.090f * k, 7.906f * k, 9.158f * k, 5.715f * k, 9.603f * k);
            g.cubicTo(5.150f * k, 9.717f * k, 4.591f * k, 9.347f * k, 4.477f * k, 8.781f * k);
            g.cubicTo(4.362f * k, 8.216f * k, 4.733f * k, 7.657f * k, 5.298f * k, 7.543f * k);
            g.cubicTo(7.722f * k, 7.050f * k, 10.213f * k, 6.976f * k, 12.662f * k, 7.323f * k);
            g.cubicTo(15.112f * k, 7.664f * k, 17.486f * k, 8.422f * k, 19.681f * k, 9.563f * k);
            g.cubicTo(20.196f * k, 9.831f * k, 20.396f * k, 10.466f * k, 20.129f * k, 10.981f * k);
        } else {
            g.moveTo(12.438f * k, 1.009f * k);
            g.cubicTo(6.368f * k, 0.769f * k, 1.251f * k, 5.494f * k, 1.008f * k, 11.565f * k);
            g.cubicTo(0.768f * k, 17.635f * k, 5.493f * k, 22.751f * k, 11.564f * k, 22.991f * k);
            g.cubicTo(17.634f * k, 23.233f * k, 22.749f * k, 18.507f * k, 22.991f * k, 12.437f * k);
            g.cubicTo(23.233f * k, 6.367f * k, 18.507f * k, 1.251f * k, 12.438f * k, 1.009f * k);
            g.moveTo(17.082f * k, 17.123f * k);
            g.cubicTo(16.996f * k, 17.275f * k, 16.853f * k, 17.386f * k, 16.685f * k, 17.432f * k);
            g.cubicTo(16.516f * k, 17.478f * k, 16.336f * k, 17.455f * k, 16.185f * k, 17.369f * k);
            g.cubicTo(14.731f * k, 16.541f * k, 13.132f * k, 15.998f * k, 11.475f * k, 15.767f * k);
            g.cubicTo(9.819f * k, 15.532f * k, 8.133f * k, 15.614f * k, 6.507f * k, 16.009f * k);
            g.cubicTo(6.162f * k, 16.079f * k, 5.820f * k, 15.861f * k, 5.737f * k, 15.519f * k);
            g.cubicTo(5.654f * k, 15.178f * k, 5.859f * k, 14.827f * k, 6.197f * k, 14.731f * k);
            g.cubicTo(7.984f * k, 14.297f * k, 9.837f * k, 14.207f * k, 11.657f * k, 14.466f * k);
            g.cubicTo(13.494f * k, 14.723f * k, 15.236f * k, 15.317f * k, 16.834f * k, 16.226f * k);
            g.cubicTo(17.149f * k, 16.404f * k, 17.259f * k, 16.806f * k, 17.080f * k, 17.122f * k);
            g.close();
            g.moveTo(18.527f * k, 14.236f * k);
            g.cubicTo(18.419f * k, 14.435f * k, 18.237f * k, 14.584f * k, 18.019f * k, 14.648f * k);
            g.cubicTo(17.802f * k, 14.713f * k, 17.568f * k, 14.688f * k, 17.369f * k, 14.580f * k);
            g.cubicTo(15.666f * k, 13.659f * k, 13.812f * k, 13.050f * k, 11.894f * k, 12.783f * k);
            g.cubicTo(9.977f * k, 12.511f * k, 8.027f * k, 12.586f * k, 6.136f * k, 13.002f * k);
            g.cubicTo(5.679f * k, 13.102f * k, 5.219f * k, 12.809f * k, 5.118f * k, 12.352f * k);
            g.cubicTo(5.068f * k, 12.131f * k, 5.109f * k, 11.899f * k, 5.231f * k, 11.707f * k);
            g.cubicTo(5.353f * k, 11.516f * k, 5.546f * k, 11.382f * k, 5.768f * k, 11.334f * k);
            g.cubicTo(7.857f * k, 10.874f * k, 10.012f * k, 10.793f * k, 12.130f * k, 11.093f * k);
            g.cubicTo(14.249f * k, 11.388f * k, 16.298f * k, 12.060f * k, 18.179f * k, 13.078f * k);
            g.cubicTo(18.594f * k, 13.302f * k, 18.749f * k, 13.821f * k, 18.523f * k, 14.236f * k);
            g.close();
            g.moveTo(20.129f * k, 10.981f * k);
            g.cubicTo(20.001f * k, 11.229f * k, 19.779f * k, 11.415f * k, 19.513f * k, 11.499f * k);
            g.cubicTo(19.247f * k, 11.583f * k, 18.958f * k, 11.558f * k, 18.711f * k, 11.429f * k);
            g.cubicTo(16.728f * k, 10.399f * k, 14.583f * k, 9.714f * k, 12.370f * k, 9.404f * k);
            g.cubicTo(10.157f * k, 9.090f * k, 7.906f * k, 9.158f * k, 5.715f * k, 9.603f * k);
            g.cubicTo(5.150f * k, 9.717f * k, 4.591f * k, 9.347f * k, 4.477f * k, 8.781f * k);
            g.cubicTo(4.362f * k, 8.216f * k, 4.733f * k, 7.657f * k, 5.298f * k, 7.543f * k);
            g.cubicTo(7.722f * k, 7.050f * k, 10.213f * k, 6.976f * k, 12.662f * k, 7.323f * k);
            g.cubicTo(15.112f * k, 7.664f * k, 17.486f * k, 8.422f * k, 19.681f * k, 9.563f * k);
            g.cubicTo(20.196f * k, 9.831f * k, 20.396f * k, 10.466f * k, 20.129f * k, 10.981f * k);
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void spPlus(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(12.000f * k, 1.000f * k);
            g.cubicTo(12.549f * k, 1.000f * k, 13.000f * k, 1.451f * k, 13.000f * k, 2.000f * k);
            g.lineTo(13.000f * k, 11.000f * k);
            g.lineTo(22.000f * k, 11.000f * k);
            g.cubicTo(22.549f * k, 11.000f * k, 23.000f * k, 11.451f * k, 23.000f * k, 12.000f * k);
            g.cubicTo(23.000f * k, 12.549f * k, 22.549f * k, 13.000f * k, 22.000f * k, 13.000f * k);
            g.lineTo(13.000f * k, 13.000f * k);
            g.lineTo(13.000f * k, 22.000f * k);
            g.cubicTo(13.000f * k, 22.549f * k, 12.549f * k, 23.000f * k, 12.000f * k, 23.000f * k);
            g.cubicTo(11.451f * k, 23.000f * k, 11.000f * k, 22.549f * k, 11.000f * k, 22.000f * k);
            g.lineTo(11.000f * k, 13.000f * k);
            g.lineTo(2.000f * k, 13.000f * k);
            g.cubicTo(1.451f * k, 13.000f * k, 1.000f * k, 12.549f * k, 1.000f * k, 12.000f * k);
            g.cubicTo(1.000f * k, 11.451f * k, 1.451f * k, 11.000f * k, 2.000f * k, 11.000f * k);
            g.lineTo(11.000f * k, 11.000f * k);
            g.lineTo(11.000f * k, 2.000f * k);
            g.cubicTo(11.000f * k, 1.451f * k, 11.451f * k, 1.000f * k, 12.000f * k, 1.000f * k);
        } else {
            g.moveTo(12.000f * k, 1.000f * k);
            g.cubicTo(12.549f * k, 1.000f * k, 13.000f * k, 1.451f * k, 13.000f * k, 2.000f * k);
            g.lineTo(13.000f * k, 11.000f * k);
            g.lineTo(22.000f * k, 11.000f * k);
            g.cubicTo(22.549f * k, 11.000f * k, 23.000f * k, 11.451f * k, 23.000f * k, 12.000f * k);
            g.cubicTo(23.000f * k, 12.549f * k, 22.549f * k, 13.000f * k, 22.000f * k, 13.000f * k);
            g.lineTo(13.000f * k, 13.000f * k);
            g.lineTo(13.000f * k, 22.000f * k);
            g.cubicTo(13.000f * k, 22.549f * k, 12.549f * k, 23.000f * k, 12.000f * k, 23.000f * k);
            g.cubicTo(11.451f * k, 23.000f * k, 11.000f * k, 22.549f * k, 11.000f * k, 22.000f * k);
            g.lineTo(11.000f * k, 13.000f * k);
            g.lineTo(2.000f * k, 13.000f * k);
            g.cubicTo(1.451f * k, 13.000f * k, 1.000f * k, 12.549f * k, 1.000f * k, 12.000f * k);
            g.cubicTo(1.000f * k, 11.451f * k, 1.451f * k, 11.000f * k, 2.000f * k, 11.000f * k);
            g.lineTo(11.000f * k, 11.000f * k);
            g.lineTo(11.000f * k, 2.000f * k);
            g.cubicTo(11.000f * k, 1.451f * k, 11.451f * k, 1.000f * k, 12.000f * k, 1.000f * k);
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }

    private SpotifyGlyphs() {
    }
}
