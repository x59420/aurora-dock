package com.hoverbar.app.apps.fanqie;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 番茄小说入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 FanqieSpec，机制在 UnifiedDock。 */
public final class FanqieEntry {

    public static final String HOST = FanqieSpec.PKG;

    private FanqieEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, FanqieSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
