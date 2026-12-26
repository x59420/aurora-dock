package com.hoverbar.app.apps.qq;

import com.hoverbar.app.UnifiedDock;

/** QQ入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 QqSpec，机制在 UnifiedDock。 */
public final class QqEntry {


    private QqEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, QqSpec.INSTANCE);
    }

}
