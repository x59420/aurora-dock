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

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "搜索", "发布", "活动", "个人资料"}; }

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
        return new int[]{HOME, SEARCH, PLUS, HEART, PERSON};
    }

    public static int[] iconKindTable() {
        return new int[]{HOME, SEARCH, PLUS, HEART, PERSON};
    }
}
