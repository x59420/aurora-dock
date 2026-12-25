package com.hoverbar.app.apps.jd;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 京东入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 JdSpec，机制在 UnifiedDock。 */
public final class JdEntry {

    public static final String HOST = JdSpec.PKG;

    private JdEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, JdSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
