package com.hoverbar.app.apps.tieba;

import com.hoverbar.app.UnifiedDock;

/** 百度贴吧入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 TiebaSpec，机制在 UnifiedDock。 */
public final class TiebaEntry {


    private TiebaEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, TiebaSpec.INSTANCE);
    }

}
