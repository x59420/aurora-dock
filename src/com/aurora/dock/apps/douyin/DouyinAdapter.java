package com.aurora.dock.apps.douyin;

import com.aurora.dock.apps.HostAdapter;

/**
 * 抖音（com.ss.android.ugc.aweme）的适配入口。
 *
 * 只做组装：身份 / 结构来自 DouyinAssets，页面判据在 DouyinPages，底色与让位在 DouyinSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class DouyinAdapter extends HostAdapter {

    @Override public String pkg() { return DouyinAssets.PKG; }
    @Override public String label() { return DouyinAssets.LABEL; }
    @Override public String category() { return DouyinAssets.category(); }
    @Override public String sortKey() { return DouyinAssets.sortKey(); }
    @Override public String desc() { return DouyinAssets.desc(); }
    @Override public String shortName() { return DouyinAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return DouyinAssets.tabs(); }
    @Override public String[] tabLabels() { return DouyinAssets.tabLabels(); }
    @Override public int forcedTabs() { return DouyinAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return DouyinAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return DouyinAssets.fixedLabels(); }
    @Override public int accent() { return DouyinAssets.accent(); }
    @Override public boolean selfDrawn() { return DouyinAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return DouyinAssets.nativeFirst(); }
    @Override public boolean splitPlus() { return DouyinPages.splitPlus(); }
    @Override public boolean inlinePlus() { return DouyinPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return DouyinPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return DouyinPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return DouyinPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return DouyinPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return DouyinPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return DouyinPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return DouyinPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return DouyinPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return DouyinPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return DouyinPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return DouyinPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return DouyinPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return DouyinPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return DouyinPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return DouyinPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return DouyinPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return DouyinPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return DouyinPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return DouyinSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return DouyinSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return DouyinSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return DouyinSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return DouyinSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return DouyinSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return DouyinSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return DouyinSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return DouyinSweep.needsVirtual(); }
}
