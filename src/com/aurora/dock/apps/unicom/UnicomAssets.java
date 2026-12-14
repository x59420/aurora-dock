package com.aurora.dock.apps.unicom;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * 中国联通 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 UnicomPages，底色怎么清在 UnicomSweep。
 */
public final class UnicomAssets {

    public static final String PKG = "com.sinovatech.unicom.ui";
    public static final String LABEL = "中国联通";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "ZGLT"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "LT"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "服务", "发现", "商城", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -1703918; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 中国联通营业厅：首页 / 服务 / 发现 / 商城 / 我的
        if (count == 5) return new int[]{HOME, LIST, DISCOVER, BAG, PERSON};
        if (count == 4) return new int[]{HOME, LIST, BAG, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, LIST, DISCOVER, BAG, PERSON}; }

}
