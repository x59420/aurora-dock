package com.aurora.dock.apps.douyin;

import com.aurora.dock.apps.HostAdapter;

/**
 * 抖音 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 DouyinPages，底色怎么清在 DouyinSweep。
 */
public final class DouyinAssets {

    public static final String PKG = "com.ss.android.ugc.aweme";
    public static final String LABEL = "抖音";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "DY"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "DY"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "朋友", "发布", "消息", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -119723; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }
}
