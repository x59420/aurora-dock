package com.hoverbar.app.apps.kuaishou;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.kuaishou.KuaishouIconKind.*;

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

    /** 快手橙 #FF4906：中间＋块与选中（实心）图标/文字同色（用户2026-12-20定实心图标和文字都改橙，推翻2026-12-19黑白口径）。 */
    public static int plusColor() { return 0xFFFF4906; }

    /** 选中实心图标实际颜色=快手橙，文字高亮同色。 */
    public static int accent() { return plusColor(); }

    /** 选中（实心）五格标签统一快手橙，与实心图标同色；未选中不变。 */
    public static int selectedLabelColor() { return plusColor(); }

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
