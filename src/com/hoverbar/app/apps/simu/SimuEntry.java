package com.hoverbar.app.apps.simu;

import com.hoverbar.app.UnifiedDock;

/** 丝目入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 SimuSpec，机制在 UnifiedDock。 */
public final class SimuEntry {


    private SimuEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, SimuSpec.INSTANCE);
    }

}
