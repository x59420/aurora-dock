package com.hoverbar.app.apps.tencentpioneer;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 腾讯先锋底栏图标：官方位图原图直画（见 TencentPioneerOfficialBitmaps），签名不变。 */
public final class TencentPioneerGlyphs {

    public static void tpHome(Canvas c, Paint p, float k, boolean filled) {
        TencentPioneerOfficialBitmaps.draw(c, p, k, 0, filled);
    }

    public static void tpGame(Canvas c, Paint p, float k, boolean filled) {
        TencentPioneerOfficialBitmaps.draw(c, p, k, 1, filled);
    }

    public static void tpPlus(Canvas c, Paint p, float k, boolean filled) {
        TencentPioneerOfficialBitmaps.draw(c, p, k, 2, filled);
    }

    public static void tpDiscover(Canvas c, Paint p, float k, boolean filled) {
        TencentPioneerOfficialBitmaps.draw(c, p, k, 3, filled);
    }

    public static void tpMine(Canvas c, Paint p, float k, boolean filled) {
        TencentPioneerOfficialBitmaps.draw(c, p, k, 4, filled);
    }

    private TencentPioneerGlyphs() {
    }
}
