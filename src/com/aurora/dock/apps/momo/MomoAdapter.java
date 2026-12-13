package com.aurora.dock.apps.momo;

import com.aurora.dock.apps.HostAdapter;

/**
 * 陌陌（com.immomo.momo）的适配入口。
 *
 * 只做组装：身份 / 结构来自 MomoAssets，页面判据在 MomoPages，底色与让位在 MomoSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class MomoAdapter extends HostAdapter {

    @Override public String pkg() { return MomoAssets.PKG; }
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
    @Override public boolean splitPlus() { return MomoPages.splitPlus(); }
    @Override public boolean inlinePlus() { return MomoPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return MomoPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return MomoPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return MomoPages.clickFirst(); }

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
    @Override public boolean skipsBackdropInVideo() { return MomoPages.skipsBackdropInVideo(); }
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
    @Override public boolean needsVirtual() { return MomoSweep.needsVirtual(); }
}
