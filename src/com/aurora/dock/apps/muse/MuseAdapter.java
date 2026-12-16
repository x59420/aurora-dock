package com.aurora.dock.apps.muse;

import com.aurora.dock.apps.HostAdapter;

/**
 * Muse（com.facebook.aura）的适配入口。
 *
 * 只做组装：身份 / 结构来自 MuseAssets，页面判据在 MusePages，底色与让位在 MuseSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class MuseAdapter extends HostAdapter {

    @Override public String pkg() { return MuseAssets.PKG; }
    @Override public String label() { return MuseAssets.LABEL; }
    @Override public String category() { return MuseAssets.category(); }
    @Override public String sortKey() { return MuseAssets.sortKey(); }
    @Override public String desc() { return MuseAssets.desc(); }
    @Override public String shortName() { return MuseAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    /** Compose 内部按 navigationBars insets 留底部 padding：归零让内容铺到玻璃下。 */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return MuseAssets.tabs(); }
    @Override public String[] tabLabels() { return MuseAssets.tabLabels(); }
    @Override public boolean nativeLabels() { return false; }
    @Override public int forcedTabs() { return MuseAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return MuseAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return MuseAssets.fixedLabels(); }
    @Override public int accent() { return MuseAssets.accent(); }
    @Override public boolean selfDrawn() { return MuseAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return MuseAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return MuseAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return MuseAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return MuseAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return MuseAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return MuseAssets.iconKindTable(); }
    @Override public int iconKindForLabel(String label) { return MuseAssets.iconKindForLabel(label); }
    @Override public boolean splitPlus() { return MusePages.splitPlus(); }
    @Override public boolean inlinePlus() { return MusePages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return MusePages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return MusePages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return MusePages.clickFirst(); }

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
    @Override public boolean skipsBackdropInVideo() { return MusePages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return MusePages.hidesInVideo(); }
    @Override public int videoTabIndex() { return MusePages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return MusePages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return MuseSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return MuseSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return MuseSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return MuseSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return MuseSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return MuseSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return MuseSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return MuseSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return MuseSweep.needsVirtual(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // 虚拟底栏：原生底栏不是 View，没有 View 层面的 chrome 可做（insets 归零走平台虚拟路径）。
    }
}
