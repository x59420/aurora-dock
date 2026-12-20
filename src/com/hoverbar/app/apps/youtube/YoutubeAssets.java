package com.hoverbar.app.apps.youtube;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.youtube.YoutubeIconKind.*;

/**
 * YouTube 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 YoutubePages，底色怎么清在 YoutubeSweep。
 */
public final class YoutubeAssets {

    public static final String PKG = "com.google.android.youtube";
    public static final String LABEL = "YouTube";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "YT"; }
    public static String desc() { return "PivotBar 四格"; }
    public static String shortName() { return "YT"; }

    public static int tabs() { return 4; }
    public static String[] tabLabels() { return new String[]{"首页", "Shorts", "＋", "你"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** YouTube 红 #FF0033（Google Partner Marketing Hub 现行官方 YouTube Red，非旧 #FF0000）：选中（实心）图标原图与文字同色。 */
    public static int accent() { return 0xFFFF0033; }

    /** 选中（实心）标签统一 YouTube 红，与实心图标同色；未选中不变。 */
    public static int selectedLabelColor() { return accent(); }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /**
     * YouTube：首页 / Shorts / ＋ / 订阅 / 我的。
     * 这四颗用 Google 官方图标集 Material Symbols 的线框 + 实心两态（和 YouTube 底栏同一套造型），
     * Shorts 那颗直接取官方包里的底栏图标本体 —— 不再手绘。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 3, 4};
        return new int[]{0, 3, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        if (count >= 5) return new int[]{YT_HOME, YT_SHORTS, YT_PLUS, YT_SUBS, YT_LIB};
        if (count == 4) return new int[]{YT_HOME, YT_SHORTS, YT_PLUS, YT_LIB};
        return new int[]{YT_HOME, YT_SUBS, YT_LIB};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{YT_HOME, YT_SHORTS, YT_PLUS, YT_SUBS, YT_LIB}; }

}
