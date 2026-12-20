package com.hoverbar.app.apps.unicom;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 联通官方位图原图（官方包 13.3 res/drawable-xxhdpi-v4/main_tab_*.png，
 *  首页/服务/我的 60x60、商城 60x63、权益 80x80，只有 xxhdpi 一档；
 *  两包全查无 iconfont/vector/Lottie 底栏真矢量，用户 2026-12-19 定五格换官方位图原图）。
 *  两态墨迹框一致、同画布重叠对齐，选中红色渐变原图原色直画、不重染。 */
public final class UnicomOfficialBitmaps {
    private static final String HOME_NOR =
        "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";
    private static final String HOME_SEL =
        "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" +
        "LBhchkKKVWEAAAAASUVORK5CYII=";
    private static final String SERVICE_NOR =
        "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";
    private static final String SERVICE_SEL =
        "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";
    private static final String SHOP_NOR =
        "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";
    private static final String SHOP_SEL =
        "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" +
        "gg==";
    private static final String QUANYI_NOR =
        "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" +
        "/wFIIMHEw61QjgAAAABJRU5ErkJggg==";
    private static final String QUANYI_SEL =
        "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" +
        "ZVTiJFAAAAAASUVORK5CYII=";
    private static final String USER_NOR =
        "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";
    private static final String USER_SEL =
        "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";

    private static final String[] DATA = {HOME_NOR, HOME_SEL, SERVICE_NOR, SERVICE_SEL, SHOP_NOR, SHOP_SEL, QUANYI_NOR, QUANYI_SEL, USER_NOR, USER_SEL};
    private static final Bitmap[] CACHE = new Bitmap[DATA.length];

    public static void draw(Canvas c, Paint p, float k, int index, boolean filled) {
        // 原图原色不重染（用户 2026-12-19 定「原图是什么就是什么」）：
        // 解码出的官方位图像素原样画，笔刷色不再改写任何像素。
        int i = index * 2 + (filled ? 1 : 0);
        Bitmap bmp = CACHE[i];
        if (bmp == null) {
            byte[] raw = Base64.decode(DATA[i], Base64.DEFAULT);
            bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bmp == null) return;
            CACHE[i] = bmp;
        }
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (p != null) bp.setAlpha(p.getAlpha());
        // 官方墨迹贴满画布，盒宽 17.4 与换前描摹（墨迹 18.9 再缩 0.92）同视觉大小
        float box = 17.4f * k;
        float scale = Math.min(box / bmp.getWidth(), box / bmp.getHeight());
        float w = bmp.getWidth() * scale;
        float h = bmp.getHeight() * scale;
        float left = (24f * k - w) / 2f;
        float top = (24f * k - h) / 2f;
        c.drawBitmap(bmp, null, new RectF(left, top, left + w, top + h), bp);
    }

    private UnicomOfficialBitmaps() {
    }
}
