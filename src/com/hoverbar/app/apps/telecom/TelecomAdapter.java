package com.hoverbar.app.apps.telecom;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 中国电信（com.ct.client）的适配入口。
 *
 * 只做组装：身份 / 结构来自 TelecomAssets，页面判据在 TelecomPages，底色与让位在 TelecomSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class TelecomAdapter extends HostAdapter {
    private static final TelecomHostPolicy POLICY = new TelecomHostPolicy() { };
    public TelecomHostPolicy policy() { return POLICY; }
    public TelecomVideoSampler videoSampler() { return null; }
    public TelecomSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return TelecomAssets.PKG; }
    /** 图标尺寸兜底规格（官方包 design_bottom_navigation_icon_size=24dp（dimen 值 0x18））；运行时探测原生图标 View 优先。 */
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

    /**
     * 平台层「把死高度补回屏底」。关掉（0.2.24「东西消失」收窄）：
     * 平台 growContentToBottom 会把所有短一截的整宽容器一起补高并全子树
     * padding 归零，与 TelecomChrome 的 expand 叠加成倍延伸、锚底元素下沉。
     * 铺底只由 TelecomChrome 单链补高负责（滚动容器 padding 补偿/非滚动真铺底）。
     */
    @Override public boolean bandFill() { return false; }

    /** 平台补高已关（bandFill=false），顶部锚点校验豁免无从谈起。 */
    @Override public boolean growAnchorExempt() { return false; }

    /**
     * 导航 inset 归零（14.0.0 底色）：窗口比物理屏短一截时内容链
     * 只能扩到窗口底，导航条那截透窗口白底。归零后宿主自己铺到
     * 物理屏底（阿里云盘/丝目/支付宝同路）；TelecomChrome 另有
     * 防顶掉重装。风险：换掉 content 的 inset 监听器，状态栏/
     * 键盘布局若异常就是它。
     */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 页面规则（0.2.1 通用 / 0.2.7 自有）----
    // 窗口链拉伸走自家 TelecomWindowChain；自有 TelecomChrome 只扩一条
    // 内容链、padding 加补偿、切页还原，布局监听只复核已扩链的漂移。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        TelecomChrome.apply(act, bar, origBarH);
    }

    /** force=底色急扫窗（电信自家重载，不走平台层签名）。 */
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar,
                            int origBarH, boolean force) {
        TelecomChrome.apply(act, bar, origBarH, force);
    }
}
