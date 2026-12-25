package com.hoverbar.app.apps.alipay;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 支付宝入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 AlipaySpec，机制在 UnifiedDock。 */
public final class AlipayEntry {

    public static final String HOST = AlipaySpec.PKG;

    private AlipayEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, AlipaySpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
