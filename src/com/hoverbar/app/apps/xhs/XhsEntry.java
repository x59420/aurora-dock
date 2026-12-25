package com.hoverbar.app.apps.xhs;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 小红书入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 XhsSpec，机制在 UnifiedDock。 */
public final class XhsEntry {

    public static final String HOST = XhsSpec.PKG;

    private XhsEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, XhsSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
