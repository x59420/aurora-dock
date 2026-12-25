package com.hoverbar.app.apps.momo;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 陌陌入口：装留原生栏钩子。判据在 MomoSpec，机制在 NativeBarDock。 */
public final class MomoEntry {

    public static final String HOST = MomoSpec.PKG;

    private MomoEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, MomoSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
