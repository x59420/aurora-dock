package com.hoverbar.app.apps.douyin;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 抖音入口：装留原生栏钩子 + 右侧竖条钩子。判据在 DouyinSpec/DouyinSideRail。 */
public final class DouyinEntry {

    public static final String HOST = DouyinSpec.PKG;

    private DouyinEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, DouyinSpec.INSTANCE);
        DouyinSideRail.install(pkg, cl);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
        DouyinSideRail.attach();
    }
}
