package com.hoverbar.app.apps.dewu;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.dewu.DewuIconKind.*;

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
    public static String[] tabLabels() { return new String[]{"得物", "购买", "探索", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 得物实心图标黑/白，不是品牌青；文字跟图标走黑白（用户2026-12-19定：文字跟随图标实际颜色，取消品牌强调色文字）。 */
    public static int accent() { return 0; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /**
     * 得物：得物（官方字标）/ 购买（购物袋）/ 探索（星球）/ 我（幽灵）。
     * 四格官方包位图原图（DewuOfficialBitmaps），不再描摹/iconfont。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 4) return new int[]{0, 1, 2, 3};
        if (count == 3) return new int[]{0, 2, 3};
        return new int[]{0, 2};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        if (count >= 4) return new int[]{DW_LOGO, DW_BAG, DW_PLANET, DW_GHOST};
        if (count == 3) return new int[]{DW_LOGO, DW_PLANET, DW_GHOST};
        return new int[]{DW_LOGO, DW_PLANET};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{DW_LOGO, DW_BAG, DW_PLANET, DW_GHOST}; }

}
