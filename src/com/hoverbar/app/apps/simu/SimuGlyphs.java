package com.hoverbar.app.apps.simu;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 丝目底栏图标：五格两态官方位图原图（见 SimuOfficialBitmaps），描摹路径已删除。 */
public final class SimuGlyphs {
    public static void smHome(Canvas c, Paint p, float k, boolean filled) {
        SimuOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    public static void smDynamic(Canvas c, Paint p, float k, boolean filled) {
        SimuOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    public static void smStream(Canvas c, Paint p, float k, boolean filled) {
        SimuOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    public static void smNews(Canvas c, Paint p, float k, boolean filled) {
        SimuOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    public static void smUseinfo(Canvas c, Paint p, float k, boolean filled) {
        SimuOfficialBitmaps.draw(c, p, k, 4, filled);
    }

    private SimuGlyphs() {
    }
}
