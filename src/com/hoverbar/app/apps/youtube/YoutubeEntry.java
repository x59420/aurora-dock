package com.hoverbar.app.apps.youtube;

import com.hoverbar.app.UnifiedDock;

/** YouTube 入口：装统一 Dock 钩子（认栏、去底色、角标取原生格子）+ 滑动方向旁观（收圆总规则）。 */
public final class YoutubeEntry {

    private YoutubeEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, YoutubeSpec.INSTANCE);
        YoutubeScrollCollapse.install();
    }
}
