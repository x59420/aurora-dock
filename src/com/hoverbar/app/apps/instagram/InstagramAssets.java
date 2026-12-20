package com.hoverbar.app.apps.instagram;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.instagram.InstagramIconKind.*;

/**
 * Instagram 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 真实底栏宿主：原生底栏是真 View，
 * 走平台真实底栏接管路径。原生纯图标无文字，文案只作兜底与图标对号用。
 * 只放数据，不放判据 —— 页面怎么判在 InstagramPages，底色怎么清在 InstagramSweep。
 */
public final class InstagramAssets {

    public static final String PKG = "com.instagram.android";
    public static final String LABEL = "Instagram";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "IG"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "IG"; }

    // 现行版底栏五格：主页 / Reels / 私信 / 搜索 / 个人主页（纯图标）。
    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"主页", "Reels", "私信", "搜索", "个人主页"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 选中实心官方图标渐变色标（左下→右上）：黄/橙/粉红/紫/蓝紫。 */
    public static int[] selectedGradient() {
        return new int[]{0xFFFEDA75, 0xFFFA7E1E, 0xFFD62976, 0xFF962FBF, 0xFF4F5BD5};
    }

    /** 选中标签渐变与图标同色标（用户 2026-12-20 定）；真实头像照片不动。 */
    public static int[] selectedLabelGradient() { return selectedGradient(); }

    /** 单色强调色不声明：选中是渐变，accent 保持 0 免得把位图染成单色。 */
    public static int accent() { return 0; }

    /** 图标自绘（本家 Glyphs，不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 3, 4};
        if (count == 3) return new int[]{0, 3, 4};
        return new int[]{0, 1, 2, 3, 4};
    }

    /** 自绘图标顺序表·显式档：主页 / Reels / 私信 / 搜索 / 个人主页。 */
    public static int[] iconKinds(int count) {
        if (count >= 5) return new int[]{IG_HOME, IG_REELS, IG_DIRECT, IG_SEARCH, IG_PROFILE};
        if (count == 4) return new int[]{IG_HOME, IG_REELS, IG_SEARCH, IG_PROFILE};
        if (count == 3) return new int[]{IG_HOME, IG_SEARCH, IG_PROFILE};
        return new int[]{IG_HOME, IG_REELS, IG_DIRECT, IG_SEARCH, IG_PROFILE};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{IG_HOME, IG_REELS, IG_DIRECT, IG_SEARCH, IG_PROFILE}; }

    /** 本家同名不同图：私信=纸飞机、Reels=场记板（压过平台通用映射）。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        String s = label.toLowerCase();
        if (label.contains("个人") || s.contains("profile")) return IG_PROFILE;
        if (label.contains("主页") || s.contains("home")) return IG_HOME;
        if (s.contains("reels") || label.contains("短视频")) return IG_REELS;
        if (label.contains("私信") || label.contains("消息") || s.contains("direct") || s.contains("message")) return IG_DIRECT;
        if (label.contains("搜索") || label.contains("探索") || s.contains("search") || s.contains("explore")) return IG_SEARCH;
        return -1;
    }
}
