package com.hoverbar.app.apps.tencentpioneer;

import com.hoverbar.app.UnifiedDock;

/** 腾讯先锋入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 TxfSpec，机制在 UnifiedDock。 */
public final class TxfEntry {


    private TxfEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, TxfSpec.INSTANCE);
        TxfHighlight.install(cl);
    }

}
