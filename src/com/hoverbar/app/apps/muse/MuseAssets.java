package com.hoverbar.app.apps.muse;

import com.hoverbar.app.apps.HostAdapter;

/**
 * Muse（com.facebook.aura）的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 21.0.0.28.138 官方包拆包口径（Aptoide 21.0.0.28.138，md5 0021203445bdb8e45e9ae2b3f5102110）：
 * 底栏五格，图标资源 aura_tab_{chat,feed,ideas,goals,library}_{filled,outline}_24。
 * 纯净重写：Compose 宿主，底栏不是 View —— 认栏走钩子探针（MuseBarHook），
 * 视图树扫描判据一律没有。
 */
public final class MuseAssets {

    public static final String PKG = "com.facebook.aura";
    public static final String LABEL = "Muse";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "MU"; }
    public static String desc() { return "五格 · 钩子探针"; }
    public static String shortName() { return "MU"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"对话", "动态", "构想", "目标", "资料库"}; }

    /** 结构固定：一格一 key，读不到也按 5 格。 */
    public static int forcedTabs() { return 5; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0xFF0082FB; }

    /** 图标等 Dock 接线时从官方包 aura_tab_* 原图导出（见 docs/anchors/muse.md）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }
}
