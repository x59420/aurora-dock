package com.hoverbar.app.apps.fanqie;

import com.hoverbar.app.UnifiedDock;

/** 番茄小说入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 FanqieSpec，机制在 UnifiedDock。 */
public final class FanqieEntry {


    private FanqieEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, FanqieSpec.INSTANCE);
    }

}
