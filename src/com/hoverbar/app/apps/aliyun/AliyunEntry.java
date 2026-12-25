package com.hoverbar.app.apps.aliyun;

import android.app.Activity;

import com.hoverbar.app.NativeBarDock;

/** 阿里云盘入口：装留原生栏钩子。判据在 AliyunSpec，机制在 NativeBarDock。 */
public final class AliyunEntry {

    public static final String HOST = AliyunSpec.PKG;

    private AliyunEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        NativeBarDock.install(pkg, cl, AliyunSpec.INSTANCE);
    }

    public static void attach(Activity a) {
        NativeBarDock.attach(a);
    }
}
