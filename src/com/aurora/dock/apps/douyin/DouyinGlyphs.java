package com.aurora.dock.apps.douyin;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * 抖音中间「＋」：官方造型 —— 白色圆角块，左后青色、右后红色错位影，
 * 中间黑十字（品牌双色 #25F4EE / #FE2C55，红色已在官方包资源表核实）。
 * 原生那颗是宽形（宽约 1.4×高），不是方块也不是圆；两态同形同色，
 * 靠原色显示（keepsIconLine/Fill），渲染层不许再着色。
 * 24 网格：整形宽 21（1.5–22.5）、高 15（4.5–19.5），三块同尺寸横向错开 2.2。
 */
public final class DouyinGlyphs {

    private DouyinGlyphs() {}

    public static void dyPlus(Canvas c, float k, boolean filled) {
        // 青影（左后）→ 红影（右后）→ 白块（正中），官方叠放次序。
        block(c, k, 1.5f, 0xFF25F4EE);
        block(c, k, 5.9f, 0xFFFE2C55);
        block(c, k, 3.7f, 0xFFFFFFFF);
        // 黑十字：圆头短棒，中心即整形中心 (12, 12)。
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF000000);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.1f * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(8.6f * k, 12f * k, 15.4f * k, 12f * k, p);
        c.drawLine(12f * k, 8.6f * k, 12f * k, 15.4f * k, p);
    }

    private static void block(Canvas c, float k, float left, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        Path path = new Path();
        path.addRoundRect(new RectF(left * k, 4.5f * k, (left + 16.6f) * k, 19.5f * k),
                4.6f * k, 4.6f * k, Path.Direction.CW);
        c.drawPath(path, p);
    }
}
