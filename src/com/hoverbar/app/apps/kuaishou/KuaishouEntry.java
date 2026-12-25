package com.hoverbar.app.apps.kuaishou;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 快手入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 KuaishouSpec，机制在 UnifiedDock。 */
public final class KuaishouEntry {

    public static final String HOST = KuaishouSpec.PKG;

    private KuaishouEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, KuaishouSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
