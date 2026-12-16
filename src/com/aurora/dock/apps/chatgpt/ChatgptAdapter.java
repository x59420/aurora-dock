package com.aurora.dock.apps.chatgpt;

import com.aurora.dock.apps.HostAdapter;

/**
 * Chatgpt（com.openai.chatgpt）的适配入口。
 *
 * 只做组装：身份 / 结构来自 ChatgptAssets，页面判据在 ChatgptPages，底色与让位在 ChatgptSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class ChatgptAdapter extends HostAdapter {

    @Override public String pkg() { return ChatgptAssets.PKG; }
    @Override public String label() { return ChatgptAssets.LABEL; }
    @Override public String category() { return ChatgptAssets.category(); }
    @Override public String sortKey() { return ChatgptAssets.sortKey(); }
    @Override public String desc() { return ChatgptAssets.desc(); }
    @Override public String shortName() { return ChatgptAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    /** Compose 内部按 navigationBars insets 留底部 padding：归零让内容铺到玻璃下。 */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return ChatgptAssets.tabs(); }
    @Override public String[] tabLabels() { return ChatgptAssets.tabLabels(); }
    @Override public boolean nativeLabels() { return false; }
    @Override public int forcedTabs() { return ChatgptAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return ChatgptAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return ChatgptAssets.fixedLabels(); }
    @Override public int accent() { return ChatgptAssets.accent(); }
    @Override public boolean selfDrawn() { return ChatgptAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return ChatgptAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return ChatgptAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return ChatgptAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return ChatgptAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return ChatgptAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return ChatgptAssets.iconKindTable(); }
    @Override public int iconKindForLabel(String label) { return ChatgptAssets.iconKindForLabel(label); }
    @Override public boolean splitPlus() { return ChatgptPages.splitPlus(); }
    @Override public boolean inlinePlus() { return ChatgptPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return ChatgptPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return ChatgptPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return ChatgptPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return ChatgptPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return ChatgptPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return ChatgptPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return ChatgptPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return ChatgptPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return ChatgptPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return ChatgptPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return ChatgptPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return ChatgptPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return ChatgptPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return ChatgptPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return ChatgptPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return ChatgptPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return ChatgptPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return ChatgptPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return ChatgptSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return ChatgptSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return ChatgptSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return ChatgptSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return ChatgptSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return ChatgptSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return ChatgptSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return ChatgptSweep.legacyLayout(); }
    @Override public boolean needsVirtual() { return ChatgptSweep.needsVirtual(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // 虚拟底栏：原生底栏不是 View，没有 View 层面的 chrome 可做（insets 归零走平台虚拟路径）。
    }
}
