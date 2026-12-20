package com.hoverbar.app.apps.jd;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 京东（com.jingdong.app.mall）的适配入口。
 *
 * 只做组装：身份 / 结构来自 JdAssets，页面判据在 JdPages，底色与让位在 JdSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class JdAdapter extends HostAdapter {
    private static final JdHostPolicy POLICY = new JdHostPolicy() { };
    public JdHostPolicy policy() { return POLICY; }
    public JdSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return JdAssets.PKG; }
    /** 图标尺寸兜底规格（官方 dimen 图标区含文字，图标本体按 24dp 兜底，运行时探测为准）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return JdAssets.LABEL; }
    @Override public String category() { return JdAssets.category(); }
    @Override public String sortKey() { return JdAssets.sortKey(); }
    @Override public String desc() { return JdAssets.desc(); }
    @Override public String shortName() { return JdAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return JdAssets.tabs(); }
    @Override public String[] tabLabels() { return JdAssets.tabLabels(); }
    @Override public int forcedTabs() { return JdAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return JdAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return JdAssets.fixedLabels(); }
    @Override public int accent() { return JdAssets.accent(); }
    @Override public boolean selfDrawn() { return JdAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return JdAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return JdAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return JdAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return JdAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return JdAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return JdAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return JdPages.splitPlus(); }
    @Override public boolean inlinePlus() { return JdPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return JdPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return JdPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return JdPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return JdPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return JdPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return JdPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return JdPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return JdPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return JdPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return JdPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return JdPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return JdPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return JdPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return JdPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return JdPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return JdPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return JdPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return JdPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return JdPages.feedCollapseNames(); }
    /** 视频区保留原生：不抬控件、不去底色、不延伸（用户 2026-12-17 定）。 */
    @Override public boolean videoPageKeepNative() { return true; }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return JdSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return JdSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return JdSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return JdSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return JdSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return JdSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return JdSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return JdSweep.legacyLayout(); }

    // ---- 页面规则 ----
    // 只跑自家的 JdChrome（购物车结算栏固定上抬 Dock 上方 4dp）。
    // 共用窗口链拉伸从未在京东生效（门票一直 false），不带回；
    // hasLiquidTabRules 必须为 true 平台层才会调到这里。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        JdChrome.apply(act, bar, origBarH);
    }

    /** 选中格自认（标签色，返回声明五格序号）：原生只读出 3 格，
     *  isSelected 递归扫描会误命中消息格，探针优先。 */
    @Override
    public int selectedTabProbe(android.app.Activity act, android.view.ViewGroup bar,
                                java.util.List<android.view.View> tabs) {
        return JdChrome.probeSelected(bar);
    }

    private static final com.hoverbar.app.apps.jd.JdSurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.jd.JdSurfaceVideoSampler("京东");

    /** 视频面抓帧采样（SurfaceControl→PixelCopy→TextureView）：真视频帧进
     *  backdrop 合成，玻璃照常模糊，不停采、不出黑块分层。 */

    public com.hoverbar.app.apps.jd.JdVideoSampler videoSampler() { return SAMPLER; }

    /** 采样延迟统一修（用户 2026-12-17）：抓帧位图自驱 40ms 一泵，
     *  不等 200ms 轮询 tick（5fps + 一帧异步旧帧就是慢半拍）。 */
    @Override public boolean fastBackdropPump() { return true; }
}
