package com.hoverbar.app.apps.youtube;

import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * YouTube规格（干净重写）：只写锚点和本家判据。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/角标/选中实时取原生格子，
 * 点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 *
 * <p>本家三处与原生对齐（2026-12-26 用户报）：
 * 原生栏只有图标没文字，Dock 也不许有文字；第四格是用户头像，
 * 走 {@link YoutubeAvatar} 抓圆形头像 View；首页上滑藏栏和 Shorts
 * 都收成圆；别人主页不是一进去就收圆，而是进去后逻辑和首页/
 * Shorts 一样（原生栏在 Dock 显示、滚动藏栏收圆、评论/搜索全藏）；
 * 首页里的 Shorts 入口点进去不是切 tab，选中格仍停在首页，
 * 但 Shorts 播放根层一显示就按 Shorts 逻辑收圆；
 * 首页和 Shorts 点开评论都不收圆：评论面板开着时 Dock 跟原生走
 * （首页原生栏在 Dock 就在，Shorts/播放页原生栏藏 Dock 就全藏），
 * 不靠选中格、也不靠祖先区分首页/Shorts——两边共用同一套评论
 * 面板，之前靠格子/祖先区分改了几回、真机两边还是都收成圆；
 * 首页点搜索时 Dock 全藏（不收圆）。
 */
public final class YoutubeSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.google.android.youtube";
    public static final YoutubeSpec INSTANCE = new YoutubeSpec();

    private YoutubeSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "YouTube"; }
    @Override public String anchorClass() { return "com.google.android.libraries.youtube.rendering.ui.pivotbar.PivotBar"; }
    @Override public String anchorId() { return null; }
    @Override public boolean collapseOnHide() { return true; }
    /** 首页(0)上滑藏栏收圆、Shorts(1)全屏收圆；其余格藏栏跟着隐藏。 */
    @Override public int[] collapseTabs() { return new int[]{0, 1}; }
    /** 原生没有文字：不许拿格子无障碍描述顶标签。 */
    @Override public boolean noLabels() { return true; }
    // 长按拖动高亮跟手指：整条 Dock 长按拖（用户 2026-12-26 点名
    // YouTube 长按高亮不跟手）。默认只拖选中胶囊那一格，手指不在
    // 胶囊上就拖不动；开了整条 Dock 长按后高亮按手指位置走、
    // 松手切落点格，点按切页不变，收成圆时不拖。
    @Override public boolean longPressDragWholeBar() { return true; }
    /**
     * PivotBar 在 bottom_bar_container 父层里（官方包主布局
     * watch_while_activity...optimized 核对）：宿主藏栏可能只藏
     * 父层，显隐必须连父层一起实测，别人主页滚动藏栏才跟得上。
     */
    @Override public boolean followBarAncestors() { return true; }
    /** 第四格（末格）头像：圆形头像 View 直取，抓空保留上一份。 */
    @Override public Bitmap iconOverride(int index, int count, View cell) {
        return index == count - 1 && count >= 3 ? YoutubeAvatar.capture(cell) : null;
    }
    /**
     * Dock 全藏信号（不收圆），id 按类型核对官方包 21.51.370
     * （aapt dump resources 只认 :id/ 类型，之前认的
     * reel_engagement_panel_overlay / search_fragment /
     * search_results_chip_bar 根本不是 id、永远认不到，已删）：
     * reel_engagement_panel_overlay_root 是 Shorts 评论层根
     * （layout/reel_engagement_panel_overlay 的根 FrameLayout）；
     * search_edit_text 是搜索页输入框，只在点搜索打开搜索页时
     * 出现，期间 Dock 全藏，退出搜索跟原生回来。
     */
    @Override public boolean isHideSignal(View v) {
        String name = idName(v);
        if (name == null) return false;
        switch (name) {
            case "reel_engagement_panel_overlay_root":
            case "search_edit_text":
                return true;
            default:
                return false;
        }
    }

    /**
     * 评论面板信号：面板开着 Dock 不收圆、跟原生走。四个 id 全部
     * 按 :id/ 类型核对官方包 21.51.370，并查过布局出处：
     * app_engagement_panel_wrapper / app_engagement_panel 是主界面
     * 布局里 engagement_panel_layout 的根层和内层，布局里初始
     * GONE、面板打开才显示，首页和 Shorts 的评论都走这套；
     * engagement_panel / engagement_panel_wrapper 是播放页
     * NextGenWatchLayout 的 engagementPanelId /
     * engagementPanelWrapperId，同样初始 GONE。之前只认
     * engagement_panel 还要求它在 reel_ 祖先里面，面板根本不在
     * reel 层级里，信号永远不触发，首页和 Shorts 点开评论
     * Dock 都收成圆（2026-12-26 用户真机）。现在不区分首页/
     * Shorts：面板开着就跟原生——首页原生栏在 Dock 显示，
     * Shorts/播放页原生栏藏 Dock 全藏，关掉评论恢复收圆/显示。
     */
    @Override public boolean isNoCollapseSignal(View v) {
        String name = idName(v);
        if (name == null) return false;
        switch (name) {
            case "app_engagement_panel_wrapper":
            case "app_engagement_panel":
            case "engagement_panel":
            case "engagement_panel_wrapper":
                return true;
            default:
                return false;
        }
    }

    /**
     * 别人主页收圆信号：只认频道页头里面的订阅按钮。id 和布局出处
     * 全部核对官方包 21.51.370：subscribe_button 在
     * channel_header_info(_v2/_with_sponsorship) 布局里，页头根是
     * channel_header，导航是 channel_page_navigation_view。
     * 别人主页能从首页、Shorts、订阅、普通视频等任意位置点进去，
     * 选中格不一定在 0/1；信号在场只说明人在别人主页，不是一进去
     * 就收圆——原生栏在 Dock 照常显示，滚动把原生栏藏掉才收圆，
     * 和首页上滑同一逻辑。订阅按钮在普通视频页也会出现，所以必须
     * 同时有频道页头祖先；channel_navigation_container 是普通
     * 视频页 slim_owner 的层，不认它，免得视频页误收圆。自己主页
     * 是编辑频道按钮、没有订阅按钮，不进这条。评论/搜索隐藏信号
     * 仍优先全藏。
     */
    @Override public boolean isCollapseSignal(View v) {
        String name = idName(v);
        if (name == null) return false;
        switch (name) {
            case "channel_subscribe_button":
            case "channel_subscribe_button_container":
            case "subscribe_button":
            case "subscribe_button_container":
                return hasChannelPageAncestor(v);
            default:
                return false;
        }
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
     * Shorts 播放页强制收圆信号：只认播放根层。id 和布局出处核对
     * 官方包 21.51.370：reel_watch_fragment_root 是
     * layout/reel_watch_fragment 的根 FrameLayout，
     * reel_watch_pager_view_pager 是 layout/reel_watch_pager_fragment
     * 里的播放页 ViewPager。首页里的 Shorts 入口点进去不是切 tab，
     * 选中格仍停在首页、底层 PivotBar 可能仍 VISIBLE，所以不能靠
     * 选中格或原生栏 visibility 判断；根层实测显示中就收圆，
     * 评论面板/搜索打开仍先全藏，关掉评论回圆，退出 Shorts 根层
     * 消失后恢复首页/原页面显隐。首页 Shorts 横排预览没有这两个
     * 根层，不会误收圆。
     */
    @Override public boolean isForceCollapseSignal(View v) {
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

    /** 只往上走 16 层认频道页头祖先，不扫页面。 */
    private static boolean hasChannelPageAncestor(View v) {
        Object p = v.getParent();
        for (int i = 0; i < 16 && p instanceof View; i++) {
            String name = idName((View) p);
            if ("channel_header".equals(name)
                    || "channel_header_v2_layout_inflated".equals(name)
                    || "channel_header_info".equals(name)
                    || "channel_header_info_v2".equals(name)
                    || "channel_header_info_with_sponsorship".equals(name)
                    || "channel_header_info_with_sponsorship_v2".equals(name)
                    || "channel_page_navigation_view".equals(name)) return true;
            p = ((View) p).getParent();
        }
        return false;
    }
    /** 切到 Shorts 格时控件/进度条/头像名称抬高复查（见 YoutubeShortsLift）。 */
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        YoutubeShortsLift.onSelectedChanged(selected);
    }
    /** Dock 拆除时 Shorts 控件还原原生位置。 */
    @Override public void onTeardown(View bar) {
        YoutubeShortsLift.restoreAll();
    }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "YT"; }
    @Override public String desc() { return "PivotBar 四格"; }
    @Override public String sortKey() { return "YT"; }
    @Override public int accent() { return 0xFFFF0033; }
}
