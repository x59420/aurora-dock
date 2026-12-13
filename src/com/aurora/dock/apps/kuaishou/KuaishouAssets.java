package com.aurora.dock.apps.kuaishou;

import com.aurora.dock.apps.HostAdapter;

/**
 * 快手 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 KuaishouPages，底色怎么清在 KuaishouSweep。
 */
public final class KuaishouAssets {

    public static final String PKG = "com.smile.gifmaker";
    public static final String LABEL = "快手";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "KS"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "KS"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "发现", "＋", "消息", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return new String[]{"首页", "精选", "消息", "我"}; }
    public static String[] fixedLabels() { return new String[]{"首页", "精选", "消息", "我"}; }

    public static int accent() { return -46842; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }
}
