package com.aurora.dock.apps.tieba;

import com.aurora.dock.apps.HostAdapter;

/**
 * 百度贴吧（com.baidu.tieba）的适配入口。
 *
 * 只做组装：身份 / 结构来自 TiebaAssets，页面判据在 TiebaPages，底色与让位在 TiebaSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class TiebaAdapter extends HostAdapter {

    @Override public String pkg() { return TiebaAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public float iconSizeDp() { return 24f; }
    @Override public String label() { return TiebaAssets.LABEL; }
    @Override public String category() { return TiebaAssets.category(); }
    @Override public String sortKey() { return TiebaAssets.sortKey(); }
    @Override public String desc() { return TiebaAssets.desc(); }
    @Override public String shortName() { return TiebaAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return TiebaAssets.tabs(); }
    @Override public String[] tabLabels() { return TiebaAssets.tabLabels(); }
    @Override public int forcedTabs() { return TiebaAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return TiebaAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return TiebaAssets.fixedLabels(); }
    @Override public int accent() { return TiebaAssets.accent(); }
    @Override public boolean selfDrawn() { return TiebaAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return TiebaAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return TiebaAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return TiebaAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return TiebaAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return TiebaAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return TiebaAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return TiebaPages.splitPlus(); }
    @Override public boolean inlinePlus() { return TiebaPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return TiebaPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return TiebaPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return TiebaPages.clickFirst(); }

    /** 0.2.3：用户给的那套图标实心态本身就是贴吧紫，选中时不要再被强调色染一遍。 */
    @Override public boolean keepsIconFill() { return true; }

    /** 用户要求保留选中动画（回弹）。 */
    @Override public boolean iconBounce() { return true; }

    /** 0.2.3：原生选中态是蓝的，用户要的是紫 —— 强调色直接用品牌色，不读原生那一格。 */
    @Override public boolean brandAccentFirst() { return true; }
    /** 0.2.3：装它自己的 hook（发布键搬到右上角 / 中间那颗＋）。 */
    @Override public void installOwnHooks(ClassLoader cl) { TiebaPublish.install(cl); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return TiebaPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return TiebaPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return TiebaPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return TiebaPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return TiebaPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return TiebaPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return TiebaPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return TiebaPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return TiebaPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return TiebaPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return TiebaPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return TiebaPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return TiebaPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return TiebaPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return TiebaPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return TiebaSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return TiebaSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return TiebaSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return TiebaSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return TiebaSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return TiebaSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return TiebaSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return TiebaSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1）----
    // 0.2.0 的分派表把这一家显式写在「走通用页面规则」那一列里，
    // 但它自己的 hasLiquidTabRules 是 false —— 靠默认实现会漏掉，所以这里显式接上。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
        TiebaChrome.apply(act, bar, origBarH);
    }

    // ---- 0.2.1：平台层里剩下的按包名分支，收回成能力位 ----
    @Override public boolean fourTabsWithoutPlus() { return true; }
}
