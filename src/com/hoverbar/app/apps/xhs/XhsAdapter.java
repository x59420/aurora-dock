package com.hoverbar.app.apps.xhs;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 小红书（com.xingin.xhs）的适配入口。
 *
 * 只做组装：身份 / 结构来自 XhsAssets，页面判据在 XhsPages，底色与让位在 XhsSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class XhsAdapter extends HostAdapter {
    private static final XhsHostPolicy POLICY = new XhsHostPolicy() { };
    public XhsHostPolicy policy() { return POLICY; }
    public XhsVideoSampler videoSampler() { return null; }
    public XhsSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return XhsAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return XhsAssets.LABEL; }
    @Override public String category() { return XhsAssets.category(); }
    @Override public String sortKey() { return XhsAssets.sortKey(); }
    @Override public String desc() { return XhsAssets.desc(); }
    @Override public String shortName() { return XhsAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return XhsAssets.tabs(); }
    @Override public String[] tabLabels() { return XhsAssets.tabLabels(); }
    @Override public int forcedTabs() { return XhsAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return XhsAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return XhsAssets.fixedLabels(); }
    @Override public int accent() { return XhsAssets.accent(); }
    @Override public int selectedLabelColor() { return XhsAssets.selectedLabelColor(); }
    @Override public boolean selfDrawn() { return XhsAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return XhsAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return XhsAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return XhsAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return XhsAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return XhsAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return XhsAssets.iconKindTable(); }
    @Override public boolean shopIconIsCart() { return XhsAssets.shopIconIsCart(); }
    @Override public boolean plusIconIsSquare() { return XhsAssets.plusIconIsSquare(); }
    @Override public boolean splitPlus() { return XhsPages.splitPlus(); }
    @Override public boolean inlinePlus() { return XhsPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return XhsPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return XhsPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return XhsPages.clickFirst(); }

    /** 0.2.3：中间那颗是「发布」，弹出型（弹出面板，不切 tab）。 */
    @Override public boolean popupSlot(int index) { return index == 2; }

    /** 0.2.3：左上角菜单拉出来的侧边栏盖住底栏那一带时，Dock 要收起来。 */
    @Override public boolean leftSheetHides() { return true; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return XhsPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return XhsPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return XhsPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return XhsPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return XhsPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return XhsPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return XhsPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return XhsPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return XhsPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return XhsPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return XhsPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return XhsPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return XhsPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return XhsPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return XhsSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return XhsSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return XhsSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return XhsSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return XhsSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return XhsSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return XhsSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return XhsSweep.legacyLayout(); }

    // ---- 页面规则 ----
    // 故意为空：窗口链拉伸 0.1.76 已退出（会把 Dock 拽到手势条），不能带回。保留这个空覆写是挡住 HostAdapter 默认实现
    // （门票 true 时默认曾会跑共用窗口链拉伸，现默认已空、共用实现已删）；以后自家规则加在这里。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
    }

    // ---- 0.2.1：平台层里剩下的按包名分支，收回成能力位 ----
    @Override public boolean plusSquareGlyph() { return true; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { XhsSelfMask.installBgWriteHook(cl); }

}
