package com.aurora.dock.apps.douyin;

import com.aurora.dock.apps.HostAdapter;

/**
 * 抖音（com.ss.android.ugc.aweme）的适配入口。
 *
 * 只做组装：身份 / 结构来自 DouyinAssets，页面判据在 DouyinPages，底色与让位在 DouyinSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class DouyinAdapter extends HostAdapter {

    @Override public String pkg() { return DouyinAssets.PKG; }
    /** 图标尺寸兜底规格（纯文字宿主，兜底 24dp）；运行时探测原生图标 View 优先。 */
    @Override public float iconSizeDp() { return 24f; }
    @Override public String label() { return DouyinAssets.LABEL; }
    @Override public String category() { return DouyinAssets.category(); }
    @Override public String sortKey() { return DouyinAssets.sortKey(); }
    @Override public String desc() { return DouyinAssets.desc(); }
    @Override public String shortName() { return DouyinAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return DouyinAssets.tabs(); }
    @Override public String[] tabLabels() { return DouyinAssets.tabLabels(); }
    @Override public int forcedTabs() { return DouyinAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return DouyinAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return DouyinAssets.fixedLabels(); }
    @Override public int accent() { return DouyinAssets.accent(); }
    @Override public boolean selfDrawn() { return DouyinAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return DouyinAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return DouyinAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return DouyinAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return DouyinAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return DouyinAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return DouyinAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return DouyinPages.splitPlus(); }
    @Override public boolean inlinePlus() { return DouyinPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return DouyinPages.noCenterPlusSlot(); }

    /** 0.2.3：页面逻辑由移植层控制器驱动，需要把胶囊高度喂给它（控制器的「清除线」）。 */
    @Override public boolean liquidTabPort() { return true; }
    @Override public boolean centerPlusAlways() { return DouyinPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return DouyinPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return DouyinPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return DouyinPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return DouyinPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return DouyinPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return DouyinPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return DouyinPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return DouyinPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return DouyinPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return DouyinPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return DouyinPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return DouyinPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return DouyinPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return DouyinPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return DouyinPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return DouyinPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return DouyinPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return DouyinPages.feedCollapseNames(); }
    /** 首页视频频道（推荐/关注/同城/直播/热点）自己判，商城等频道不收。 */
    @Override public boolean onFeedCollapsePage(android.app.Activity act,
                                                android.view.ViewGroup bar) {
        return io.github.offlineglass.hook.adapters.douyin.DouyinBridge.feedCollapsePage(act);
    }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return DouyinSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return DouyinSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return DouyinSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return DouyinSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return DouyinSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return DouyinSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return DouyinSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return DouyinSweep.legacyLayout(); }

    // ---- 页面规则（0.2.1：从平台层的字符串分派搬回来）----
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        io.github.offlineglass.hook.adapters.douyin.DouyinBridge.apply(act, bar, origBarH);
    }

    /**
     * 用户从 0.1.52 起反复强调的一条：「抖音只替换 dock，别的逻辑全部交官方」。
     *
     * 它的内容层（播放器 / 列表 / 浮层）和底栏那一带共用一批节点，我们任何一次
     * 「底栏那一条」的清扫都可能把画面扒掉（日志里那条「底栏底色摘掉 View 1280x360」
     * 就在视频区）。打开这条之后，清扫入口只允许碰底栏子树，页面一个节点都不碰。
     */
    @Override
    public boolean onlyOwnBar() { return true; }

    // ---- 0.2.7：对齐 LiquidTab 原版的帧级机制（实现都在 DouyinBridge / DouyinSampler）----

    /** 显隐只看原生行在不在，每泵复核（原版 preDraw 决策），不再 200ms 轮询+两轮确认。 */
    @Override public boolean frameVisibility() { return true; }

    @Override
    public Boolean frameRowReady(android.app.Activity act) {
        return io.github.offlineglass.hook.adapters.douyin.DouyinBridge.rowReady(act);
    }

    /** 显隐走原版场景动画参数（缩到 1/3 宽、0.72 高、下沉、300ms），翻视频时收成紧凑态。 */
    @Override public boolean collapseAnimation() { return true; }

    @Override
    public boolean scrollFlipping(android.app.Activity act) {
        return io.github.offlineglass.hook.adapters.douyin.DouyinBridge.flipping(act);
    }

    /** 视频帧走 SurfaceControl 层捕获通道（PixelCopy 在抖音播放器缓冲上拿不到帧）。 */
    @Override
    public com.aurora.dock.VideoSampler videoSampler() { return DouyinSampler.INSTANCE; }

    /** 商城页只停视频采样（原版 blocksBackdropSampling=shopPageActive），普通捕获照常；
     *  直播卡同样停视频采样（整片停采走 backdropSuppressed）。 */
    @Override
    public boolean videoSamplingBlocked(android.app.Activity act) {
        return io.github.offlineglass.hook.adapters.douyin.DouyinBridge.shopActive(act)
                || io.github.offlineglass.hook.adapters.douyin.DouyinBridge.liveActive(act);
    }

    /** 只有直播卡整片停采（用户实证分层只在直播出现，普通视频采样正常）。 */
    @Override
    public boolean backdropSuppressed(android.app.Activity act) {
        return io.github.offlineglass.hook.adapters.douyin.DouyinBridge.liveActive(act);
    }
    @Override public boolean textOnly() { return true; }
    /** 纯文字例外：中间「＋」画官方双色图标，其余四格纯文字。 */
    @Override public boolean textOnlyPlusIcon() { return true; }
    @Override public boolean plusWideGlyph() { return true; }
    @Override public boolean plusNoLabel() { return true; }
    /** 官方＋宽形：40dp 方位图里整形约 35×25dp，与原生比例一致。 */
    @Override public float plusIconSizeDp() { return 40f; }
    /** 双色原色两态都保留，不许渲染层着色成单色剪影。 */
    @Override public boolean keepsIconLine() { return true; }
    @Override public boolean keepsIconFill() { return true; }
    /** 纯文字标签字号兜底 16sp（原生底栏本身就是大字纯文字）；运行时探测优先。 */
    @Override public float textOnlyLabelSizeSp() { return 16f; }
}
