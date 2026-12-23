package com.hoverbar.app.apps.tencentpioneer;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 腾讯先锋（com.tencent.gamereva）的适配入口。
 *
 * 只做组装：身份 / 结构来自 TxfAssets，页面判据在 TxfPages，底色与让位在 TxfSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class TxfAdapter extends HostAdapter {
    private static final TxfHostPolicy POLICY = new TxfHostPolicy() { };
    public TxfHostPolicy policy() { return POLICY; }
    public TxfVideoSampler videoSampler() { return null; }
    public TxfSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return TxfAssets.PKG; }
    /** 图标尺寸兜底规格（官方包 design_bottom_navigation_icon_size=24dp）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return TxfAssets.LABEL; }
    @Override public String category() { return TxfAssets.category(); }
    @Override public String sortKey() { return TxfAssets.sortKey(); }
    @Override public String desc() { return TxfAssets.desc(); }
    @Override public String shortName() { return TxfAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return TxfAssets.tabs(); }
    @Override public String[] tabLabels() { return TxfAssets.tabLabels(); }
    @Override public int forcedTabs() { return TxfAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return TxfAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return TxfAssets.fixedLabels(); }
    @Override public int accent() { return TxfAssets.accent(); }
    @Override public int selectedLabelColor() { return TxfAssets.selectedLabelColor(); }
    @Override public boolean selfDrawn() { return TxfAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return TxfAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return TxfAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return TxfAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return TxfAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return TxfAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return TxfAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return TxfPages.splitPlus(); }
    @Override public boolean inlinePlus() { return TxfPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return TxfPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return TxfPages.centerPlusAlways(); }
    /** 中间黑圆绿＋无文字（原生发布键造型）。 */
    @Override public boolean plusNoLabel() { return true; }
    /** 中间＋放大（用户 22:52：太小了）；黑圆直径约 34dp，区别于普通格恒 24dp。 */
    @Override public float plusIconSizeDp() { return 34f; }
    @Override public boolean clickFirst() { return TxfPages.clickFirst(); }

    /** 0.2.3：这一家的底栏带走它自己那条流程（TxfDock.onTick），平台层不再点名。 */
    @Override public boolean separateBandPath() { return true; }
    /** 官方图标两态都是多层填充原图（选中绿黑、未选中灰阶），两态都保留原色不 tint。 */
    @Override public boolean keepsIconFill() { return true; }
    @Override public boolean keepsIconLine() { return true; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return TxfPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return TxfPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return TxfPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return TxfPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return TxfPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return TxfPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return TxfPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return TxfPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return TxfPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return TxfPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return TxfPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return TxfPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return TxfPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return TxfPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return TxfSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return TxfSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return TxfSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return TxfSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return TxfSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return TxfSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return TxfSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return TxfSweep.legacyLayout(); }

    /**
     * 0.2.2（用户第 2 条：底色一直没去掉）：这家的底栏是自绘 / Compose 画的，
     * 没有背景可摘；内容容器的高度又被宿主写死成「屏高 − 底栏高」——
     * 底栏那一带根本没有页面像素，玻璃透过去就是那条死色。
     * 打开这一条之后，平台层会把那个死高度按几何补回屏底（原值记着，换页还原）。
     */
    @Override public boolean bandFill() { return true; }

    // ---- 页面规则 ----
    // 故意为空：这家走 separateBandPath 自有底栏流程且 skipStructuralChrome，窗口链拉伸从未生效过、不能带回。保留这个空覆写是挡住 HostAdapter 默认实现
    // （门票 true 时默认曾会跑共用窗口链拉伸，现默认已空、共用实现已删）；以后自家规则加在这里。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
    }

    // ---- 0.2.1：平台层里剩下的按包名分支，收回成能力位 ----
    @Override public boolean skipStructuralChrome() { return true; }
    @Override public boolean dumpsBand() { return true; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { TxfSelfMask.installBgWriteHook(cl); }

}
