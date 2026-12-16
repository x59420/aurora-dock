package com.aurora.dock.apps.kuaishou;

/**
 * 快手 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class KuaishouPages {

    private KuaishouPages() {}

    public static boolean hasLiquidTabRules() { return true; }
    public static boolean collapsesOnFullPage() { return false; }
    public static boolean coversBarHides() { return true; }
    public static boolean ignoresBarVisibility() { return false; }
    public static boolean backMeansPushed() { return true; }
    public static boolean sheetsHide() { return true; }
    public static boolean swapsInContent() { return true; }
    public static boolean pagedPushCounts() { return false; }
    public static boolean noContentSwap() { return false; }
    public static boolean stickyDisplay() { return false; }

    public static boolean isVideoHost() { return true; }
    public static boolean skipsBackdropInVideo() { return true; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return -1; }
    public static String[] videoTabNames() { return new String[0]; }

    /** 精选直接全屏视频流：上滑收起成按钮（用户 2026-12-16 决定，同抖音/六家逻辑）。
     *  显示格序 首页/精选/消息/我（＋独立），精选下标 1；选中靠标签颜色探针
     *  （KuaishouChrome.probeSelected）落 shownSelected，平台下标判定走它。 */
    public static int feedCollapseTab() { return 1; }
    public static String[] feedCollapseNames() { return new String[]{"精选"}; }

    public static boolean splitPlus() { return true; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
