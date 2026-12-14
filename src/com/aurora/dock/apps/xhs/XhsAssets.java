package com.aurora.dock.apps.xhs;

import com.aurora.dock.apps.HostAdapter;

import com.aurora.dock.R;
import static com.aurora.dock.IconKind.*;

/**
 * 小红书 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 XhsPages，底色怎么清在 XhsSweep。
 */
public final class XhsAssets {

    public static final String PKG = "com.xingin.xhs";
    public static final String LABEL = "小红书";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "XHS"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "XHS"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "热门", "＋", "消息", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -53684; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /**
     * 小红书（官方包 res/d/index_new_*，normal / selected）：
     * 首页（房子）/ 市集（遮阳篷商店，0.1.35 换成官方包里的原图）/ 中间＋ / 消息（铃铛）/ 我（人像）。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return new int[]{R.drawable.ic_xhs_home_normal, R.drawable.ic_xhs_store_normal, R.drawable.ic_xhs_post, R.drawable.ic_xhs_msg_normal, R.drawable.ic_xhs_me_normal}; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return new int[]{R.drawable.ic_xhs_home_selected, R.drawable.ic_xhs_store_selected, R.drawable.ic_xhs_post, R.drawable.ic_xhs_msg_selected, R.drawable.ic_xhs_me_selected}; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 3, 4};
        if (count == 3) return new int[]{0, 3, 4};
        return new int[]{0, 1, 2, 3, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 首页 / 热门 / ＋ / 消息 / 我 —— 第二格是「热门」，不是购物
        if (count == 5) return new int[]{HOME, FLAME, PLUS_SQUARE, CHAT, PERSON};
        if (count == 4) return new int[]{HOME, FLAME, CHAT, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, FLAME, PLUS_SQUARE, CHAT, PERSON}; }

    /** 文字→形状的能力位（0.2.5 从 HostIcons.byText 的包名分支改来）：这家的这几格与通用语义不同。 */
    public static boolean shopIconIsCart() { return true; }
    public static boolean plusIconIsSquare() { return true; }
}
