package com.aurora.dock.apps.googleplay;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * Google Play 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 整屏 Compose 宿主：底栏不是 View，走平台虚拟底栏（语义树定位 + 玻璃自绘导航）。
 * 文案以语义树读到的真实标签为准，这里是兜底表。
 */
public final class GooglePlayAssets {

    public static final String PKG = "com.android.vending";
    public static final String LABEL = "Google Play";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "GP"; }
    public static String desc() { return "Compose 虚拟底栏"; }
    public static String shortName() { return "GP"; }

    // 2026-12-15 真机截图定版：三格 游戏/应用/搜索（带文字）。
    // 其他地区/版本可能有图书/我的格——tab 集合靠标签映射认（图书→PL_BOOK、我的→PL_PERSON），
    // 格数以探测实际读到的为准，这里是本机兜底。
    public static int tabs() { return 3; }
    public static String[] tabLabels() { return new String[]{"游戏", "应用", "搜索"}; }

    public static int forcedTabs() { return 3; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0xFF01875F; }

    /** 图标自绘（Compose 宿主没有原生 drawable 可取）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    public static int[] nativeIconLine() { return null; }
    public static int[] nativeIconFill() { return null; }
    public static int[] nativeIconSlots(int count) { return null; }

    public static int[] iconKinds(int count) {
        return new int[]{PL_GAME, PL_GRID, PL_SEARCH};
    }

    public static int[] iconKindTable() {
        return new int[]{PL_GAME, PL_GRID, PL_SEARCH};
    }

    /** 本家标签全部认回本家字形（含地区变体格 图书/我的），不借通用形状。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        String s = label.trim();
        if (s.contains("游戏") || s.equalsIgnoreCase("games")) return PL_GAME;
        if (s.contains("应用") || s.equalsIgnoreCase("apps")) return PL_GRID;
        if (s.contains("搜索") || s.equalsIgnoreCase("search")) return PL_SEARCH;
        if (s.contains("图书") || s.equalsIgnoreCase("books")) return PL_BOOK;
        if (s.contains("我的") || s.equalsIgnoreCase("profile")) return PL_PERSON;
        return -1;
    }
}
