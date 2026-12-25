package com.hoverbar.app.apps.jd;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 京东入口：装留原生栏钩子。判据在 JdSpec，机制在 NativeBarDock。 */
public final class JdEntry {

    public static final String HOST = JdSpec.PKG;

    private JdEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, JdSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
