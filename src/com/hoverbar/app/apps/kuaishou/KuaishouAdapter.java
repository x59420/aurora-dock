package com.hoverbar.app.apps.kuaishou;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 快手（com.smile.gifmaker）的适配入口。
 *
 * 只做组装：身份 / 结构来自 KuaishouAssets，页面判据在 KuaishouPages，底色与让位在 KuaishouSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class KuaishouAdapter extends HostAdapter {
    private static final KuaishouHostPolicy POLICY = new KuaishouHostPolicy() { };
    public KuaishouHostPolicy policy() { return POLICY; }
    public KuaishouSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return KuaishouAssets.PKG; }
    @Override public String label() { return KuaishouAssets.LABEL; }
    @Override public String category() { return KuaishouAssets.category(); }
    @Override public String sortKey() { return KuaishouAssets.sortKey(); }
    @Override public String desc() { return KuaishouAssets.desc(); }
    @Override public String shortName() { return KuaishouAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return KuaishouAssets.tabs(); }
    @Override public String[] tabLabels() { return KuaishouAssets.tabLabels(); }
    @Override public int forcedTabs() { return KuaishouAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return KuaishouAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return KuaishouAssets.fixedLabels(); }
    @Override public int accent() { return KuaishouAssets.accent(); }
    @Override public int selectedLabelColor() { return KuaishouAssets.selectedLabelColor(); }
    @Override public boolean selfDrawn() { return KuaishouAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return KuaishouAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return KuaishouAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return KuaishouAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return KuaishouAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return KuaishouAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return KuaishouAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return KuaishouPages.splitPlus(); }
    @Override public boolean inlinePlus() { return KuaishouPages.inlinePlus(); }
    @Override public boolean syntheticCenterPlus() { return KuaishouPages.syntheticCenterPlus(); }
    @Override public boolean noCenterPlusSlot() { return KuaishouPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return KuaishouPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return KuaishouPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return KuaishouPages.hasLiquidTabRules(); }
    @Override public void applyChrome(android.app.Activity act, android.view.ViewGroup bar,
                                      int origBarH) {
        KuaishouChrome.apply(act, bar, origBarH);
    }
    @Override public boolean drawerOpen(android.app.Activity act, android.view.View decor,
                                        android.view.View bar, android.view.View shield,
                                        android.view.View layerView) {
        return KuaishouChrome.drawerOpen(decor, bar, shield, layerView);
    }
    @Override public boolean sheetOpen(android.app.Activity act, android.view.View decor,
                                       android.view.View bar, android.view.View shield,
                                       android.view.View layerView) {
        return KuaishouChrome.commentSheetOpen(decor);
    }
    @Override public int selectedTabProbe(android.app.Activity act, android.view.ViewGroup bar,
                                          java.util.List<android.view.View> tabs) {
        return KuaishouChrome.probeSelected(bar);
    }
    @Override public boolean collapsesOnFullPage() { return KuaishouPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return KuaishouPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return KuaishouPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return KuaishouPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return KuaishouPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return KuaishouPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return KuaishouPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return KuaishouPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return KuaishouPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return KuaishouPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return KuaishouPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return KuaishouPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return KuaishouPages.videoTabNames(); }
    @Override public int feedCollapseTab() { return KuaishouPages.feedCollapseTab(); }
    @Override public String[] feedCollapseNames() { return KuaishouPages.feedCollapseNames(); }
    /** 精选页自己判：快手无 isSelected 标记，平台新鲜读数恒把精选读成
     *  首页、收起判定被短路永不武装（用户报收起不灵敏）。用标签颜色
     *  探针认精选（与选中画法同一证据），探针认到即视频流页。 */
    @Override public boolean onFeedCollapsePage(android.app.Activity act,
                                                android.view.ViewGroup bar) {
        return KuaishouChrome.probeSelected(bar) == KuaishouPages.feedCollapseTab();
    }
    /** 精选整页恢复原生、只不动采样（用户 2026-12-20 21:08「恢复原生」，
     *  同拼多多多多视频口径；Dock 后可能露出原生底色带，用户已接受）。
     *  进精选停延伸/摘底色/占位回收并还原已动过的，采样照常。 */
    @Override public boolean videoPageKeepNative() { return true; }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return KuaishouSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return KuaishouSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return KuaishouSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return KuaishouSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return KuaishouSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return KuaishouSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return KuaishouSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return KuaishouSweep.legacyLayout(); }
    @Override public boolean plusNoLabel() { return true; }
    /** 中间＋放大（用户 01:46 仍报太小）：此前没声明尺寸、恒 24dp，
     *  橙块实际只有约 22dp 还被渲染层裁成圆。34dp 方位图里橙块约 31dp。 */
    @Override public float plusIconSizeDp() { return 34f; }
    /** 橙块是圆角方块不是圆：借 plusWide 的「不裁圆」档整块显示，
     *  否则 CircleShape 把四角裁掉、看着又小一圈。 */
    @Override public boolean plusWideGlyph() { return true; }
    /** 中间橙块＋原色两态保留，其余四格 Remix 图标照常着色。 */
    @Override public boolean keepsCenterIcon() { return true; }

    private static final com.hoverbar.app.apps.kuaishou.KuaishouSurfaceVideoSampler SAMPLER =
            new com.hoverbar.app.apps.kuaishou.KuaishouSurfaceVideoSampler("快手");

    /** 视频面抓帧采样（SurfaceControl→PixelCopy→TextureView）：真视频帧进
     *  backdrop 合成，玻璃照常模糊，不停采、不出黑块分层。 */

    public com.hoverbar.app.apps.kuaishou.KuaishouVideoSampler videoSampler() { return SAMPLER; }

    /** 采样延迟统一修（用户 2026-12-17）：已切 TextureView，玻璃走 painter
     *  实时带视频纹理（40fps），抓帧位图只垫底；没切成时自动退回位图路。
     *  位图兜底也自驱 40ms 一泵，不等 200ms 轮询 tick（5fps 慢半拍）。 */
    @Override public boolean textureLiveBackdrop() { return true; }
    @Override public boolean fastBackdropPump() { return true; }

    /** 视频输出钉 TextureView（默认已是，防服务端配置翻成 SurfaceView）。 */
    @Override
    public void installOwnHooks(ClassLoader cl) {
        KuaishouSelfMask.installBgWriteHook(cl); KuaishouTexture.install(cl); }
}
