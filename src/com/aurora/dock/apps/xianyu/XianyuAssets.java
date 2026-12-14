package com.aurora.dock.apps.xianyu;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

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

    public static int accent() { return -19712; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 闲鱼 7.29.50 真实原生底栏（用户截图核对）：闲鱼 / 同城 / 卖闲置 / 消息 / 我的。
        // 之前按「闲鱼 / 会玩 / ＋ / 消息 / 我的」画的，第二格火焰、中间那颗加号都不对：
        // 第二格是定位针 + 中心点（同城），中间是黄色圆钮里的「卖」字。
        if (count >= 5) return new int[]{XY_HOME, CITY, SELL, BUBBLE, FACE};
        if (count == 4) return new int[]{XY_HOME, CITY, BUBBLE, FACE};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{XY_HOME, CITY, SELL, BUBBLE, FACE}; }

    /** 文字→形状的能力位（0.2.5 从 HostIcons.byText 的包名分支改来）：这家的这几格与通用语义不同。 */
    public static boolean cityIconIsPin() { return true; }
    public static boolean messageIconIsBubble() { return true; }
    public static boolean plusIconIsSell() { return true; }
    public static boolean personIconIsFace() { return true; }
    public static boolean homeIconIsXy() { return true; }
}
