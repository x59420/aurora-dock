package com.hoverbar.app.apps.pdd;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.pdd.PddIconKind.*;

/**
 * 拼多多 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 PddPages，底色怎么清在 PddSweep。
 */
public final class PddAssets {

    public static final String PKG = "com.xunmeng.pinduoduo";
    public static final String LABEL = "拼多多";

    public static String category() { return HostAdapter.CAT_SHOP; }
    public static String sortKey() { return "PDD"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "PDD"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "多多视频", "点我领券", "聊天", "个人中心"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -2085340; }

    /** 选中标签色 = 原生选中红 #E02E24，与选中实心图标原色同色
     *  （官方位图选中态就是这个红，未选中灰 #666666 跟图标主色）。
     *  以前没声明、靠显示层从图标位图算主色，用户问「文字怎么是
     *  默认红色」——其实是原生红，但来源不写明就像默认色，现写死
     *  声明并由控制器推给显示层，来源可查。 */
    public static int selectedLabelColor() { return accent(); }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /**
     * 拼多多：首页 / 多多视频 / 点我领券 / 聊天 / 个人中心。
     * 四格官方包 8.36.0 WebP 位图原图（PddOfficialBitmaps，无真矢量）；
     * 中间点我领券是服务端活动格，运行时抓原生图标跟随（PddIconPick），
     * 抓不到回落用户选的 Lucide ticket。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 2, 4};
        return new int[]{0, 2, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        if (count >= 5) return new int[]{PD_HOME, PD_TVPLAY, PD_TICKET, PD_CHAT, PD_MINE};
        if (count == 4) return new int[]{PD_HOME, PD_TVPLAY, PD_TICKET, PD_MINE};
        return new int[]{PD_HOME, PD_TICKET, PD_MINE};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{PD_HOME, PD_TVPLAY, PD_TICKET, PD_CHAT, PD_MINE}; }

}
