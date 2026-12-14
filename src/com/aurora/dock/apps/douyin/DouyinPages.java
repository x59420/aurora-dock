package com.aurora.dock.apps.douyin;

/**
 * 抖音 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class DouyinPages {

    private DouyinPages() {}

    public static boolean hasLiquidTabRules() { return true; }
    public static boolean collapsesOnFullPage() { return false; }
    public static boolean coversBarHides() { return false; }
    public static boolean ignoresBarVisibility() { return false; }
    public static boolean backMeansPushed() { return false; }
    public static boolean sheetsHide() { return false; }
    public static boolean swapsInContent() { return false; }
    public static boolean pagedPushCounts() { return false; }
    public static boolean noContentSwap() { return false; }
    public static boolean stickyDisplay() { return false; }

    public static boolean isVideoHost() { return true; }
    // 0.2.7：不再整页关背景。以前非静态 tab 一律 videoPage=true → 背景全关，
    // 首页各频道（商城/团购/直播/精选/经验）玻璃里没有任何像素，底色问题被放大。
    // 照 LiquidTab 原版：视频页照常采样（SurfaceControl 通道，见 DouyinSampler），
    // 只有商城页停视频采样（videoSamplingBlocked），普通内容捕获不停。
    public static boolean skipsBackdropInVideo() { return false; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return -1; }
    public static String[] videoTabNames() { return new String[0]; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return true; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
