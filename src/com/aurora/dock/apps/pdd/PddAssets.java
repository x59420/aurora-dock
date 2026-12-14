package com.aurora.dock.apps.pdd;

import com.aurora.dock.apps.HostAdapter;

import com.aurora.dock.R;
import static com.aurora.dock.IconKind.*;

/**
 * 拼多多 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 PddPages，底色怎么清在 PddSweep。
 */
public final class PddAssets {

    public static final String PKG = "com.xunmeng.pinduoduo";
    public static final String LABEL = "拼多多";

    public static String category() { return HostAdapter.CAT_SHOP; }
    public static String sortKey() { return "PDD"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "PDD"; }

    public static int tabs() { return 5; }
    public static String[] tabLabels() { return new String[]{"首页", "多多视频", "点我领券", "聊天", "个人中心"}; }

    /** 结构固定：读出来的格子少了按这个数画（0 = 不强制）。 */
    public static int forcedTabs() { return 0; }

    /** 底栏顺序写死；null = 按读到的真实文字。 */
    public static String[] splitLabels() { return null; }
    public static String[] fixedLabels() { return null; }

    public static int accent() { return -2085340; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return true; }
    public static boolean nativeFirst() { return false; }

    /**
     * 拼多多：首页 / 多多视频 / 点我领券 / 聊天 / 个人中心。
     * 首页、聊天、个人中心是官方包里那颗（res/x/bu* 一组，normal / selected 各一份）；
     * 多多视频与领券在包里是服务端下发的贴图，按底栏实拍重绘成同一套规范。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return new int[]{R.drawable.ic_pdd_home_line, R.drawable.ic_tvplay_line, R.drawable.ic_ticket_line, R.drawable.ic_pdd_chat_line, R.drawable.ic_pdd_mine_line}; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return new int[]{R.drawable.ic_pdd_home_fill, R.drawable.ic_tvplay_fill, R.drawable.ic_ticket_fill, R.drawable.ic_pdd_chat_fill, R.drawable.ic_pdd_mine_fill}; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 2, 4};
        return new int[]{0, 2, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 首页 / 多多视频 / 聊天 / 领券 / 个人中心
        if (count >= 5) return new int[]{HOME, VIDEO, CHAT, TICKET, PERSON};
        if (count == 4) return new int[]{HOME, VIDEO, CHAT, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, VIDEO, CHAT, TICKET, PERSON}; }

}
