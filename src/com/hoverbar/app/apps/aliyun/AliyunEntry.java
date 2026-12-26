package com.hoverbar.app.apps.aliyun;

import com.hoverbar.app.UnifiedDock;

/** 阿里云盘入口：装统一Dock钩子（只留原生图标、藏原生栏）。判据在 AliyunSpec，机制在 UnifiedDock。 */
public final class AliyunEntry {


    private AliyunEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        UnifiedDock.install(pkg, cl, AliyunSpec.INSTANCE);
    }

}
