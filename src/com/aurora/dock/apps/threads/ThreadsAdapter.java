package com.aurora.dock.apps.threads;

import com.aurora.dock.apps.HostAdapter;

/**
 * Threads（com.instagram.barcelona）的适配入口。
 *
 * 只做组装：身份 / 结构来自 ThreadsAssets，页面判据在 ThreadsPages，底色与让位在 ThreadsSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class ThreadsAdapter extends HostAdapter {

    @Override public String pkg() { return ThreadsAssets.PKG; }
    @Override public String label() { return ThreadsAssets.LABEL; }
    @Override public String category() { return ThreadsAssets.category(); }
    @Override public String sortKey() { return ThreadsAssets.sortKey(); }
    @Override public String desc() { return ThreadsAssets.desc(); }
    @Override public String shortName() { return ThreadsAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    /** Compose 内部按 navigationBars insets 留底部 padding：归零让内容铺到玻璃下。 */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return ThreadsAssets.tabs(); }
    @Override public String[] tabLabels() { return ThreadsAssets.tabLabels(); }
    @Override public boolean nativeLabels() { return false; }
    @Override public int forcedTabs() { return ThreadsAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return ThreadsAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return ThreadsAssets.fixedLabels(); }
    @Override public int accent() { return ThreadsAssets.accent(); }
    @Override public boolean selfDrawn() { return ThreadsAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return ThreadsAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return ThreadsAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return ThreadsAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return ThreadsAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return ThreadsAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return ThreadsAssets.iconKindTable(); }
    @Override public int iconKindForLabel(String label) { return ThreadsAssets.iconKindForLabel(label); }
    @Override public boolean splitPlus() { return ThreadsPages.splitPlus(); }
    @Override public boolean inlinePlus() { return ThreadsPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return ThreadsPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return ThreadsPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return ThreadsPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return ThreadsPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return ThreadsPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return ThreadsPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return ThreadsPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return ThreadsPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return ThreadsPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return ThreadsPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return ThreadsPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return ThreadsPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return ThreadsPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return ThreadsPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return ThreadsPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return ThreadsPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return ThreadsPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return ThreadsPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return ThreadsSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return ThreadsSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return ThreadsSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return ThreadsSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return ThreadsSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return ThreadsSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return ThreadsSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return ThreadsSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return ThreadsSweep.needsVirtual(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // 虚拟底栏：原生底栏不是 View，没有 View 层面的 chrome 可做（insets 归零走平台虚拟路径）。
    }
}
