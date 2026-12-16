package com.aurora.dock.apps.tieba;

/**
 * 百度贴吧 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class TiebaPages {

    private TiebaPages() {}

    /**
     * 必须为 true：平台层 LiquidTabPort 只在这一位为真时才调 applyChrome，
     * 之前写 false，TiebaChrome（左下「管理」＋上抬）从写出来就从未运行过，
     * 真机上按钮一直没抬高。applyChrome 里只跑 TiebaChrome、不跑
     * GenericChrome（窗口链拉伸贴吧 0.1.76 已退出，会把 Dock 拽到手势条），
     * 所以开这一位不会把那条老路带回来。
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
    public static boolean noCenterPlusSlot() { return true; }
    public static boolean centerPlusAlways() { return true; }
    public static boolean clickFirst() { return false; }
}
