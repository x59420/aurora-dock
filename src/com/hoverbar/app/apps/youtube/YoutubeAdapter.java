package com.hoverbar.app.apps.youtube;

import com.hoverbar.app.apps.HostAdapter;

/**
 * YouTube（com.google.android.youtube）的适配入口。
 *
 * 只做组装：身份 / 结构来自 YoutubeAssets，页面判据在 YoutubePages，底色与让位在 YoutubeSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class YoutubeAdapter extends HostAdapter {
    private static final YoutubeHostPolicy POLICY = new YoutubeHostPolicy() { };
    public YoutubeHostPolicy policy() { return POLICY; }
    public YoutubeSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return YoutubeAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标 24dp）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return YoutubeAssets.LABEL; }
    @Override public String category() { return YoutubeAssets.category(); }
    @Override public String sortKey() { return YoutubeAssets.sortKey(); }
    @Override public String desc() { return YoutubeAssets.desc(); }
    @Override public String shortName() { return YoutubeAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return YoutubeAssets.tabs(); }
    @Override public String[] tabLabels() { return YoutubeAssets.tabLabels(); }
    @Override public int forcedTabs() { return YoutubeAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return YoutubeAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return YoutubeAssets.fixedLabels(); }
    @Override public int accent() { return YoutubeAssets.accent(); }
    @Override public int selectedLabelColor() { return YoutubeAssets.selectedLabelColor(); }
    @Override public boolean selfDrawn() { return YoutubeAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return YoutubeAssets.nativeFirst(); }
    @Override public boolean sheetOpen(android.app.Activity act, android.view.View decor, android.view.View bar,
                                       android.view.View shield, android.view.View layerView) { return YoutubeChrome.sheetOpen(act, decor, bar, shield, layerView); }
    @Override public Boolean retainWhenNativeHidden(android.view.View decor, android.view.View bar) { return YoutubeChrome.retainWhenNativeHidden(decor, bar); }
    @Override public int[] nativeIconLine() { return YoutubeAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return YoutubeAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return YoutubeAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return YoutubeAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return YoutubeAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return YoutubePages.splitPlus(); }
    @Override public boolean inlinePlus() { return YoutubePages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return YoutubePages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return YoutubePages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return YoutubePages.clickFirst(); }

    /** 0.2.3：中间那颗是「创建」，弹出型。 */
    @Override public boolean popupSlot(int index) { return index == 2; }

    /** 0.2.3：Shorts / 全屏页的返回键只闪一下，要多验一轮才认定压了新页。 */
    @Override public boolean slowPushConfirm() { return true; }
    /** 0.2.3：原生底栏的下内边距不能动（图标位置是抓来的）。 */
    @Override public boolean keepsBarPadding() { return true; }

    /** 0.2.3：频道页 / 别人主页是「内容区整页换掉」，这一页要压住 Dock。 */
    @Override public boolean contentSwapCollapses() { return true; }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return YoutubePages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return YoutubePages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return YoutubePages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return YoutubePages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return YoutubePages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return YoutubePages.sheetsHide(); }
    @Override public boolean swapsInContent() { return YoutubePages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return YoutubePages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return YoutubePages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return YoutubePages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return YoutubePages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return YoutubePages.hidesInVideo(); }
    @Override public int videoTabIndex() { return YoutubePages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return YoutubePages.videoTabNames(); }
    @Override public int feedCollapseTab() { return YoutubePages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return YoutubePages.feedCollapseNames(); }
    /** 视频区保留原生：不抬控件、不去底色、不延伸（用户 2026-12-17 定）。 */
    @Override public boolean videoPageKeepNative() { return true; }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return YoutubeSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return YoutubeSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return YoutubeSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return YoutubeSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return YoutubeSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return YoutubeSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return YoutubeSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return YoutubeSweep.legacyLayout(); }
    /** 只动底栏自己那一支：「你」页页脚/信息流滚过 Dock 不许被清扫误删。 */
    @Override public boolean onlyOwnBar() { return YoutubeSweep.onlyOwnBar(); }

    // ---- 页面规则（0.2.1：从平台层的字符串分派搬回来）----
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        YoutubeChrome.apply(act, bar, origBarH);
        // Shorts 视频铺到屏底（Dock 背后）+ 控件同步补偿回原生锚点，不下沉不跳。
        YoutubeExtend.apply(act, bar, origBarH);
    }

    // ---- 0.2.1：平台层里剩下的按包名分支，收回成能力位 ----
    /** 底色偶尔重现（切页/回收宿主刷回底栏 alpha/背景）：绘制前每帧压住登记层，不露白带。 */
    @Override public boolean frameEnforce() { return true; }
    @Override public boolean nativeLabels() { return false; }
    /** 第 4 格「你」原生是用户头像。 */
    @Override public boolean lastTabAvatar() { return true; }

    private static final com.hoverbar.app.apps.youtube.YoutubeSurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.youtube.YoutubeSurfaceVideoSampler("YouTube");

    /** 视频面抓帧采样（SurfaceControl→PixelCopy→TextureView）：真视频帧进
     *  backdrop 合成，玻璃照常模糊，不停采、不出黑块分层。 */

    public com.hoverbar.app.apps.youtube.YoutubeVideoSampler videoSampler() { return SAMPLER; }

    /** 采样延迟统一修（用户 2026-12-17）：已切 TextureView，玻璃走 painter
     *  实时带视频纹理（40fps），抓帧位图只垫底；没切成时自动退回位图路。
     *  位图兜底也自驱 40ms 一泵，不等 200ms 轮询 tick（5fps 慢半拍）。 */
    @Override public boolean textureLiveBackdrop() { return true; }
    @Override public boolean fastBackdropPump() { return true; }

    /** Shorts 视频面自建换 TextureView（无原生分支，失败装回回落捕获）。 */
    @Override
    public void installOwnHooks(ClassLoader cl) {
        YoutubeSelfMask.installBgWriteHook(cl); YoutubeTexture.install(cl); }
}
