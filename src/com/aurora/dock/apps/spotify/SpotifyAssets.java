package com.aurora.dock.apps.spotify;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * Spotify 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 整屏 Compose 宿主：底栏不是 View，走平台虚拟底栏（语义树定位 + 玻璃自绘导航）。
 * 文案以语义树读到的真实标签为准，这里是兜底表。
 */
public final class SpotifyAssets {

    public static final String PKG = "com.spotify.music";
    public static final String LABEL = "Spotify";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "SP"; }
    public static String desc() { return "Compose 虚拟底栏"; }
    public static String shortName() { return "SP"; }

    // 2026-12-15 真机截图定版：免费版五格（主页/搜索/音乐库/Premium/创建）；
    // 会员版没有 Premium 格。格数写死 5 不靠探测增减（LiquidTab 思路），
    // Premium 缺席时按可选格隐藏，其余四格照常。
    public static int tabs() { return 5; }
    public static String[] tabLabels() {
        return new String[]{"主页", "搜索", "音乐库", "Premium", "创建"};
    }

    /** 规格格数写死五格，探测只定位/点击，不改格数。 */
    public static int forcedTabs() { return 5; }

    /** Premium 是可选格：会员版缺席时隐藏（下标 3）。 */
    public static int[] optionalSlots() { return new int[]{3}; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0xFF1DB954; }

    /** 图标自绘（Compose 宿主没有原生 drawable 可取）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    public static int[] nativeIconLine() { return null; }
    public static int[] nativeIconFill() { return null; }
    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序：主页 / 搜索 / 音乐库 / Premium / 创建（会员版少 Premium 时标签映射优先）。 */
    public static int[] iconKinds(int count) {
        return new int[]{SP_HOME, SP_SEARCH, SP_LIBRARY, SP_LOGO, SP_PLUS};
    }

    public static int[] iconKindTable() {
        return new int[]{SP_HOME, SP_SEARCH, SP_LIBRARY, SP_LOGO, SP_PLUS};
    }

    /** 本家同名不同图：创建=纯加号（原生没有外圈）。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        if (label.contains("创建")) return SP_PLUS;
        return -1;
    }
}
