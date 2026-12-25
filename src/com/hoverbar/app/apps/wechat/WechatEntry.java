package com.hoverbar.app.apps.wechat;

import android.app.Activity;

import com.hoverbar.app.UnifiedDock;

/** 微信入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 WechatSpec，机制在 UnifiedDock。 */
public final class WechatEntry {

    public static final String HOST = WechatSpec.PKG;

    private WechatEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, WechatSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        UnifiedDock.attach(a);
    }
}
