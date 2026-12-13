package com.aurora.dock.apps.tencentpioneer;

import com.aurora.dock.apps.HostAdapter;

/**
 * 腾讯先锋（com.tencent.gamereva）的适配入口。
 *
 * 只做组装：身份 / 结构来自 TxfAssets，页面判据在 TxfPages，底色与让位在 TxfSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class TxfAdapter extends HostAdapter {

    @Override public String pkg() { return TxfAssets.PKG; }
    @Override public String label() { return TxfAssets.LABEL; }
    @Override public String category() { return TxfAssets.category(); }
    @Override public String sortKey() { return TxfAssets.sortKey(); }
    @Override public String desc() { return TxfAssets.desc(); }
    @Override public String shortName() { return TxfAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return TxfAssets.tabs(); }
    @Override public String[] tabLabels() { return TxfAssets.tabLabels(); }
    @Override public int forcedTabs() { return TxfAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return TxfAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return TxfAssets.fixedLabels(); }
    @Override public int accent() { return TxfAssets.accent(); }
    @Override public boolean selfDrawn() { return TxfAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return TxfAssets.nativeFirst(); }
    @Override public boolean splitPlus() { return TxfPages.splitPlus(); }
    @Override public boolean inlinePlus() { return TxfPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return TxfPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return TxfPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return TxfPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return TxfPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return TxfPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return TxfPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return TxfPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return TxfPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return TxfPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return TxfPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return TxfPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return TxfPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return TxfPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return TxfPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return TxfPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return TxfPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return TxfPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return TxfPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return TxfSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return TxfSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return TxfSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return TxfSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return TxfSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return TxfSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return TxfSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return TxfSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return TxfSweep.needsVirtual(); }
}
