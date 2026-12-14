package com.aurora.dock.apps.xianyu;

/**
 * 闲鱼 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class XianyuPages {

    private XianyuPages() {}

    public static boolean hasLiquidTabRules() { return true; }
    public static boolean collapsesOnFullPage() { return false; }
    public static boolean coversBarHides() { return true; }
    public static boolean ignoresBarVisibility() { return false; }
    public static boolean backMeansPushed() { return false; }
    public static boolean sheetsHide() { return false; }
    public static boolean swapsInContent() { return false; }
    public static boolean pagedPushCounts() { return false; }
    public static boolean noContentSwap() { return false; }
    public static boolean stickyDisplay() { return false; }

    public static boolean isVideoHost() { return false; }
    public static boolean skipsBackdropInVideo() { return false; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return -1; }
    public static String[] videoTabNames() { return new String[0]; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return true; }
    public static boolean noCenterPlusSlot() { return false; }
    // 0.2.3：中间那颗是发布键，按几何无条件去找（跟贴吧同待遇；
    // 以前这条判据是平台层里一句 Hosts.XIANYU，现在归它自己）。
    public static boolean centerPlusAlways() { return true; }
    public static boolean clickFirst() { return false; }
}
