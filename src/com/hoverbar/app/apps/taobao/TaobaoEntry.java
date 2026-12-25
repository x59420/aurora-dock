package com.hoverbar.app.apps.taobao;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 淘宝入口：装留原生栏钩子。判据在 TaobaoSpec，机制在 NativeBarDock。 */
public final class TaobaoEntry {

    public static final String HOST = TaobaoSpec.PKG;

    private TaobaoEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, TaobaoSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
