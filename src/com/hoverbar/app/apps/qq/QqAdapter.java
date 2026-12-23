package com.hoverbar.app.apps.qq;

import com.hoverbar.app.apps.HostAdapter;

/**
 * QQ（com.tencent.mobileqq）的适配入口。
 *
 * 只做组装：身份 / 结构来自 QqAssets，页面判据在 QqPages，底色与让位在 QqSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class QqAdapter extends HostAdapter {
    private static final QqHostPolicy POLICY = new QqHostPolicy() { };
    public QqHostPolicy policy() { return POLICY; }
    public QqVideoSampler videoSampler() { return null; }
    public QqSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return QqAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return QqAssets.LABEL; }
    @Override public String category() { return QqAssets.category(); }
    @Override public String sortKey() { return QqAssets.sortKey(); }
    @Override public String desc() { return QqAssets.desc(); }
    @Override public String shortName() { return QqAssets.shortName(); }
    @Override public boolean dedicated() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return QqAssets.tabs(); }
    @Override public String[] tabLabels() { return QqAssets.tabLabels(); }
    @Override public int forcedTabs() { return QqAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return QqAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return QqAssets.fixedLabels(); }
    @Override public int accent() { return QqAssets.accent(); }
    @Override public boolean selfDrawn() { return QqAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return QqAssets.nativeFirst(); }
    @Override public void applySettings() { QqDockController.applySettings(); }
    @Override public int[] nativeIconLine() { return QqAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return QqAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return QqAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return QqAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return QqAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return QqPages.splitPlus(); }
    @Override public boolean inlinePlus() { return QqPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return QqPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return QqPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return QqPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return QqPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return QqPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return QqPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return QqPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return QqPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return QqPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return QqPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return QqPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return QqPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return QqPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return QqPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return QqPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return QqPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return QqPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return QqSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return QqSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return QqSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return QqSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return QqSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return QqSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return QqSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return QqSweep.legacyLayout(); }
    @Override public boolean iconBounce() { return true; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { QqSelfMask.installBgWriteHook(cl); }

}
