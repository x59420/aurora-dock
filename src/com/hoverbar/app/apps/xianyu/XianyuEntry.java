package com.hoverbar.app.apps.xianyu;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 闲鱼入口：装留原生栏钩子。判据在 XianyuSpec，机制在 NativeBarDock。 */
public final class XianyuEntry {

    public static final String HOST = XianyuSpec.PKG;

    private XianyuEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, XianyuSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
