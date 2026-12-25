package com.hoverbar.app.apps.douyin;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 抖音入口：装统一Dock钩子（只留原生图标、藏原生栏） + 右侧竖条钩子。判据在 DouyinSpec/DouyinSideRail。 */
public final class DouyinEntry {

    public static final String HOST = DouyinSpec.PKG;

    private DouyinEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, DouyinSpec.INSTANCE);
        DouyinSideRail.install(pkg, cl);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
        DouyinSideRail.attach();
    }
}
