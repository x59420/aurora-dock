package com.aurora.dock.apps.kuaishou;

import com.aurora.dock.apps.HostAdapter;

/**
 * 快手（com.smile.gifmaker）的适配入口。
 *
 * 只做组装：身份 / 结构来自 KuaishouAssets，页面判据在 KuaishouPages，底色与让位在 KuaishouSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class KuaishouAdapter extends HostAdapter {

    @Override public String pkg() { return KuaishouAssets.PKG; }
    /** 图标尺寸兜底规格（纯文字宿主，兜底 24dp）；运行时探测原生图标 View 优先。 */
    @Override public float iconSizeDp() { return 24f; }
    @Override public String label() { return KuaishouAssets.LABEL; }
    @Override public String category() { return KuaishouAssets.category(); }
    @Override public String sortKey() { return KuaishouAssets.sortKey(); }
    @Override public String desc() { return KuaishouAssets.desc(); }
    @Override public String shortName() { return KuaishouAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return KuaishouAssets.tabs(); }
    @Override public String[] tabLabels() { return KuaishouAssets.tabLabels(); }
    @Override public int forcedTabs() { return KuaishouAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return KuaishouAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return KuaishouAssets.fixedLabels(); }
    @Override public int accent() { return KuaishouAssets.accent(); }
    @Override public boolean selfDrawn() { return KuaishouAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return KuaishouAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return KuaishouAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return KuaishouAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return KuaishouAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return KuaishouAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return KuaishouAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return KuaishouPages.splitPlus(); }
    @Override public boolean inlinePlus() { return KuaishouPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return KuaishouPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return KuaishouPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return KuaishouPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return KuaishouPages.hasLiquidTabRules(); }
    @Override public void applyChrome(android.app.Activity act, android.view.ViewGroup bar,
                                      int origBarH) {
        KuaishouChrome.apply(act, bar, origBarH);
    }
    @Override public boolean drawerOpen(android.app.Activity act, android.view.View decor,
                                        android.view.View bar, android.view.View shield,
                                        android.view.View layerView) {
        return KuaishouChrome.drawerOpen(decor, bar, shield, layerView);
    }
    @Override public int selectedTabProbe(android.app.Activity act, android.view.ViewGroup bar,
                                          java.util.List<android.view.View> tabs) {
        return KuaishouChrome.probeSelected(tabs);
    }
    @Override public boolean collapsesOnFullPage() { return KuaishouPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return KuaishouPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return KuaishouPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return KuaishouPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return KuaishouPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return KuaishouPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return KuaishouPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return KuaishouPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return KuaishouPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return KuaishouPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return KuaishouPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return KuaishouPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return KuaishouPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return KuaishouPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return KuaishouPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return KuaishouPages.feedCollapseNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return KuaishouSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return KuaishouSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return KuaishouSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return KuaishouSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return KuaishouSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return KuaishouSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return KuaishouSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return KuaishouSweep.legacyLayout(); }
    @Override public boolean textOnly() { return true; }
    /** 纯文字标签字号兜底 16sp（原生底栏本身就是大字纯文字）；运行时探测优先。 */
    @Override public float textOnlyLabelSizeSp() { return 16f; }
}
