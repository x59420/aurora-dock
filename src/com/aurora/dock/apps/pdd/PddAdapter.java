package com.aurora.dock.apps.pdd;

import com.aurora.dock.apps.HostAdapter;
import com.aurora.dock.apps.HostPolicy;

/**
 * 拼多多（com.xunmeng.pinduoduo）的适配入口。
 *
 * 只做组装：身份 / 结构来自 PddAssets，页面判据在 PddPages，底色与让位在 PddSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class PddAdapter extends HostAdapter {

    /** 拼多多的渲染 / 让位脾气全在 PddPolicy 里，别家不受影响。 */
    @Override public HostPolicy policy() { return POLICY; }

    private static final HostPolicy POLICY = new PddPolicy();

    @Override public String pkg() { return PddAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return PddAssets.LABEL; }
    @Override public String category() { return PddAssets.category(); }
    @Override public String sortKey() { return PddAssets.sortKey(); }
    @Override public String desc() { return PddAssets.desc(); }
    @Override public String shortName() { return PddAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return PddAssets.tabs(); }
    @Override public String[] tabLabels() { return PddAssets.tabLabels(); }
    @Override public int forcedTabs() { return PddAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return PddAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return PddAssets.fixedLabels(); }
    @Override public int accent() { return PddAssets.accent(); }
    @Override public boolean selfDrawn() { return PddAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return PddAssets.nativeFirst(); }
    @Override public boolean onFrozenPage(com.aurora.dock.GlassDockController.Holder h) { return PddDock.onCouponPage(h); }
    @Override public boolean takeOverBand(android.app.Activity act, com.aurora.dock.GlassDockController.Holder h) { PddDock.takeOverBand(act, h); return true; }
    @Override public boolean stripGuardEveryFrame() { return true; }
    @Override public int bandSweepTickMod() { return 3; }
    @Override public boolean navBarLightOnly() { return true; }
    @Override public void contentInset(android.app.Activity act, com.aurora.dock.GlassDockController.Holder h) { PddDock.contentInset(act, h); }
    @Override public boolean onPromoPage(com.aurora.dock.GlassDockController.Holder h) { return PddDock.isPromoPage(h); }
    @Override public int[] nativeIconLine() { return PddAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return PddAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return PddAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return PddAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return PddAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return PddPages.splitPlus(); }
    @Override public boolean inlinePlus() { return PddPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return PddPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return PddPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return PddPages.clickFirst(); }
    /** 0.2.3：原生底栏的下内边距不能动（图标位置是抓来的）。 */
    @Override public boolean keepsBarPadding() { return true; }
    /** 0.2.3：RN(Yoga) 渲染，布局一动就重排 —— 不走回收占位 / 扫底栏带。 */
    @Override public boolean layoutSensitive() { return true; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return PddPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return PddPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return PddPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return PddPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return PddPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return PddPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return PddPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return PddPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return PddPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return PddPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return PddPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return PddPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return PddPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return PddPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return PddPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return PddPages.feedCollapseNames(); }
    /** 视频区保留原生：不抬控件、不去底色、不延伸（用户 2026-12-17 定）。 */
    @Override public boolean videoPageKeepNative() { return true; }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return PddSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return PddSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return PddSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return PddSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return PddSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return PddSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return PddSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return PddSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1：从平台层的字符串分派搬回来）----
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        PddChrome.apply(act, bar, origBarH);
    }

    private static final com.aurora.dock.SurfaceVideoSampler SAMPLER =
            new com.aurora.dock.SurfaceVideoSampler("拼多多");

    /** 视频面抓帧采样（SurfaceControl→PixelCopy→TextureView）：真视频帧进
     *  backdrop 合成，玻璃照常模糊，不停采、不出黑块分层。 */
    @Override
    public com.aurora.dock.VideoSampler videoSampler() { return SAMPLER; }

    /** 多多视频/点我领券采样自驱 40ms 快泵（policy 门只开这两页）：
     *  只靠 200ms tick 泵，玻璃背景 5fps 还叠异步旧帧，用户报采样延迟。 */
    @Override public boolean fastBackdropPump() { return true; }
}
