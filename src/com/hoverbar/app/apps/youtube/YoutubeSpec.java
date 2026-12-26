package com.hoverbar.app.apps.youtube;

import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * YouTube 规格：只写锚点和收圆总规则所需的本家判据。
 * 只留原生图标进统一悬浮 Dock：藏原生栏去底色，图标/角标/选中实时取
 * 原生格子，点击转发原生，显隐跟原生。原生栏只有图标没文字，Dock
 * 也不加文字；末格是原生头像图标，走 {@link YoutubeAvatar} 取图。
 * 收圆按总规则：首页（非视频区）上滑收圆、下滑不展开、滑回列表
 * 顶部才展开；Shorts（视频区）进界面不直接收圆、上滑收圆、下滑
 * 展开、展开停留 30 秒自动收圆。方向信号见 YoutubeScrollCollapse。
 */
public final class YoutubeSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.google.android.youtube";
    public static final YoutubeSpec INSTANCE = new YoutubeSpec();

    private YoutubeSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "YouTube"; }
    @Override public String anchorClass() { return "com.google.android.libraries.youtube.rendering.ui.pivotbar.PivotBar"; }
    @Override public String anchorId() { return null; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return true; }
    // 长按拖动高亮低刷新（拖动保留项）。
    @Override public boolean lowRefreshDrag() { return true; }
    /** 首页(0)/Shorts(1)是滑动方向收圆界面；其余格藏栏跟着隐藏。 */
    @Override public int[] collapseTabs() { return new int[]{0, 1}; }
    /** 切 tab 刚进入展开，上滑收圆；首页下滑只认到顶展开，Shorts 下滑展开。 */
    @Override public boolean scrollDirectionCollapse() { return true; }
    /** 只在 Shorts 界面本身展开停留 30 秒自动收圆（视频区总规则）。 */
    @Override public long scrollSurfaceAutoCollapseMs() { return 30_000L; }
    /** 原生没有文字：不许拿格子无障碍描述顶标签。 */
    @Override public boolean noLabels() { return true; }
    /**
     * PivotBar 在 bottom_bar_container 父层里（官方包主布局核对）：
     * 宿主藏栏可能只藏父层，显隐必须连父层一起实测才跟得上原生。
     */
    @Override public boolean followBarAncestors() { return true; }
    /** 末格原生头像图标：圆形头像 View 直取，抓空保留上一份。 */
    @Override public Bitmap iconOverride(int index, int count, View cell) {
        return index == count - 1 && count >= 3 ? YoutubeAvatar.capture(cell) : null;
    }

    private static String idName(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return null;
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Shorts 界面信号（视频区判据，信号本身不收圆）：id 和布局出处
     * 核对官方包 21.51.370，reel_watch_fragment_root 是
     * layout/reel_watch_fragment 的根 FrameLayout，
     * reel_watch_pager_view_pager 是 layout/reel_watch_pager_fragment
     * 里的播放页 ViewPager。首页入口点进 Shorts 不是切 tab、选中格
     * 仍停在首页，靠根层认人正在视频区；刚进去保持展开，上滑收圆、
     * 下滑展开。首页 Shorts 横排预览没有这两个根层，不误认。
     */
    @Override public boolean isScrollCollapseSurfaceSignal(View v) {
        String name = idName(v);
        if (name == null) return false;
        switch (name) {
            case "reel_watch_fragment_root":
            case "reel_watch_pager_view_pager":
                return true;
            default:
                return false;
        }
    }

    /**
     * 首页列表信号（非视频区到顶判据）：首页上滑收圆后下滑不自动
     * 展开，实测列表滑回最顶部才展开。候选 id 按 :id/ 类型核对
     * 官方包 21.51.370（aapt dump resources）：results_recycler_view /
     * results / results_view 是浏览结果列表一族。实测不到显示中的
     * 列表时不假装到顶（日志在 UnifiedDock 记警告）。
     */
    @Override public boolean isScrollTopSignal(View v) {
        String name = idName(v);
        if (name == null) return false;
        switch (name) {
            case "results_recycler_view":
            case "results":
            case "results_view":
                return true;
            default:
                return false;
        }
    }

    /** 切格后本家底色复查。 */
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        YoutubeBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        YoutubeBaseColor.onTeardown(bar);
    }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "YT"; }
    @Override public String desc() { return "PivotBar 四格"; }
    @Override public String sortKey() { return "YT"; }
    @Override public int accent() { return 0xFFFF0033; }
}
