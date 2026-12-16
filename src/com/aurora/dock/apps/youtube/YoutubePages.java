package com.aurora.dock.apps.youtube;

/**
 * YouTube 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class YoutubePages {

    private YoutubePages() {}

    public static boolean hasLiquidTabRules() { return true; }
    public static boolean collapsesOnFullPage() { return true; }
    public static boolean coversBarHides() { return true; }
    public static boolean ignoresBarVisibility() { return false; }
    public static boolean backMeansPushed() { return true; }
    public static boolean sheetsHide() { return true; }
    public static boolean swapsInContent() { return true; }
    public static boolean pagedPushCounts() { return true; }
    public static boolean noContentSwap() { return false; }
    public static boolean stickyDisplay() { return false; }

    public static boolean isVideoHost() { return false; }
    public static boolean skipsBackdropInVideo() { return false; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return -1; }
    public static String[] videoTabNames() { return new String[0]; }

    /** Shorts 直接全屏视频流：上滑收起成按钮（用户定范围）。 */
    public static int feedCollapseTab() { return 1; }
    public static String[] feedCollapseNames() { return new String[]{"Shorts"}; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return true; }
}
