package com.hoverbar.app.apps.kuaishou;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 快手入口：装留原生栏钩子。判据在 KuaishouSpec，机制在 NativeBarDock。 */
public final class KuaishouEntry {

    public static final String HOST = KuaishouSpec.PKG;

    private KuaishouEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, KuaishouSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
