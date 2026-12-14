package com.aurora.dock.apps.unicom;

import com.aurora.dock.apps.HostAdapter;

/**
 * 中国联通（com.sinovatech.unicom.ui）的适配入口。
 *
 * 只做组装：身份 / 结构来自 UnicomAssets，页面判据在 UnicomPages，底色与让位在 UnicomSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class UnicomAdapter extends HostAdapter {

    @Override public String pkg() { return UnicomAssets.PKG; }
    @Override public String label() { return UnicomAssets.LABEL; }
    @Override public String category() { return UnicomAssets.category(); }
    @Override public String sortKey() { return UnicomAssets.sortKey(); }
    @Override public String desc() { return UnicomAssets.desc(); }
    @Override public String shortName() { return UnicomAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return UnicomAssets.tabs(); }
    @Override public String[] tabLabels() { return UnicomAssets.tabLabels(); }
    @Override public int forcedTabs() { return UnicomAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return UnicomAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return UnicomAssets.fixedLabels(); }
    @Override public int accent() { return UnicomAssets.accent(); }
    @Override public boolean selfDrawn() { return UnicomAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return UnicomAssets.nativeFirst(); }
    @Override public boolean splitPlus() { return UnicomPages.splitPlus(); }
    @Override public boolean inlinePlus() { return UnicomPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return UnicomPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return UnicomPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return UnicomPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return UnicomPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return UnicomPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return UnicomPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return UnicomPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return UnicomPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return UnicomPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return UnicomPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return UnicomPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return UnicomPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return UnicomPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return UnicomPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return UnicomPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return UnicomPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return UnicomPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return UnicomPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return UnicomSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return UnicomSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return UnicomSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return UnicomSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return UnicomSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return UnicomSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return UnicomSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return UnicomSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return UnicomSweep.needsVirtual(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
    }
}
