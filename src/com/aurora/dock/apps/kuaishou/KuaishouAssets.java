package com.aurora.dock.apps.kuaishou;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.apps.kuaishou.KuaishouIconKind.*;

/**
 * 快手 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 KuaishouPages，底色怎么清在 KuaishouSweep。
 */
public final class KuaishouAssets {

    public static final String PKG = "com.smile.gifmaker";
    public static final String LABEL = "快手";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "KS"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "KS"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "精选", "＋", "消息", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 5; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    /** 五格写死：原生只报四格，中间＋是合成格；消息/我按五格序画，
     *  不靠读出来的名字（读出来的是四格序，套五格会错位）。 */
    public static String[] fixedLabels() { return new String[]{"首页", "精选", "＋", "消息", "我"}; }

    /** 快手实心图标黑/白，不是品牌橙；文字跟图标走黑白，中间橙块见 plusColor（用户2026-12-19定：文字跟随图标实际颜色，取消品牌强调色文字）。 */
    public static int accent() { return 0; }

    /** 快手中间橙块 #FF4906，只给＋块，不给文字。 */
    public static int plusColor() { return 0xFFFF4906; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // Remix A 套：首页 home-5 / 精选 sparkling-2（用户挑定）/ 消息 message-3
        // / 我 user-3，中间＋保留官方橙块白十字。
        if (count >= 5) return new int[]{KS_HOME, KS_FEATURED, KS_PLUS, KS_MSG, KS_MINE};
        if (count == 4) return new int[]{KS_HOME, KS_FEATURED, KS_MSG, KS_MINE};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{KS_HOME, KS_FEATURED, KS_PLUS, KS_MSG, KS_MINE}; }

}
