package com.hoverbar.app.apps.dewu;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 得物底栏图标：四格官方位图原图（见 DewuOfficialBitmaps），描摹路径已删除。 */
public final class DewuGlyphs {
    public static void dwLogo(Canvas c, Paint p, float k, boolean filled) {
        DewuOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    public static void dwBag(Canvas c, Paint p, float k, boolean filled) {
        DewuOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    public static void dwPlanet(Canvas c, Paint p, float k, boolean filled) {
        DewuOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    public static void dwGhost(Canvas c, Paint p, float k, boolean filled) {
        DewuOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    private DewuGlyphs() {
    }
}
