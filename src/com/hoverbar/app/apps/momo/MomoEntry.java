package com.hoverbar.app.apps.momo;

import com.hoverbar.app.UnifiedDock;

/** 陌陌入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 MomoSpec，机制在 UnifiedDock。 */
public final class MomoEntry {


    private MomoEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, MomoSpec.INSTANCE);
    }

}
