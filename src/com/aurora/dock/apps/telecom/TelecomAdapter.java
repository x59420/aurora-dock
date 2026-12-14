package com.aurora.dock.apps.telecom;

import com.aurora.dock.apps.HostAdapter;

/**
 * 中国电信（com.ct.client）的适配入口。
 *
 * 只做组装：身份 / 结构来自 TelecomAssets，页面判据在 TelecomPages，底色与让位在 TelecomSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class TelecomAdapter extends HostAdapter {

    @Override public String pkg() { return TelecomAssets.PKG; }
    @Override public String label() { return TelecomAssets.LABEL; }
    @Override public String category() { return TelecomAssets.category(); }
    @Override public String sortKey() { return TelecomAssets.sortKey(); }
    @Override public String desc() { return TelecomAssets.desc(); }
    @Override public String shortName() { return TelecomAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return TelecomAssets.tabs(); }
    @Override public String[] tabLabels() { return TelecomAssets.tabLabels(); }
    @Override public int forcedTabs() { return TelecomAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return TelecomAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return TelecomAssets.fixedLabels(); }
    @Override public int accent() { return TelecomAssets.accent(); }
    @Override public boolean selfDrawn() { return TelecomAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return TelecomAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return TelecomAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return TelecomAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return TelecomAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return TelecomAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return TelecomAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return TelecomPages.splitPlus(); }
    @Override public boolean inlinePlus() { return TelecomPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return TelecomPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return TelecomPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return TelecomPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return TelecomPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return TelecomPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return TelecomPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return TelecomPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return TelecomPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return TelecomPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return TelecomPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return TelecomPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return TelecomPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return TelecomPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return TelecomPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return TelecomPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return TelecomPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return TelecomPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return TelecomPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return TelecomSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return TelecomSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return TelecomSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return TelecomSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return TelecomSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return TelecomSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return TelecomSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return TelecomSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return TelecomSweep.needsVirtual(); }

    /**
     * 0.2.2（用户第 2 条：底色一直没去掉）：这家的底栏是自绘 / Compose 画的，
     * 没有背景可摘；内容容器的高度又被宿主写死成「屏高 − 底栏高」——
     * 底栏那一带根本没有页面像素，玻璃透过去就是那条死色。
     * 打开这一条之后，平台层会把那个死高度按几何补回屏底（原值记着，换页还原）。
     */
    @Override public boolean bandFill() { return true; }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
    }
}
