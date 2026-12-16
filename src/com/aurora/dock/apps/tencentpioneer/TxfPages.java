package com.aurora.dock.apps.tencentpioneer;

/**
 * 腾讯先锋 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class TxfPages {

    private TxfPages() {}

    public static boolean hasLiquidTabRules() { return false; }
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
    /** 中间格固定是黑圆绿＋发布键（原生标签会误读成「社群」，靠固定结构认，不靠读）。 */
    public static boolean inlinePlus() { return true; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return true; }
    public static boolean clickFirst() { return false; }
}
