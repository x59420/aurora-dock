package com.hoverbar.app.apps.xhs;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 小红书入口：装留原生栏钩子。判据在 XhsSpec，机制在 NativeBarDock。 */
public final class XhsEntry {

    public static final String HOST = XhsSpec.PKG;

    private XhsEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, XhsSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
