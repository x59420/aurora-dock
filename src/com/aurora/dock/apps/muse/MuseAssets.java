package com.aurora.dock.apps.muse;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * Muse 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * Litho 宿主：底栏不是 View，走平台虚拟底栏（无障碍虚拟层级定位 + 玻璃自绘导航）。
 * 文案以探测读到的真实标签为准，这里是兜底表。
 * 0.2.11：真机截图确认原生底栏是 5 格（旧表写 3 格，盲显时格子全错位）。
 */
public final class MuseAssets {

    public static final String PKG = "com.facebook.aura";
    public static final String LABEL = "Muse";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "MU"; }
    public static String desc() { return "虚拟底栏"; }
    public static String shortName() { return "MU"; }

    // 2026-12-15 真机截图定版：纯图标五格 对话（气泡）/动态（文档）/构想（灯泡）/目标（勾选框）/资料库（图形）。
    public static int tabs() { return 5; }
    public static String[] tabLabels() {
        return new String[]{"对话", "动态", "构想", "目标", "资料库"};
    }

    public static int forcedTabs() { return 5; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0xFF0082FB; }

    /** 图标自绘（Compose 宿主没有原生 drawable 可取）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    public static int[] nativeIconLine() { return null; }
    public static int[] nativeIconFill() { return null; }
    public static int[] nativeIconSlots(int count) { return null; }

    public static int[] iconKinds(int count) {
        return new int[]{MU_CHAT, MU_FEED, MU_BULB, MU_CHECK, MU_SHAPES};
    }

    public static int[] iconKindTable() {
        return new int[]{MU_CHAT, MU_FEED, MU_BULB, MU_CHECK, MU_SHAPES};
    }

    /** 本家同名不同图：对话=纯气泡、动态=文档、资料库=图形组合（压过平台通用映射）。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        if (label.contains("对话")) return MU_CHAT;
        if (label.contains("动态")) return MU_FEED;
        if (label.contains("资料库")) return MU_SHAPES;
        return -1;
    }
}
