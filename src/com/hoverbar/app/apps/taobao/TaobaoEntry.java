package com.hoverbar.app.apps.taobao;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 淘宝入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 TaobaoSpec，机制在 UnifiedDock。 */
public final class TaobaoEntry {

    public static final String HOST = TaobaoSpec.PKG;

    private TaobaoEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, TaobaoSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
