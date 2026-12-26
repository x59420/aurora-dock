package com.hoverbar.app.apps.wechat;

import com.hoverbar.app.UnifiedDock;

/** 微信入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 WechatSpec，机制在 UnifiedDock。 */
public final class WechatEntry {


    private WechatEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, WechatSpec.INSTANCE);
    }

}
