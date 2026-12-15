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

    public static int tabs() { return 5; }
    public static String[] tabLabels() {
        return new String[]{"对话", "动态", "发现", "目标", "我的"};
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
        return new int[]{CHAT, STAR, DISCOVER, LIST, PERSON};
    }

    public static int[] iconKindTable() {
        return new int[]{CHAT, STAR, DISCOVER, LIST, PERSON};
    }
}
