package com.hoverbar.app.apps.instagram;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** Instagram入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 InstagramSpec，机制在 UnifiedDock。 */
public final class InstagramEntry {

    public static final String HOST = InstagramSpec.PKG;

    private InstagramEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, InstagramSpec.INSTANCE);
        InstagramReels.install();
        InstagramPlus.install(cl);
        InstagramLog.onEntryInstalled();
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
