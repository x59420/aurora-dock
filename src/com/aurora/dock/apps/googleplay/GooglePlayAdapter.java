package com.aurora.dock.apps.googleplay;

import com.aurora.dock.apps.HostAdapter;

/**
 * GooglePlay（com.android.vending）的适配入口。
 *
 * 只做组装：身份 / 结构来自 GooglePlayAssets，页面判据在 GooglePlayPages，底色与让位在 GooglePlaySweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class GooglePlayAdapter extends HostAdapter {

    @Override public String pkg() { return GooglePlayAssets.PKG; }
    @Override public String label() { return GooglePlayAssets.LABEL; }
    @Override public String category() { return GooglePlayAssets.category(); }
    @Override public String sortKey() { return GooglePlayAssets.sortKey(); }
    @Override public String desc() { return GooglePlayAssets.desc(); }
    @Override public String shortName() { return GooglePlayAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    /** Compose 内部按 navigationBars insets 留底部 padding：归零让内容铺到玻璃下。 */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return GooglePlayAssets.tabs(); }
    @Override public String[] tabLabels() { return GooglePlayAssets.tabLabels(); }
    @Override public int forcedTabs() { return GooglePlayAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return GooglePlayAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return GooglePlayAssets.fixedLabels(); }
    @Override public int accent() { return GooglePlayAssets.accent(); }
    @Override public boolean selfDrawn() { return GooglePlayAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return GooglePlayAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return GooglePlayAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return GooglePlayAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return GooglePlayAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return GooglePlayAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return GooglePlayAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return GooglePlayPages.splitPlus(); }
    @Override public boolean inlinePlus() { return GooglePlayPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return GooglePlayPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return GooglePlayPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return GooglePlayPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return GooglePlayPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return GooglePlayPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return GooglePlayPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return GooglePlayPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return GooglePlayPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return GooglePlayPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return GooglePlayPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return GooglePlayPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return GooglePlayPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return GooglePlayPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return GooglePlayPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return GooglePlayPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return GooglePlayPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return GooglePlayPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return GooglePlayPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return GooglePlaySweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return GooglePlaySweep.forceBandClear(); }
    @Override public boolean stripGuard() { return GooglePlaySweep.stripGuard(); }
    @Override public boolean bandColorFix() { return GooglePlaySweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return GooglePlaySweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return GooglePlaySweep.minimalSweep(); }
    @Override public boolean noContentPull() { return GooglePlaySweep.noContentPull(); }
    @Override public boolean legacyLayout() { return GooglePlaySweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return GooglePlaySweep.needsVirtual(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // 虚拟底栏：原生底栏不是 View，没有 View 层面的 chrome 可做（insets 归零走平台虚拟路径）。
    }
}
