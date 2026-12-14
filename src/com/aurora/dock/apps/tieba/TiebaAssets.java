package com.aurora.dock.apps.tieba;

import com.aurora.dock.apps.HostAdapter;

import com.aurora.dock.R;
import static com.aurora.dock.IconKind.*;

/**
 * 百度贴吧 的「素材与文案」：包名、格数、标签、品牌色、设置页里的名字与描述。
 *
 * 只放数据，不放判据 —— 页面怎么判在 TiebaPages，底色怎么清在 TiebaSweep。
 */
public final class TiebaAssets {

    public static final String PKG = "com.baidu.tieba";
    public static final String LABEL = "百度贴吧";

    public static String category() { return HostAdapter.CAT_TOOL; }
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

    public static int accent() { return -8889857; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public static boolean selfDrawn() { return false; }
    public static boolean nativeFirst() { return false; }

    /**
     * 百度贴吧五格（首页 / 进吧 / 小卖部 / 消息 / 我的）—— 0.1.70 用户提供的一整套：
     * 1280×2772 深色截图逐像素提取、16 倍亚像素重采样、过点三次贝塞尔重建的保形曲线版。
     *
     * 线框态是纯黑（会被渲染层当成剪影着色：未点击跟玻璃内容色），
     * 实心态是贴吧紫 #7859FF —— 这一套按原色保留（见 GlassDockController 里贴吧的 keepColors）。
     */
    /** 线框数组（与实心同序）。 */
    public static int[] nativeIconLine() { return new int[]{R.drawable.ic_tieba_home_line, R.drawable.ic_tieba_bar_line, R.drawable.ic_tieba_shop_line, R.drawable.ic_tieba_msg_line, R.drawable.ic_tieba_me_line}; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public static int[] nativeIconFill() { return new int[]{R.drawable.ic_tieba_home_fill, R.drawable.ic_tieba_bar_fill, R.drawable.ic_tieba_shop_fill, R.drawable.ic_tieba_msg_fill, R.drawable.ic_tieba_me_fill}; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标。 */
    public static int[] nativeIconSlots(int count) {
        if (count >= 5) return new int[]{0, 1, 2, 3, 4};
        if (count == 4) return new int[]{0, 1, 3, 4};
        return new int[]{0, 3, 4};
    }

    /** 自绘图标顺序表·显式档（0.2.5 从 HostIcons.byHost 搬入）：null = 走 iconKindTable 比例兜底。 */
    public static int[] iconKinds(int count) {
        // 百度贴吧 0.1.49（用户点名）：首页 / 进吧 / 小卖部 / 消息 / 我的 —— 五格都不是＋。
        // 进吧是列表，小卖部是购物袋，中间那颗蓝＋不再占格。
        if (count == 5) return new int[]{HOME, LIST, BAG, CHAT, PERSON};
        if (count == 4) return new int[]{HOME, LIST, CHAT, PERSON};
        return null;
    }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射。 */
    public static int[] iconKindTable() { return new int[]{HOME, LIST, BAG, CHAT, PERSON}; }

}
