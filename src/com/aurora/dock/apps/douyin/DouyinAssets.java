package com.aurora.dock.apps.douyin;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.apps.douyin.DouyinIconKind.*;

/**
 * 抖音 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 DouyinPages，底色怎么清在 DouyinSweep。
 */
public final class DouyinAssets {

    public static final String PKG = "com.ss.android.ugc.aweme";
    public static final String LABEL = "抖音";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "DY"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "DY"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "朋友", "＋", "消息", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }

    /**
     * 五格写死：中间是「＋」不是「拍同款」（那是宿主给发布键的无障碍描述，
     * 被当标签读出来了）；消息格读出来的是角标「99+」不是名字，写死后
     * 99+ 只作角标画到右上角，标签恒为「消息」。
     */
    public static String[] fixedLabels() {
        return new String[]{"首页", "朋友", "＋", "消息", "我"};
    }

    public static int accent() { return -119723; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // Remix A 套：首页 home-5 / 朋友 group / 消息 message-3 / 我 user-3，
        // 中间＋保留官方双色造型。
        if (count >= 5) return new int[]{DY_HOME, DY_FRIENDS, DY_PLUS, DY_MSG, DY_MINE};
        if (count == 4) return new int[]{DY_HOME, DY_FRIENDS, DY_MSG, DY_MINE};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{DY_HOME, DY_FRIENDS, DY_PLUS, DY_MSG, DY_MINE}; }

}
