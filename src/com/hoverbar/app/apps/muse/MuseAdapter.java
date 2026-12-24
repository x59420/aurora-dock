package com.hoverbar.app.apps.muse;

import com.hoverbar.app.apps.HostAdapter;

/**
 * Muse（com.facebook.aura）的适配入口。
 *
 * 只做组装：身份 / 结构来自 MuseAssets，页面判据在 MusePages，清扫开关在 MuseSweep。
 * 21.0.0.28.138：Compose 宿主，认栏走钩子探针（MuseBarHook），无视图树扫描。
 */
public final class MuseAdapter extends HostAdapter {

    @Override public String pkg() { return MuseAssets.PKG; }
    @Override public String label() { return MuseAssets.LABEL; }
    @Override public String category() { return MuseAssets.category(); }
    @Override public String sortKey() { return MuseAssets.sortKey(); }
    @Override public String desc() { return MuseAssets.desc(); }
    @Override public String shortName() { return MuseAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return MuseAssets.tabs(); }
    @Override public String[] tabLabels() { return MuseAssets.tabLabels(); }
    @Override public int forcedTabs() { return MuseAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return MuseAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return MuseAssets.fixedLabels(); }
    @Override public int accent() { return MuseAssets.accent(); }
    @Override public boolean selfDrawn() { return MuseAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return MuseAssets.nativeFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return MusePages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return MusePages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return MusePages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return MusePages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return MusePages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return MusePages.sheetsHide(); }
    @Override public boolean swapsInContent() { return MusePages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return MusePages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return MusePages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return MusePages.stickyDisplay(); }

    @Override public boolean isVideoHost() { return MusePages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return MusePages.hidesInVideo(); }
    @Override public int videoTabIndex() { return MusePages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return MusePages.videoTabNames(); }

    @Override public boolean splitPlus() { return MusePages.splitPlus(); }
    @Override public boolean inlinePlus() { return MusePages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return MusePages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return MusePages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return MusePages.clickFirst(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return MuseSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return MuseSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return MuseSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return MuseSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return MuseSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return MuseSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return MuseSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return MuseSweep.legacyLayout(); }
}
