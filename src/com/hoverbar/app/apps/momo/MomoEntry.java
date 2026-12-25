package com.hoverbar.app.apps.momo;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 陌陌入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 MomoSpec，机制在 UnifiedDock。 */
public final class MomoEntry {

    public static final String HOST = MomoSpec.PKG;

    private MomoEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, MomoSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
