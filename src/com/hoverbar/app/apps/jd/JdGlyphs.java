package com.hoverbar.app.apps.jd;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 京东底栏图标：五格两态官方位图原图（见 JdOfficialBitmaps），描摹路径已删除。 */
public final class JdGlyphs {
    public static void jdHome(Canvas c, Paint p, float k, boolean filled) {
        JdOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    public static void jdFaxian(Canvas c, Paint p, float k, boolean filled) {
        JdOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    public static void jdMsg(Canvas c, Paint p, float k, boolean filled) {
        JdOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    public static void jdCart(Canvas c, Paint p, float k, boolean filled) {
        JdOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    public static void jdMine(Canvas c, Paint p, float k, boolean filled) {
        JdOfficialBitmaps.draw(c, p, k, 4, filled);
    }

    private JdGlyphs() {
    }
}
