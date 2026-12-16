package com.aurora.dock.apps.github;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * GitHub 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 整屏 Compose 宿主：底栏不是 View，走平台虚拟底栏（语义树定位 + 玻璃自绘导航）。
 * 文案以语义树读到的真实标签为准，这里是兜底表。
 */
public final class GithubAssets {

    public static final String PKG = "com.github.android";
    public static final String LABEL = "GitHub";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "GH"; }
    public static String desc() { return "Compose 虚拟底栏"; }
    public static String shortName() { return "GH"; }

    // 2026-12-15 真机截图定版：主页 / Inbox / 探索 / Copilot（带文字）。
    public static int tabs() { return 4; }
    public static String[] tabLabels() { return new String[]{"主页", "Inbox", "探索", "Copilot"}; }

    public static int forcedTabs() { return 4; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0xFF2F81F7; }

    /** 图标自绘（Compose 宿主没有原生 drawable 可取）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    public static int[] nativeIconLine() { return null; }
    public static int[] nativeIconFill() { return null; }
    public static int[] nativeIconSlots(int count) { return null; }

    /** 房子 / 收件托盘 / 望远镜（探索）/ 机器人（Copilot）。 */
    public static int[] iconKinds(int count) {
        return new int[]{GH_HOME, GH_INBOX, GH_EXPLORE, GH_COPILOT};
    }

    public static int[] iconKindTable() {
        return new int[]{GH_HOME, GH_INBOX, GH_EXPLORE, GH_COPILOT};
    }

    /** 本家同名不同图：探索=望远镜（不是通用罗盘）；四格标签全部认回本家字形。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        if (label.contains("主页") || label.equalsIgnoreCase("home")) return GH_HOME;
        if (label.equalsIgnoreCase("inbox") || label.contains("收件")) return GH_INBOX;
        if (label.contains("探索") || label.equalsIgnoreCase("explore")) return GH_EXPLORE;
        if (label.equalsIgnoreCase("copilot")) return GH_COPILOT;
        return -1;
    }
}
