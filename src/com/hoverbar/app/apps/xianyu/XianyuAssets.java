package com.hoverbar.app.apps.xianyu;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.xianyu.XianyuIconKind.*;

/**
 * 闲鱼 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 XianyuPages，底色怎么清在 XianyuSweep。
 */
public final class XianyuAssets {

    public static final String PKG = "com.taobao.idlefish";
    public static final String LABEL = "闲鱼";

    public static String category() { return HostAdapter.CAT_SHOP; }
    public static String sortKey() { return "XY"; }
    public static String desc() { return "底部四格"; }
    public static String shortName() { return "XY"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"闲鱼", "同城", "卖闲置", "消息", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 强调色 = 图标选中态的闲鱼黄 #FFE500，文字与图标同色（不读原生那一格的橙）。 */
    public static int accent() { return 0xFFFFE500; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        return new int[]{XY2_HOME, XY2_CITY, XY2_SELL, XY2_MSG, XY2_MINE};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{XY2_HOME, XY2_CITY, XY2_SELL, XY2_MSG, XY2_MINE}; }

    /** 文字→形状的能力位（0.2.5 从 HostIcons.byText 的包名分支改来）：这家的这几格与通用语义不同。 */
    public static boolean cityIconIsPin() { return true; }
    public static boolean messageIconIsBubble() { return true; }
    public static boolean plusIconIsSell() { return true; }
    public static boolean personIconIsFace() { return true; }
    public static boolean homeIconIsXy() { return true; }
}
