package com.aurora.dock.apps.chatgpt;

import com.aurora.dock.apps.HostAdapter;

import static com.aurora.dock.IconKind.*;

/**
 * ChatGPT 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 整屏 Compose 宿主：底栏不是 View，走平台虚拟底栏（语义树定位 + 玻璃自绘导航）。
 * 文案以语义树读到的真实标签为准，这里是兜底表。
 */
public final class ChatgptAssets {

    public static final String PKG = "com.openai.chatgpt";
    public static final String LABEL = "ChatGPT";

    public static String category() { return HostAdapter.CAT_TOOL; }
    public static String sortKey() { return "CG"; }
    public static String desc() { return "Compose 虚拟底栏"; }
    public static String shortName() { return "CG"; }

    // 2026-12-15 真机截图定版：纯图标四格 首页（房子）/Dots（云朵）/图片（照片）/探索（四圆圈）。
    // 中间格可被用户固定替换（项目/图片/Codex 等），格数与构成以探测实际读到的为准。
    public static int tabs() { return 4; }
    public static String[] tabLabels() { return new String[]{"首页", "Dots", "图片", "探索"}; }

    public static int forcedTabs() { return 4; }

    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return 0xFF10A37F; }

    /** 图标自绘（Compose 宿主没有原生 drawable 可取）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    public static int[] nativeIconLine() { return null; }
    public static int[] nativeIconFill() { return null; }
    public static int[] nativeIconSlots(int count) { return null; }

    public static int[] iconKinds(int count) {
        return new int[]{CG_HOME, CG_DOTS, CG_PHOTO, CG_GRID};
    }

    public static int[] iconKindTable() {
        return new int[]{CG_HOME, CG_DOTS, CG_PHOTO, CG_GRID};
    }

    /** 本家同名不同图：探索=四圆圈（不是通用罗盘）；可固定工具按名认。 */
    public static int iconKindForLabel(String label) {
        if (label == null) return -1;
        String s = label.trim();
        if (s.contains("首页") || s.contains("主页") || s.equalsIgnoreCase("home")) return CG_HOME;
        if (s.contains("云朵") || s.equalsIgnoreCase("dots")) return CG_DOTS;
        if (s.contains("探索") || s.equalsIgnoreCase("explore") || s.equalsIgnoreCase("more")) {
            return CG_GRID;
        }
        if (s.contains("图片") || s.equalsIgnoreCase("images")) return CG_PHOTO;
        if (s.contains("项目") || s.equalsIgnoreCase("projects")) return CG_FOLDER;
        if (s.equalsIgnoreCase("codex")) return CG_CODEX;
        return -1;
    }
}
