package com.aurora.dock.apps.kuaishou;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * 快手中间「＋」：官方造型 —— 品牌橙（#FF4906，accent 同色）圆角块，
 * 中间白十字。原生那颗在底栏正中间（发布键），两态同形同色，
 * 靠原色显示（keepsIconLine/Fill），渲染层不许再着色。
 * 24 网格：块 3–21（18×18）、圆角 5，十字圆头短棒居中。
 */
public final class KuaishouGlyphs {

    private KuaishouGlyphs() {}

    public static void ksPlus(Canvas c, float k, boolean filled) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFF4906);
        p.setStyle(Paint.Style.FILL);
        Path path = new Path();
        path.addRoundRect(new RectF(3f * k, 3f * k, 21f * k, 21f * k),
                5f * k, 5f * k, Path.Direction.CW);
        c.drawPath(path, p);
        // 白十字：圆头短棒，中心即整形中心 (12, 12)。
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.4f * k);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(8f * k, 12f * k, 16f * k, 12f * k, p);
        c.drawLine(12f * k, 8f * k, 12f * k, 16f * k, p);
    }
}
