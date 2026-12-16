package com.aurora.dock.apps.aliyun;

import com.aurora.dock.apps.HostAdapter;

/**
 * 阿里云盘（com.alicloud.databox）的适配入口。
 *
 * 只做组装：身份 / 结构来自 AliyunAssets，页面判据在 AliyunPages，底色与让位在 AliyunSweep。
 * 这一家的任何改动都只落在这个文件夹里，平台层一行都不碰。
 */
public final class AliyunAdapter extends HostAdapter {

    @Override public String pkg() { return AliyunAssets.PKG; }
    /** 图标尺寸兜底规格（官方包 Material design_bottom_navigation_icon_size=24dp）；运行时探测原生图标 View 优先。 */
    @Override public float iconSizeDp() { return 24f; }
    @Override public String label() { return AliyunAssets.LABEL; }
    @Override public String category() { return AliyunAssets.category(); }
    @Override public String sortKey() { return AliyunAssets.sortKey(); }
    @Override public String desc() { return AliyunAssets.desc(); }
    @Override public String shortName() { return AliyunAssets.shortName(); }
    @Override public boolean dedicated() { return false; }

    // ---- 结构 ----
    @Override public int tabs() { return AliyunAssets.tabs(); }
    @Override public String[] tabLabels() { return AliyunAssets.tabLabels(); }
    @Override public int forcedTabs() { return AliyunAssets.forcedTabs(); }
    @Override public String[] splitLabels() { return AliyunAssets.splitLabels(); }
    @Override public String[] fixedLabels() { return AliyunAssets.fixedLabels(); }
    @Override public int accent() { return AliyunAssets.accent(); }
    @Override public boolean selfDrawn() { return AliyunAssets.selfDrawn(); }
    @Override public boolean nativeFirst() { return AliyunAssets.nativeFirst(); }
    @Override public int[] nativeIconLine() { return AliyunAssets.nativeIconLine(); }
    @Override public int[] nativeIconFill() { return AliyunAssets.nativeIconFill(); }
    @Override public int[] nativeIconSlots(int count) { return AliyunAssets.nativeIconSlots(count); }
    @Override public int[] iconKinds(int count) { return AliyunAssets.iconKinds(count); }
    @Override public int[] iconKindTable() { return AliyunAssets.iconKindTable(); }
    @Override public boolean splitPlus() { return AliyunPages.splitPlus(); }
    @Override public boolean inlinePlus() { return AliyunPages.inlinePlus(); }
    @Override public boolean noCenterPlusSlot() { return AliyunPages.noCenterPlusSlot(); }
    @Override public boolean centerPlusAlways() { return AliyunPages.centerPlusAlways(); }
    @Override public boolean clickFirst() { return AliyunPages.clickFirst(); }

    // ---- 页面判据 ----
    @Override public boolean hasLiquidTabRules() { return AliyunPages.hasLiquidTabRules(); }
    @Override public boolean collapsesOnFullPage() { return AliyunPages.collapsesOnFullPage(); }
    @Override public boolean coversBarHides() { return AliyunPages.coversBarHides(); }
    @Override public boolean ignoresBarVisibility() { return AliyunPages.ignoresBarVisibility(); }
    @Override public boolean backMeansPushed() { return AliyunPages.backMeansPushed(); }
    @Override public boolean sheetsHide() { return AliyunPages.sheetsHide(); }
    @Override public boolean swapsInContent() { return AliyunPages.swapsInContent(); }
    @Override public boolean pagedPushCounts() { return AliyunPages.pagedPushCounts(); }
    @Override public boolean noContentSwap() { return AliyunPages.noContentSwap(); }
    @Override public boolean stickyDisplay() { return AliyunPages.stickyDisplay(); }
    @Override public boolean isVideoHost() { return AliyunPages.isVideoHost(); }
    @Override public boolean skipsBackdropInVideo() { return AliyunPages.skipsBackdropInVideo(); }
    @Override public boolean hidesInVideo() { return AliyunPages.hidesInVideo(); }
    @Override public int videoTabIndex() { return AliyunPages.videoTabIndex(); }
    @Override public String[] videoTabNames() { return AliyunPages.videoTabNames(); }

    // ---- 底色与让位 ----
    @Override public boolean bandHardClear() { return AliyunSweep.bandHardClear(); }
    @Override public boolean forceBandClear() { return AliyunSweep.forceBandClear(); }
    @Override public boolean stripGuard() { return AliyunSweep.stripGuard(); }
    @Override public boolean bandColorFix() { return AliyunSweep.bandColorFix(); }
    @Override public boolean zeroBarHeight() { return AliyunSweep.zeroBarHeight(); }
    @Override public boolean minimalSweep() { return AliyunSweep.minimalSweep(); }
    @Override public boolean noContentPull() { return AliyunSweep.noContentPull(); }
    @Override public boolean legacyLayout() { return AliyunSweep.legacyLayout(); }

    /**
     * 0.2.2（用户第 2 条：底色一直没去掉）：这家的底栏是自绘 / Compose 画的，
     * 没有背景可摘；内容容器的高度又被宿主写死成「屏高 − 底栏高」——
     * 底栏那一带根本没有页面像素，玻璃透过去就是那条死色。
     * 打开这一条之后，平台层会把那个死高度按几何补回屏底（原值记着，换页还原）。
     */
    @Override public boolean bandFill() { return true; }

    /**
     * 阿里云盘：窗口比屏幕短一截（日志里底栏底 2687 / 屏 2772，差 85px），
     * 那一条里宿主不画任何像素，摘背景摘不到、让位也铺不到。
     * 把 content 的导航栏下内边距归零，宿主自己会把内容铺到屏底。
     */
    @Override public boolean zeroNavInset() { return true; }

    // ---- 页面规则（0.2.1 通用 / 0.2.7 自有）----
    // 通用部分（窗口链拉伸 + zeroNavInsets）仍走 GenericChrome；
    // 0.2.7 新增 AliyunChrome：把列表子项的 bottom 约束从底栏改锚到屏底
    // （通用让位补的是外层容器，约束钉住的列表进不了底栏带，底色就是这么剩下的）。
    @Override
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        AliyunChrome.apply(act, bar, origBarH);
    }

    /**
     * 0.2.9：豁免铺底的顶部锚点校验。日志证据：首页改锚成功后，
     * 平台「铺底会把顶部控件挤走，已还原高度」把补好的高度还原了——
     * 文件/我的页靠高度补的那部分就这么被还原回去，底色回来。
     */
    @Override public boolean growAnchorExempt() { return true; }
}
