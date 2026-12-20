package com.hoverbar.app.apps.telecom;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 电信官方位图原图（官方包 14.0.0 ic_main_* 80x80，未选中 PNG 原图、
 *  选中为官方 GIF 末帧；13.3.0 与 14.0.0 逐字节相同，全查无底栏真矢量）。
 *  首页/我的直接用原图；看看/逛逛是旧 service/life 图作兜底，
 *  运行时抓到的原生新图仍优先（TelecomHostIcons），消息保留运行时抓+铃铛兜底。
 *  原图原色直画、不重染。 */
public final class TelecomOfficialBitmaps {
    private static final String HOME_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAAFAAAABQCAQAAAAkGDomAAAC3UlEQVRo3u3aP2gTcRTA8W+fUgNWKgVRQ1HETkoQu1QXoWKr" +
        "g4MIpR0EHexYHJyc1bWVuokgVuq/pXWKUqjiYqHg0kxWELRaKBIIVFoDNg5eLmmSs3e59/vdFe4t+SUvl3xyv3v53b2kpUS8" +
        "Q0iA4WJnedARM1je0B5MkY7zFF9mme985Gg8gQO8ZC9wknd0xQ84wDN2OONO3moRxQBPlShGeIpEUedt6BJFmfeaEyxpEkWZ" +
        "d4kcZzWJosz7DSxqEkWdhy5RDPBUiWKEp0gUQzw1ohjjKRHFIE+FKEZ5CkQxzAtNFOO8kESxwAtFFCu8EESxxGuaKNZ4TRLF" +
        "Iq8poljlNUEUy7zARLHOC0iUCHiBiBIJLwCxMXCQ54Z5vonisffEOM8nURryWqzwysT/diNayj3qjsZNjJRR3r/Y3CZfopfP" +
        "Xg3Mi3U9FvM8GvR00l5TfLeuBRRFdHLDC3iAeMQ+L+DjiGHfnP7YU68iEYY5wxzjlbwFVqVI9nOLPUzwvlIktVVcu4ldYNW7" +
        "1QGphkYGzKt2t6zE9vkpTCFSZEhTZIlF1uMGPMVNLtDm3FslyyhzGi+sUSRtPGCo7pklXjDMatgiCQ88yBsyHrkFzrMcbRWn" +
        "mPLkQYYpUtFW8W16qu6tkCXLStUjPdyJ8hhM84VWZ1xghEk2AOEK47Q7jxc5wo+opviqy1ujjyfOz2AbTNDHmpNp5Vp0U9zv" +
        "jsaY35SZZ7TBs6wDj7ujybpc5ZTpWHTH4B/3A+6iWJNrdS8XSlvsBoPHYGXrYl2uqHNGlJzNJMAEmABjDRxzbu81kbWykgjX" +
        "Oc0HHlb9W8Zv1toZdXJdvC2BlYW+07jgsDta9X9dnKPbGb3iPr8M8nYz4o4/+QdOu8BuHlmbzWn/XzPtLFZ3Oa3ET7oo+K3i" +
        "AkN63RVfsc4ghSBVPEsvC9Z4OXqZDbKSlPHn6OeQYdxXZpgprzX5QMAIwgcwWUkCxl/cCi1y9gJ7ZAAAAABJRU5ErkJggg==";
    private static final String HOME_SEL =
        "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";
    private static final String SERVICE_NOR =
        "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" +
        "Lwf8G4OskLBx+ttiAAAAAElFTkSuQmCC";
    private static final String SERVICE_SEL =
        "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";
    private static final String LIFE_NOR =
        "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";
    private static final String LIFE_SEL =
        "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";
    private static final String MINE_NOR =
        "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" +
        "rkJggg==";
    private static final String MINE_SEL =
        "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" +
        "BTBNdQFMU/8HkJnxPXYdwDMAAAAASUVORK5CYII=";

    private static final String[] DATA = {HOME_NOR, HOME_SEL, SERVICE_NOR, SERVICE_SEL, LIFE_NOR, LIFE_SEL, MINE_NOR, MINE_SEL};
    private static final Bitmap[] CACHE = new Bitmap[DATA.length];

    public static void draw(Canvas c, Paint p, float k, int index, boolean filled) {
        // 官方位图 0.2.51 换上、电信闪退 0.2.52 首报（无栈不能定罪）：
        // 解码/绘制任何异常只丢这一格图标，绝不带崩宿主。
        try { drawInner(c, p, k, index, filled); } catch (Throwable ignored) { }
    }

    private static void drawInner(Canvas c, Paint p, float k, int index, boolean filled) {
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
        // 80 画布含留白（墨迹约 69 宽），画布映射 21.6 与换前描摹墨迹约 18.6 同视觉大小
        float box = 21.6f * k;
        float scale = Math.min(box / bmp.getWidth(), box / bmp.getHeight());
        float w = bmp.getWidth() * scale;
        float h = bmp.getHeight() * scale;
        float left = (24f * k - w) / 2f;
        float top = (24f * k - h) / 2f;
        c.drawBitmap(bmp, null, new RectF(left, top, left + w, top + h), bp);
    }

    private TelecomOfficialBitmaps() {
    }
}
