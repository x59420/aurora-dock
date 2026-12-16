package com.aurora.dock.apps.instagram;

/**
 * Instagram 的「页面判据」：什么时候该收、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。真实底栏宿主，判据按同类信息流应用（小红书）起步，
 * 真机验证后在本文件内调整，不碰平台层。
 */
public final class InstagramPages {

    private InstagramPages() {}

    /** 走 LiquidTab 移植维护路：applyChrome 每轮被调用，IG 内容链延伸靠它维护。 */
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
    /** Reels 是整屏视频面，内容树采回来是黑块，玻璃会变灰板：这一格停采。 */
    public static boolean skipsBackdropInVideo() { return true; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return 1; }
    public static String[] videoTabNames() { return new String[]{"Reels"}; }

    /** Reels 直接全屏视频流：上滑收起成按钮（用户定范围）。 */
    public static int feedCollapseTab() { return 1; }
    public static String[] feedCollapseNames() { return new String[]{"Reels"}; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return true; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
