package com.hoverbar.app.apps.unicom;

import com.hoverbar.app.UnifiedDock;

/** 中国联通入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 UnicomSpec，机制在 UnifiedDock。 */
public final class UnicomEntry {


    private UnicomEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, UnicomSpec.INSTANCE);
    }

}
