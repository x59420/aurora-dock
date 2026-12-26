package com.hoverbar.app.apps.xhs;

import com.hoverbar.app.UnifiedDock;

/** 小红书入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 XhsSpec，机制在 UnifiedDock。 */
public final class XhsEntry {


    private XhsEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, XhsSpec.INSTANCE);
    }

}
