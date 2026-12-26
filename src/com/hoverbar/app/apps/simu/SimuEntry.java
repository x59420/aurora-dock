package com.hoverbar.app.apps.simu;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 丝目入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 SimuSpec，机制在 UnifiedDock。 */
public final class SimuEntry {

    public static final String HOST = SimuSpec.PKG;

    private SimuEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        SimuBaseColor.installWindowHook();
        UnifiedDock.install(pkg, cl, SimuSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
