package com.hoverbar.app.apps.tencentpioneer;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 腾讯先锋入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 TxfSpec，机制在 UnifiedDock。 */
public final class TxfEntry {

    public static final String HOST = TxfSpec.PKG;

    private TxfEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        TxfBaseColor.installWindowHook();
        UnifiedDock.install(pkg, cl, TxfSpec.INSTANCE);
        TxfHighlight.install(cl);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
