package com.hoverbar.app.apps.tieba;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.tieba.TiebaIconKind.*;

/**
 * 百度贴吧 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 TiebaPages，底色怎么清在 TiebaSweep。
 */
public final class TiebaAssets {

    public static final String PKG = "com.baidu.tieba";
    public static final String LABEL = "百度贴吧";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "BDTB"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "TIEBA"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "进吧", "小卖部", "消息", "我的"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return new String[]{"首页", "进吧", "小卖部", "消息", "我的"}; }

    /** 贴吧蓝紫 #4070FF（官方包 22.15.5.0 主色 color_bg_primary/color_text_primary 原值；此前 #7559FF 是包内 AI 紫 ai_color_*，非贴吧主色，用户 01:28 觉不对已纠正）：选中（实心）图标原图与文字同色。 */
    public static int accent() { return 0xFF4070FF; }

    /** 选中（实心）五格标签统一贴吧紫，与实心图标同色；未选中不变。 */
    public static int selectedLabelColor() { return accent(); }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /**
     * 百度贴吧五格（首页 / 进吧 / 小卖部 / 消息 / 我的）—— 0.1.70 用户提供的一整套：
     * 1280×2772 深色截图逐像素提取、16 倍亚像素重采样、过点三次贝塞尔重建的保形曲线版。
     *
     * 两态位图都是黑剪影、交给渲染层着色：未选中跟玻璃内容色，
     * 选中态源图已改贴吧紫 #4070FF（用户 2026-12-20），与选中文字同色。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 3, 4};
        return new int[]{0, 3, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        if (count >= 5) return new int[]{TI_HOME, TI_BAR, TI_SHOP, TI_MSG, TI_ME};
        if (count == 4) return new int[]{TI_HOME, TI_BAR, TI_MSG, TI_ME};
        return new int[]{TI_HOME, TI_MSG, TI_ME};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{TI_HOME, TI_BAR, TI_SHOP, TI_MSG, TI_ME}; }

}
