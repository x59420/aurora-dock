package com.aurora.dock.apps.taobao;

import com.aurora.dock.apps.HostAdapter;

import com.aurora.dock.R;
import static com.aurora.dock.IconKind.*;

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

    /**
     * 淘宝：首页 / 视频 / 消息 / 购物车 / 我的淘宝。
     * 0.1.33 起用用户从官方 APK 底栏导出的**真矢量**（1184~2128 的官方 viewport），
     * 未点击是官方线框、点击是官方橙色（首页那颗是「淘」字圆标）。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return new int[]{R.drawable.ic_tb_home_line, R.drawable.ic_tb_video_line, R.drawable.ic_tb_message_line, R.drawable.ic_tb_cart_line, R.drawable.ic_tb_mine_line}; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return new int[]{R.drawable.ic_tb_home_fill, R.drawable.ic_tb_video_fill, R.drawable.ic_tb_message_fill, R.drawable.ic_tb_cart_fill, R.drawable.ic_tb_mine_fill}; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 2, 4};
        return new int[]{0, 2, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 首页 / 逛逛 / 消息 / 购物车 / 我的淘宝
        if (count == 5) return new int[]{HOME, VIDEO, CHAT, CART, PERSON};
        if (count == 4) return new int[]{HOME, VIDEO, CART, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, VIDEO, CHAT, CART, PERSON}; }

}
