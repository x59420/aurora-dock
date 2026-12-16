package com.aurora.dock.apps.simu;

import com.aurora.dock.apps.HostAdapter;

/**
 * 丝目（com.shizhuang.duapp）的适配入口。
 *
 * 只做组装：身份 / 结构来自 SimuAssets，页面判据在 SimuPages，底色与让位在 SimuSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class SimuAdapter extends HostAdapter {

    @Override public String pkg() { return SimuAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public float iconSizeDp() { return 24f; }
    @Override public String label() { return SimuAssets.LABEL; }
    @Override public String category() { return SimuAssets.category(); }
    @Override public String sortKey() { return SimuAssets.sortKey(); }
    @Override public String desc() { return SimuAssets.desc(); }
    @Override public String shortName() { return SimuAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return SimuAssets.tabs(); }
    @Override public String[] tabLabels() { return SimuAssets.tabLabels(); }
    @Override public int forcedTabs() { return SimuAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return SimuAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return SimuAssets.fixedLabels(); }
    @Override public int accent() { return SimuAssets.accent(); }
    @Override public boolean selfDrawn() { return SimuAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return SimuAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return SimuAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return SimuAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return SimuAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return SimuAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return SimuAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return SimuPages.splitPlus(); }
    @Override public boolean inlinePlus() { return SimuPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return SimuPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return SimuPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return SimuPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return SimuPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return SimuPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return SimuPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return SimuPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return SimuPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return SimuPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return SimuPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return SimuPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return SimuPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return SimuPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return SimuPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return SimuPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return SimuPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return SimuPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return SimuPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return SimuSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return SimuSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return SimuSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return SimuSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return SimuSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return SimuSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return SimuSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return SimuSweep.legacyLayout(); }

    // ---- 页面规则 ----
    // 故意为空：noContentPull=true 本就不改宿主布局，窗口链拉伸从未生效过、不能带回。保留这个空覆写是挡住 HostAdapter 默认实现
    // （门票 true 时默认会跑 GenericChrome）；以后自家规则加在这里。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
    }
}
