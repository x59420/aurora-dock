package com.aurora.dock.apps.github;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import com.aurora.dock.NativeGlyphs;

/**
 * github 专属图标字形（自 NativeGlyphs/HostIcons 迁入本家分类）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class GithubGlyphs {


    public static void ghHome(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        if (filled) {
            g.moveTo(10.359f * k, 0.576f * k);
            g.cubicTo(11.314f * k, -0.189f * k, 12.684f * k, -0.189f * k, 13.639f * k, 0.576f * k);
            g.lineTo(21.514f * k, 6.876f * k);
            g.cubicTo(22.137f * k, 7.374f * k, 22.500f * k, 8.129f * k, 22.500f * k, 8.927f * k);
            g.lineTo(22.500f * k, 19.455f * k);
            g.cubicTo(22.500f * k, 20.895f * k, 21.315f * k, 22.080f * k, 19.875f * k, 22.080f * k);
            g.lineTo(16.125f * k, 22.080f * k);
            g.cubicTo(15.508f * k, 22.080f * k, 15.000f * k, 21.572f * k, 15.000f * k, 20.955f * k);
            g.lineTo(15.000f * k, 13.080f * k);
            g.lineTo(9.000f * k, 13.080f * k);
            g.lineTo(9.000f * k, 20.955f * k);
            g.cubicTo(9.000f * k, 21.572f * k, 8.492f * k, 22.080f * k, 7.875f * k, 22.080f * k);
            g.lineTo(4.125f * k, 22.080f * k);
            g.cubicTo(2.685f * k, 22.080f * k, 1.500f * k, 20.895f * k, 1.500f * k, 19.455f * k);
            g.lineTo(1.500f * k, 8.925f * k);
            g.cubicTo(1.500f * k, 8.129f * k, 1.863f * k, 7.374f * k, 2.486f * k, 6.876f * k);
            g.lineTo(10.359f * k, 0.576f * k);
            g.close();
        } else {
            g.moveTo(10.359f * k, 0.996f * k);
            g.cubicTo(11.314f * k, 0.231f * k, 12.684f * k, 0.231f * k, 13.639f * k, 0.996f * k);
            g.lineTo(21.514f * k, 7.296f * k);
            g.cubicTo(22.137f * k, 7.794f * k, 22.500f * k, 8.549f * k, 22.500f * k, 9.346f * k);
            g.lineTo(22.500f * k, 19.875f * k);
            g.cubicTo(22.500f * k, 21.315f * k, 21.315f * k, 22.500f * k, 19.875f * k, 22.500f * k);
            g.lineTo(14.625f * k, 22.500f * k);
            g.cubicTo(14.008f * k, 22.500f * k, 13.500f * k, 21.992f * k, 13.500f * k, 21.375f * k);
            g.lineTo(13.500f * k, 13.500f * k);
            g.lineTo(10.500f * k, 13.500f * k);
            g.lineTo(10.500f * k, 21.375f * k);
            g.cubicTo(10.500f * k, 21.992f * k, 9.992f * k, 22.500f * k, 9.375f * k, 22.500f * k);
            g.lineTo(4.125f * k, 22.500f * k);
            g.cubicTo(2.685f * k, 22.500f * k, 1.500f * k, 21.315f * k, 1.500f * k, 19.875f * k);
            g.lineTo(1.500f * k, 9.345f * k);
            g.cubicTo(1.500f * k, 8.549f * k, 1.863f * k, 7.794f * k, 2.486f * k, 7.296f * k);
            g.lineTo(10.361f * k, 0.996f * k);
            g.close();
            g.moveTo(12.234f * k, 2.752f * k);
            g.cubicTo(12.098f * k, 2.644f * k, 11.902f * k, 2.644f * k, 11.766f * k, 2.752f * k);
            g.lineTo(3.891f * k, 9.053f * k);
            g.cubicTo(3.802f * k, 9.124f * k, 3.750f * k, 9.232f * k, 3.750f * k, 9.346f * k);
            g.lineTo(3.750f * k, 19.875f * k);
            g.cubicTo(3.750f * k, 20.082f * k, 3.918f * k, 20.250f * k, 4.125f * k, 20.250f * k);
            g.lineTo(8.250f * k, 20.250f * k);
            g.lineTo(8.250f * k, 12.375f * k);
            g.cubicTo(8.250f * k, 11.758f * k, 8.758f * k, 11.250f * k, 9.375f * k, 11.250f * k);
            g.lineTo(14.625f * k, 11.250f * k);
            g.cubicTo(15.242f * k, 11.250f * k, 15.750f * k, 11.758f * k, 15.750f * k, 12.375f * k);
            g.lineTo(15.750f * k, 20.250f * k);
            g.lineTo(19.875f * k, 20.250f * k);
            g.cubicTo(20.081f * k, 20.250f * k, 20.250f * k, 20.081f * k, 20.250f * k, 19.875f * k);
            g.lineTo(20.250f * k, 9.345f * k);
            g.cubicTo(20.250f * k, 9.231f * k, 20.198f * k, 9.123f * k, 20.109f * k, 9.053f * k);
            g.close();
        }
        c.drawPath(g, NativeGlyphs.filler(p));
    }


    public static void bot(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        g.moveTo(12.00f * k, 22.55f * k);
        g.cubicTo(5.15f * k, 22.55f * k, 0.19f * k, 18.18f * k, 0.00f * k, 16.93f * k);
        g.lineTo(0.00f * k, 14.01f * k);
        g.cubicTo(0.13f * k, 13.06f * k, 1.02f * k, 11.48f * k, 2.38f * k, 10.91f * k);
        g.cubicTo(2.40f * k, 10.80f * k, 2.42f * k, 10.70f * k, 2.44f * k, 10.58f * k);
        g.cubicTo(2.48f * k, 10.31f * k, 2.53f * k, 10.01f * k, 2.62f * k, 9.66f * k);
        g.cubicTo(2.32f * k, 8.90f * k, 2.24f * k, 8.04f * k, 2.24f * k, 7.18f * k);
        g.cubicTo(2.24f * k, 5.88f * k, 2.44f * k, 4.53f * k, 3.28f * k, 3.45f * k);
        g.cubicTo(4.15f * k, 2.35f * k, 5.52f * k, 1.77f * k, 7.37f * k, 1.56f * k);
        g.cubicTo(9.18f * k, 1.36f * k, 10.76f * k, 1.61f * k, 11.79f * k, 2.71f * k);
        g.cubicTo(11.86f * k, 2.79f * k, 11.93f * k, 2.87f * k, 11.99f * k, 2.96f * k);
        g.cubicTo(12.06f * k, 2.87f * k, 12.13f * k, 2.79f * k, 12.21f * k, 2.71f * k);
        g.cubicTo(13.23f * k, 1.61f * k, 14.82f * k, 1.36f * k, 16.62f * k, 1.56f * k);
        g.cubicTo(18.47f * k, 1.77f * k, 19.84f * k, 2.35f * k, 20.71f * k, 3.45f * k);
        g.cubicTo(21.56f * k, 4.53f * k, 21.75f * k, 5.88f * k, 21.75f * k, 7.18f * k);
        g.cubicTo(21.75f * k, 8.04f * k, 21.67f * k, 8.90f * k, 21.37f * k, 9.66f * k);
        g.cubicTo(21.47f * k, 10.01f * k, 21.52f * k, 10.31f * k, 21.56f * k, 10.58f * k);
        g.cubicTo(21.58f * k, 10.70f * k, 21.59f * k, 10.80f * k, 21.61f * k, 10.91f * k);
        g.cubicTo(23.00f * k, 11.49f * k, 23.90f * k, 13.12f * k, 24.00f * k, 14.05f * k);
        g.lineTo(24.00f * k, 16.86f * k);
        g.cubicTo(24.00f * k, 18.01f * k, 18.97f * k, 22.55f * k, 12.00f * k, 22.55f * k);
        g.close();
        g.moveTo(12.00f * k, 20.33f * k);
        g.cubicTo(15.42f * k, 20.33f * k, 18.87f * k, 18.66f * k, 19.50f * k, 18.18f * k);
        g.lineTo(19.50f * k, 11.79f * k);
        g.lineTo(19.47f * k, 11.62f * k);
        g.cubicTo(18.73f * k, 11.93f * k, 17.85f * k, 12.06f * k, 16.88f * k, 12.06f * k);
        g.cubicTo(15.16f * k, 12.06f * k, 13.79f * k, 11.57f * k, 12.81f * k, 10.57f * k);
        g.cubicTo(12.49f * k, 10.24f * k, 12.22f * k, 9.86f * k, 12.00f * k, 9.45f * k);
        g.cubicTo(11.78f * k, 9.86f * k, 11.51f * k, 10.24f * k, 11.18f * k, 10.57f * k);
        g.cubicTo(10.21f * k, 11.56f * k, 8.84f * k, 12.06f * k, 7.12f * k, 12.06f * k);
        g.cubicTo(6.14f * k, 12.06f * k, 5.26f * k, 11.93f * k, 4.53f * k, 11.62f * k);
        g.lineTo(4.49f * k, 11.79f * k);
        g.lineTo(4.49f * k, 18.18f * k);
        g.cubicTo(5.12f * k, 18.66f * k, 8.58f * k, 20.33f * k, 12.00f * k, 20.33f * k);
        g.close();
        g.moveTo(10.14f * k, 4.25f * k);
        g.cubicTo(9.85f * k, 3.94f * k, 9.19f * k, 3.63f * k, 7.62f * k, 3.80f * k);
        g.cubicTo(6.09f * k, 3.97f * k, 5.40f * k, 4.41f * k, 5.05f * k, 4.85f * k);
        g.cubicTo(4.68f * k, 5.32f * k, 4.50f * k, 6.03f * k, 4.50f * k, 7.18f * k);
        g.cubicTo(4.50f * k, 8.37f * k, 4.69f * k, 8.94f * k, 4.96f * k, 9.24f * k);
        g.cubicTo(5.20f * k, 9.51f * k, 5.74f * k, 9.81f * k, 7.12f * k, 9.81f * k);
        g.cubicTo(8.40f * k, 9.81f * k, 9.13f * k, 9.45f * k, 9.58f * k, 9.00f * k);
        g.cubicTo(10.05f * k, 8.51f * k, 10.37f * k, 7.75f * k, 10.50f * k, 6.67f * k);
        g.cubicTo(10.68f * k, 5.26f * k, 10.45f * k, 4.57f * k, 10.14f * k, 4.24f * k);
        g.close();
        g.moveTo(16.38f * k, 3.80f * k);
        g.cubicTo(14.81f * k, 3.63f * k, 14.14f * k, 3.94f * k, 13.85f * k, 4.25f * k);
        g.cubicTo(13.55f * k, 4.57f * k, 13.32f * k, 5.26f * k, 13.49f * k, 6.67f * k);
        g.cubicTo(13.63f * k, 7.75f * k, 13.95f * k, 8.51f * k, 14.42f * k, 9.00f * k);
        g.cubicTo(14.87f * k, 9.45f * k, 15.59f * k, 9.81f * k, 16.88f * k, 9.81f * k);
        g.cubicTo(18.26f * k, 9.81f * k, 18.79f * k, 9.51f * k, 19.04f * k, 9.24f * k);
        g.cubicTo(19.31f * k, 8.94f * k, 19.50f * k, 8.37f * k, 19.50f * k, 7.18f * k);
        g.cubicTo(19.50f * k, 6.03f * k, 19.32f * k, 5.32f * k, 18.95f * k, 4.85f * k);
        g.cubicTo(18.60f * k, 4.41f * k, 17.91f * k, 3.97f * k, 16.38f * k, 3.80f * k);
        g.close();
        g.moveTo(9.38f * k, 13.56f * k);
        g.cubicTo(9.99f * k, 13.56f * k, 10.50f * k, 14.06f * k, 10.50f * k, 14.68f * k);
        g.lineTo(10.50f * k, 16.93f * k);
        g.cubicTo(10.50f * k, 17.55f * k, 9.99f * k, 18.06f * k, 9.38f * k, 18.06f * k);
        g.cubicTo(8.76f * k, 18.06f * k, 8.25f * k, 17.55f * k, 8.25f * k, 16.93f * k);
        g.lineTo(8.25f * k, 14.68f * k);
        g.cubicTo(8.25f * k, 14.06f * k, 8.76f * k, 13.56f * k, 9.38f * k, 13.56f * k);
        g.close();
        g.moveTo(15.75f * k, 14.68f * k);
        g.lineTo(15.75f * k, 16.93f * k);
        g.cubicTo(15.75f * k, 17.55f * k, 15.24f * k, 18.06f * k, 14.62f * k, 18.06f * k);
        g.cubicTo(14.01f * k, 18.06f * k, 13.50f * k, 17.55f * k, 13.50f * k, 16.93f * k);
        g.lineTo(13.50f * k, 14.68f * k);
        g.cubicTo(13.50f * k, 14.06f * k, 14.01f * k, 13.56f * k, 14.62f * k, 13.56f * k);
        g.cubicTo(15.24f * k, 13.56f * k, 15.75f * k, 14.06f * k, 15.75f * k, 14.68f * k);
        g.close();
        if (filled) {
            c.drawPath(g, NativeGlyphs.filler(p));
        } else {
            Paint s = NativeGlyphs.stroker(p, k);
            s.setStrokeWidth(1.5f * k);
            c.drawPath(g, s);
        }
    }


    public static void telescope(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        g.moveTo(21.28f * k, 1.71f * k);
        g.lineTo(21.28f * k, 1.71f * k);
        g.lineTo(23.41f * k, 5.41f * k);
        g.cubicTo(23.77f * k, 6.04f * k, 23.86f * k, 6.80f * k, 23.64f * k, 7.49f * k);
        g.cubicTo(23.43f * k, 8.19f * k, 22.93f * k, 8.77f * k, 22.27f * k, 9.09f * k);
        g.lineTo(4.66f * k, 17.57f * k);
        g.cubicTo(3.42f * k, 18.16f * k, 1.93f * k, 17.70f * k, 1.24f * k, 16.52f * k);
        g.lineTo(0.57f * k, 15.35f * k);
        g.cubicTo(-0.11f * k, 14.17f * k, 0.24f * k, 12.64f * k, 1.37f * k, 11.87f * k);
        g.lineTo(17.52f * k, 0.86f * k);
        g.cubicTo(18.13f * k, 0.45f * k, 18.87f * k, 0.30f * k, 19.59f * k, 0.47f * k);
        g.cubicTo(20.30f * k, 0.63f * k, 20.91f * k, 1.08f * k, 21.28f * k, 1.71f * k);
        g.close();
        g.moveTo(14.21f * k, 15.69f * k);
        g.lineTo(14.21f * k, 15.69f * k);
        g.lineTo(18.18f * k, 21.49f * k);
        g.cubicTo(18.53f * k, 22.00f * k, 18.39f * k, 22.70f * k, 17.88f * k, 23.05f * k);
        g.cubicTo(17.38f * k, 23.40f * k, 16.67f * k, 23.27f * k, 16.32f * k, 22.76f * k);
        g.lineTo(13.50f * k, 18.64f * k);
        g.lineTo(13.50f * k, 22.88f * k);
        g.cubicTo(13.50f * k, 23.49f * k, 12.99f * k, 24.00f * k, 12.37f * k, 24.00f * k);
        g.cubicTo(11.76f * k, 24.00f * k, 11.25f * k, 23.49f * k, 11.25f * k, 22.88f * k);
        g.lineTo(11.25f * k, 18.64f * k);
        g.lineTo(8.43f * k, 22.76f * k);
        g.cubicTo(8.08f * k, 23.27f * k, 7.37f * k, 23.40f * k, 6.86f * k, 23.05f * k);
        g.cubicTo(6.35f * k, 22.70f * k, 6.22f * k, 22.00f * k, 6.57f * k, 21.49f * k);
        g.lineTo(9.64f * k, 17.00f * k);
        g.cubicTo(9.75f * k, 16.84f * k, 9.91f * k, 16.71f * k, 10.08f * k, 16.62f * k);
        g.lineTo(12.80f * k, 15.32f * k);
        g.cubicTo(13.29f * k, 15.08f * k, 13.90f * k, 15.24f * k, 14.21f * k, 15.69f * k);
        g.close();
        g.moveTo(14.15f * k, 5.88f * k);
        g.lineTo(14.15f * k, 5.88f * k);
        g.lineTo(6.70f * k, 10.96f * k);
        g.lineTo(8.11f * k, 13.41f * k);
        g.lineTo(16.24f * k, 9.50f * k);
        g.close();
        g.moveTo(18.79f * k, 2.72f * k);
        g.lineTo(18.79f * k, 2.72f * k);
        g.lineTo(16.02f * k, 4.61f * k);
        g.lineTo(18.27f * k, 8.52f * k);
        g.lineTo(21.30f * k, 7.06f * k);
        g.cubicTo(21.39f * k, 7.02f * k, 21.46f * k, 6.93f * k, 21.49f * k, 6.83f * k);
        g.cubicTo(21.53f * k, 6.73f * k, 21.51f * k, 6.63f * k, 21.46f * k, 6.54f * k);
        g.lineTo(19.33f * k, 2.84f * k);
        g.cubicTo(19.27f * k, 2.75f * k, 19.19f * k, 2.68f * k, 19.09f * k, 2.66f * k);
        g.cubicTo(18.98f * k, 2.64f * k, 18.88f * k, 2.66f * k, 18.79f * k, 2.72f * k);
        g.close();
        g.moveTo(2.63f * k, 13.74f * k);
        g.cubicTo(2.47f * k, 13.85f * k, 2.43f * k, 14.06f * k, 2.52f * k, 14.23f * k);
        g.lineTo(3.19f * k, 15.39f * k);
        g.cubicTo(3.29f * k, 15.56f * k, 3.50f * k, 15.63f * k, 3.68f * k, 15.54f * k);
        g.lineTo(6.08f * k, 14.39f * k);
        g.lineTo(4.83f * k, 12.24f * k);
        g.lineTo(2.63f * k, 13.74f * k);
        g.close();
        if (filled) {
            c.drawPath(g, NativeGlyphs.filler(p));
        } else {
            Path l0 = new Path();
            l0.moveTo(10.06f * k, 12.49f * k);
            l0.lineTo(3.88f * k, 13.81f * k);
            l0.cubicTo(3.39f * k, 13.92f * k, 2.89f * k, 13.60f * k, 2.78f * k, 13.11f * k);
            l0.lineTo(2.24f * k, 10.96f * k);
            l0.cubicTo(2.11f * k, 10.42f * k, 2.41f * k, 9.87f * k, 2.93f * k, 9.69f * k);
            l0.lineTo(16.43f * k, 5.25f * k);
            Path l1 = new Path();
            l1.moveTo(13.56f * k, 11.75f * k);
            l1.lineTo(17.89f * k, 10.82f * k);
            Path l2 = new Path();
            l2.moveTo(16.00f * k, 21.00f * k);
            l2.lineTo(12.89f * k, 14.79f * k);
            Path l3 = new Path();
            l3.moveTo(16.48f * k, 5.94f * k);
            l3.cubicTo(16.22f * k, 4.88f * k, 16.88f * k, 3.78f * k, 17.94f * k, 3.52f * k);
            l3.lineTo(19.03f * k, 3.24f * k);
            l3.cubicTo(19.56f * k, 3.11f * k, 20.11f * k, 3.44f * k, 20.24f * k, 3.97f * k);
            l3.lineTo(21.76f * k, 10.03f * k);
            l3.cubicTo(21.89f * k, 10.56f * k, 21.56f * k, 11.11f * k, 21.03f * k, 11.24f * k);
            l3.lineTo(19.94f * k, 11.51f * k);
            l3.cubicTo(18.88f * k, 11.78f * k, 17.78f * k, 11.12f * k, 17.51f * k, 10.06f * k);
            l3.close();
            Path l4 = new Path();
            l4.moveTo(6.16f * k, 8.63f * k);
            l4.lineTo(7.27f * k, 13.09f * k);
            Path l5 = new Path();
            l5.moveTo(8.00f * k, 21.00f * k);
            l5.lineTo(11.11f * k, 14.79f * k);
            Path l6 = new Path();
            l6.moveTo(10.00f * k, 13.00f * k);
            l6.cubicTo(10.00f * k, 11.90f * k, 10.90f * k, 11.00f * k, 12.00f * k, 11.00f * k);
            l6.cubicTo(13.10f * k, 11.00f * k, 14.00f * k, 11.90f * k, 14.00f * k, 13.00f * k);
            l6.cubicTo(14.00f * k, 14.10f * k, 13.10f * k, 15.00f * k, 12.00f * k, 15.00f * k);
            l6.cubicTo(10.90f * k, 15.00f * k, 10.00f * k, 14.10f * k, 10.00f * k, 13.00f * k);
            l6.close();
            Paint s = NativeGlyphs.stroker(p, k);
            c.drawPath(l0, s);
            c.drawPath(l1, s);
            c.drawPath(l2, s);
            c.drawPath(l3, s);
            c.drawPath(l4, s);
            c.drawPath(l5, s);
            c.drawPath(l6, s);
        }
    }


    public static void tray(Canvas c, Paint p, float k, boolean filled) {
        Path g = new Path();
        g.setFillType(Path.FillType.EVEN_ODD);
        g.moveTo(4.20f * k, 3.09f * k);
        g.cubicTo(4.61f * k, 2.13f * k, 5.57f * k, 1.50f * k, 6.62f * k, 1.50f * k);
        g.lineTo(17.38f * k, 1.50f * k);
        g.cubicTo(18.43f * k, 1.50f * k, 19.38f * k, 2.13f * k, 19.80f * k, 3.09f * k);
        g.lineTo(23.91f * k, 12.68f * k);
        g.cubicTo(23.97f * k, 12.82f * k, 24.00f * k, 12.97f * k, 24.00f * k, 13.12f * k);
        g.lineTo(24.00f * k, 19.88f * k);
        g.cubicTo(24.00f * k, 21.32f * k, 22.82f * k, 22.50f * k, 21.38f * k, 22.50f * k);
        g.lineTo(2.62f * k, 22.50f * k);
        g.cubicTo(1.18f * k, 22.50f * k, 0.00f * k, 21.32f * k, 0.00f * k, 19.88f * k);
        g.lineTo(0.00f * k, 13.12f * k);
        g.cubicTo(0.00f * k, 12.97f * k, 0.03f * k, 12.82f * k, 0.09f * k, 12.68f * k);
        g.close();
        g.moveTo(6.62f * k, 3.75f * k);
        g.cubicTo(6.46f * k, 3.75f * k, 6.33f * k, 3.84f * k, 6.27f * k, 3.98f * k);
        g.lineTo(2.83f * k, 12.00f * k);
        g.lineTo(7.12f * k, 12.00f * k);
        g.cubicTo(7.48f * k, 12.00f * k, 7.81f * k, 12.17f * k, 8.02f * k, 12.45f * k);
        g.lineTo(9.94f * k, 15.00f * k);
        g.lineTo(14.06f * k, 15.00f * k);
        g.lineTo(15.98f * k, 12.45f * k);
        g.cubicTo(16.19f * k, 12.17f * k, 16.52f * k, 12.00f * k, 16.87f * k, 12.00f * k);
        g.lineTo(21.17f * k, 12.00f * k);
        g.lineTo(17.73f * k, 3.98f * k);
        g.cubicTo(17.67f * k, 3.84f * k, 17.54f * k, 3.75f * k, 17.38f * k, 3.75f * k);
        g.close();
        g.moveTo(21.75f * k, 14.25f * k);
        g.lineTo(17.44f * k, 14.25f * k);
        g.lineTo(15.52f * k, 16.80f * k);
        g.cubicTo(15.31f * k, 17.08f * k, 14.98f * k, 17.25f * k, 14.63f * k, 17.25f * k);
        g.lineTo(9.38f * k, 17.25f * k);
        g.cubicTo(9.02f * k, 17.25f * k, 8.69f * k, 17.08f * k, 8.48f * k, 16.80f * k);
        g.lineTo(6.56f * k, 14.25f * k);
        g.lineTo(2.25f * k, 14.25f * k);
        g.lineTo(2.25f * k, 19.88f * k);
        g.cubicTo(2.25f * k, 20.08f * k, 2.42f * k, 20.25f * k, 2.62f * k, 20.25f * k);
        g.lineTo(21.38f * k, 20.25f * k);
        g.cubicTo(21.58f * k, 20.25f * k, 21.75f * k, 20.08f * k, 21.75f * k, 19.88f * k);
        g.close();
        if (filled) {
            c.drawPath(g, NativeGlyphs.filler(p));
        } else {
            Path l0 = new Path();
            l0.moveTo(22.00f * k, 12.00f * k);
            l0.lineTo(16.00f * k, 12.00f * k);
            l0.lineTo(14.00f * k, 15.00f * k);
            l0.lineTo(10.00f * k, 15.00f * k);
            l0.lineTo(8.00f * k, 12.00f * k);
            l0.lineTo(2.00f * k, 12.00f * k);
            Path l1 = new Path();
            l1.moveTo(5.45f * k, 5.11f * k);
            l1.lineTo(2.00f * k, 12.00f * k);
            l1.lineTo(2.00f * k, 18.00f * k);
            l1.cubicTo(2.00f * k, 19.10f * k, 2.90f * k, 20.00f * k, 4.00f * k, 20.00f * k);
            l1.lineTo(20.00f * k, 20.00f * k);
            l1.cubicTo(21.10f * k, 20.00f * k, 22.00f * k, 19.10f * k, 22.00f * k, 18.00f * k);
            l1.lineTo(22.00f * k, 12.00f * k);
            l1.lineTo(18.55f * k, 5.11f * k);
            l1.cubicTo(18.21f * k, 4.43f * k, 17.52f * k, 4.00f * k, 16.76f * k, 4.00f * k);
            l1.lineTo(7.24f * k, 4.00f * k);
            l1.cubicTo(6.48f * k, 4.00f * k, 5.79f * k, 4.43f * k, 5.45f * k, 5.11f * k);
            Paint s = NativeGlyphs.stroker(p, k);
            c.drawPath(l0, s);
            c.drawPath(l1, s);
        }
    }

    private GithubGlyphs() {
    }
}
