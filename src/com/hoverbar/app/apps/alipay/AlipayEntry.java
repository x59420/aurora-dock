package com.hoverbar.app.apps.alipay;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 支付宝入口：装留原生栏钩子。判据在 AlipaySpec，机制在 NativeBarDock。 */
public final class AlipayEntry {

    public static final String HOST = AlipaySpec.PKG;

    private AlipayEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, AlipaySpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
