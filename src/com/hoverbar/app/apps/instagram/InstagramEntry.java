package com.hoverbar.app.apps.instagram;

import com.hoverbar.app.UnifiedDock;

/** Instagram 入口：装统一 Dock 钩子（认栏、角标取原生格子；不去底色）+ Reels 方向旁观 + 本家日志通道。 */
public final class InstagramEntry {

    private InstagramEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, InstagramSpec.INSTANCE);
        InstagramReels.install();
        InstagramLog.onEntryInstalled();
    }
}
