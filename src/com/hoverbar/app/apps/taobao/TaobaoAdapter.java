package com.hoverbar.app.apps.taobao;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 淘宝（com.taobao.taobao）的适配入口。
 *
 * 只做组装：身份 / 结构来自 TaobaoAssets，页面判据在 TaobaoPages，底色与让位在 TaobaoSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class TaobaoAdapter extends HostAdapter {
    private static final TaobaoHostPolicy POLICY = new TaobaoHostPolicy() { };
    public TaobaoHostPolicy policy() { return POLICY; }
    public TaobaoSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return TaobaoAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return TaobaoAssets.LABEL; }
    @Override public String category() { return TaobaoAssets.category(); }
    @Override public String sortKey() { return TaobaoAssets.sortKey(); }
    @Override public String desc() { return TaobaoAssets.desc(); }
    @Override public String shortName() { return TaobaoAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return TaobaoAssets.tabs(); }
    @Override public String[] tabLabels() { return TaobaoAssets.tabLabels(); }
    @Override public int forcedTabs() { return TaobaoAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return TaobaoAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return TaobaoAssets.fixedLabels(); }
    @Override public int accent() { return TaobaoAssets.accent(); }
    @Override public boolean selfDrawn() { return TaobaoAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return TaobaoAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return TaobaoAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return TaobaoAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return TaobaoAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return TaobaoAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return TaobaoAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return TaobaoPages.splitPlus(); }
    @Override public boolean inlinePlus() { return TaobaoPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return TaobaoPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return TaobaoPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return TaobaoPages.clickFirst(); }
    /** 0.2.3：原生底栏的下内边距不能动（图标位置是抓来的）。 */
    @Override public boolean keepsBarPadding() { return true; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return TaobaoPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return TaobaoPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return TaobaoPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return TaobaoPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return TaobaoPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return TaobaoPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return TaobaoPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return TaobaoPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return TaobaoPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return TaobaoPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return TaobaoPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return TaobaoPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return TaobaoPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return TaobaoPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return TaobaoPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return TaobaoPages.feedCollapseNames(); }
    /** 视频区保留原生：不抬控件、不去底色、不延伸（用户 2026-12-17 定）。 */
    @Override public boolean videoPageKeepNative() { return true; }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return TaobaoSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return TaobaoSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return TaobaoSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return TaobaoSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return TaobaoSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return TaobaoSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return TaobaoSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return TaobaoSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1：从平台层的字符串分派搬回来）----
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        TaobaoChrome.apply(act, bar, origBarH);
    }

    private static final com.hoverbar.app.apps.taobao.TaobaoSurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.taobao.TaobaoSurfaceVideoSampler("淘宝");

    /** 视频面抓帧采样（SurfaceControl→PixelCopy→TextureView）：真视频帧进
     *  backdrop 合成，玻璃照常模糊，不停采、不出黑块分层。 */

    public com.hoverbar.app.apps.taobao.TaobaoVideoSampler videoSampler() { return SAMPLER; }

    /** 采样延迟统一修（用户 2026-12-17）：抓帧位图自驱 40ms 一泵，
     *  不等 200ms 轮询 tick（5fps + 一帧异步旧帧就是慢半拍）。 */
    @Override public boolean fastBackdropPump() { return true; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { TaobaoSelfMask.installBgWriteHook(cl); }

}
