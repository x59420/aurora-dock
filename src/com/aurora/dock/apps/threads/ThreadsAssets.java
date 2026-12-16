package com.aurora.dock.apps.threads;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * Threads 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 整屏 Compose 宿主：底栏不是 View，走平台虚拟底栏（语义树定位 + 玻璃自绘导航）。
 * 文案以语义树读到的真实标签为准，这里是兜底表。
 */
public final class ThreadsAssets {

    public static final String PKG = "com.instagram.barcelona";
    public static final String LABEL = "Threads";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "TH"; }
    public static String desc() { return "Compose 虚拟底栏"; }
    public static String shortName() { return "TH"; }

    // 2026-12-15 真机截图定版：纯图标五格，主页/私信（纸飞机）/发帖（加号）/动态（爱心）/个人主页。
    // 搜索已移到顶栏，不在底栏。
    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"主页", "私信", "发帖", "动态", "个人主页"}; }

    public static int forcedTabs() { return 5; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0; }

    /** 图标自绘（Compose 宿主没有原生 drawable 可取）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    public static int[] nativeIconLine() { return null; }
    public static int[] nativeIconFill() { return null; }
    public static int[] nativeIconSlots(int count) { return null; }

    public static int[] iconKinds(int count) {
        // 发帖原生是浅底胶囊上一个纯加号（真机截图），Dock 里画纯加号，不套方框。
        return new int[]{TH_HOME, TH_PLANE, TH_PLUS, TH_HEART, TH_PERSON};
    }

    public static int[] iconKindTable() {
        return new int[]{TH_HOME, TH_PLANE, TH_PLUS, TH_HEART, TH_PERSON};
    }

    /** 本家同名不同图：私信=纸飞机、动态=爱心（压过平台通用映射）。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        if (label.contains("主页")) return TH_HOME;
        if (label.contains("私信")) return TH_PLANE;
        if (label.contains("动态")) return TH_HEART;
        return -1;
    }
}
