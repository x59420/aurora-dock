package com.hoverbar.app.apps.qq;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.qq.QqIconKind.*;

/**
 * QQ 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 QqPages，底色怎么清在 QqSweep。
 */
public final class QqAssets {

    public static final String PKG = "com.tencent.mobileqq";
    public static final String LABEL = "QQ";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "QQ"; }
    public static String desc() { return "原生底栏"; }
    public static String shortName() { return "QQ"; }

    public static int tabs() { return 4; }
    public static String[] tabLabels() { return new String[]{"消息", "频道", "联系人", "动态"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** QQ 实心图标蓝底 #0099FF，文字同蓝（用户2026-12-19定：文字跟随图标实际颜色，取消品牌强调色文字）。 */
    public static int accent() { return 0xFF0099FF; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /**
     * QQ（官方包 res/r/k/skin_tab_icon_*，normal / selected 各一份）：
     * 消息（带笑脸的气泡）/ 频道（官方那颗内容图标）/ 联系人（人像）/ 动态（环形箭头）。
     * 用户 0.1.32 的底栏顺序是「消息 / 频道 / 联系人 / 动态」。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 实心数组：选中态是官方那一套「蓝底 + 白色图案」，不是把线框灌实心。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 2};
        if (count == 4) return new int[]{0, 1, 2, 3};
        if (count == 3) return new int[]{0, 2, 3};
        return new int[]{0, 1, 2, 3};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        if (count >= 5) return new int[]{QQ_MESSAGE, QQ_CHANNEL, QQ_CONTACT, QQ_ACTIVITY, QQ_CONTACT};
        if (count == 4) return new int[]{QQ_MESSAGE, QQ_CHANNEL, QQ_CONTACT, QQ_ACTIVITY};
        if (count == 3) return new int[]{QQ_MESSAGE, QQ_CONTACT, QQ_ACTIVITY};
        return new int[]{QQ_MESSAGE, QQ_CHANNEL, QQ_CONTACT, QQ_ACTIVITY};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{QQ_MESSAGE, QQ_CHANNEL, QQ_CONTACT, QQ_ACTIVITY}; }

}
