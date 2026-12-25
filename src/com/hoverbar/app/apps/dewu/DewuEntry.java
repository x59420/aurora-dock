package com.hoverbar.app.apps.dewu;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 得物入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 DewuSpec，机制在 UnifiedDock。 */
public final class DewuEntry {

    public static final String HOST = DewuSpec.PKG;

    private DewuEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, DewuSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
