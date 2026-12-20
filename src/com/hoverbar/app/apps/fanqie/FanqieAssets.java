package com.hoverbar.app.apps.fanqie;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.fanqie.FanqieIconKind.*;

/**
 * 番茄小说 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 FanqiePages，底色怎么清在 FanqieSweep。
 */
public final class FanqieAssets {

    public static final String PKG = "com.dragon.read";
    public static final String LABEL = "番茄小说";

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "FQXS"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "FQ"; }

    public static int tabs() { return 5; }
    /** 实际五格序（短剧下标 1、赚钱下标 2，与 FanqiePages 收起判据一致）。 */
    public static String[] tabLabels() {
        return new String[]{"书城", "短剧", "赚钱", "书架", "我的"};
    }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -506308; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /** 这家没有内建原生图标资源（走自绘 / 宿主取形）。 */
    public static int[] nativeIconLine() { return null; }

    public static int[] nativeIconFill() { return null; }

    public static int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // Remix A 套：书城 book-open / 短剧 play-circle / 赚钱 money-cny-circle
        // / 书架 book-2 / 我的 user-3。
        if (count >= 5) return new int[]{FQ_MALL, FQ_DRAMA, FQ_MONEY, FQ_SHELF, FQ_MINE};
        if (count == 4) return new int[]{FQ_MALL, FQ_DRAMA, FQ_SHELF, FQ_MINE};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() {
        return new int[]{FQ_MALL, FQ_DRAMA, FQ_MONEY, FQ_SHELF, FQ_MINE};
    }

}
