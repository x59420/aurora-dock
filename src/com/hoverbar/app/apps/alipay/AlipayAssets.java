package com.hoverbar.app.apps.alipay;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.alipay.AlipayIconKind.*;

/**
 * 支付宝 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 AlipayPages，底色怎么清在 AlipaySweep。
 */
public final class AlipayAssets {

    public static final String PKG = "com.eg.android.AlipayGphone";
    public static final String LABEL = "支付宝";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "ZFB"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "ZFB"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "理财", "视频", "消息", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 支付宝蓝（原生选中色，真机待确认）。 */
    public static int accent() { return 0xFF1677FF; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /** 五颗图标自官方包 12.12.66.8000 assets/tab_selected_effect_*.png 轮廓追踪，见 AlipayGlyphs。 */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        return new int[]{0, 1, 2, 3, 4};
    }

    /** 自绘图标顺序表·显式档：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        if (count >= 5) return new int[]{AP_HOME, AP_WEALTH, AP_LIFE, AP_MESSAGE, AP_MINE};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{AP_HOME, AP_WEALTH, AP_LIFE, AP_MESSAGE, AP_MINE}; }

}
