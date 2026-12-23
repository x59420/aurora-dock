package com.hoverbar.app.apps.alipay;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 支付宝（com.eg.android.AlipayGphone）的适配入口。
 *
 * 只做组装：身份 / 结构来自 AlipayAssets，页面判据在 AlipayPages，底色与让位在 AlipaySweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class AlipayAdapter extends HostAdapter {
    private static final AlipayHostPolicy POLICY = new AlipayHostPolicy() { };
    public AlipayHostPolicy policy() { return POLICY; }
    public AlipaySideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return AlipayAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return AlipayAssets.LABEL; }
    @Override public String category() { return AlipayAssets.category(); }
    @Override public String sortKey() { return AlipayAssets.sortKey(); }
    @Override public String desc() { return AlipayAssets.desc(); }
    @Override public String shortName() { return AlipayAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return AlipayAssets.tabs(); }
    @Override public String[] tabLabels() { return AlipayAssets.tabLabels(); }
    @Override public int forcedTabs() { return AlipayAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return AlipayAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return AlipayAssets.fixedLabels(); }
    @Override public int accent() { return AlipayAssets.accent(); }
    @Override public boolean selfDrawn() { return AlipayAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return AlipayAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return AlipayAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return AlipayAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return AlipayAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return AlipayAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return AlipayAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return AlipayPages.splitPlus(); }
    @Override public boolean inlinePlus() { return AlipayPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return AlipayPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return AlipayPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return AlipayPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return AlipayPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return AlipayPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return AlipayPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return AlipayPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return AlipayPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return AlipayPages.sheetsHide(); }
    @Override public int feedCollapseTab() { return AlipayPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return AlipayPages.feedCollapseNames(); }
    /** 视频区保留原生：不抬控件、不去底色、不延伸（用户 2026-12-17 定）。 */
    @Override public boolean videoPageKeepNative() { return true; }
    @Override public boolean rejectBarCandidate(android.view.ViewGroup candidate) {
        return AlipayPages.rejectBarCandidate(candidate);
    }
    @Override public boolean swapsInContent() { return AlipayPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return AlipayPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return AlipayPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return AlipayPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return AlipayPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return AlipayPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return AlipayPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return AlipayPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return AlipaySweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return AlipaySweep.forceBandClear(); }
    @Override public boolean stripGuard() { return AlipaySweep.stripGuard(); }
    @Override public boolean bandColorFix() { return AlipaySweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return AlipaySweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return AlipaySweep.minimalSweep(); }
    @Override public boolean noContentPull() { return AlipaySweep.noContentPull(); }
    @Override public boolean legacyLayout() { return AlipaySweep.legacyLayout(); }

    /** 标签 11sp：原生字小，恒 12sp 看着大（用户 2026-12-17）。 */
    @Override public float labelTextSizeSp() { return 11f; }
    /** bandFill 声明保留，但 noContentPull=true 时平台 growContentToBottom
     *  在 !noContentPull 分支内够不着；死高度补屏底由 AlipayChrome 自家
     *  expand 链做（不翻 noContentPull，避免平台 pull/bleed 叠加）。 */
    @Override public boolean bandFill() { return true; }
    /** 导航 inset 归零在 AlipayChrome 落地（窗口短导航条那截）。 */
    @Override public boolean zeroNavInset() { return true; }
    /** 壳层切 tab 重建，逐帧守卫每帧扫不隔帧（同拼多多口径）。 */
    @Override public boolean stripGuardEveryFrame() { return true; }

    // ---- 页面规则 ----
    // 自家规则在 AlipayChrome（壳层预登记守卫 + 导航 inset 归零 +
    // 自家 expand 内容链真铺屏底）；保留覆写走自家规则（默认实现
    // 现已为空，窗口链拉伸从未生效过、不能带回）。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        AlipayChrome.apply(act, bar, origBarH);
    }

    /** 视频格保留原生门控转发（expand 停并还原，见 AlipayChrome）。 */
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar,
                            int origBarH, boolean keepNativeVideo) {
        AlipayChrome.apply(act, bar, origBarH, keepNativeVideo);
    }

    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar,
                            int origBarH, boolean keepNativeVideo, boolean force) {
        AlipayChrome.apply(act, bar, origBarH, keepNativeVideo, force);
    }

    private static final com.hoverbar.app.apps.alipay.AlipaySurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.alipay.AlipaySurfaceVideoSampler("支付宝");

    /** 视频格抓帧采样（SurfaceControl→PixelCopy→TextureView）：此前没声明
     *  采样器，视频面进不了 backdrop 合成。采样延迟统一修（用户
     *  2026-12-17）：位图自驱 40ms 一泵，不等 200ms 轮询 tick。 */

    public com.hoverbar.app.apps.alipay.AlipayVideoSampler videoSampler() { return SAMPLER; }
    @Override public boolean fastBackdropPump() { return true; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { AlipaySelfMask.installBgWriteHook(cl); }

}
