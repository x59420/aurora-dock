package com.aurora.dock.apps.tencentpioneer;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * 腾讯先锋 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 TxfPages，底色怎么清在 TxfSweep。
 */
public final class TxfAssets {

    public static final String PKG = "com.tencent.gamereva";
    public static final String LABEL = "腾讯先锋";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "TXXF"; }
    public static String desc() { return "底部四格"; }
    public static String shortName() { return "TXF"; }

    public static int tabs() { return 4; }
    public static String[] tabLabels() { return new String[]{"首页", "游戏", "发现", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -38400; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 腾讯先锋 7.x：首页 / 游戏 / 发现 / 我的（发布位不在底栏里）
        // 0.1.37（用户点名「自己找两套对应的图标」）：第二格是「游戏」，
        // 以前借用播放框那一颗，和原生那个手柄差着一截。现在按手柄画，两套都对得上。
        if (count == 4) return new int[]{HOME, GAME, DISCOVER, PERSON};
        if (count == 5) return new int[]{HOME, GAME, DISCOVER, CHAT, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, GAME, DISCOVER, PERSON}; }

}
