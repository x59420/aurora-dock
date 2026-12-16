package com.aurora.dock.apps.taobao;

/**
 * 淘宝 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class TaobaoPages {

    private TaobaoPages() {}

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
    public static boolean hidesInVideo() { return true; }
    public static int videoTabIndex() { return 1; }
    public static String[] videoTabNames() { return new String[]{"视频", "逛逛"}; }

    /** 淘宝逛逛/视频直接全屏视频流：上滑收起成按钮（用户定范围）。 */
    public static int feedCollapseTab() { return 1; }
    public static String[] feedCollapseNames() { return new String[]{"逛逛", "视频"}; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
