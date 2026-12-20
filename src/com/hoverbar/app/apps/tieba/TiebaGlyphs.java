package com.hoverbar.app.apps.tieba;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 贴吧底栏图标：五格两态官方 73 位图原图（见 TiebaOfficialBitmaps），描摹路径已删除。 */
public final class TiebaGlyphs {
    public static void tiHome(Canvas c, Paint p, float k, boolean filled) {
        TiebaOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    public static void tiBar(Canvas c, Paint p, float k, boolean filled) {
        TiebaOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    public static void tiShop(Canvas c, Paint p, float k, boolean filled) {
        TiebaOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    public static void tiMsg(Canvas c, Paint p, float k, boolean filled) {
        TiebaOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    public static void tiMe(Canvas c, Paint p, float k, boolean filled) {
        TiebaOfficialBitmaps.draw(c, p, k, 4, filled);
    }

    private TiebaGlyphs() {
    }
}
