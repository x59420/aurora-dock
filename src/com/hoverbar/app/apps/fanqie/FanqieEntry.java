package com.hoverbar.app.apps.fanqie;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 番茄小说入口：装留原生栏钩子。判据在 FanqieSpec，机制在 NativeBarDock。 */
public final class FanqieEntry {

    public static final String HOST = FanqieSpec.PKG;

    private FanqieEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, FanqieSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
