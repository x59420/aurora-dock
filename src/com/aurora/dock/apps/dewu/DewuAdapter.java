package com.aurora.dock.apps.dewu;

import com.aurora.dock.apps.HostAdapter;

/**
 * 得物（com.shizhuang.duapp）的适配入口。
 *
 * 只做组装：身份 / 结构来自 DewuAssets，页面判据在 DewuPages，底色与让位在 DewuSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class DewuAdapter extends HostAdapter {

    @Override public String pkg() { return DewuAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public float iconSizeDp() { return 24f; }
    @Override public String label() { return DewuAssets.LABEL; }
    @Override public String category() { return DewuAssets.category(); }
    @Override public String sortKey() { return DewuAssets.sortKey(); }
    @Override public String desc() { return DewuAssets.desc(); }
    @Override public String shortName() { return DewuAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return DewuAssets.tabs(); }
    @Override public String[] tabLabels() { return DewuAssets.tabLabels(); }
    @Override public int forcedTabs() { return DewuAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return DewuAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return DewuAssets.fixedLabels(); }
    @Override public int accent() { return DewuAssets.accent(); }
    @Override public boolean selfDrawn() { return DewuAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return DewuAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return DewuAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return DewuAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return DewuAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return DewuAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return DewuAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return DewuPages.splitPlus(); }
    @Override public boolean inlinePlus() { return DewuPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return DewuPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return DewuPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return DewuPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return DewuPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return DewuPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return DewuPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return DewuPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return DewuPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return DewuPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return DewuPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return DewuPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return DewuPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return DewuPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return DewuPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return DewuPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return DewuPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return DewuPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return DewuPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return DewuSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return DewuSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return DewuSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return DewuSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return DewuSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return DewuSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return DewuSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return DewuSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
    }
}
