package com.hoverbar.app.apps.fanqie;

/**
 * 番茄小说 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class FanqiePages {

    private FanqiePages() {}

    public static boolean hasLiquidTabRules() { return true; }
    public static boolean collapsesOnFullPage() { return false; }
    // 内容已铺到 Dock 后面（铺底设计），底栏带采样摸到整页内容是
    // 正常态，「被整页盖住」判据对本家结构性误判（点 tab 新页铺满
    // 就收 Dock），关掉；二级页靠另一 Activity/几何/manage 判据收。
    public static boolean coversBarHides() { return false; }
    public static boolean ignoresBarVisibility() { return false; }
    public static boolean backMeansPushed() { return false; }
    public static boolean sheetsHide() { return false; }
    public static boolean swapsInContent() { return false; }
    public static boolean pagedPushCounts() { return false; }
    public static boolean noContentSwap() { return false; }
    public static boolean stickyDisplay() { return false; }

    public static boolean isVideoHost() { return false; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return -1; }
    public static String[] videoTabNames() { return new String[0]; }

    /** 短剧直接全屏视频流：上滑收起成按钮（用户定范围）。
     *  实际五格 书城/短剧/赚钱/书架/我的，短剧下标 1——写 2 会落到
     *  赚钱格，探针判否后平台下标兜底又把赚钱认成视频流。 */
    public static int feedCollapseTab() { return 1; }
    public static String[] feedCollapseNames() { return new String[]{"短剧"}; }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
