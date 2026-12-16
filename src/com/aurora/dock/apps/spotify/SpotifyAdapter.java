package com.aurora.dock.apps.spotify;

import com.aurora.dock.apps.HostAdapter;

/**
 * Spotify（com.spotify.music）的适配入口。
 *
 * 只做组装：身份 / 结构来自 SpotifyAssets，页面判据在 SpotifyPages，底色与让位在 SpotifySweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class SpotifyAdapter extends HostAdapter {

    @Override public String pkg() { return SpotifyAssets.PKG; }
    @Override public String label() { return SpotifyAssets.LABEL; }
    @Override public String category() { return SpotifyAssets.category(); }
    @Override public String sortKey() { return SpotifyAssets.sortKey(); }
    @Override public String desc() { return SpotifyAssets.desc(); }
    @Override public String shortName() { return SpotifyAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    /** Compose 内部按 navigationBars insets 留底部 padding：归零让内容铺到玻璃下。 */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return SpotifyAssets.tabs(); }
    @Override public String[] tabLabels() { return SpotifyAssets.tabLabels(); }
    @Override public int forcedTabs() { return SpotifyAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return SpotifyAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return SpotifyAssets.fixedLabels(); }
    @Override public int accent() { return SpotifyAssets.accent(); }
    @Override public boolean selfDrawn() { return SpotifyAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return SpotifyAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return SpotifyAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return SpotifyAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return SpotifyAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return SpotifyAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return SpotifyAssets.iconKindTable(); }
    @Override public int iconKindForLabel(String label) { return SpotifyAssets.iconKindForLabel(label); }
    @Override public boolean splitPlus() { return SpotifyPages.splitPlus(); }
    @Override public boolean inlinePlus() { return SpotifyPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return SpotifyPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return SpotifyPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return SpotifyPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return SpotifyPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return SpotifyPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return SpotifyPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return SpotifyPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return SpotifyPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return SpotifyPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return SpotifyPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return SpotifyPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return SpotifyPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return SpotifyPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return SpotifyPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return SpotifyPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return SpotifyPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return SpotifyPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return SpotifyPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return SpotifySweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return SpotifySweep.forceBandClear(); }
    @Override public boolean stripGuard() { return SpotifySweep.stripGuard(); }
    @Override public boolean bandColorFix() { return SpotifySweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return SpotifySweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return SpotifySweep.minimalSweep(); }
    @Override public boolean noContentPull() { return SpotifySweep.noContentPull(); }
    @Override public boolean legacyLayout() { return SpotifySweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return SpotifySweep.needsVirtual(); }
    @Override public int[] virtualOptionalSlots() { return SpotifyAssets.optionalSlots(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // 虚拟底栏：原生底栏不是 View，没有 View 层面的 chrome 可做（insets 归零走平台虚拟路径）。
    }
}
