package com.aurora.dock.apps.fanqie;

import com.aurora.dock.apps.HostAdapter;

/**
 * 番茄小说（com.dragon.read）的适配入口。
 *
 * 只做组装：身份 / 结构来自 FanqieAssets，页面判据在 FanqiePages，底色与让位在 FanqieSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class FanqieAdapter extends HostAdapter {

    @Override public String pkg() { return FanqieAssets.PKG; }
    /** 图标尺寸兜底规格（纯文字宿主，兜底 24dp）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return FanqieAssets.LABEL; }
    @Override public String category() { return FanqieAssets.category(); }
    @Override public String sortKey() { return FanqieAssets.sortKey(); }
    @Override public String desc() { return FanqieAssets.desc(); }
    @Override public String shortName() { return FanqieAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return FanqieAssets.tabs(); }
    @Override public String[] tabLabels() { return FanqieAssets.tabLabels(); }
    @Override public int forcedTabs() { return FanqieAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return FanqieAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return FanqieAssets.fixedLabels(); }
    @Override public int accent() { return FanqieAssets.accent(); }
    @Override public boolean selfDrawn() { return FanqieAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return FanqieAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return FanqieAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return FanqieAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return FanqieAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return FanqieAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return FanqieAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return FanqiePages.splitPlus(); }
    @Override public boolean inlinePlus() { return FanqiePages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return FanqiePages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return FanqiePages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return FanqiePages.clickFirst(); }

    /** 0.2.3：番茄只点真实控件一次（点 tab 的卡顿就出在这条「触摸 + 强制翻页」上）。 */
    @Override public boolean tapRealCellOnly() { return true; }

    /** 0.2.3：选中态自绘，`isSelected` 常读不到。 */
    @Override public boolean selectionSelfDrawn() { return true; }

    /** 0.2.3：它有一整屏竖版视频（短剧）页，那一页不许下沉 / 让位。 */
    @Override public boolean hasDramaPage() { return true; }


    /** 0.2.3：内容容器是「屏高 − 底栏 − 顶部行」，判据不放宽就一次都铺不上。 */
    @Override public boolean looseGrow() { return true; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return FanqiePages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return FanqiePages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return FanqiePages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return FanqiePages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return FanqiePages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return FanqiePages.sheetsHide(); }
    @Override public boolean swapsInContent() { return FanqiePages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return FanqiePages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return FanqiePages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return FanqiePages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return FanqiePages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return FanqiePages.hidesInVideo(); }
    @Override public int videoTabIndex() { return FanqiePages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return FanqiePages.videoTabNames(); }
    @Override public int feedCollapseTab() { return FanqiePages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return FanqiePages.feedCollapseNames(); }
    /** 选中态自绘格号读不到，短剧页自己判（整屏视频面/选中文字）。 */
    @Override public boolean onFeedCollapsePage(android.app.Activity act,
                                                android.view.ViewGroup bar) {
        return FanqieChrome.isDramaPageOf(act, bar);
    }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return FanqieSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return FanqieSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return FanqieSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return FanqieSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return FanqieSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return FanqieSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return FanqieSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return FanqieSweep.legacyLayout(); }

    /**
     * 0.2.2（用户第 2 条：底色一直没去掉）：这家的底栏是自绘 / Compose 画的，
     * 没有背景可摘；内容容器的高度又被宿主写死成「屏高 − 底栏高」——
     * 底栏那一带根本没有页面像素，玻璃透过去就是那条死色。
     * 打开这一条之后，平台层会把那个死高度按几何补回屏底（原值记着，换页还原）。
     */
    @Override public boolean bandFill() { return true; }

    // ---- 页面规则（0.2.1：从平台层的字符串分派搬回来）----
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        FanqieChrome.apply(act, bar, origBarH);
    }
    @Override public boolean textOnly() { return true; }
    /** 纯文字标签字号 15sp（原生底栏标签量级，无图标）。 */
    @Override public float textOnlyLabelSizeSp() { return 15f; }

    private static final com.aurora.dock.SurfaceVideoSampler SAMPLER =
            new com.aurora.dock.SurfaceVideoSampler("番茄");

    /** 视频面抓帧采样（SurfaceControl→PixelCopy→TextureView）：真视频帧进
     *  backdrop 合成，玻璃照常模糊，不停采、不出黑块分层。 */
    @Override
    public com.aurora.dock.VideoSampler videoSampler() { return SAMPLER; }
}
