package com.hoverbar.app.apps.tieba;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 百度贴吧入口：装留原生栏钩子。判据在 TiebaSpec，机制在 NativeBarDock。 */
public final class TiebaEntry {

    public static final String HOST = TiebaSpec.PKG;

    private TiebaEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, TiebaSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
