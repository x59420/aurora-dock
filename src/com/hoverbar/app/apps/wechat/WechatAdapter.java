package com.hoverbar.app.apps.wechat;

import com.hoverbar.app.apps.HostAdapter;

/**
 * 微信（com.tencent.mm）的适配入口。
 *
 * 只做组装：身份 / 结构来自 WechatAssets，页面判据在 WechatPages，底色与让位在 WechatSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class WechatAdapter extends HostAdapter {
    private static final WechatHostPolicy POLICY = new WechatHostPolicy() { };
    public WechatHostPolicy policy() { return POLICY; }
    public WechatVideoSampler videoSampler() { return null; }
    public WechatSideRail sideRail(android.app.Activity act, android.view.ViewGroup bar) { return null; }

    @Override public String pkg() { return WechatAssets.PKG; }
    /** 图标尺寸兜底规格（iOS Duo 官方 24 网格）；运行时探测原生图标 View 优先。 */
    @Override public String label() { return WechatAssets.LABEL; }
    @Override public String category() { return WechatAssets.category(); }
    @Override public String sortKey() { return WechatAssets.sortKey(); }
    @Override public String desc() { return WechatAssets.desc(); }
    @Override public String shortName() { return WechatAssets.shortName(); }
    @Override public boolean dedicated() { return true; }

    // ---- 结构 ----
    @Override public int tabs() { return WechatAssets.tabs(); }
    @Override public String[] tabLabels() { return WechatAssets.tabLabels(); }
    @Override public int forcedTabs() { return WechatAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return WechatAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return WechatAssets.fixedLabels(); }
    @Override public int accent() { return WechatAssets.accent(); }
    @Override public int selectedLabelColor() { return WechatAssets.selectedLabelColor(); }
    @Override public boolean selfDrawn() { return WechatAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return WechatAssets.nativeFirst(); }
    @Override public void applySettings() { WxDockController.applySettingsToAll(); }
    @Override public int[] nativeIconLine() { return WechatAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return WechatAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return WechatAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return WechatAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return WechatAssets.iconKindTable(); }
    @Override public boolean contactsIconIsBook() { return WechatAssets.contactsIconIsBook(); }
    @Override public boolean splitPlus() { return WechatPages.splitPlus(); }
    @Override public boolean inlinePlus() { return WechatPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return WechatPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return WechatPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return WechatPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return WechatPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return WechatPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return WechatPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return WechatPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return WechatPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return WechatPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return WechatPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return WechatPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return WechatPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return WechatPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return WechatPages.isVideoHost(); }
    @Override public boolean hidesInVideo() { return WechatPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return WechatPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return WechatPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return WechatSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return WechatSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return WechatSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return WechatSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return WechatSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return WechatSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return WechatSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return WechatSweep.legacyLayout(); }

    // ---- 0.2.1：平台层里剩下的按包名分支，收回成能力位 ----
    @Override public boolean frameEnforce() { return false; }

    /** 0.2.86：装本家的背景/透明度写入钩子（宿主写回的底色直接吞掉）。 */
    @Override public void installOwnHooks(ClassLoader cl) { WechatSelfMask.installBgWriteHook(cl); }

}
