package com.hoverbar.app.apps.wechat;

import com.hoverbar.app.apps.HostAdapter;

import static com.hoverbar.app.apps.wechat.WechatIconKind.*;

/**
 * 微信 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 WechatPages，底色怎么清在 WechatSweep。
 */
public final class WechatAssets {

    public static final String PKG = "com.tencent.mm";
    public static final String LABEL = "微信";

    public static String category() { return HostAdapter.CAT_SOCIAL; }
    public static String sortKey() { return "WX"; }
    public static String desc() { return "原生四格"; }
    public static String shortName() { return "WX"; }

    public static int tabs() { return 4; }
    public static String[] tabLabels() { return new String[]{"微信", "通讯录", "发现", "我"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    /** 微信绿 #07C160（腾讯 WeUI 官方 --weui-BRAND-100 原值）：选中（实心）图标原图与文字同色。 */
    public static int accent() { return 0xFF07C160; }

    /** 选中（实心）四格标签统一微信绿，与实心图标同色；未选中不变。 */
    public static int selectedLabelColor() { return accent(); }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 微信四格（微信 / 通讯录 / 发现 / 我）—— iPhone Duo 适配版字形（用户 2026-12-15 点名，截图描摹）。 */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        return new int[]{0, 1, 2, 3};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        return new int[]{WX_CHAT, WX_CONTACTS, WX_DISCOVER, WX_ME};
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{WX_CHAT, WX_CONTACTS, WX_DISCOVER, WX_ME}; }

    /** 文字→形状的能力位（0.2.5 从 HostIcons.byText 的包名分支改来）：这家的这几格与通用语义不同。 */
    public static boolean contactsIconIsBook() { return true; }
}
