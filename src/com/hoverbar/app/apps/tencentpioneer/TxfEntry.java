package com.hoverbar.app.apps.tencentpioneer;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 腾讯先锋入口：装留原生栏钩子。判据在 TxfSpec，机制在 NativeBarDock。 */
public final class TxfEntry {

    public static final String HOST = TxfSpec.PKG;

    private TxfEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, TxfSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
