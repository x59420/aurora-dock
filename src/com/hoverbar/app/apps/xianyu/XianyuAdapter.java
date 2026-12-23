package com.hoverbar.app.apps.xianyu;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 闲鱼（com.taobao.idlefish）的适配入口。
 *
 * 只做组装：身份 / 结构来自 XianyuAssets，页面判据在 XianyuPages，底色与让位在 XianyuSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class XianyuAdapter extends HostAdapter {
    private static final XianyuHostPolicy POLICY = new XianyuHostPolicy() { };
    public XianyuHostPolicy policy() { return POLICY; }
    public XianyuVideoSampler videoSampler() { return null; }
    public XianyuSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return XianyuAssets.PKG; }
    /** 图标尺寸兜底规格（官方包 design_bottom_navigation_icon_size=24dp）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return XianyuAssets.LABEL; }
    @Override public String category() { return XianyuAssets.category(); }
    @Override public String sortKey() { return XianyuAssets.sortKey(); }
    @Override public String desc() { return XianyuAssets.desc(); }
    @Override public String shortName() { return XianyuAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return XianyuAssets.tabs(); }
    @Override public String[] tabLabels() { return XianyuAssets.tabLabels(); }
    @Override public int forcedTabs() { return XianyuAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return XianyuAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return XianyuAssets.fixedLabels(); }
    @Override public int accent() { return XianyuAssets.accent(); }
    @Override public boolean selfDrawn() { return XianyuAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return XianyuAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return XianyuAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return XianyuAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return XianyuAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return XianyuAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return XianyuAssets.iconKindTable(); }
    @Override public boolean cityIconIsPin() { return XianyuAssets.cityIconIsPin(); }
    @Override public boolean messageIconIsBubble() { return XianyuAssets.messageIconIsBubble(); }
    @Override public boolean plusIconIsSell() { return XianyuAssets.plusIconIsSell(); }
    @Override public boolean personIconIsFace() { return XianyuAssets.personIconIsFace(); }
    @Override public boolean homeIconIsXy() { return XianyuAssets.homeIconIsXy(); }
    @Override public boolean splitPlus() { return XianyuPages.splitPlus(); }
    @Override public boolean inlinePlus() { return XianyuPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return XianyuPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return XianyuPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return XianyuPages.clickFirst(); }

    /** 0.2.3：闲鱼只点真实控件一次（不派合成触摸、不补点、不翻页）。 */
    @Override public boolean tapRealCellOnly() { return true; }

    /** 0.2.3：直发那条（找 post_wrapper / indicator_itmes 的具名控件点一次）。 */
    @Override public boolean directTapCell() { return true; }
    @Override public void suppressShellChrome(android.view.View bar) { XianyuChrome.suppressShellChrome(bar); }
    @Override public boolean directTap(android.view.View bar, int index, int barOrigH, int barZeroBottom) { return XianyuChrome.tapDirect(bar, index, barOrigH, barZeroBottom); }
    @Override public android.view.View popupTarget(android.view.View bar) { return XianyuChrome.popupTarget(bar); }

    /** 0.2.3：底栏外壳那一圈 chrome 要按拍压掉。 */

    /** 0.2.3：中间那颗是「卖闲置」，名字保持原样，别改成「＋」。 */
    @Override public boolean keepsPlusName() { return true; }
    /** 用户定：中间卖闲置不要文字，图标放大到 44dp 填格。 */
    @Override public boolean plusNoLabel() { return true; }
    @Override public float plusIconSizeDp() { return 60f; }
    /** 0.2.3：底栏的内边距不能动（图标位置是抓来的）。 */
    @Override public boolean keepsBarPadding() { return true; }

    /** 0.2.3：选中态自绘，`isSelected` 常读不到 —— 补点不能因此放弃。 */
    @Override public boolean selectionSelfDrawn() { return true; }

    /** 0.2.3：中间那颗「卖闲置」是弹出型（弹发布页，不切 tab）。 */
    @Override public boolean popupSlot(int index) { return index == 2; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return XianyuPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return XianyuPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return XianyuPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return XianyuPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return XianyuPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return XianyuPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return XianyuPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return XianyuPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return XianyuPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return XianyuPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return XianyuPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return XianyuPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return XianyuPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return XianyuPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return XianyuSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return XianyuSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return XianyuSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return XianyuSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return XianyuSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return XianyuSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return XianyuSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return XianyuSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1：从平台层的字符串分派搬回来）----
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        XianyuChrome.apply(act, bar, origBarH);
    }
    @Override public boolean iconBounce() { return true; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { XianyuSelfMask.installBgWriteHook(cl); }

}
