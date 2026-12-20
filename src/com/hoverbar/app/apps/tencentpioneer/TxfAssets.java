package com.hoverbar.app.apps.tencentpioneer;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.tencentpioneer.TxfIconKind.*;

/**
 * 腾讯先锋 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 TxfPages，底色怎么清在 TxfSweep。
 */
public final class TxfAssets {

    public static final String PKG = "com.tencent.gamereva";
    public static final String LABEL = "腾讯先锋";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "TXXF"; }
    public static String desc() { return "底部四格"; }
    public static String shortName() { return "TXF"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "游戏", "＋", "社群", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    /** 格序写死：首页/游戏/＋/社群/我的（中间＋原生标签误读成社群会串格）。 */
    public static String[] fixedLabels() { return new String[]{"首页", "游戏", "＋", "社群", "我的"}; }

    /** 强调色 = 图标选中态的先锋绿（官方包 color/gu_color_606 #CDFF50，图标实心同色）；旧值橙黄 #FF6A00 图标上没有，文字跟着发黄。 */
    /** 腾讯先锋实心图标荧光绿 #CCFE4F，文字同色（用户2026-12-19定：文字跟随图标实际颜色，取消品牌强调色文字）。 */
    public static int accent() { return 0xFFCCFE4F; }

    /** 选中（实心）五格标签统一先锋绿（用户2026-12-20定）：游戏/我的实心图主色是黑、文字跟主色发黑，改与选中图标同绿；未选中不变。 */
    public static int selectedLabelColor() { return accent(); }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        return new int[]{TP_HOME, TP_GAME, TP_PLUS, TP_DISCOVER, TP_MINE};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{TP_HOME, TP_GAME, TP_PLUS, TP_DISCOVER, TP_MINE}; }

}
