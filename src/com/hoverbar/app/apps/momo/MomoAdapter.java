package com.hoverbar.app.apps.momo;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 陌陌（com.immomo.momo）的适配入口。
 *
 * 只做组装：身份 / 结构来自 MomoAssets，页面判据在 MomoPages，底色与让位在 MomoSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class MomoAdapter extends HostAdapter {
    private static final MomoHostPolicy POLICY = new MomoHostPolicy() { };
    public MomoHostPolicy policy() { return POLICY; }
    public MomoSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return MomoAssets.PKG; }
    /** 图标尺寸兜底规格（官方包 design_bottom_navigation_icon_size=24dp）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return MomoAssets.LABEL; }
    @Override public String category() { return MomoAssets.category(); }
    @Override public String sortKey() { return MomoAssets.sortKey(); }
    @Override public String desc() { return MomoAssets.desc(); }
    @Override public String shortName() { return MomoAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return MomoAssets.tabs(); }
    @Override public String[] tabLabels() { return MomoAssets.tabLabels(); }
    @Override public int forcedTabs() { return MomoAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return MomoAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return MomoAssets.fixedLabels(); }
    @Override public int accent() { return MomoAssets.accent(); }
    @Override public boolean selfDrawn() { return MomoAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return MomoAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return MomoAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return MomoAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return MomoAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return MomoAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return MomoAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return MomoPages.splitPlus(); }
    @Override public boolean inlinePlus() { return MomoPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return MomoPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return MomoPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return MomoPages.clickFirst(); }
    @Override public boolean keepsIconFill() { return true; }
    @Override public boolean iconBounce() { return true; }
    /** 直播页采样延迟：泵只在 200ms 轮询 tick 里跑时玻璃背景只有 5fps，
     *  自驱 40ms 一泵（同拼多多视频页路子，pump 自带节流+变化检测）。 */
    @Override public boolean fastBackdropPump() { return true; }

    private static final com.hoverbar.app.apps.momo.MomoSurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.momo.MomoSurfaceVideoSampler("陌陌");

    /** 直播面抓帧采样：此前只有快泵画树，SurfaceView 直播面画不进
     *  backdrop，玻璃只能回退。声明采样器真抓帧（同其它视频宿主）。 */

    public com.hoverbar.app.apps.momo.MomoVideoSampler videoSampler() { return SAMPLER; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return MomoPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return MomoPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return MomoPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return MomoPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return MomoPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return MomoPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return MomoPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return MomoPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return MomoPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return MomoPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return MomoPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return MomoPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return MomoPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return MomoPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return MomoSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return MomoSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return MomoSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return MomoSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return MomoSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return MomoSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return MomoSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return MomoSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        MomoWindowChain.apply(act, bar);
        // 右下角悬浮按钮被 Dock 盖住：上抬到 Dock 上方（用户决定）。
        MomoChrome.apply(act, bar, origBarH);
    }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { MomoSelfMask.installBgWriteHook(cl); }

}
