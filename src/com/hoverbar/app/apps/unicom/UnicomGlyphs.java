package com.hoverbar.app.apps.unicom;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 联通底栏图标：五格两态官方位图原图（见 UnicomOfficialBitmaps），描摹路径已删除。 */
public final class UnicomGlyphs {
    public static void ucHome(Canvas c, Paint p, float k, boolean filled) {
        UnicomOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    public static void ucService(Canvas c, Paint p, float k, boolean filled) {
        UnicomOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    public static void ucShop(Canvas c, Paint p, float k, boolean filled) {
        UnicomOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    // 「权益」格（历史名 ucDiscover，规格表第 4 格）
    public static void ucDiscover(Canvas c, Paint p, float k, boolean filled) {
        UnicomOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    public static void ucMine(Canvas c, Paint p, float k, boolean filled) {
        UnicomOfficialBitmaps.draw(c, p, k, 4, filled);
    }

    private UnicomGlyphs() {
    }
}
