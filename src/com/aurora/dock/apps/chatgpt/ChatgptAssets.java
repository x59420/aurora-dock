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

    public static int tabs() { return 3; }
    public static String[] tabLabels() { return new String[]{"对话", "探索", "我的"}; }

    public static int forcedTabs() { return 3; }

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
        return new int[]{CHAT, DISCOVER, PERSON};
    }

    public static int[] iconKindTable() {
        return new int[]{CHAT, DISCOVER, PERSON};
    }
}
