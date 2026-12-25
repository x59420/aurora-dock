package com.hoverbar.app.apps.instagram;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** Instagram入口：装留原生栏钩子。判据在 InstagramSpec，机制在 NativeBarDock。 */
public final class InstagramEntry {

    public static final String HOST = InstagramSpec.PKG;

    private InstagramEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, InstagramSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
