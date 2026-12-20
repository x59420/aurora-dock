package com.hoverbar.app.apps.momo;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.momo.MomoIconKind.*;

/**
 * 陌陌 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 MomoPages，底色怎么清在 MomoSweep。
 */
public final class MomoAssets {

    public static final String PKG = "com.immomo.momo";
    public static final String LABEL = "陌陌";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "MM"; }
    public static String desc() { return "原生底栏"; }
    public static String shortName() { return "MM"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "直播", "消息", "小宇宙", "更多"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 陌陌字形黑 #1A1A1A；图标原图原色（选中彩色底衬+黑描边），文字取当前图标主色、逐格不同，accent 只作中间块/设置色点。 */
    public static int accent() { return 0xFF1A1A1A; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    public static int[] iconKinds(int count) {
        return new int[]{MM_HOME, MM_LIVE, MM_CHAT, MM_UNIVERSE, MM_MORE};
    }

    public static int[] iconKindTable() {
        return new int[]{MM_HOME, MM_LIVE, MM_CHAT, MM_UNIVERSE, MM_MORE};
    }

}
