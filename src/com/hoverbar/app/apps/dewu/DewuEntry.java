package com.hoverbar.app.apps.dewu;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 得物入口：装留原生栏钩子。判据在 DewuSpec，机制在 NativeBarDock。 */
public final class DewuEntry {

    public static final String HOST = DewuSpec.PKG;

    private DewuEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, DewuSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
