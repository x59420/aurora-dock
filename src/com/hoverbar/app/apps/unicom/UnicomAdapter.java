package com.hoverbar.app.apps.unicom;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 中国联通（com.sinovatech.unicom.ui）的适配入口。
 *
 * 只做组装：身份 / 结构来自 UnicomAssets，页面判据在 UnicomPages，底色与让位在 UnicomSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class UnicomAdapter extends HostAdapter {
    private static final UnicomHostPolicy POLICY = new UnicomHostPolicy() { };
    public UnicomHostPolicy policy() { return POLICY; }
    public UnicomVideoSampler videoSampler() { return null; }
    public UnicomSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return UnicomAssets.PKG; }
    /** 图标尺寸兜底规格（官方包 design_bottom_navigation_icon_size=24dp）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return UnicomAssets.LABEL; }
    @Override public String category() { return UnicomAssets.category(); }
    @Override public String sortKey() { return UnicomAssets.sortKey(); }
    @Override public String desc() { return UnicomAssets.desc(); }
    @Override public String shortName() { return UnicomAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return UnicomAssets.tabs(); }
    @Override public String[] tabLabels() { return UnicomAssets.tabLabels(); }
    @Override public int forcedTabs() { return UnicomAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return UnicomAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return UnicomAssets.fixedLabels(); }
    @Override public int accent() { return UnicomAssets.accent(); }
    @Override public boolean selfDrawn() { return UnicomAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return UnicomAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return UnicomAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return UnicomAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return UnicomAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return UnicomAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return UnicomAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return UnicomPages.splitPlus(); }
    @Override public boolean inlinePlus() { return UnicomPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return UnicomPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return UnicomPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return UnicomPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return UnicomPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return UnicomPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return UnicomPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return UnicomPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return UnicomPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return UnicomPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return UnicomPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return UnicomPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return UnicomPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return UnicomPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return UnicomPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return UnicomPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return UnicomPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return UnicomPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return UnicomSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return UnicomSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return UnicomSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return UnicomSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return UnicomSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return UnicomSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return UnicomSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return UnicomSweep.legacyLayout(); }

    /**
     * 0.2.2（用户第 2 条：底色一直没去掉）：这家的底栏是自绘 / Compose 画的，
     * 没有背景可摘；内容容器的高度又被宿主写死成「屏高 − 底栏高」——
     * 底栏那一带根本没有页面像素，玻璃透过去就是那条死色。
     * 打开这一条之后，平台层会把那个死高度按几何补回屏底（原值记着，换页还原）。
     */
    @Override public boolean bandFill() { return true; }

    /**
     * 0.2.7：首页顶部轮播 / 公告一直在动，铺底的顶部锚点校验每轮误判还原、
     * 三振黑名单 15 秒 —— 这就是「底色偶尔去掉、立马又恢复」。豁免校验，保留补高。
     */
    @Override public boolean growAnchorExempt() { return true; }

    // ---- 页面规则（0.2.1 通用 / 0.2.7 自有）----
    // 窗口链拉伸走自家 UnicomWindowChain；自有 UnicomChrome 挂布局监听，
    // 宿主重设布局的同一帧把铺底写回去，不等平台 800ms 节拍。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        UnicomChrome.apply(act, bar, origBarH);
    }
    @Override public boolean iconBounce() { return true; }

    /**
     * 0.2.38 前（用户：底色已去除，但系统导航栏那里每次闪一下再消失）：
     * 收起还原导航栏窗口 flags、显示再压回透明，翻转那一帧就是闪。
     * 联通恒透明到拆除为止，不再来回倒。
     */
    @Override public boolean keepNavTransparentOnHide() { return true; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { UnicomSelfMask.installBgWriteHook(cl); }

}
