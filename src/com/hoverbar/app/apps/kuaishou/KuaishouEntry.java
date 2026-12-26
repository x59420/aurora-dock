package com.hoverbar.app.apps.kuaishou;

import com.hoverbar.app.UnifiedDock;

/** 快手入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 KuaishouSpec，机制在 UnifiedDock。 */
public final class KuaishouEntry {


    private KuaishouEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, KuaishouSpec.INSTANCE);
    }

}
