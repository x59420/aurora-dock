package com.hoverbar.app.apps.wechat;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 微信入口：装留原生栏钩子。判据在 WechatSpec，机制在 NativeBarDock。 */
public final class WechatEntry {

    public static final String HOST = WechatSpec.PKG;

    private WechatEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, WechatSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
