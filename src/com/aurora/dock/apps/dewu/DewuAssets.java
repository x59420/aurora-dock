package com.aurora.dock.apps.dewu;

import com.aurora.dock.apps.HostAdapter;

/**
 * 得物 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 DewuPages，底色怎么清在 DewuSweep。
 */
public final class DewuAssets {

    public static final String PKG = "com.shizhuang.duapp";
    public static final String LABEL = "得物";

    public static String category() { return HostAdapter.CAT_SHOP; }
    public static String sortKey() { return "DW"; }
    public static String desc() { return "底部四格"; }
    public static String shortName() { return "DW"; }

    public static int tabs() { return 4; }
    public static String[] tabLabels() { return new String[]{"得物", "购买", "社区", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -16728155; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }
}
