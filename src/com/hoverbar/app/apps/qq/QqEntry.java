package com.hoverbar.app.apps.qq;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** QQ入口：装留原生栏钩子。判据在 QqSpec，机制在 NativeBarDock。 */
public final class QqEntry {

    public static final String HOST = QqSpec.PKG;

    private QqEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, QqSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
