package com.hoverbar.app.apps.instagram;

import com.hoverbar.app.apps.HostAdapter;

/**
 * Instagram（com.instagram.android）的适配入口。
 *
 * 只做组装：身份 / 结构来自 InstagramAssets，页面判据在 InstagramPages，底色与让位在 InstagramSweep。
 * 真实底栏宿主。这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class InstagramAdapter extends HostAdapter {
    private static final InstagramHostPolicy POLICY = new InstagramHostPolicy() { };
    public InstagramHostPolicy policy() { return POLICY; }
    public InstagramSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return InstagramAssets.PKG; }
    /** 图标尺寸兜底规格（官方图标名 *_24，24dp）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return InstagramAssets.LABEL; }
    @Override public String category() { return InstagramAssets.category(); }
    @Override public String sortKey() { return InstagramAssets.sortKey(); }
    @Override public String desc() { return InstagramAssets.desc(); }
    @Override public String shortName() { return InstagramAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return InstagramAssets.tabs(); }
    @Override public String[] tabLabels() { return InstagramAssets.tabLabels(); }
    @Override public int forcedTabs() { return InstagramAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return InstagramAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return InstagramAssets.fixedLabels(); }
    @Override public int accent() { return InstagramAssets.accent(); }
    @Override public int[] selectedLabelGradient() { return InstagramAssets.selectedLabelGradient(); }
    @Override public boolean selfDrawn() { return InstagramAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return InstagramAssets.nativeFirst(); }
    /** 原生底栏纯图标无文字，Dock 同步隐藏标签。 */
    @Override public boolean nativeLabels() { return false; }
    /** 第 5 格原生是用户头像。 */
    @Override public boolean lastTabAvatar() { return true; }
    @Override public int[] nativeIconLine() { return InstagramAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return InstagramAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return InstagramAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return InstagramAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return InstagramAssets.iconKindTable(); }
    @Override public int iconKindForLabel(String label) { return InstagramAssets.iconKindForLabel(label); }
    @Override public boolean splitPlus() { return InstagramPages.splitPlus(); }
    @Override public boolean inlinePlus() { return InstagramPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return InstagramPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return InstagramPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return InstagramPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return InstagramPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return InstagramPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return InstagramPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return InstagramPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return InstagramPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return InstagramPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return InstagramPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return InstagramPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return InstagramPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return InstagramPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return InstagramPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return InstagramPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return InstagramPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return InstagramPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return InstagramPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return InstagramPages.feedCollapseNames(); }
    /** 视频区保留原生：不抬控件、不去底色、不延伸（用户 2026-12-17 定）。 */
    @Override public boolean videoPageKeepNative() { return true; }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return InstagramSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return InstagramSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return InstagramSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return InstagramSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return InstagramSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return InstagramSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return InstagramSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return InstagramSweep.legacyLayout(); }
    /** 只动底栏自己那一支：feed 帖子下方滚过 Dock 不许被清扫误删。 */
    @Override public boolean onlyOwnBar() { return InstagramSweep.onlyOwnBar(); }

    // ---- 页面规则：走通用页面规则 ----
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        // Reels 保留原生（用户 2026-12-17 定）：通用延伸也停；
        // 其它页 feed 内容铺到屏底照常。进 Reels 还要把窗口链拉伸
        // 按原值还原（只停跑不还原，拉满的祖先链会把 Reels 画面
        // 底边盖住一点，用户 2026-12-19）。
        if (InstagramExtend.onReelsPage(bar)) {
            InstagramWindowChain.restore(act, bar);
        } else {
            InstagramWindowChain.apply(act, bar);
        }
        InstagramExtend.apply(act, bar, origBarH);
    }

    private static final com.hoverbar.app.apps.instagram.InstagramSurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.instagram.InstagramSurfaceVideoSampler("Instagram");

    /** 视频面抓帧采样（SurfaceControl→PixelCopy→TextureView）：真视频帧进
     *  backdrop 合成，玻璃照常模糊，不停采、不出黑块分层。 */

    public com.hoverbar.app.apps.instagram.InstagramVideoSampler videoSampler() { return SAMPLER; }

    /** 已切 TextureView（InstagramTexture）：painter 实时画树带视频纹理，
     *  不再让 200ms 一泵的抓帧位图压过 painter（采样延迟根因）。 */
    @Override
    public boolean textureLiveBackdrop() { return true; }

    /** 采样延迟统一修（用户 2026-12-17）：抓帧位图自驱 40ms 一泵，
     *  不等 200ms 轮询 tick（5fps + 一帧异步旧帧就是慢半拍）。 */
    @Override public boolean fastBackdropPump() { return true; }

    /** 评论 / 分享 / 更多面板开着就收 Dock（判据在 InstagramSheet）。 */
    @Override
    public boolean sheetOpen(android.app.Activity act, android.view.View decor,
                             android.view.View bar, android.view.View shield,
                             android.view.View layerView) {
        return InstagramSheet.sheetOpen(act, decor, bar, shield, layerView);
    }

    /** 别人主页等推入页开着就收 Dock（判据在 InstagramProfile：顶栏返回键）。 */
    @Override
    public boolean pushedPageOpen(android.app.Activity act, android.view.View decor,
                                  android.view.View bar, android.view.View shield,
                                  android.view.View layerView) {
        return InstagramProfile.pushedPageOpen(act, decor, bar, shield, layerView);
    }

    /** 视频输出切 TextureView（拨容器 getEnforceTextureView 休眠开关）。 */
    @Override
    public void installOwnHooks(ClassLoader cl) {
        InstagramSelfMask.installBgWriteHook(cl); InstagramTexture.install(cl); }
}
