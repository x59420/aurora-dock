package com.hoverbar.app.apps.pdd;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 拼多多入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 PddSpec，机制在 UnifiedDock。 */
public final class PddEntry {

    public static final String HOST = PddSpec.PKG;

    private PddEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, PddSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
