package com.aurora.dock.apps.taobao;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import com.aurora.dock.NativeGlyphs;

/**
 * taobao 专属图标字形（自原内建矢量资源逐路径转换，品牌色保留）。
 * 共享笔刷在 NativeGlyphs；本文件只放本家独有的形状。
 */
public final class TaobaoGlyphs {

    // 自 ic_tb_home_line.xml / ic_tb_home_fill.xml 转换

    // 自 ic_tb_video_line.xml / ic_tb_video_fill.xml 转换

    // 自 ic_tb_message_line.xml / ic_tb_message_fill.xml 转换

    // 自 ic_tb_cart_line.xml / ic_tb_cart_fill.xml 转换

    // 自 ic_tb_mine_line.xml / ic_tb_mine_fill.xml 转换

    // 自 ic_tb_home_line.xml / ic_tb_home_fill.xml 转换

    // 自 ic_tb_video_line.xml / ic_tb_video_fill.xml 转换

    // 自 ic_tb_message_line.xml / ic_tb_message_fill.xml 转换

    // 自 ic_tb_cart_line.xml / ic_tb_cart_fill.xml 转换

    // 自 ic_tb_mine_line.xml / ic_tb_mine_fill.xml 转换

    // 自 ic_tb_home_line.xml / ic_tb_home_fill.xml 转换
    public static void tbHome(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(22.26f*k, 14.95f*k);
                q.cubicTo(21.88f*k, 16.10f*k, 21.47f*k, 17.08f*k, 20.77f*k, 18.08f*k);
                q.cubicTo(20.28f*k, 18.78f*k, 19.62f*k, 19.53f*k, 18.97f*k, 20.09f*k);
                q.cubicTo(17.87f*k, 21.03f*k, 16.45f*k, 21.81f*k, 15.06f*k, 22.22f*k);
                q.cubicTo(14.54f*k, 22.38f*k, 14.01f*k, 22.47f*k, 13.47f*k, 22.56f*k);
                q.cubicTo(13.32f*k, 22.58f*k, 13.16f*k, 22.62f*k, 13.00f*k, 22.64f*k);
                q.cubicTo(12.53f*k, 22.70f*k, 12.04f*k, 22.71f*k, 11.57f*k, 22.69f*k);
                q.cubicTo(11.18f*k, 22.67f*k, 10.81f*k, 22.60f*k, 10.43f*k, 22.54f*k);
                q.cubicTo(10.05f*k, 22.48f*k, 9.65f*k, 22.42f*k, 9.28f*k, 22.33f*k);
                q.cubicTo(9.06f*k, 22.28f*k, 8.84f*k, 22.19f*k, 8.63f*k, 22.12f*k);
                q.cubicTo(7.85f*k, 21.85f*k, 7.11f*k, 21.50f*k, 6.41f*k, 21.07f*k);
                q.cubicTo(4.77f*k, 20.07f*k, 3.38f*k, 18.59f*k, 2.51f*k, 16.88f*k);
                q.cubicTo(2.33f*k, 16.53f*k, 2.18f*k, 16.18f*k, 2.05f*k, 15.82f*k);
                q.cubicTo(1.78f*k, 15.12f*k, 1.61f*k, 14.44f*k, 1.49f*k, 13.70f*k);
                q.cubicTo(1.31f*k, 12.62f*k, 1.28f*k, 11.62f*k, 1.45f*k, 10.54f*k);
                q.cubicTo(1.49f*k, 10.30f*k, 1.51f*k, 10.05f*k, 1.56f*k, 9.82f*k);
                q.cubicTo(1.61f*k, 9.56f*k, 1.69f*k, 9.29f*k, 1.76f*k, 9.04f*k);
                q.cubicTo(1.97f*k, 8.32f*k, 2.25f*k, 7.61f*k, 2.60f*k, 6.94f*k);
                q.cubicTo(3.05f*k, 6.08f*k, 3.79f*k, 5.12f*k, 4.48f*k, 4.43f*k);
                q.cubicTo(5.36f*k, 3.56f*k, 6.40f*k, 2.86f*k, 7.51f*k, 2.32f*k);
                q.cubicTo(7.87f*k, 2.14f*k, 8.26f*k, 2.00f*k, 8.64f*k, 1.88f*k);
                q.cubicTo(8.79f*k, 1.83f*k, 8.94f*k, 1.77f*k, 9.09f*k, 1.73f*k);
                q.cubicTo(9.55f*k, 1.60f*k, 10.04f*k, 1.52f*k, 10.51f*k, 1.45f*k);
                q.cubicTo(10.70f*k, 1.42f*k, 10.88f*k, 1.38f*k, 11.06f*k, 1.35f*k);
                q.cubicTo(11.35f*k, 1.31f*k, 11.66f*k, 1.30f*k, 11.94f*k, 1.30f*k);
                q.cubicTo(12.59f*k, 1.30f*k, 13.21f*k, 1.39f*k, 13.84f*k, 1.50f*k);
                q.cubicTo(17.46f*k, 2.15f*k, 20.42f*k, 4.53f*k, 21.86f*k, 7.91f*k);
                q.cubicTo(22.07f*k, 8.43f*k, 22.23f*k, 8.97f*k, 22.36f*k, 9.51f*k);
                q.cubicTo(22.39f*k, 9.61f*k, 22.42f*k, 9.71f*k, 22.44f*k, 9.81f*k);
                q.cubicTo(22.50f*k, 10.05f*k, 22.53f*k, 10.31f*k, 22.56f*k, 10.56f*k);
                q.cubicTo(22.69f*k, 11.56f*k, 22.69f*k, 12.59f*k, 22.54f*k, 13.59f*k);
                q.cubicTo(22.47f*k, 14.05f*k, 22.36f*k, 14.49f*k, 22.26f*k, 14.95f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFF5000); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(10.50f*k, 7.48f*k);
                q.cubicTo(10.59f*k, 7.55f*k, 10.69f*k, 7.55f*k, 10.81f*k, 7.54f*k);
                q.cubicTo(10.99f*k, 7.50f*k, 11.16f*k, 7.43f*k, 11.34f*k, 7.37f*k);
                q.cubicTo(11.55f*k, 7.30f*k, 11.76f*k, 7.24f*k, 11.97f*k, 7.18f*k);
                q.cubicTo(12.06f*k, 7.16f*k, 12.14f*k, 7.13f*k, 12.23f*k, 7.11f*k);
                q.cubicTo(13.90f*k, 6.75f*k, 15.76f*k, 6.70f*k, 17.26f*k, 7.60f*k);
                q.cubicTo(17.37f*k, 7.68f*k, 17.47f*k, 7.75f*k, 17.56f*k, 7.84f*k);
                q.cubicTo(17.59f*k, 7.86f*k, 17.62f*k, 7.89f*k, 17.64f*k, 7.91f*k);
                q.cubicTo(18.24f*k, 8.51f*k, 18.55f*k, 9.24f*k, 18.72f*k, 10.05f*k);
                q.cubicTo(18.74f*k, 10.15f*k, 18.76f*k, 10.24f*k, 18.78f*k, 10.33f*k);
                q.cubicTo(18.97f*k, 11.75f*k, 19.01f*k, 13.26f*k, 18.68f*k, 14.67f*k);
                q.cubicTo(18.66f*k, 14.79f*k, 18.64f*k, 14.91f*k, 18.62f*k, 15.03f*k);
                q.cubicTo(18.33f*k, 15.99f*k, 17.89f*k, 16.72f*k, 17.02f*k, 17.23f*k);
                q.cubicTo(16.03f*k, 17.70f*k, 14.80f*k, 17.71f*k, 13.77f*k, 17.37f*k);
                q.cubicTo(13.64f*k, 17.25f*k, 13.64f*k, 17.25f*k, 13.60f*k, 17.18f*k);
                q.cubicTo(13.62f*k, 17.03f*k, 13.62f*k, 17.03f*k, 13.69f*k, 16.96f*k);
                q.cubicTo(13.98f*k, 16.82f*k, 14.36f*k, 16.88f*k, 14.68f*k, 16.88f*k);
                q.cubicTo(15.20f*k, 16.85f*k, 15.64f*k, 16.77f*k, 16.05f*k, 16.41f*k);
                q.cubicTo(16.08f*k, 16.38f*k, 16.10f*k, 16.36f*k, 16.13f*k, 16.34f*k);
                q.cubicTo(17.27f*k, 15.07f*k, 17.30f*k, 12.99f*k, 17.23f*k, 11.38f*k);
                q.cubicTo(17.08f*k, 9.35f*k, 17.08f*k, 9.35f*k, 16.37f*k, 8.63f*k);
                q.cubicTo(16.36f*k, 8.62f*k, 16.36f*k, 8.62f*k, 16.32f*k, 8.58f*k);
                q.cubicTo(15.53f*k, 7.87f*k, 14.42f*k, 7.84f*k, 13.42f*k, 7.87f*k);
                q.cubicTo(13.18f*k, 7.89f*k, 12.93f*k, 7.93f*k, 12.69f*k, 7.96f*k);
                q.cubicTo(12.59f*k, 7.98f*k, 12.50f*k, 7.99f*k, 12.40f*k, 8.00f*k);
                q.cubicTo(12.20f*k, 8.03f*k, 12.01f*k, 8.07f*k, 11.82f*k, 8.12f*k);
                q.cubicTo(11.62f*k, 8.16f*k, 11.43f*k, 8.20f*k, 11.24f*k, 8.24f*k);
                q.cubicTo(10.60f*k, 8.43f*k, 9.99f*k, 8.67f*k, 9.39f*k, 8.96f*k);
                q.cubicTo(9.31f*k, 9.00f*k, 9.23f*k, 9.04f*k, 9.15f*k, 9.09f*k);
                q.cubicTo(8.90f*k, 9.23f*k, 8.90f*k, 9.23f*k, 8.79f*k, 9.30f*k);
                q.cubicTo(8.25f*k, 9.64f*k, 8.25f*k, 9.64f*k, 8.03f*k, 9.64f*k);
                q.cubicTo(7.93f*k, 9.59f*k, 7.89f*k, 9.57f*k, 7.84f*k, 9.47f*k);
                q.cubicTo(7.84f*k, 9.22f*k, 7.96f*k, 9.05f*k, 8.09f*k, 8.85f*k);
                q.cubicTo(8.40f*k, 8.29f*k, 8.67f*k, 7.73f*k, 8.86f*k, 7.12f*k);
                q.cubicTo(9.08f*k, 6.50f*k, 9.08f*k, 6.50f*k, 9.23f*k, 6.39f*k);
                q.cubicTo(9.59f*k, 6.24f*k, 10.20f*k, 6.34f*k, 10.51f*k, 6.56f*k);
                q.cubicTo(10.57f*k, 6.64f*k, 10.58f*k, 6.67f*k, 10.60f*k, 6.77f*k);
                q.cubicTo(10.59f*k, 6.91f*k, 10.55f*k, 7.04f*k, 10.50f*k, 7.18f*k);
                q.cubicTo(10.47f*k, 7.29f*k, 10.48f*k, 7.37f*k, 10.50f*k, 7.48f*k);
                q.close();
                q.moveTo(15.64f*k, 13.96f*k);
                q.cubicTo(15.87f*k, 14.19f*k, 15.83f*k, 14.57f*k, 15.84f*k, 14.88f*k);
                q.cubicTo(15.80f*k, 15.18f*k, 15.71f*k, 15.38f*k, 15.47f*k, 15.57f*k);
                q.cubicTo(15.33f*k, 15.62f*k, 15.26f*k, 15.63f*k, 15.11f*k, 15.58f*k);
                q.cubicTo(15.01f*k, 15.50f*k, 14.94f*k, 15.38f*k, 14.86f*k, 15.27f*k);
                q.cubicTo(14.80f*k, 15.19f*k, 14.75f*k, 15.16f*k, 14.66f*k, 15.13f*k);
                q.cubicTo(14.40f*k, 15.13f*k, 14.22f*k, 15.21f*k, 14.00f*k, 15.32f*k);
                q.cubicTo(13.56f*k, 15.51f*k, 13.12f*k, 15.69f*k, 12.67f*k, 15.86f*k);
                q.cubicTo(12.58f*k, 15.90f*k, 12.49f*k, 15.93f*k, 12.40f*k, 15.97f*k);
                q.cubicTo(11.45f*k, 16.26f*k, 10.27f*k, 16.51f*k, 9.34f*k, 16.02f*k);
                q.cubicTo(9.05f*k, 15.78f*k, 8.89f*k, 15.53f*k, 8.82f*k, 15.16f*k);
                q.cubicTo(8.78f*k, 14.79f*k, 8.74f*k, 14.25f*k, 8.98f*k, 13.94f*k);
                q.cubicTo(9.14f*k, 13.80f*k, 9.32f*k, 13.82f*k, 9.52f*k, 13.82f*k);
                q.cubicTo(9.86f*k, 13.87f*k, 9.86f*k, 13.87f*k, 10.02f*k, 13.96f*k);
                q.cubicTo(10.16f*k, 14.14f*k, 10.13f*k, 14.35f*k, 10.14f*k, 14.56f*k);
                q.cubicTo(10.18f*k, 14.80f*k, 10.27f*k, 14.98f*k, 10.47f*k, 15.12f*k);
                q.cubicTo(10.76f*k, 15.27f*k, 11.04f*k, 15.28f*k, 11.36f*k, 15.21f*k);
                q.cubicTo(11.55f*k, 15.12f*k, 11.65f*k, 15.04f*k, 11.72f*k, 14.84f*k);
                q.cubicTo(11.83f*k, 14.29f*k, 11.90f*k, 13.40f*k, 11.65f*k, 12.90f*k);
                q.cubicTo(11.25f*k, 12.58f*k, 10.55f*k, 12.73f*k, 10.07f*k, 12.75f*k);
                q.cubicTo(9.28f*k, 12.75f*k, 9.28f*k, 12.75f*k, 9.10f*k, 12.59f*k);
                q.cubicTo(9.05f*k, 12.50f*k, 9.03f*k, 12.45f*k, 9.03f*k, 12.35f*k);
                q.cubicTo(9.07f*k, 12.23f*k, 9.12f*k, 12.14f*k, 9.23f*k, 12.07f*k);
                q.cubicTo(9.52f*k, 11.97f*k, 9.84f*k, 11.99f*k, 10.15f*k, 11.98f*k);
                q.cubicTo(11.37f*k, 11.95f*k, 11.37f*k, 11.95f*k, 11.65f*k, 11.75f*k);
                q.cubicTo(11.79f*k, 11.50f*k, 11.78f*k, 11.24f*k, 11.73f*k, 10.96f*k);
                q.cubicTo(11.69f*k, 10.84f*k, 11.63f*k, 10.77f*k, 11.53f*k, 10.69f*k);
                q.cubicTo(10.89f*k, 10.49f*k, 10.14f*k, 10.64f*k, 9.56f*k, 10.94f*k);
                q.cubicTo(9.43f*k, 10.99f*k, 9.34f*k, 11.01f*k, 9.20f*k, 11.02f*k);
                q.cubicTo(9.06f*k, 10.95f*k, 9.03f*k, 10.94f*k, 8.98f*k, 10.80f*k);
                q.cubicTo(9.01f*k, 10.53f*k, 9.20f*k, 10.36f*k, 9.37f*k, 10.18f*k);
                q.cubicTo(9.45f*k, 10.09f*k, 9.52f*k, 10.01f*k, 9.59f*k, 9.92f*k);
                q.cubicTo(10.44f*k, 8.88f*k, 10.44f*k, 8.88f*k, 11.09f*k, 9.32f*k);
                q.cubicTo(11.18f*k, 9.42f*k, 11.21f*k, 9.50f*k, 11.26f*k, 9.62f*k);
                q.cubicTo(11.33f*k, 9.73f*k, 11.39f*k, 9.77f*k, 11.51f*k, 9.82f*k);
                q.cubicTo(12.33f*k, 9.94f*k, 13.24f*k, 9.80f*k, 14.06f*k, 9.76f*k);
                q.cubicTo(15.37f*k, 9.72f*k, 15.37f*k, 9.72f*k, 15.56f*k, 9.88f*k);
                q.cubicTo(15.63f*k, 9.96f*k, 15.61f*k, 10.03f*k, 15.61f*k, 10.13f*k);
                q.cubicTo(15.52f*k, 10.27f*k, 15.45f*k, 10.34f*k, 15.31f*k, 10.42f*k);
                q.cubicTo(14.97f*k, 10.52f*k, 14.61f*k, 10.50f*k, 14.26f*k, 10.51f*k);
                q.cubicTo(13.58f*k, 10.55f*k, 13.58f*k, 10.55f*k, 13.39f*k, 10.76f*k);
                q.cubicTo(13.28f*k, 11.03f*k, 13.27f*k, 11.33f*k, 13.35f*k, 11.61f*k);
                q.cubicTo(13.43f*k, 11.74f*k, 13.49f*k, 11.78f*k, 13.63f*k, 11.84f*k);
                q.cubicTo(14.00f*k, 11.88f*k, 14.38f*k, 11.86f*k, 14.75f*k, 11.86f*k);
                q.cubicTo(15.83f*k, 11.85f*k, 15.83f*k, 11.85f*k, 15.97f*k, 11.96f*k);
                q.cubicTo(16.03f*k, 12.08f*k, 16.03f*k, 12.13f*k, 16.00f*k, 12.26f*k);
                q.cubicTo(15.73f*k, 12.55f*k, 15.40f*k, 12.59f*k, 15.02f*k, 12.61f*k);
                q.cubicTo(14.86f*k, 12.61f*k, 14.71f*k, 12.62f*k, 14.55f*k, 12.62f*k);
                q.cubicTo(13.71f*k, 12.65f*k, 13.71f*k, 12.65f*k, 13.48f*k, 12.76f*k);
                q.cubicTo(13.16f*k, 13.13f*k, 13.28f*k, 13.78f*k, 13.30f*k, 14.24f*k);
                q.cubicTo(13.33f*k, 14.39f*k, 13.36f*k, 14.50f*k, 13.49f*k, 14.60f*k);
                q.cubicTo(13.82f*k, 14.65f*k, 14.14f*k, 14.48f*k, 14.43f*k, 14.35f*k);
                q.cubicTo(14.62f*k, 14.27f*k, 14.81f*k, 14.18f*k, 15.00f*k, 14.10f*k);
                q.cubicTo(15.08f*k, 14.06f*k, 15.16f*k, 14.03f*k, 15.23f*k, 13.99f*k);
                q.cubicTo(15.39f*k, 13.94f*k, 15.48f*k, 13.92f*k, 15.64f*k, 13.96f*k);
                q.close();
                q.moveTo(4.48f*k, 16.37f*k);
                q.cubicTo(4.56f*k, 15.93f*k, 4.94f*k, 15.59f*k, 5.21f*k, 15.27f*k);
                q.cubicTo(5.49f*k, 14.91f*k, 5.76f*k, 14.55f*k, 6.04f*k, 14.18f*k);
                q.cubicTo(6.32f*k, 13.81f*k, 6.62f*k, 13.42f*k, 6.82f*k, 13.00f*k);
                q.cubicTo(6.89f*k, 12.84f*k, 6.98f*k, 12.59f*k, 6.94f*k, 12.41f*k);
                q.cubicTo(6.93f*k, 12.33f*k, 6.86f*k, 12.23f*k, 6.81f*k, 12.16f*k);
                q.cubicTo(6.48f*k, 11.70f*k, 5.91f*k, 11.58f*k, 5.47f*k, 11.26f*k);
                q.cubicTo(5.38f*k, 11.20f*k, 5.22f*k, 11.04f*k, 5.20f*k, 10.93f*k);
                q.cubicTo(5.20f*k, 10.91f*k, 5.21f*k, 10.86f*k, 5.22f*k, 10.84f*k);
                q.cubicTo(5.25f*k, 10.70f*k, 5.32f*k, 10.58f*k, 5.41f*k, 10.47f*k);
                q.cubicTo(5.72f*k, 10.11f*k, 6.10f*k, 10.40f*k, 6.41f*k, 10.59f*k);
                q.cubicTo(6.63f*k, 10.73f*k, 6.84f*k, 10.87f*k, 7.04f*k, 11.02f*k);
                q.cubicTo(7.45f*k, 11.34f*k, 7.73f*k, 11.62f*k, 7.79f*k, 12.16f*k);
                q.cubicTo(7.83f*k, 12.46f*k, 7.78f*k, 12.73f*k, 7.71f*k, 13.03f*k);
                q.cubicTo(7.62f*k, 13.36f*k, 7.50f*k, 13.69f*k, 7.39f*k, 14.01f*k);
                q.cubicTo(7.23f*k, 14.44f*k, 7.04f*k, 14.86f*k, 6.87f*k, 15.29f*k);
                q.cubicTo(6.76f*k, 15.57f*k, 6.64f*k, 15.85f*k, 6.53f*k, 16.13f*k);
                q.cubicTo(6.43f*k, 16.37f*k, 6.33f*k, 16.62f*k, 6.21f*k, 16.85f*k);
                q.cubicTo(6.17f*k, 16.92f*k, 6.13f*k, 16.98f*k, 6.07f*k, 17.03f*k);
                q.cubicTo(6.04f*k, 17.06f*k, 5.96f*k, 17.11f*k, 5.92f*k, 17.12f*k);
                q.cubicTo(5.71f*k, 17.17f*k, 4.84f*k, 16.76f*k, 4.67f*k, 16.62f*k);
                q.cubicTo(4.58f*k, 16.55f*k, 4.53f*k, 16.47f*k, 4.48f*k, 16.37f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFFFFFF); c.drawPath(q, s);
            }
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(6.95f*k, 8.81f*k);
                q.cubicTo(6.61f*k, 9.07f*k, 6.18f*k, 9.20f*k, 5.76f*k, 9.05f*k);
                q.cubicTo(5.56f*k, 8.98f*k, 5.36f*k, 8.86f*k, 5.21f*k, 8.70f*k);
                q.cubicTo(5.01f*k, 8.49f*k, 4.88f*k, 8.07f*k, 4.90f*k, 7.78f*k);
                q.cubicTo(4.92f*k, 7.60f*k, 5.02f*k, 7.38f*k, 5.13f*k, 7.24f*k);
                q.cubicTo(5.54f*k, 6.65f*k, 6.24f*k, 6.55f*k, 6.84f*k, 6.91f*k);
                q.cubicTo(6.97f*k, 6.99f*k, 7.08f*k, 7.14f*k, 7.16f*k, 7.27f*k);
                q.cubicTo(7.41f*k, 7.67f*k, 7.40f*k, 8.13f*k, 7.16f*k, 8.53f*k);
                q.cubicTo(7.10f*k, 8.63f*k, 7.03f*k, 8.72f*k, 6.95f*k, 8.81f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFFD400); c.drawPath(q, s);
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(9.24f*k, 21.75f*k);
                q.cubicTo(8.44f*k, 22.49f*k, 7.19f*k, 22.36f*k, 6.19f*k, 22.30f*k);
                q.cubicTo(4.94f*k, 22.21f*k, 3.49f*k, 21.96f*k, 2.65f*k, 20.92f*k);
                q.cubicTo(2.16f*k, 20.32f*k, 1.92f*k, 19.29f*k, 1.81f*k, 18.55f*k);
                q.cubicTo(1.57f*k, 16.86f*k, 1.78f*k, 15.15f*k, 1.81f*k, 13.45f*k);
                q.cubicTo(1.82f*k, 12.75f*k, 1.82f*k, 12.04f*k, 1.82f*k, 11.34f*k);
                q.cubicTo(1.82f*k, 10.82f*k, 1.82f*k, 10.31f*k, 1.89f*k, 9.79f*k);
                q.cubicTo(1.96f*k, 9.33f*k, 2.10f*k, 8.88f*k, 2.35f*k, 8.47f*k);
                q.cubicTo(2.80f*k, 7.72f*k, 3.52f*k, 7.21f*k, 4.19f*k, 6.68f*k);
                q.cubicTo(5.01f*k, 6.04f*k, 5.81f*k, 5.39f*k, 6.63f*k, 4.74f*k);
                q.cubicTo(6.81f*k, 4.59f*k, 7.01f*k, 4.46f*k, 7.20f*k, 4.31f*k);
                q.cubicTo(7.67f*k, 3.91f*k, 8.16f*k, 3.54f*k, 8.64f*k, 3.16f*k);
                q.cubicTo(8.90f*k, 2.95f*k, 9.15f*k, 2.72f*k, 9.43f*k, 2.52f*k);
                q.cubicTo(10.33f*k, 1.89f*k, 11.38f*k, 1.54f*k, 12.49f*k, 1.73f*k);
                q.cubicTo(13.65f*k, 1.91f*k, 14.54f*k, 2.57f*k, 15.44f*k, 3.26f*k);
                q.cubicTo(16.48f*k, 4.06f*k, 17.50f*k, 4.89f*k, 18.54f*k, 5.70f*k);
                q.cubicTo(19.02f*k, 6.07f*k, 19.49f*k, 6.45f*k, 19.97f*k, 6.83f*k);
                q.cubicTo(20.61f*k, 7.33f*k, 21.25f*k, 7.80f*k, 21.67f*k, 8.51f*k);
                q.cubicTo(21.89f*k, 8.88f*k, 22.05f*k, 9.32f*k, 22.11f*k, 9.75f*k);
                q.cubicTo(22.20f*k, 10.32f*k, 22.18f*k, 10.94f*k, 22.18f*k, 11.53f*k);
                q.cubicTo(22.19f*k, 12.37f*k, 22.19f*k, 13.22f*k, 22.19f*k, 14.07f*k);
                q.cubicTo(22.19f*k, 15.20f*k, 22.20f*k, 16.33f*k, 22.17f*k, 17.46f*k);
                q.cubicTo(22.16f*k, 17.94f*k, 22.14f*k, 18.42f*k, 22.10f*k, 18.90f*k);
                q.cubicTo(22.01f*k, 19.94f*k, 21.76f*k, 20.56f*k, 20.97f*k, 21.27f*k);
                q.cubicTo(20.36f*k, 21.81f*k, 19.69f*k, 22.08f*k, 18.89f*k, 22.23f*k);
                q.cubicTo(18.07f*k, 22.39f*k, 16.73f*k, 22.44f*k, 15.90f*k, 22.31f*k);
                q.cubicTo(15.53f*k, 22.26f*k, 14.99f*k, 22.05f*k, 14.74f*k, 21.75f*k);
                q.cubicTo(14.31f*k, 21.23f*k, 14.37f*k, 20.08f*k, 14.37f*k, 19.44f*k);
                q.cubicTo(14.37f*k, 19.01f*k, 14.37f*k, 18.59f*k, 14.36f*k, 18.16f*k);
                q.cubicTo(14.35f*k, 17.89f*k, 14.35f*k, 17.59f*k, 14.27f*k, 17.32f*k);
                q.cubicTo(14.03f*k, 16.56f*k, 13.08f*k, 16.56f*k, 12.43f*k, 16.58f*k);
                q.cubicTo(11.90f*k, 16.59f*k, 10.77f*k, 16.53f*k, 10.34f*k, 16.67f*k);
                q.cubicTo(10.11f*k, 16.74f*k, 9.87f*k, 16.96f*k, 9.77f*k, 17.18f*k);
                q.cubicTo(9.48f*k, 17.79f*k, 9.57f*k, 18.54f*k, 9.58f*k, 19.20f*k);
                q.cubicTo(9.59f*k, 19.60f*k, 9.59f*k, 20.00f*k, 9.58f*k, 20.40f*k);
                q.cubicTo(9.57f*k, 20.74f*k, 9.57f*k, 21.09f*k, 9.42f*k, 21.41f*k);
                q.cubicTo(9.40f*k, 21.45f*k, 9.38f*k, 21.49f*k, 9.36f*k, 21.53f*k);
                q.cubicTo(9.32f*k, 21.60f*k, 9.28f*k, 21.68f*k, 9.24f*k, 21.75f*k);
                q.close();
                q.moveTo(8.19f*k, 20.63f*k);
                q.cubicTo(8.42f*k, 20.00f*k, 8.34f*k, 19.29f*k, 8.33f*k, 18.63f*k);
                q.cubicTo(8.31f*k, 17.77f*k, 8.33f*k, 16.60f*k, 8.99f*k, 15.94f*k);
                q.cubicTo(9.65f*k, 15.28f*k, 11.02f*k, 15.23f*k, 11.89f*k, 15.26f*k);
                q.cubicTo(12.66f*k, 15.28f*k, 13.67f*k, 15.26f*k, 14.38f*k, 15.56f*k);
                q.cubicTo(14.64f*k, 15.67f*k, 14.94f*k, 15.85f*k, 15.12f*k, 16.07f*k);
                q.cubicTo(16.15f*k, 17.24f*k, 15.30f*k, 20.19f*k, 15.92f*k, 20.77f*k);
                q.cubicTo(16.23f*k, 21.06f*k, 17.09f*k, 21.07f*k, 17.49f*k, 21.04f*k);
                q.cubicTo(18.24f*k, 21.00f*k, 19.30f*k, 20.89f*k, 19.90f*k, 20.41f*k);
                q.cubicTo(20.13f*k, 20.23f*k, 20.38f*k, 19.96f*k, 20.52f*k, 19.70f*k);
                q.cubicTo(20.99f*k, 18.80f*k, 20.85f*k, 17.19f*k, 20.85f*k, 16.18f*k);
                q.cubicTo(20.85f*k, 15.40f*k, 20.85f*k, 14.61f*k, 20.85f*k, 13.83f*k);
                q.cubicTo(20.85f*k, 13.05f*k, 20.85f*k, 12.27f*k, 20.85f*k, 11.49f*k);
                q.cubicTo(20.85f*k, 10.89f*k, 20.91f*k, 10.09f*k, 20.74f*k, 9.51f*k);
                q.cubicTo(20.63f*k, 9.13f*k, 20.31f*k, 8.81f*k, 20.03f*k, 8.55f*k);
                q.cubicTo(19.80f*k, 8.35f*k, 19.55f*k, 8.17f*k, 19.32f*k, 7.99f*k);
                q.cubicTo(19.01f*k, 7.75f*k, 18.71f*k, 7.50f*k, 18.41f*k, 7.26f*k);
                q.cubicTo(17.26f*k, 6.35f*k, 16.10f*k, 5.45f*k, 14.95f*k, 4.54f*k);
                q.cubicTo(14.21f*k, 3.97f*k, 13.52f*k, 3.31f*k, 12.59f*k, 3.07f*k);
                q.cubicTo(10.89f*k, 2.65f*k, 9.59f*k, 4.11f*k, 8.36f*k, 5.05f*k);
                q.cubicTo(7.55f*k, 5.67f*k, 6.77f*k, 6.33f*k, 5.97f*k, 6.96f*k);
                q.cubicTo(5.50f*k, 7.32f*k, 5.05f*k, 7.69f*k, 4.59f*k, 8.06f*k);
                q.cubicTo(4.35f*k, 8.25f*k, 4.09f*k, 8.43f*k, 3.87f*k, 8.64f*k);
                q.cubicTo(3.70f*k, 8.79f*k, 3.55f*k, 9.00f*k, 3.45f*k, 9.20f*k);
                q.cubicTo(3.27f*k, 9.52f*k, 3.18f*k, 9.88f*k, 3.14f*k, 10.25f*k);
                q.cubicTo(3.09f*k, 10.74f*k, 3.11f*k, 11.24f*k, 3.12f*k, 11.73f*k);
                q.cubicTo(3.12f*k, 12.42f*k, 3.12f*k, 13.10f*k, 3.12f*k, 13.79f*k);
                q.cubicTo(3.12f*k, 14.82f*k, 3.11f*k, 15.86f*k, 3.12f*k, 16.90f*k);
                q.cubicTo(3.12f*k, 17.55f*k, 3.11f*k, 18.22f*k, 3.18f*k, 18.87f*k);
                q.cubicTo(3.22f*k, 19.17f*k, 3.28f*k, 19.47f*k, 3.44f*k, 19.74f*k);
                q.cubicTo(4.07f*k, 20.76f*k, 5.16f*k, 20.98f*k, 6.29f*k, 21.00f*k);
                q.cubicTo(6.72f*k, 21.02f*k, 7.44f*k, 21.05f*k, 7.83f*k, 20.89f*k);
                q.cubicTo(7.97f*k, 20.83f*k, 8.09f*k, 20.74f*k, 8.19f*k, 20.63f*k);
                q.close();
                c.drawPath(q, NativeGlyphs.filler(p));
            }
        }
    }

    // 自 ic_tb_video_line.xml / ic_tb_video_fill.xml 转换
    public static void tbVideo(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(20.97f*k, 19.83f*k);
                q.cubicTo(20.19f*k, 20.51f*k, 19.14f*k, 20.82f*k, 18.13f*k, 20.99f*k);
                q.cubicTo(15.83f*k, 21.36f*k, 13.50f*k, 21.06f*k, 11.19f*k, 21.04f*k);
                q.cubicTo(10.14f*k, 21.03f*k, 9.10f*k, 21.04f*k, 8.06f*k, 21.04f*k);
                q.cubicTo(7.05f*k, 21.04f*k, 6.01f*k, 21.07f*k, 5.02f*k, 20.84f*k);
                q.cubicTo(4.24f*k, 20.67f*k, 3.59f*k, 20.32f*k, 2.98f*k, 19.79f*k);
                q.cubicTo(1.49f*k, 18.49f*k, 1.56f*k, 16.41f*k, 1.56f*k, 14.61f*k);
                q.cubicTo(1.56f*k, 13.69f*k, 1.56f*k, 12.77f*k, 1.56f*k, 11.84f*k);
                q.cubicTo(1.56f*k, 10.91f*k, 1.56f*k, 9.98f*k, 1.56f*k, 9.06f*k);
                q.cubicTo(1.56f*k, 7.15f*k, 1.52f*k, 5.73f*k, 2.92f*k, 4.25f*k);
                q.cubicTo(3.49f*k, 3.65f*k, 4.27f*k, 3.29f*k, 5.07f*k, 3.12f*k);
                q.cubicTo(6.05f*k, 2.92f*k, 7.08f*k, 2.98f*k, 8.08f*k, 2.98f*k);
                q.cubicTo(9.31f*k, 2.97f*k, 10.54f*k, 2.98f*k, 11.78f*k, 2.97f*k);
                q.cubicTo(13.07f*k, 2.97f*k, 14.37f*k, 2.97f*k, 15.66f*k, 2.97f*k);
                q.cubicTo(16.74f*k, 2.97f*k, 17.86f*k, 2.91f*k, 18.92f*k, 3.14f*k);
                q.cubicTo(19.77f*k, 3.33f*k, 20.64f*k, 3.76f*k, 21.23f*k, 4.41f*k);
                q.cubicTo(21.40f*k, 4.60f*k, 21.55f*k, 4.83f*k, 21.67f*k, 5.04f*k);
                q.cubicTo(22.52f*k, 6.47f*k, 22.40f*k, 8.12f*k, 22.40f*k, 9.72f*k);
                q.cubicTo(22.41f*k, 10.74f*k, 22.40f*k, 11.77f*k, 22.41f*k, 12.79f*k);
                q.cubicTo(22.41f*k, 13.52f*k, 22.41f*k, 14.25f*k, 22.41f*k, 14.98f*k);
                q.cubicTo(22.41f*k, 16.24f*k, 22.44f*k, 17.49f*k, 21.85f*k, 18.65f*k);
                q.cubicTo(21.62f*k, 19.11f*k, 21.31f*k, 19.45f*k, 20.97f*k, 19.83f*k);
                q.close();
                q.moveTo(9.91f*k, 8.96f*k);
                q.cubicTo(9.33f*k, 9.55f*k, 9.41f*k, 10.46f*k, 9.43f*k, 11.21f*k);
                q.cubicTo(9.45f*k, 11.73f*k, 9.43f*k, 12.24f*k, 9.43f*k, 12.76f*k);
                q.cubicTo(9.43f*k, 13.22f*k, 9.35f*k, 14.37f*k, 9.67f*k, 14.78f*k);
                q.cubicTo(9.86f*k, 15.02f*k, 10.25f*k, 15.17f*k, 10.55f*k, 15.16f*k);
                q.cubicTo(11.11f*k, 15.14f*k, 12.34f*k, 14.28f*k, 12.85f*k, 13.96f*k);
                q.cubicTo(13.17f*k, 13.76f*k, 13.49f*k, 13.57f*k, 13.81f*k, 13.37f*k);
                q.cubicTo(14.35f*k, 13.04f*k, 15.05f*k, 12.64f*k, 14.97f*k, 11.91f*k);
                q.cubicTo(14.94f*k, 11.58f*k, 14.78f*k, 11.37f*k, 14.55f*k, 11.15f*k);
                q.cubicTo(14.05f*k, 10.70f*k, 11.42f*k, 9.03f*k, 10.83f*k, 8.88f*k);
                q.cubicTo(10.52f*k, 8.81f*k, 10.21f*k, 8.83f*k, 9.91f*k, 8.96f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFF5000); c.drawPath(q, s);
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(2.93f*k, 19.76f*k);
                q.cubicTo(2.58f*k, 19.38f*k, 2.28f*k, 19.03f*k, 2.07f*k, 18.55f*k);
                q.cubicTo(1.56f*k, 17.44f*k, 1.61f*k, 16.17f*k, 1.61f*k, 14.98f*k);
                q.cubicTo(1.61f*k, 14.28f*k, 1.61f*k, 13.59f*k, 1.61f*k, 12.90f*k);
                q.cubicTo(1.61f*k, 11.69f*k, 1.61f*k, 10.48f*k, 1.61f*k, 9.28f*k);
                q.cubicTo(1.61f*k, 8.33f*k, 1.54f*k, 7.34f*k, 1.75f*k, 6.42f*k);
                q.cubicTo(1.89f*k, 5.77f*k, 2.16f*k, 5.17f*k, 2.56f*k, 4.65f*k);
                q.cubicTo(3.15f*k, 3.87f*k, 4.00f*k, 3.41f*k, 4.94f*k, 3.17f*k);
                q.cubicTo(6.05f*k, 2.90f*k, 7.23f*k, 2.97f*k, 8.36f*k, 2.97f*k);
                q.cubicTo(9.63f*k, 2.96f*k, 10.91f*k, 2.96f*k, 12.18f*k, 2.96f*k);
                q.cubicTo(13.35f*k, 2.96f*k, 14.53f*k, 2.96f*k, 15.70f*k, 2.96f*k);
                q.cubicTo(16.73f*k, 2.96f*k, 17.78f*k, 2.92f*k, 18.79f*k, 3.12f*k);
                q.cubicTo(19.62f*k, 3.28f*k, 20.50f*k, 3.66f*k, 21.11f*k, 4.27f*k);
                q.cubicTo(21.30f*k, 4.47f*k, 21.48f*k, 4.72f*k, 21.63f*k, 4.96f*k);
                q.cubicTo(22.45f*k, 6.27f*k, 22.40f*k, 7.73f*k, 22.41f*k, 9.23f*k);
                q.cubicTo(22.41f*k, 10.11f*k, 22.41f*k, 10.99f*k, 22.41f*k, 11.88f*k);
                q.cubicTo(22.41f*k, 12.84f*k, 22.41f*k, 13.80f*k, 22.41f*k, 14.76f*k);
                q.cubicTo(22.41f*k, 16.36f*k, 22.51f*k, 17.67f*k, 21.58f*k, 19.08f*k);
                q.cubicTo(21.36f*k, 19.40f*k, 21.11f*k, 19.72f*k, 20.82f*k, 19.97f*k);
                q.cubicTo(20.22f*k, 20.46f*k, 19.50f*k, 20.73f*k, 18.74f*k, 20.86f*k);
                q.cubicTo(17.78f*k, 21.03f*k, 16.79f*k, 20.99f*k, 15.81f*k, 20.99f*k);
                q.cubicTo(14.50f*k, 20.99f*k, 13.18f*k, 20.99f*k, 11.86f*k, 20.99f*k);
                q.cubicTo(10.62f*k, 20.99f*k, 9.38f*k, 20.99f*k, 8.15f*k, 20.99f*k);
                q.cubicTo(7.16f*k, 20.99f*k, 6.15f*k, 21.04f*k, 5.18f*k, 20.85f*k);
                q.cubicTo(4.34f*k, 20.69f*k, 3.58f*k, 20.33f*k, 2.93f*k, 19.76f*k);
                q.close();
                q.moveTo(3.91f*k, 18.97f*k);
                q.cubicTo(4.42f*k, 19.34f*k, 5.00f*k, 19.56f*k, 5.63f*k, 19.65f*k);
                q.cubicTo(6.34f*k, 19.76f*k, 7.07f*k, 19.73f*k, 7.79f*k, 19.73f*k);
                q.cubicTo(8.81f*k, 19.73f*k, 9.82f*k, 19.73f*k, 10.84f*k, 19.73f*k);
                q.cubicTo(12.46f*k, 19.73f*k, 14.09f*k, 19.73f*k, 15.71f*k, 19.73f*k);
                q.cubicTo(16.68f*k, 19.73f*k, 18.10f*k, 19.78f*k, 19.03f*k, 19.56f*k);
                q.cubicTo(19.56f*k, 19.43f*k, 20.06f*k, 19.06f*k, 20.38f*k, 18.62f*k);
                q.cubicTo(20.73f*k, 18.15f*k, 20.94f*k, 17.62f*k, 21.04f*k, 17.04f*k);
                q.cubicTo(21.16f*k, 16.34f*k, 21.13f*k, 15.60f*k, 21.13f*k, 14.89f*k);
                q.cubicTo(21.13f*k, 13.88f*k, 21.13f*k, 12.88f*k, 21.13f*k, 11.87f*k);
                q.cubicTo(21.13f*k, 10.92f*k, 21.13f*k, 9.97f*k, 21.13f*k, 9.02f*k);
                q.cubicTo(21.13f*k, 8.28f*k, 21.18f*k, 7.51f*k, 21.02f*k, 6.78f*k);
                q.cubicTo(20.90f*k, 6.16f*k, 20.57f*k, 5.46f*k, 20.09f*k, 5.05f*k);
                q.cubicTo(19.62f*k, 4.64f*k, 18.91f*k, 4.41f*k, 18.30f*k, 4.31f*k);
                q.cubicTo(17.47f*k, 4.19f*k, 16.60f*k, 4.23f*k, 15.76f*k, 4.23f*k);
                q.cubicTo(14.44f*k, 4.23f*k, 13.12f*k, 4.23f*k, 11.80f*k, 4.23f*k);
                q.cubicTo(10.55f*k, 4.23f*k, 9.30f*k, 4.23f*k, 8.05f*k, 4.23f*k);
                q.cubicTo(7.20f*k, 4.23f*k, 6.31f*k, 4.17f*k, 5.48f*k, 4.33f*k);
                q.cubicTo(4.83f*k, 4.45f*k, 4.17f*k, 4.74f*k, 3.70f*k, 5.20f*k);
                q.cubicTo(2.66f*k, 6.25f*k, 2.84f*k, 8.10f*k, 2.84f*k, 9.45f*k);
                q.cubicTo(2.84f*k, 10.29f*k, 2.84f*k, 11.13f*k, 2.84f*k, 11.97f*k);
                q.cubicTo(2.84f*k, 12.87f*k, 2.84f*k, 13.78f*k, 2.84f*k, 14.69f*k);
                q.cubicTo(2.84f*k, 16.28f*k, 2.69f*k, 17.75f*k, 3.91f*k, 18.97f*k);
                q.close();
                q.moveTo(10.19f*k, 14.76f*k);
                q.cubicTo(9.93f*k, 14.61f*k, 9.81f*k, 14.49f*k, 9.67f*k, 14.23f*k);
                q.cubicTo(9.51f*k, 13.53f*k, 9.60f*k, 12.76f*k, 9.60f*k, 12.04f*k);
                q.cubicTo(9.60f*k, 11.87f*k, 9.60f*k, 11.70f*k, 9.60f*k, 11.52f*k);
                q.cubicTo(9.60f*k, 9.75f*k, 9.60f*k, 9.75f*k, 9.93f*k, 9.36f*k);
                q.cubicTo(10.75f*k, 8.83f*k, 11.77f*k, 9.73f*k, 12.45f*k, 10.19f*k);
                q.cubicTo(12.83f*k, 10.44f*k, 13.22f*k, 10.67f*k, 13.62f*k, 10.90f*k);
                q.cubicTo(13.99f*k, 11.13f*k, 14.28f*k, 11.33f*k, 14.48f*k, 11.72f*k);
                q.cubicTo(14.52f*k, 12.04f*k, 14.49f*k, 12.23f*k, 14.31f*k, 12.50f*k);
                q.cubicTo(14.00f*k, 12.85f*k, 13.59f*k, 13.07f*k, 13.19f*k, 13.31f*k);
                q.cubicTo(12.96f*k, 13.46f*k, 12.73f*k, 13.61f*k, 12.50f*k, 13.76f*k);
                q.cubicTo(12.28f*k, 13.90f*k, 12.05f*k, 14.04f*k, 11.83f*k, 14.17f*k);
                q.cubicTo(11.74f*k, 14.23f*k, 11.64f*k, 14.29f*k, 11.55f*k, 14.35f*k);
                q.cubicTo(11.11f*k, 14.61f*k, 10.71f*k, 14.85f*k, 10.19f*k, 14.76f*k);
                q.close();
                c.drawPath(q, NativeGlyphs.filler(p));
            }
        }
    }

    // 自 ic_tb_message_line.xml / ic_tb_message_fill.xml 转换
    public static void tbMessage(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(3.09f*k, 21.19f*k);
                q.cubicTo(2.76f*k, 20.93f*k, 2.55f*k, 20.67f*k, 2.48f*k, 20.24f*k);
                q.cubicTo(2.48f*k, 19.48f*k, 2.72f*k, 18.73f*k, 2.95f*k, 18.00f*k);
                q.cubicTo(3.06f*k, 17.39f*k, 2.92f*k, 16.95f*k, 2.68f*k, 16.39f*k);
                q.cubicTo(1.56f*k, 13.64f*k, 1.34f*k, 10.79f*k, 2.50f*k, 8.00f*k);
                q.cubicTo(2.86f*k, 7.18f*k, 3.26f*k, 6.41f*k, 3.81f*k, 5.71f*k);
                q.cubicTo(3.85f*k, 5.66f*k, 3.89f*k, 5.60f*k, 3.94f*k, 5.55f*k);
                q.cubicTo(5.75f*k, 3.31f*k, 8.30f*k, 1.89f*k, 11.18f*k, 1.57f*k);
                q.cubicTo(14.33f*k, 1.44f*k, 17.08f*k, 2.38f*k, 19.42f*k, 4.53f*k);
                q.cubicTo(21.18f*k, 6.29f*k, 22.19f*k, 8.44f*k, 22.50f*k, 10.91f*k);
                q.cubicTo(22.53f*k, 11.09f*k, 22.55f*k, 11.28f*k, 22.57f*k, 11.46f*k);
                q.cubicTo(22.74f*k, 14.12f*k, 21.76f*k, 16.75f*k, 20.08f*k, 18.79f*k);
                q.cubicTo(19.32f*k, 19.61f*k, 19.32f*k, 19.61f*k, 19.03f*k, 19.87f*k);
                q.cubicTo(18.97f*k, 19.92f*k, 18.91f*k, 19.98f*k, 18.85f*k, 20.03f*k);
                q.cubicTo(17.44f*k, 21.11f*k, 15.83f*k, 21.94f*k, 14.08f*k, 22.23f*k);
                q.cubicTo(13.85f*k, 22.28f*k, 13.61f*k, 22.32f*k, 13.38f*k, 22.36f*k);
                q.cubicTo(11.32f*k, 22.59f*k, 9.30f*k, 22.20f*k, 7.45f*k, 21.30f*k);
                q.cubicTo(6.32f*k, 20.76f*k, 5.55f*k, 20.94f*k, 4.38f*k, 21.27f*k);
                q.cubicTo(3.92f*k, 21.36f*k, 3.54f*k, 21.38f*k, 3.09f*k, 21.19f*k);
                q.close();
                q.moveTo(7.11f*k, 12.95f*k);
                q.cubicTo(7.53f*k, 13.07f*k, 7.86f*k, 13.06f*k, 8.25f*k, 12.86f*k);
                q.cubicTo(8.50f*k, 12.64f*k, 8.64f*k, 12.43f*k, 8.70f*k, 12.11f*k);
                q.cubicTo(8.70f*k, 11.66f*k, 8.59f*k, 11.40f*k, 8.27f*k, 11.09f*k);
                q.cubicTo(7.80f*k, 10.85f*k, 7.36f*k, 10.80f*k, 6.93f*k, 11.14f*k);
                q.cubicTo(6.67f*k, 11.39f*k, 6.58f*k, 11.67f*k, 6.53f*k, 12.02f*k);
                q.cubicTo(6.61f*k, 12.44f*k, 6.76f*k, 12.69f*k, 7.11f*k, 12.95f*k);
                q.close();
                q.moveTo(16.00f*k, 11.09f*k);
                q.cubicTo(15.62f*k, 11.47f*k, 15.43f*k, 11.91f*k, 15.65f*k, 12.43f*k);
                q.cubicTo(15.70f*k, 12.56f*k, 15.80f*k, 12.72f*k, 15.90f*k, 12.79f*k);
                q.cubicTo(16.16f*k, 12.98f*k, 16.43f*k, 13.03f*k, 16.74f*k, 13.03f*k);
                q.cubicTo(16.95f*k, 13.02f*k, 17.13f*k, 12.95f*k, 17.30f*k, 12.83f*k);
                q.cubicTo(18.26f*k, 12.15f*k, 17.41f*k, 10.32f*k, 16.00f*k, 11.09f*k);
                q.close();
                q.moveTo(11.41f*k, 12.81f*k);
                q.cubicTo(11.73f*k, 13.00f*k, 11.97f*k, 13.04f*k, 12.34f*k, 13.04f*k);
                q.cubicTo(12.68f*k, 12.95f*k, 12.89f*k, 12.81f*k, 13.09f*k, 12.52f*k);
                q.cubicTo(13.24f*k, 12.21f*k, 13.26f*k, 11.98f*k, 13.18f*k, 11.64f*k);
                q.cubicTo(12.98f*k, 11.26f*k, 12.75f*k, 11.04f*k, 12.34f*k, 10.91f*k);
                q.cubicTo(11.97f*k, 10.91f*k, 11.74f*k, 10.95f*k, 11.43f*k, 11.16f*k);
                q.cubicTo(11.17f*k, 11.42f*k, 11.07f*k, 11.66f*k, 11.03f*k, 12.02f*k);
                q.cubicTo(11.09f*k, 12.35f*k, 11.20f*k, 12.55f*k, 11.41f*k, 12.81f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFF5000); c.drawPath(q, s);
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(3.11f*k, 21.21f*k);
                q.cubicTo(1.71f*k, 20.19f*k, 3.10f*k, 18.70f*k, 3.01f*k, 17.42f*k);
                q.cubicTo(2.98f*k, 16.95f*k, 2.79f*k, 16.54f*k, 2.62f*k, 16.12f*k);
                q.cubicTo(2.49f*k, 15.79f*k, 2.38f*k, 15.46f*k, 2.28f*k, 15.13f*k);
                q.cubicTo(1.69f*k, 13.19f*k, 1.61f*k, 11.17f*k, 2.12f*k, 9.20f*k);
                q.cubicTo(2.22f*k, 8.79f*k, 2.34f*k, 8.37f*k, 2.50f*k, 7.99f*k);
                q.cubicTo(3.08f*k, 6.57f*k, 4.03f*k, 5.35f*k, 5.14f*k, 4.31f*k);
                q.cubicTo(6.20f*k, 3.31f*k, 7.44f*k, 2.54f*k, 8.84f*k, 2.08f*k);
                q.cubicTo(11.58f*k, 1.17f*k, 14.65f*k, 1.54f*k, 17.18f*k, 2.90f*k);
                q.cubicTo(17.70f*k, 3.18f*k, 18.24f*k, 3.51f*k, 18.70f*k, 3.90f*k);
                q.cubicTo(20.27f*k, 5.22f*k, 21.41f*k, 6.91f*k, 22.04f*k, 8.86f*k);
                q.cubicTo(22.91f*k, 11.57f*k, 22.61f*k, 14.54f*k, 21.25f*k, 17.04f*k);
                q.cubicTo(20.80f*k, 17.87f*k, 20.24f*k, 18.56f*k, 19.60f*k, 19.24f*k);
                q.cubicTo(17.18f*k, 21.82f*k, 13.56f*k, 22.81f*k, 10.12f*k, 22.17f*k);
                q.cubicTo(9.62f*k, 22.08f*k, 9.07f*k, 21.97f*k, 8.59f*k, 21.79f*k);
                q.cubicTo(7.89f*k, 21.52f*k, 7.26f*k, 21.10f*k, 6.51f*k, 20.96f*k);
                q.cubicTo(5.26f*k, 20.74f*k, 4.18f*k, 21.61f*k, 3.11f*k, 21.21f*k);
                q.close();
                q.moveTo(4.56f*k, 19.80f*k);
                q.cubicTo(5.05f*k, 19.68f*k, 5.60f*k, 19.48f*k, 6.10f*k, 19.47f*k);
                q.cubicTo(7.03f*k, 19.46f*k, 7.73f*k, 20.01f*k, 8.55f*k, 20.34f*k);
                q.cubicTo(9.23f*k, 20.62f*k, 9.94f*k, 20.82f*k, 10.66f*k, 20.93f*k);
                q.cubicTo(12.03f*k, 21.15f*k, 13.42f*k, 21.06f*k, 14.76f*k, 20.70f*k);
                q.cubicTo(15.05f*k, 20.63f*k, 15.35f*k, 20.55f*k, 15.62f*k, 20.44f*k);
                q.cubicTo(15.96f*k, 20.30f*k, 16.30f*k, 20.11f*k, 16.61f*k, 19.93f*k);
                q.cubicTo(18.69f*k, 18.75f*k, 20.29f*k, 16.83f*k, 20.90f*k, 14.51f*k);
                q.cubicTo(21.22f*k, 13.28f*k, 21.33f*k, 11.74f*k, 21.14f*k, 10.48f*k);
                q.cubicTo(21.03f*k, 9.76f*k, 20.78f*k, 9.02f*k, 20.49f*k, 8.36f*k);
                q.cubicTo(20.02f*k, 7.28f*k, 19.33f*k, 6.28f*k, 18.47f*k, 5.48f*k);
                q.cubicTo(18.04f*k, 5.07f*k, 17.63f*k, 4.70f*k, 17.14f*k, 4.37f*k);
                q.cubicTo(15.23f*k, 3.04f*k, 12.64f*k, 2.60f*k, 10.37f*k, 3.04f*k);
                q.cubicTo(8.50f*k, 3.39f*k, 6.68f*k, 4.41f*k, 5.42f*k, 5.85f*k);
                q.cubicTo(4.30f*k, 7.14f*k, 3.53f*k, 8.49f*k, 3.22f*k, 10.18f*k);
                q.cubicTo(2.93f*k, 11.70f*k, 3.02f*k, 13.52f*k, 3.54f*k, 14.98f*k);
                q.cubicTo(3.84f*k, 15.80f*k, 4.34f*k, 16.50f*k, 4.37f*k, 17.41f*k);
                q.cubicTo(4.38f*k, 17.73f*k, 4.33f*k, 18.04f*k, 4.25f*k, 18.35f*k);
                q.cubicTo(4.16f*k, 18.70f*k, 3.79f*k, 19.52f*k, 4.27f*k, 19.74f*k);
                q.cubicTo(4.36f*k, 19.78f*k, 4.47f*k, 19.79f*k, 4.56f*k, 19.80f*k);
                q.close();
                q.moveTo(12.57f*k, 11.12f*k);
                q.cubicTo(12.82f*k, 11.31f*k, 12.93f*k, 11.44f*k, 13.06f*k, 11.73f*k);
                q.cubicTo(13.10f*k, 12.07f*k, 13.06f*k, 12.27f*k, 12.90f*k, 12.57f*k);
                q.cubicTo(12.60f*k, 12.84f*k, 12.38f*k, 12.93f*k, 11.98f*k, 12.93f*k);
                q.cubicTo(11.71f*k, 12.85f*k, 11.53f*k, 12.74f*k, 11.34f*k, 12.52f*k);
                q.cubicTo(11.20f*k, 12.23f*k, 11.17f*k, 12.00f*k, 11.23f*k, 11.68f*k);
                q.cubicTo(11.36f*k, 11.41f*k, 11.49f*k, 11.27f*k, 11.73f*k, 11.10f*k);
                q.cubicTo(12.04f*k, 11.01f*k, 12.26f*k, 11.03f*k, 12.57f*k, 11.12f*k);
                q.close();
                q.moveTo(16.28f*k, 11.09f*k);
                q.cubicTo(17.67f*k, 10.79f*k, 18.04f*k, 12.45f*k, 16.98f*k, 12.85f*k);
                q.cubicTo(16.79f*k, 12.92f*k, 16.59f*k, 12.95f*k, 16.39f*k, 12.89f*k);
                q.cubicTo(16.21f*k, 12.84f*k, 15.93f*k, 12.70f*k, 15.84f*k, 12.52f*k);
                q.cubicTo(15.54f*k, 11.91f*k, 15.70f*k, 11.42f*k, 16.28f*k, 11.09f*k);
                q.close();
                q.moveTo(8.00f*k, 12.86f*k);
                q.cubicTo(7.52f*k, 12.97f*k, 7.10f*k, 12.93f*k, 6.82f*k, 12.47f*k);
                q.cubicTo(6.75f*k, 12.36f*k, 6.68f*k, 12.19f*k, 6.68f*k, 12.05f*k);
                q.cubicTo(6.65f*k, 11.45f*k, 7.18f*k, 10.95f*k, 7.78f*k, 11.06f*k);
                q.cubicTo(7.99f*k, 11.10f*k, 8.26f*k, 11.23f*k, 8.37f*k, 11.41f*k);
                q.cubicTo(8.73f*k, 11.97f*k, 8.52f*k, 12.51f*k, 8.00f*k, 12.86f*k);
                q.close();
                c.drawPath(q, NativeGlyphs.filler(p));
            }
        }
    }

    // 自 ic_tb_cart_line.xml / ic_tb_cart_fill.xml 转换
    public static void tbCart(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(1.75f*k, 1.96f*k);
                q.cubicTo(2.06f*k, 1.57f*k, 2.62f*k, 1.53f*k, 3.09f*k, 1.58f*k);
                q.cubicTo(3.42f*k, 1.62f*k, 3.75f*k, 1.71f*k, 4.05f*k, 1.85f*k);
                q.cubicTo(4.21f*k, 1.92f*k, 4.43f*k, 2.01f*k, 4.56f*k, 2.12f*k);
                q.cubicTo(5.28f*k, 2.76f*k, 4.68f*k, 4.15f*k, 5.40f*k, 4.67f*k);
                q.cubicTo(5.58f*k, 4.80f*k, 5.92f*k, 4.85f*k, 6.13f*k, 4.88f*k);
                q.cubicTo(6.59f*k, 4.93f*k, 7.05f*k, 4.89f*k, 7.51f*k, 4.89f*k);
                q.cubicTo(8.28f*k, 4.89f*k, 9.05f*k, 4.89f*k, 9.82f*k, 4.89f*k);
                q.cubicTo(12.35f*k, 4.89f*k, 14.89f*k, 4.89f*k, 17.42f*k, 4.90f*k);
                q.cubicTo(17.97f*k, 4.90f*k, 18.53f*k, 4.90f*k, 19.08f*k, 4.90f*k);
                q.cubicTo(19.69f*k, 4.90f*k, 20.34f*k, 4.86f*k, 20.93f*k, 5.03f*k);
                q.cubicTo(21.52f*k, 5.20f*k, 21.93f*k, 5.52f*k, 22.18f*k, 6.09f*k);
                q.cubicTo(22.34f*k, 6.43f*k, 22.42f*k, 6.87f*k, 22.39f*k, 7.25f*k);
                q.cubicTo(22.38f*k, 7.58f*k, 22.29f*k, 7.91f*k, 22.25f*k, 8.24f*k);
                q.cubicTo(22.20f*k, 8.60f*k, 22.18f*k, 8.96f*k, 22.13f*k, 9.32f*k);
                q.cubicTo(22.06f*k, 9.80f*k, 21.97f*k, 10.26f*k, 21.89f*k, 10.73f*k);
                q.cubicTo(21.82f*k, 11.17f*k, 21.74f*k, 11.61f*k, 21.68f*k, 12.05f*k);
                q.cubicTo(21.62f*k, 12.45f*k, 21.61f*k, 12.86f*k, 21.55f*k, 13.25f*k);
                q.cubicTo(21.52f*k, 13.50f*k, 21.46f*k, 13.76f*k, 21.41f*k, 14.00f*k);
                q.cubicTo(21.29f*k, 14.60f*k, 21.21f*k, 15.20f*k, 21.10f*k, 15.80f*k);
                q.cubicTo(21.07f*k, 16.00f*k, 21.04f*k, 16.21f*k, 21.00f*k, 16.41f*k);
                q.cubicTo(20.91f*k, 16.77f*k, 20.68f*k, 17.15f*k, 20.44f*k, 17.43f*k);
                q.cubicTo(20.08f*k, 17.84f*k, 19.71f*k, 18.07f*k, 19.18f*k, 18.20f*k);
                q.cubicTo(18.51f*k, 18.37f*k, 17.81f*k, 18.35f*k, 17.12f*k, 18.35f*k);
                q.cubicTo(16.55f*k, 18.35f*k, 15.97f*k, 18.35f*k, 15.39f*k, 18.35f*k);
                q.cubicTo(13.34f*k, 18.35f*k, 11.30f*k, 18.35f*k, 9.25f*k, 18.35f*k);
                q.cubicTo(8.07f*k, 18.35f*k, 6.41f*k, 18.48f*k, 5.55f*k, 17.48f*k);
                q.cubicTo(5.28f*k, 17.17f*k, 5.11f*k, 16.72f*k, 5.01f*k, 16.32f*k);
                q.cubicTo(4.83f*k, 15.58f*k, 4.78f*k, 14.79f*k, 4.70f*k, 14.03f*k);
                q.cubicTo(4.64f*k, 13.45f*k, 4.54f*k, 12.88f*k, 4.47f*k, 12.30f*k);
                q.cubicTo(4.41f*k, 11.79f*k, 4.41f*k, 11.26f*k, 4.37f*k, 10.74f*k);
                q.cubicTo(4.33f*k, 10.31f*k, 4.27f*k, 9.88f*k, 4.22f*k, 9.46f*k);
                q.cubicTo(4.17f*k, 8.99f*k, 4.14f*k, 8.52f*k, 4.08f*k, 8.05f*k);
                q.cubicTo(4.01f*k, 7.50f*k, 3.93f*k, 6.96f*k, 3.88f*k, 6.40f*k);
                q.cubicTo(3.84f*k, 5.91f*k, 3.81f*k, 5.42f*k, 3.78f*k, 4.93f*k);
                q.cubicTo(3.76f*k, 4.62f*k, 3.74f*k, 4.30f*k, 3.68f*k, 4.00f*k);
                q.cubicTo(3.64f*k, 3.82f*k, 3.54f*k, 3.50f*k, 3.42f*k, 3.36f*k);
                q.cubicTo(2.92f*k, 2.80f*k, 1.53f*k, 3.04f*k, 1.75f*k, 1.96f*k);
                q.close();
                q.moveTo(5.96f*k, 22.02f*k);
                q.cubicTo(5.44f*k, 21.44f*k, 5.36f*k, 20.42f*k, 6.05f*k, 19.92f*k);
                q.cubicTo(6.52f*k, 19.58f*k, 7.26f*k, 19.61f*k, 7.72f*k, 19.94f*k);
                q.cubicTo(7.89f*k, 20.06f*k, 8.03f*k, 20.28f*k, 8.12f*k, 20.47f*k);
                q.cubicTo(8.29f*k, 20.85f*k, 8.27f*k, 21.28f*k, 8.06f*k, 21.65f*k);
                q.cubicTo(7.60f*k, 22.48f*k, 6.69f*k, 22.49f*k, 5.96f*k, 22.02f*k);
                q.close();
                q.moveTo(20.26f*k, 20.89f*k);
                q.cubicTo(20.24f*k, 21.36f*k, 20.12f*k, 21.65f*k, 19.81f*k, 22.00f*k);
                q.cubicTo(19.52f*k, 22.23f*k, 19.21f*k, 22.33f*k, 18.85f*k, 22.36f*k);
                q.cubicTo(18.39f*k, 22.30f*k, 18.08f*k, 22.13f*k, 17.77f*k, 21.79f*k);
                q.cubicTo(17.56f*k, 21.37f*k, 17.52f*k, 21.03f*k, 17.61f*k, 20.57f*k);
                q.cubicTo(17.77f*k, 20.20f*k, 17.97f*k, 19.99f*k, 18.31f*k, 19.78f*k);
                q.cubicTo(18.85f*k, 19.60f*k, 19.27f*k, 19.67f*k, 19.76f*k, 19.96f*k);
                q.cubicTo(20.04f*k, 20.24f*k, 20.17f*k, 20.51f*k, 20.26f*k, 20.89f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFF5000); c.drawPath(q, s);
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(1.68f*k, 2.27f*k);
                q.cubicTo(1.71f*k, 2.08f*k, 1.77f*k, 1.87f*k, 1.93f*k, 1.75f*k);
                q.cubicTo(2.21f*k, 1.52f*k, 3.03f*k, 1.62f*k, 3.37f*k, 1.69f*k);
                q.cubicTo(3.64f*k, 1.75f*k, 4.06f*k, 1.86f*k, 4.29f*k, 2.02f*k);
                q.cubicTo(5.22f*k, 2.66f*k, 4.73f*k, 4.18f*k, 5.30f*k, 4.67f*k);
                q.cubicTo(5.44f*k, 4.79f*k, 5.71f*k, 4.86f*k, 5.90f*k, 4.89f*k);
                q.cubicTo(6.39f*k, 4.97f*k, 6.90f*k, 4.90f*k, 7.39f*k, 4.89f*k);
                q.cubicTo(8.01f*k, 4.87f*k, 8.63f*k, 4.89f*k, 9.24f*k, 4.89f*k);
                q.cubicTo(12.02f*k, 4.89f*k, 14.80f*k, 4.88f*k, 17.58f*k, 4.88f*k);
                q.cubicTo(18.50f*k, 4.88f*k, 20.16f*k, 4.78f*k, 20.98f*k, 5.06f*k);
                q.cubicTo(21.69f*k, 5.29f*k, 22.10f*k, 5.71f*k, 22.27f*k, 6.43f*k);
                q.cubicTo(22.36f*k, 6.79f*k, 22.37f*k, 7.16f*k, 22.35f*k, 7.53f*k);
                q.cubicTo(22.30f*k, 8.36f*k, 22.08f*k, 9.19f*k, 21.96f*k, 10.02f*k);
                q.cubicTo(21.89f*k, 10.52f*k, 21.84f*k, 11.02f*k, 21.77f*k, 11.52f*k);
                q.cubicTo(21.73f*k, 11.79f*k, 21.66f*k, 12.05f*k, 21.62f*k, 12.32f*k);
                q.cubicTo(21.45f*k, 13.49f*k, 21.28f*k, 14.65f*k, 21.07f*k, 15.81f*k);
                q.cubicTo(20.99f*k, 16.29f*k, 20.93f*k, 16.90f*k, 20.61f*k, 17.30f*k);
                q.cubicTo(20.24f*k, 17.75f*k, 19.71f*k, 18.04f*k, 19.15f*k, 18.19f*k);
                q.cubicTo(18.20f*k, 18.44f*k, 17.12f*k, 18.35f*k, 16.14f*k, 18.35f*k);
                q.cubicTo(14.93f*k, 18.35f*k, 13.73f*k, 18.35f*k, 12.52f*k, 18.35f*k);
                q.cubicTo(11.46f*k, 18.35f*k, 10.40f*k, 18.35f*k, 9.34f*k, 18.35f*k);
                q.cubicTo(8.70f*k, 18.35f*k, 8.04f*k, 18.39f*k, 7.41f*k, 18.31f*k);
                q.cubicTo(7.08f*k, 18.27f*k, 6.75f*k, 18.19f*k, 6.44f*k, 18.06f*k);
                q.cubicTo(5.90f*k, 17.82f*k, 5.50f*k, 17.49f*k, 5.25f*k, 16.96f*k);
                q.cubicTo(4.85f*k, 16.11f*k, 4.85f*k, 15.07f*k, 4.75f*k, 14.15f*k);
                q.cubicTo(4.63f*k, 13.08f*k, 4.53f*k, 12.01f*k, 4.42f*k, 10.94f*k);
                q.cubicTo(4.37f*k, 10.43f*k, 4.28f*k, 9.93f*k, 4.22f*k, 9.42f*k);
                q.cubicTo(4.18f*k, 9.01f*k, 4.16f*k, 8.60f*k, 4.12f*k, 8.19f*k);
                q.cubicTo(4.07f*k, 7.66f*k, 4.00f*k, 7.14f*k, 3.95f*k, 6.61f*k);
                q.cubicTo(3.90f*k, 5.93f*k, 3.83f*k, 5.25f*k, 3.75f*k, 4.56f*k);
                q.cubicTo(3.72f*k, 4.24f*k, 3.72f*k, 3.89f*k, 3.61f*k, 3.59f*k);
                q.cubicTo(3.28f*k, 2.64f*k, 2.13f*k, 3.24f*k, 1.68f*k, 2.27f*k);
                q.close();
                q.moveTo(20.91f*k, 6.57f*k);
                q.cubicTo(20.58f*k, 6.27f*k, 19.95f*k, 6.22f*k, 19.53f*k, 6.18f*k);
                q.cubicTo(18.21f*k, 6.07f*k, 16.89f*k, 6.23f*k, 15.58f*k, 6.23f*k);
                q.cubicTo(12.63f*k, 6.23f*k, 9.67f*k, 6.21f*k, 6.72f*k, 6.23f*k);
                q.cubicTo(6.45f*k, 6.23f*k, 6.14f*k, 6.21f*k, 5.87f*k, 6.27f*k);
                q.cubicTo(5.10f*k, 6.43f*k, 5.40f*k, 7.42f*k, 5.44f*k, 7.96f*k);
                q.cubicTo(5.56f*k, 9.56f*k, 5.74f*k, 11.14f*k, 5.91f*k, 12.73f*k);
                q.cubicTo(6.01f*k, 13.79f*k, 6.04f*k, 14.86f*k, 6.24f*k, 15.90f*k);
                q.cubicTo(6.28f*k, 16.09f*k, 6.33f*k, 16.29f*k, 6.44f*k, 16.45f*k);
                q.cubicTo(6.69f*k, 16.80f*k, 7.08f*k, 16.92f*k, 7.48f*k, 16.99f*k);
                q.cubicTo(8.09f*k, 17.09f*k, 8.72f*k, 17.03f*k, 9.33f*k, 17.01f*k);
                q.cubicTo(9.96f*k, 16.99f*k, 10.60f*k, 17.00f*k, 11.24f*k, 17.00f*k);
                q.cubicTo(12.75f*k, 17.00f*k, 14.27f*k, 17.01f*k, 15.78f*k, 17.00f*k);
                q.cubicTo(16.73f*k, 17.00f*k, 17.71f*k, 17.03f*k, 18.65f*k, 16.91f*k);
                q.cubicTo(18.94f*k, 16.88f*k, 19.17f*k, 16.82f*k, 19.39f*k, 16.62f*k);
                q.cubicTo(19.41f*k, 16.61f*k, 19.44f*k, 16.59f*k, 19.46f*k, 16.57f*k);
                q.cubicTo(19.62f*k, 16.34f*k, 19.72f*k, 16.01f*k, 19.79f*k, 15.74f*k);
                q.cubicTo(19.92f*k, 15.20f*k, 19.96f*k, 14.63f*k, 20.04f*k, 14.08f*k);
                q.cubicTo(20.13f*k, 13.43f*k, 20.22f*k, 12.78f*k, 20.32f*k, 12.13f*k);
                q.cubicTo(20.37f*k, 11.75f*k, 20.45f*k, 11.37f*k, 20.50f*k, 10.99f*k);
                q.cubicTo(20.62f*k, 10.12f*k, 20.78f*k, 9.26f*k, 20.91f*k, 8.40f*k);
                q.cubicTo(20.98f*k, 7.96f*k, 21.10f*k, 7.45f*k, 21.06f*k, 7.00f*k);
                q.cubicTo(21.04f*k, 6.84f*k, 20.98f*k, 6.71f*k, 20.91f*k, 6.57f*k);
                q.close();
                q.moveTo(19.72f*k, 22.07f*k);
                q.cubicTo(18.07f*k, 23.00f*k, 16.88f*k, 21.10f*k, 17.95f*k, 20.03f*k);
                q.cubicTo(18.20f*k, 19.78f*k, 18.46f*k, 19.66f*k, 18.81f*k, 19.65f*k);
                q.cubicTo(19.10f*k, 19.63f*k, 19.57f*k, 19.74f*k, 19.77f*k, 19.95f*k);
                q.cubicTo(20.07f*k, 20.26f*k, 20.28f*k, 20.75f*k, 20.23f*k, 21.19f*k);
                q.cubicTo(20.19f*k, 21.52f*k, 19.95f*k, 21.85f*k, 19.72f*k, 22.07f*k);
                q.close();
                q.moveTo(7.72f*k, 22.07f*k);
                q.cubicTo(6.93f*k, 22.49f*k, 6.08f*k, 22.40f*k, 5.64f*k, 21.55f*k);
                q.cubicTo(5.50f*k, 21.28f*k, 5.53f*k, 20.86f*k, 5.60f*k, 20.57f*k);
                q.cubicTo(5.68f*k, 20.29f*k, 5.84f*k, 20.08f*k, 6.08f*k, 19.91f*k);
                q.cubicTo(7.34f*k, 18.99f*k, 9.07f*k, 20.62f*k, 7.72f*k, 22.07f*k);
                q.close();
                c.drawPath(q, NativeGlyphs.filler(p));
            }
        }
    }

    // 自 ic_tb_mine_line.xml / ic_tb_mine_fill.xml 转换
    public static void tbMine(Canvas c, Paint p, float k, boolean filled) {
        if (filled) {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(5.89f*k, 20.33f*k);
                q.cubicTo(5.42f*k, 19.96f*k, 4.96f*k, 19.58f*k, 4.55f*k, 19.14f*k);
                q.cubicTo(3.08f*k, 17.56f*k, 2.08f*k, 15.45f*k, 1.79f*k, 13.31f*k);
                q.cubicTo(1.62f*k, 12.03f*k, 1.73f*k, 10.81f*k, 2.04f*k, 9.56f*k);
                q.cubicTo(3.08f*k, 5.36f*k, 6.42f*k, 2.22f*k, 10.78f*k, 1.68f*k);
                q.cubicTo(12.84f*k, 1.42f*k, 14.93f*k, 1.80f*k, 16.79f*k, 2.71f*k);
                q.cubicTo(19.28f*k, 3.94f*k, 21.11f*k, 6.05f*k, 22.01f*k, 8.68f*k);
                q.cubicTo(23.09f*k, 11.87f*k, 22.50f*k, 15.49f*k, 20.49f*k, 18.19f*k);
                q.cubicTo(18.39f*k, 21.02f*k, 14.83f*k, 22.69f*k, 11.31f*k, 22.38f*k);
                q.cubicTo(9.36f*k, 22.21f*k, 7.49f*k, 21.46f*k, 5.89f*k, 20.33f*k);
                q.close();
                q.moveTo(7.73f*k, 15.15f*k);
                q.cubicTo(7.65f*k, 15.84f*k, 8.18f*k, 16.34f*k, 8.69f*k, 16.71f*k);
                q.cubicTo(10.55f*k, 18.04f*k, 13.09f*k, 17.84f*k, 14.89f*k, 16.52f*k);
                q.cubicTo(15.11f*k, 16.35f*k, 15.34f*k, 16.16f*k, 15.53f*k, 15.96f*k);
                q.cubicTo(15.77f*k, 15.71f*k, 15.95f*k, 15.42f*k, 16.21f*k, 15.19f*k);
                q.cubicTo(16.60f*k, 14.85f*k, 17.42f*k, 14.48f*k, 17.17f*k, 13.83f*k);
                q.cubicTo(16.96f*k, 13.26f*k, 16.32f*k, 12.84f*k, 15.70f*k, 12.98f*k);
                q.cubicTo(15.62f*k, 13.00f*k, 15.49f*k, 13.03f*k, 15.42f*k, 13.08f*k);
                q.cubicTo(15.16f*k, 13.25f*k, 14.89f*k, 13.84f*k, 14.74f*k, 14.11f*k);
                q.cubicTo(14.35f*k, 14.85f*k, 13.57f*k, 15.49f*k, 12.77f*k, 15.75f*k);
                q.cubicTo(11.94f*k, 16.01f*k, 10.88f*k, 15.93f*k, 10.08f*k, 15.58f*k);
                q.cubicTo(9.56f*k, 15.35f*k, 9.16f*k, 14.84f*k, 8.59f*k, 14.73f*k);
                q.cubicTo(8.17f*k, 14.66f*k, 7.95f*k, 14.81f*k, 7.73f*k, 15.15f*k);
                q.close();
                Paint s = new Paint(Paint.ANTI_ALIAS_FLAG); s.setStyle(Paint.Style.FILL); s.setColor(0xFFFF5000); c.drawPath(q, s);
            }
        } else {
            {
                Path q = new Path(); q.setFillType(Path.FillType.EVEN_ODD);
                q.moveTo(19.44f*k, 19.40f*k);
                q.cubicTo(19.10f*k, 19.70f*k, 18.78f*k, 20.00f*k, 18.41f*k, 20.27f*k);
                q.cubicTo(16.73f*k, 21.51f*k, 14.76f*k, 22.18f*k, 12.68f*k, 22.32f*k);
                q.cubicTo(12.09f*k, 22.36f*k, 11.43f*k, 22.39f*k, 10.84f*k, 22.32f*k);
                q.cubicTo(10.11f*k, 22.24f*k, 9.33f*k, 21.99f*k, 8.64f*k, 21.75f*k);
                q.cubicTo(4.42f*k, 20.24f*k, 1.87f*k, 16.49f*k, 1.79f*k, 12.04f*k);
                q.cubicTo(1.78f*k, 11.50f*k, 1.79f*k, 10.94f*k, 1.86f*k, 10.40f*k);
                q.cubicTo(2.06f*k, 8.76f*k, 2.77f*k, 7.15f*k, 3.76f*k, 5.83f*k);
                q.cubicTo(3.97f*k, 5.55f*k, 4.18f*k, 5.26f*k, 4.41f*k, 5.00f*k);
                q.cubicTo(4.52f*k, 4.88f*k, 4.64f*k, 4.78f*k, 4.76f*k, 4.67f*k);
                q.cubicTo(5.04f*k, 4.40f*k, 5.32f*k, 4.13f*k, 5.62f*k, 3.88f*k);
                q.cubicTo(6.66f*k, 3.02f*k, 7.94f*k, 2.37f*k, 9.24f*k, 2.02f*k);
                q.cubicTo(12.53f*k, 1.13f*k, 15.83f*k, 1.71f*k, 18.53f*k, 3.80f*k);
                q.cubicTo(19.11f*k, 4.26f*k, 19.68f*k, 4.79f*k, 20.15f*k, 5.37f*k);
                q.cubicTo(20.41f*k, 5.68f*k, 20.64f*k, 6.05f*k, 20.86f*k, 6.40f*k);
                q.cubicTo(22.05f*k, 8.33f*k, 22.75f*k, 10.72f*k, 22.48f*k, 13.00f*k);
                q.cubicTo(22.33f*k, 14.36f*k, 21.88f*k, 15.76f*k, 21.25f*k, 16.97f*k);
                q.cubicTo(20.94f*k, 17.56f*k, 20.57f*k, 18.11f*k, 20.14f*k, 18.62f*k);
                q.cubicTo(19.92f*k, 18.89f*k, 19.67f*k, 19.14f*k, 19.44f*k, 19.40f*k);
                q.close();
                q.moveTo(5.39f*k, 18.09f*k);
                q.cubicTo(6.27f*k, 18.98f*k, 7.06f*k, 19.65f*k, 8.20f*k, 20.19f*k);
                q.cubicTo(9.59f*k, 20.85f*k, 11.11f*k, 21.11f*k, 12.64f*k, 21.02f*k);
                q.cubicTo(13.28f*k, 20.99f*k, 13.95f*k, 20.91f*k, 14.56f*k, 20.75f*k);
                q.cubicTo(15.88f*k, 20.40f*k, 17.16f*k, 19.69f*k, 18.17f*k, 18.77f*k);
                q.cubicTo(18.58f*k, 18.40f*k, 18.97f*k, 18.01f*k, 19.31f*k, 17.57f*k);
                q.cubicTo(20.54f*k, 16.02f*k, 21.15f*k, 14.00f*k, 21.19f*k, 12.04f*k);
                q.cubicTo(21.23f*k, 10.19f*k, 20.73f*k, 8.36f*k, 19.63f*k, 6.86f*k);
                q.cubicTo(18.47f*k, 5.26f*k, 17.00f*k, 4.05f*k, 15.11f*k, 3.40f*k);
                q.cubicTo(12.18f*k, 2.40f*k, 9.03f*k, 2.96f*k, 6.57f*k, 4.80f*k);
                q.cubicTo(4.16f*k, 6.60f*k, 2.97f*k, 9.46f*k, 3.09f*k, 12.42f*k);
                q.cubicTo(3.11f*k, 12.93f*k, 3.15f*k, 13.47f*k, 3.25f*k, 13.97f*k);
                q.cubicTo(3.48f*k, 15.04f*k, 3.96f*k, 16.14f*k, 4.57f*k, 17.04f*k);
                q.cubicTo(4.82f*k, 17.41f*k, 5.10f*k, 17.75f*k, 5.39f*k, 18.09f*k);
                q.close();
                q.moveTo(8.59f*k, 14.83f*k);
                q.cubicTo(8.89f*k, 14.98f*k, 9.10f*k, 15.18f*k, 9.36f*k, 15.36f*k);
                q.cubicTo(9.74f*k, 15.62f*k, 10.14f*k, 15.84f*k, 10.58f*k, 15.96f*k);
                q.cubicTo(12.05f*k, 16.39f*k, 13.72f*k, 15.79f*k, 14.67f*k, 14.62f*k);
                q.cubicTo(14.95f*k, 14.28f*k, 15.06f*k, 13.78f*k, 15.41f*k, 13.49f*k);
                q.cubicTo(15.73f*k, 13.22f*k, 16.26f*k, 13.19f*k, 16.62f*k, 13.36f*k);
                q.cubicTo(16.68f*k, 13.39f*k, 16.74f*k, 13.45f*k, 16.78f*k, 13.50f*k);
                q.cubicTo(16.89f*k, 13.61f*k, 17.06f*k, 13.81f*k, 17.07f*k, 13.97f*k);
                q.cubicTo(17.08f*k, 14.03f*k, 17.05f*k, 14.13f*k, 17.03f*k, 14.19f*k);
                q.cubicTo(16.91f*k, 14.59f*k, 16.55f*k, 14.64f*k, 16.25f*k, 14.85f*k);
                q.cubicTo(16.05f*k, 14.99f*k, 15.86f*k, 15.24f*k, 15.72f*k, 15.44f*k);
                q.cubicTo(15.56f*k, 15.65f*k, 15.38f*k, 15.88f*k, 15.19f*k, 16.07f*k);
                q.cubicTo(14.68f*k, 16.57f*k, 13.90f*k, 16.94f*k, 13.23f*k, 17.15f*k);
                q.cubicTo(12.59f*k, 17.35f*k, 11.81f*k, 17.49f*k, 11.14f*k, 17.45f*k);
                q.cubicTo(10.67f*k, 17.42f*k, 10.14f*k, 17.26f*k, 9.71f*k, 17.09f*k);
                q.cubicTo(9.15f*k, 16.85f*k, 7.37f*k, 15.83f*k, 7.95f*k, 15.06f*k);
                q.cubicTo(8.14f*k, 14.81f*k, 8.31f*k, 14.83f*k, 8.59f*k, 14.83f*k);
                q.close();
                c.drawPath(q, NativeGlyphs.filler(p));
            }
        }
    }

    private TaobaoGlyphs() {
    }
}
