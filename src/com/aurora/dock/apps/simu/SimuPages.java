package com.aurora.dock.apps.simu;

/**
 * 丝目 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class SimuPages {

    private SimuPages() {}

    /**
     * 开门票与贴吧同病全扫：平台层只在这一位为真时才调 applyChrome。
     * applyChrome 走自家 SimuChrome（container 下边距抬到 Dock 上方），
     * 不能删覆写：删了会落到 HostAdapter 默认实现跑 GenericChrome。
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

    /** 整家深色（官方包 colors 实证），玻璃恒深色，不走字色平均猜测。 */
    public static boolean darkGlass() { return true; }

    public static boolean isVideoHost() { return false; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return -1; }
    public static String[] videoTabNames() { return new String[0]; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
