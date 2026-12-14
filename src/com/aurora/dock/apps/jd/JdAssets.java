package com.aurora.dock.apps.jd;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * 京东 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 JdPages，底色怎么清在 JdSweep。
 */
public final class JdAssets {

    public static final String PKG = "com.jingdong.app.mall";
    public static final String LABEL = "京东";

    public static String category() { return HostAdapter.CAT_SHOP; }
    public static String sortKey() { return "JD"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "JD"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "逛", "消息", "购物车", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 5; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return new String[]{"首页", "逛", "消息", "购物车", "我的"}; }

    public static int accent() { return -1957094; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 京东（照 LiquidTab 的 jd TargetSpec）：首页 / 逛 / 消息 / 购物车 / 我的
        if (count == 5) return new int[]{HOME, VIDEO, CHAT, CART, PERSON};
        if (count == 4) return new int[]{HOME, VIDEO, CART, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, VIDEO, CHAT, CART, PERSON}; }

}
