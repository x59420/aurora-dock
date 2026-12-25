package com.hoverbar.app.apps.pdd;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 拼多多入口：装留原生栏钩子。判据在 PddSpec，机制在 NativeBarDock。 */
public final class PddEntry {

    public static final String HOST = PddSpec.PKG;

    private PddEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, PddSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
