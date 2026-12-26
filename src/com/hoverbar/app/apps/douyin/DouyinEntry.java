package com.hoverbar.app.apps.douyin;

import com.hoverbar.app.UnifiedDock;

/** 抖音入口：装统一 Dock 钩子（认栏、去底色、角标取原生格子）。判据在 DouyinSpec。 */
public final class DouyinEntry {

    private DouyinEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, DouyinSpec.INSTANCE);
    }
}
