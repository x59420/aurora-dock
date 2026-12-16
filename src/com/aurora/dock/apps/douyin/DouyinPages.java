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
    // 不整页停采（用户实证：分层只有刷到直播才有，普通视频采样正常）。
    // 普通视频走 DouyinSampler 的 SurfaceControl 通道照常采样折射；
    // 只有直播卡停采（DouyinBridge.liveActive 认「直播中/点击进入直播间」，
    // 经 backdropSuppressed 通道），玻璃直接叠真实画面，无拼接缝。
    public static boolean skipsBackdropInVideo() { return false; }
    public static boolean hidesInVideo() { return false; }
    public static int videoTabIndex() { return -1; }
    public static String[] videoTabNames() { return new String[0]; }

    // 视频流收起（用户 2026-12-16 决定，抖音加入六家逻辑）：朋友格是
    // 直接全屏视频流，下标认；首页下只有推荐/关注/同城/直播/热点频道
    // 是视频流，商城/精选/团购/经验不收——首页格不能整格认，靠
    // DouyinBridge 探针认顶部选中频道（onFeedCollapsePage）。
    public static int feedCollapseTab() { return 1; }
    public static String[] feedCollapseNames() { return new String[]{"朋友"}; }

    public static boolean splitPlus() { return false; }
    // 中间格就是官方「＋」：按 inline 纯＋格认（不参与选中、不写文字），
    // 图标走 DouyinGlyphs 官方双色宽形。
    public static boolean inlinePlus() { return true; }
    public static boolean noCenterPlusSlot() { return false; }
    public static boolean centerPlusAlways() { return true; }
    public static boolean clickFirst() { return false; }
}
