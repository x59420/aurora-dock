package com.hoverbar.app.apps.simu;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 丝目（com.shizhuang.duapp）的适配入口。
 *
 * 只做组装：身份 / 结构来自 SimuAssets，页面判据在 SimuPages，底色与让位在 SimuSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class SimuAdapter extends HostAdapter {
    private static final SimuHostPolicy POLICY = new SimuHostPolicy() { };
    public SimuHostPolicy policy() { return POLICY; }
    public SimuSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return SimuAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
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
    @Override public boolean darkGlass() { return SimuPages.darkGlass(); }
    @Override public boolean isVideoHost() { return SimuPages.isVideoHost(); }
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

    /** 导航 inset 归零：内容铺到物理屏底（见 SimuChrome 注释）。 */
    @Override public boolean zeroNavInset() { return true; }

    private static final com.hoverbar.app.apps.simu.SimuSurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.simu.SimuSurfaceVideoSampler("丝目");

    /** 直播格视频面抓帧采样+快泵：此前没声明采样器，直播面进不了
     *  backdrop 合成，玻璃回退没模糊（同陌陌/其它视频宿主口径）。 */

    public com.hoverbar.app.apps.simu.SimuVideoSampler videoSampler() { return SAMPLER; }
    @Override public boolean fastBackdropPump() { return true; }

    // ---- 页面规则 ----
    // 自家规则在 SimuChrome；保留覆写挡住 HostAdapter 默认实现
    // （门票 true 时默认曾会跑共用窗口链拉伸，现默认已空、共用实现已删）。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        SimuChrome.apply(act, bar, origBarH);
    }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { SimuSelfMask.installBgWriteHook(cl); }

}
