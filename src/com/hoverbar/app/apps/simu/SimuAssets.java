package com.hoverbar.app.apps.simu;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.simu.SimuIconKind.*;

/**
 * 丝目 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 SimuPages，底色怎么清在 SimuSweep。
 */
public final class SimuAssets {

    public static final String PKG = "com.wuhui.magpie";
    public static final String LABEL = "丝目";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "SM"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "SM"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "消息", "动态", "直播", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 原生选中色 mainTabSelectColor 白（未选中 #5e5e68、底栏底 #1f1f2f）。 */
    public static int accent() { return 0xFFFFFFFF; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /** 五颗图标自官方包 5.18.0 res/mipmap-xxhdpi/tab_index/dynamic/stream/news/useinfo 的 _n/_s.png 轮廓追踪，见 SimuGlyphs。 */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        return new int[]{0, 1, 2, 3, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        if (count >= 5) return new int[]{SM_HOME, SM_NEWS, SM_DYNAMIC, SM_STREAM, SM_MINE};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{SM_HOME, SM_NEWS, SM_DYNAMIC, SM_STREAM, SM_MINE}; }

}
