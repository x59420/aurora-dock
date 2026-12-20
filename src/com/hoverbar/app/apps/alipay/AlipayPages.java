package com.hoverbar.app.apps.alipay;

/**
 * 支付宝 的「页面判据」：什么时候该收、视频页怎么认、点击怎么派发。
 *
 * 全是纯判断，不改宿主一个像素。
 */
public final class AlipayPages {

    private AlipayPages() {}

    /**
     * 开门票与贴吧同病全扫：平台层只在这一位为真时才调 applyChrome，
     * 之前 false，applyChrome 覆写从未运行。开这一位是让以后自家页面规则
     * 能真正跑起来；当前 applyChrome 故意为空——noContentPull=true 本就不改宿主布局，窗口链拉伸从未生效过、不能带回。
     * 注意不能删掉那个空覆写：删了会落到 HostAdapter 默认实现，
     * 门票为 true 时默认实现曾会跑共用窗口链拉伸，正是要避免的（现默认已空）。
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
    public static boolean hidesInVideo() { return false; }
    /**
     * 中间格（下标 2）是短视频流（直接全屏视频界面），视频采样/收起都认这一格。
     * 现行版本这一格叫「视频」，老版本叫「生活」（用户 2026-12-17 指正），
     * 名字判据两个都认，下标不变。
     */
    public static int videoTabIndex() { return 2; }
    public static String[] videoTabNames() { return new String[]{"视频", "生活"}; }

    /**
     * 视频界面收起逻辑（与 Reels/Shorts/逛逛同套）：视频流上滑翻页
     * Dock 收成左下角按钮，回滑/点按钮/切 tab 展开。
     */
    public static int feedCollapseTab() { return 2; }
    public static String[] feedCollapseNames() { return new String[]{"视频", "生活"}; }

    /**
     * 假底栏拒绝（日志 2026-12-17 01:11 实证）：首页信息流的
     * com.alipay.mobile.tabhomefeeds.multitab.ui.MultiTabBarLayout
     * （3 格、1280x178 @0,2210）类名含 tabbar 被平台优先认成底栏，
     * 真五格 TabWidget（1280x176 @0,2531）被在线接管顶掉，玻璃随后
     * 跟着信息流那条假栏满屏跑、底色清扫也全打在错的那一条上。
     * 真底栏只有 TabWidget 这一支，信息流多标签条一律跳过。
     */
    public static boolean rejectBarCandidate(android.view.ViewGroup candidate) {
        if (candidate == null) return false;
        String cn = candidate.getClass().getName();
        return cn.contains("tabhomefeeds") || cn.contains("MultiTabBarLayout");
    }

    public static boolean splitPlus() { return false; }
    public static boolean inlinePlus() { return false; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return false; }
    public static boolean clickFirst() { return false; }
}
