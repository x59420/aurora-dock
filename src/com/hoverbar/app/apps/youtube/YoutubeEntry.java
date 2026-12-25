package com.hoverbar.app.apps.youtube;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** YouTube入口：装留原生栏钩子。判据在 YoutubeSpec，机制在 NativeBarDock。 */
public final class YoutubeEntry {

    public static final String HOST = YoutubeSpec.PKG;

    private YoutubeEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, YoutubeSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
