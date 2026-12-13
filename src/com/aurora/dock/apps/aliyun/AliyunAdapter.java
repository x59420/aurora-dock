package com.aurora.dock.apps.aliyun;

import com.aurora.dock.apps.HostAdapter;

/**
 * 阿里云盘（com.alicloud.databox）的适配入口。
 *
 * 只做组装：身份 / 结构来自 AliyunAssets，页面判据在 AliyunPages，底色与让位在 AliyunSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class AliyunAdapter extends HostAdapter {

    @Override public String pkg() { return AliyunAssets.PKG; }
    @Override public String label() { return AliyunAssets.LABEL; }
    @Override public String category() { return AliyunAssets.category(); }
    @Override public String sortKey() { return AliyunAssets.sortKey(); }
    @Override public String desc() { return AliyunAssets.desc(); }
    @Override public String shortName() { return AliyunAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return AliyunAssets.tabs(); }
    @Override public String[] tabLabels() { return AliyunAssets.tabLabels(); }
    @Override public int forcedTabs() { return AliyunAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return AliyunAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return AliyunAssets.fixedLabels(); }
    @Override public int accent() { return AliyunAssets.accent(); }
    @Override public boolean selfDrawn() { return AliyunAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return AliyunAssets.nativeFirst(); }
    @Override public boolean splitPlus() { return AliyunPages.splitPlus(); }
    @Override public boolean inlinePlus() { return AliyunPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return AliyunPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return AliyunPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return AliyunPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return AliyunPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return AliyunPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return AliyunPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return AliyunPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return AliyunPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return AliyunPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return AliyunPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return AliyunPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return AliyunPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return AliyunPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return AliyunPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return AliyunPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return AliyunPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return AliyunPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return AliyunPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return AliyunSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return AliyunSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return AliyunSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return AliyunSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return AliyunSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return AliyunSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return AliyunSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return AliyunSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return AliyunSweep.needsVirtual(); }
}
