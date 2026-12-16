package com.aurora.dock.apps.github;

import com.aurora.dock.apps.HostAdapter;

/**
 * Github（com.github.android）的适配入口。
 *
 * 只做组装：身份 / 结构来自 GithubAssets，页面判据在 GithubPages，底色与让位在 GithubSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class GithubAdapter extends HostAdapter {

    @Override public String pkg() { return GithubAssets.PKG; }
    @Override public String label() { return GithubAssets.LABEL; }
    @Override public String category() { return GithubAssets.category(); }
    @Override public String sortKey() { return GithubAssets.sortKey(); }
    @Override public String desc() { return GithubAssets.desc(); }
    @Override public String shortName() { return GithubAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    /** Compose 内部按 navigationBars insets 留底部 padding：归零让内容铺到玻璃下。 */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return GithubAssets.tabs(); }
    @Override public String[] tabLabels() { return GithubAssets.tabLabels(); }
    @Override public int forcedTabs() { return GithubAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return GithubAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return GithubAssets.fixedLabels(); }
    @Override public int accent() { return GithubAssets.accent(); }
    @Override public boolean selfDrawn() { return GithubAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return GithubAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return GithubAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return GithubAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return GithubAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return GithubAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return GithubAssets.iconKindTable(); }
    @Override public int iconKindForLabel(String label) { return GithubAssets.iconKindForLabel(label); }
    @Override public boolean splitPlus() { return GithubPages.splitPlus(); }
    @Override public boolean inlinePlus() { return GithubPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return GithubPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return GithubPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return GithubPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return GithubPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return GithubPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return GithubPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return GithubPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return GithubPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return GithubPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return GithubPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return GithubPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return GithubPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return GithubPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return GithubPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return GithubPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return GithubPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return GithubPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return GithubPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return GithubSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return GithubSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return GithubSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return GithubSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return GithubSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return GithubSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return GithubSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return GithubSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return GithubSweep.needsVirtual(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // 虚拟底栏：原生底栏不是 View，没有 View 层面的 chrome 可做（insets 归零走平台虚拟路径）。
    }
}
