package com.aurora.dock.apps.dewu;

import com.aurora.dock.apps.HostAdapter;

import com.aurora.dock.R;
import static com.aurora.dock.IconKind.*;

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

    /**
     * 得物：得物（官方字标）/ 购买（购物袋）/ 探索（多面体）/ 我（人像卡）。
     * 四颗全部取自官方包 assets/iconfont.ttf 里对应的字形，不再手绘。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return new int[]{R.drawable.ic_dew_logo_line, R.drawable.ic_dw_bag_line, R.drawable.ic_dw_planet_line, R.drawable.ic_dw_ghost_line}; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return new int[]{R.drawable.ic_dew_logo_line, R.drawable.ic_dw_bag_fill, R.drawable.ic_dw_planet_fill, R.drawable.ic_dw_ghost_fill}; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 4) return new int[]{0, 1, 2, 3};
        if (count == 3) return new int[]{0, 2, 3};
        return new int[]{0, 2};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 得物 / 购买 / 社区 / 我
        // 只有恰好 4 格才能直接取下标：多一格（宿主加了「消息」）时直接取会越界，
        // 落到下面按比例映射的兜底里。
        if (count == 4) return new int[]{HOME, BAG, DISCOVER, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, BAG, PERSON}; }

}
