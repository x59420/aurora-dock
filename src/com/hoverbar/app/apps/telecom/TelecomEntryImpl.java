package com.hoverbar.app.apps.telecom;

import com.hoverbar.app.Glass;

/**
 * 电信延迟段（壳初始化后才装载，见 TelecomEntry 极小门）。
 * 锚点未定：真实代码动态加载、静态 dex 只有壳，认不到原生底栏。
 * 本批只记警告说明卡点，不猜锚点、不扫描、不装全局钩子，避免再触发壳检测。
 */
public final class TelecomEntryImpl {

    private TelecomEntryImpl() {}

    public static void install(String pkg, ClassLoader cl) {
        Glass.warn("中国电信:锚点未定（加固壳动态加载），Dock 未改造，单独报进展");
    }
}
