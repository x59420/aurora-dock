package com.hoverbar.app.apps.youtube;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** YouTube入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 YoutubeSpec，机制在 UnifiedDock。 */
public final class YoutubeEntry {

    public static final String HOST = YoutubeSpec.PKG;

    private YoutubeEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, YoutubeSpec.INSTANCE);
        YoutubeShortsLift.install();
        YoutubeScrollCollapse.install();
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
