package com.aurora.dock.apps.taobao;

import com.aurora.dock.apps.HostAdapter;

/**
 * 淘宝 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 TaobaoPages，底色怎么清在 TaobaoSweep。
 */
public final class TaobaoAssets {

    public static final String PKG = "com.taobao.taobao";
    public static final String LABEL = "淘宝";

    public static String category() { return HostAdapter.CAT_SHOP; }
    public static String sortKey() { return "TB"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "TB"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "逛逛", "消息", "购物车", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -45056; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }
}
