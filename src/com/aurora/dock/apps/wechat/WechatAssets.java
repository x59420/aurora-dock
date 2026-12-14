package com.aurora.dock.apps.wechat;

import com.aurora.dock.apps.HostAdapter;

import com.aurora.dock.R;
import static com.aurora.dock.IconKind.*;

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
    public static String[] tabLabels() { return new String[]{"1", "2", "3", "4", "5"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -16268960; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /** 微信四格（聊天 / 通讯录 / 发现 / 我）—— 官方 SVG，用户明确要求不动。 */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return new int[]{R.drawable.ic_wx_chats_line, R.drawable.ic_wx_contacts_line, R.drawable.ic_wx_discover_line, R.drawable.ic_wx_me_line}; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return new int[]{R.drawable.ic_wx_chats_fill, R.drawable.ic_wx_contacts_fill, R.drawable.ic_wx_discover_fill, R.drawable.ic_wx_me_fill}; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        return new int[]{0, 1, 2, 3};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // Chats / Contacts / Discover / Me
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{WECHAT, CONTACTS, DISCOVER, PERSON}; }

    /** 文字→形状的能力位（0.2.5 从 HostIcons.byText 的包名分支改来）：这家的这几格与通用语义不同。 */
    public static boolean contactsIconIsBook() { return true; }
}
