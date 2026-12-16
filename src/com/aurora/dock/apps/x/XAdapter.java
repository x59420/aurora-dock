package com.aurora.dock.apps.x;

import com.aurora.dock.apps.HostAdapter;

/**
 * X（com.twitter.android）的适配入口。
 *
 * 只做组装：身份 / 结构来自 XAssets，页面判据在 XPages，底色与让位在 XSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class XAdapter extends HostAdapter {

    @Override public String pkg() { return XAssets.PKG; }
    @Override public String label() { return XAssets.LABEL; }
    @Override public String category() { return XAssets.category(); }
    @Override public String sortKey() { return XAssets.sortKey(); }
    @Override public String desc() { return XAssets.desc(); }
    @Override public String shortName() { return XAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    /** Compose 内部按 navigationBars insets 留底部 padding：归零让内容铺到玻璃下。 */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return XAssets.tabs(); }
    @Override public String[] tabLabels() { return XAssets.tabLabels(); }
    @Override public boolean nativeLabels() { return false; }
    @Override public int forcedTabs() { return XAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return XAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return XAssets.fixedLabels(); }
    @Override public int accent() { return XAssets.accent(); }
    @Override public boolean selfDrawn() { return XAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return XAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return XAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return XAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return XAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return XAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return XAssets.iconKindTable(); }
    @Override public int iconKindForLabel(String label) { return XAssets.iconKindForLabel(label); }
    @Override public boolean splitPlus() { return XPages.splitPlus(); }
    @Override public boolean inlinePlus() { return XPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return XPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return XPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return XPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return XPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return XPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return XPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return XPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return XPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return XPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return XPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return XPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return XPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return XPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return XPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return XPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return XPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return XPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return XPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return XSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return XSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return XSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return XSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return XSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return XSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return XSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return XSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return XSweep.needsVirtual(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // 虚拟底栏：原生底栏不是 View，没有 View 层面的 chrome 可做（insets 归零走平台虚拟路径）。
    }
}
