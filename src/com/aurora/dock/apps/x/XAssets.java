package com.aurora.dock.apps.x;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * X 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 整屏 Compose 宿主：底栏不是 View，走平台虚拟底栏（语义树定位 + 玻璃自绘导航）。
 * 文案以语义树读到的真实标签为准，这里是兜底表。发帖按钮是底栏上方的悬浮层，
 * 不在底栏行内，探测按底边容差排除，玻璃不与其重叠。
 */
public final class XAssets {

    public static final String PKG = "com.twitter.android";
    public static final String LABEL = "X";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "X"; }
    public static String desc() { return "Compose 虚拟底栏"; }
    public static String shortName() { return "X"; }

    public static int tabs() { return 5; }
    // 2026-12-15 真机截图定版：纯图标五格，主页/搜索/Grok（斜线圆）/通知/消息（气泡）。
    public static String[] tabLabels() {
        return new String[]{"主页", "搜索", "Grok", "通知", "消息"};
    }

    /** 结构固定五格：语义探测少读时按这个数画。 */
    public static int forcedTabs() { return 5; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0xFF1D9BF0; }

    /** 图标自绘（Compose 宿主没有原生 drawable 可取）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    public static int[] nativeIconLine() { return null; }
    public static int[] nativeIconFill() { return null; }
    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序：主页 / 搜索 / Grok / 通知 / 消息（气泡，截图确认不是信封）。 */
    public static int[] iconKinds(int count) {
        return new int[]{X_HOME, X_SEARCH, X_GROK, X_BELL, X_CHAT};
    }

    public static int[] iconKindTable() {
        return new int[]{X_HOME, X_SEARCH, X_GROK, X_BELL, X_CHAT};
    }

    /** 本家同名不同图：消息=纯气泡（原生没有三个点）。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        if (label.contains("消息")) return X_CHAT;
        return -1;
    }
}
