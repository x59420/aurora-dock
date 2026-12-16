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
    // Shorts 视频面是 SurfaceView，采样画 View 树画不进去，只会采到黑块：
    // Dock 上半透视频、下半灰板就是分层缝，黑带偶尔重现也是它。与 IG Reels 同法停采，
    // 玻璃半透明面直接叠真实视频。只停 Shorts 格，首页照常采样。
    public static boolean skipsBackdropInVideo() { return true; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return 1; }
    public static String[] videoTabNames() { return new String[]{"Shorts"}; }

    /** Shorts 直接全屏视频流：上滑收起成按钮（用户定范围）。 */
    public static int feedCollapseTab() { return 1; }
    public static String[] feedCollapseNames() { return new String[]{"Shorts"}; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return true; }
}
