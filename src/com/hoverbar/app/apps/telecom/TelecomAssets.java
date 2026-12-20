package com.hoverbar.app.apps.telecom;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.telecom.TelecomIconKind.*;

/**
 * 中国电信 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 TelecomPages，底色怎么清在 TelecomSweep。
 */
public final class TelecomAssets {

    public static final String PKG = "com.ct.client";
    public static final String LABEL = "中国电信";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "ZGDX"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "DX"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "看看", "逛逛", "消息", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 电信实心图标蓝 #395AF8，文字同蓝（用户2026-12-19定：文字跟随图标实际颜色，取消品牌强调色文字）。 */
    public static int accent() { return 0xFF395AF8; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        return new int[]{TC_HOME, TC_SERVICE, TC_LIFE, TC_MSG, TC_MINE};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{TC_HOME, TC_SERVICE, TC_LIFE, TC_MSG, TC_MINE}; }

}
