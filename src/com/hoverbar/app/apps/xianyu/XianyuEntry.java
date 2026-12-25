package com.hoverbar.app.apps.xianyu;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 闲鱼入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 XianyuSpec，机制在 UnifiedDock。 */
public final class XianyuEntry {

    public static final String HOST = XianyuSpec.PKG;

    private XianyuEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, XianyuSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
