package com.aurora.dock.apps.jd;

import com.aurora.dock.apps.HostAdapter;

/**
 * 京东（com.jingdong.app.mall）的适配入口。
 *
 * 只做组装：身份 / 结构来自 JdAssets，页面判据在 JdPages，底色与让位在 JdSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class JdAdapter extends HostAdapter {

    @Override public String pkg() { return JdAssets.PKG; }
    /** 图标尺寸兜底规格（官方 dimen 图标区含文字，图标本体按 24dp 兜底，运行时探测为准）；运行时探测原生图标 View 优先。 */
    @Override public float iconSizeDp() { return 24f; }
    @Override public String label() { return JdAssets.LABEL; }
    @Override public String category() { return JdAssets.category(); }
    @Override public String sortKey() { return JdAssets.sortKey(); }
    @Override public String desc() { return JdAssets.desc(); }
    @Override public String shortName() { return JdAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return JdAssets.tabs(); }
    @Override public String[] tabLabels() { return JdAssets.tabLabels(); }
    @Override public int forcedTabs() { return JdAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return JdAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return JdAssets.fixedLabels(); }
    @Override public int accent() { return JdAssets.accent(); }
    @Override public boolean selfDrawn() { return JdAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return JdAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return JdAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return JdAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return JdAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return JdAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return JdAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return JdPages.splitPlus(); }
    @Override public boolean inlinePlus() { return JdPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return JdPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return JdPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return JdPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return JdPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return JdPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return JdPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return JdPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return JdPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return JdPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return JdPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return JdPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return JdPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return JdPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return JdPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return JdPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return JdPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return JdPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return JdPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return JdPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return JdPages.feedCollapseNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return JdSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return JdSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return JdSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return JdSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return JdSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return JdSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return JdSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return JdSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
        JdChrome.apply(act, bar, origBarH);
    }
}
