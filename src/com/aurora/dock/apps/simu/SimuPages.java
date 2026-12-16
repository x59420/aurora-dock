package com.aurora.dock.apps.simu;

/**
 * 丝目 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class SimuPages {

    private SimuPages() {}

    /**
     * 开门票与贴吧同病全扫：平台层只在这一位为真时才调 applyChrome，
     * 之前 false，applyChrome 覆写从未运行。开这一位是让以后自家页面规则
     * 能真正跑起来；当前 applyChrome 故意为空——noContentPull=true 本就不改宿主布局，窗口链拉伸从未生效过、不能带回。
     * 注意不能删掉那个空覆写：删了会落到 HostAdapter 默认实现，
     * 门票为 true 时默认实现会跑 GenericChrome，正是要避免的。
     */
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
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
