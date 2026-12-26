package com.hoverbar.app.apps.youtube;

import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

/**
 * YouTube规格（干净重写）：只写锚点和本家判据。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/角标/选中实时取原生格子，
 * 点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 *
 * <p>本家三处与原生对齐（2026-12-26 用户报）：
 * 原生栏只有图标没文字，Dock 也不许有文字；第四格是用户头像，
 * 走 {@link YoutubeAvatar} 抓圆形头像 View；首页和 Shorts 同一套
 * 收圆逻辑：正常点 tab 切换进入首页或 Shorts 时 Dock 保持展开，
 * 人在界面里上滑才收成圆，不许一进 Shorts 就直接收圆（以前扫描
 * 时期的旧逻辑，方向信号见 YoutubeScrollCollapse）。展开只有一个
 * 首页特例：Shorts 下滑展开恢复，首页下滑不自动展开，只有首页
 * 视频列表真正滑回最顶部才自动展开；首页收成圆后点圆手动展开，
 * 再下滑保持展开、不重新收圆，上滑照常收圆；非手动展开没到顶
 * 下滑收圆/保持圆。从首页或 Shorts 进别人主页同方式：
 * 刚进去不直接收圆，上滑收圆，下滑没划到别人主页列表顶部
 * 不自动展开，划到顶部才展开，点圆手动展开后下滑又收圆
 * （到顶除外）；Shorts 别人主页已真机达到要求、保护不动，
 * 首页别人主页按同一方式，初始位置严格认顶部那套已删。
 * 其它来源别人主页和首页点进 Shorts 不受顶部特例影响，
 * 刚进去不直接收圆，进去以后上滑收圆、下滑展开。Shorts 界面本身展开停留 30 秒自动收成圆，离开 Shorts、
 * 进评论、进别人主页、回首页不触发；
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
    // 拖动高亮低刷新（只丝目/腾讯先锋/YouTube/Instagram 四家，Muse 不走统一控制器）。
    @Override public boolean lowRefreshDrag() { return true; }
    /** 首页(0)/Shorts(1)是滑动方向收圆界面；其余格藏栏跟着隐藏。 */
    @Override public int[] collapseTabs() { return new int[]{0, 1}; }
    /** 首页/Shorts 同一套：切 tab 刚进入展开，上滑收圆；首页下滑只认到顶展开。 */
    @Override public boolean scrollDirectionCollapse() { return true; }
    /** 只在 Shorts 界面本身展开停留 30 秒自动收成圆。 */
    @Override public long scrollSurfaceAutoCollapseMs() { return 30_000L; }
    /** Shorts 采样有些时候直接透出画面没模糊：采样失效短间隔重新挂。 */
    @Override public boolean backdropKeepAlive() { return true; }
    /** 原生没有文字：不许拿格子无障碍描述顶标签。 */
    @Override public boolean noLabels() { return true; }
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
     * Shorts/播放页原生栏藏 Dock 全藏，关掉评论恢复打开前的
     * 圆或展开状态。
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
     * 别人主页界面信号：认频道页头根/频道导航层本身，加上频道
     * 页头里面的订阅按钮。id 全部按 :id/ 类型核对官方包
     * 21.51.370：页头根 channel_header、页头信息
     * channel_header_info(_v2/_with_sponsorship(_v2))、导航
     * channel_page_navigation_view 都只在频道页出现；
     * subscribe_button 在页头信息布局里。
     * 2026-12-27 00:03 真机日志：人在首页进的别人主页上滑五次，
     * 每次都是别人主页信号=false、来源=首页，上滑收圆后抬手
     * 复查按首页到顶判据立刻自动展开。日志里没有一条收圆信号
     * 出现行，说明只认订阅按钮这一条路整段没登记上（按钮没以
     * 带 id 的 View 挂上、或挂上时页头祖先链对不上），分类掉回
     * 首页。改成页头根和频道导航层本身也算信号，任一层挂上就
     * 认人在别人主页，不再只押订阅按钮一个点。
     * 别人主页能从首页、Shorts、订阅、普通视频等任意位置点进去，
     * 选中格不一定在 0/1；信号在场只说明人在别人主页，不是一进去
     * 就收圆——刚进去 Dock 保持展开，进去以后上滑收圆。从首页或
     * Shorts 进来的别人主页同方式，下滑划到列表顶部才展开；
     * 其它来源别人主页下滑展开。来源由 UnifiedDock 按 Shorts
     * 根层/选中格/Shorts 触摸落下区分。订阅按钮在普通视频页也会出现，所以必须
     * 同时有频道页头祖先；channel_navigation_container 是普通
     * 视频页 slim_owner 的层，不认它，免得视频页误收圆。评论/搜索隐藏信号
     * 仍优先全藏。
     */
    @Override public boolean isCollapseSignal(View v) {
        String name = idName(v);
        if (name == null) return false;
        switch (name) {
            case "channel_header":
            case "channel_header_v2_layout_inflated":
            case "channel_header_info":
            case "channel_header_info_v2":
            case "channel_header_info_with_sponsorship":
            case "channel_header_info_with_sponsorship_v2":
            case "channel_page_navigation_view":
                return true;
            case "channel_subscribe_button":
            case "channel_subscribe_button_container":
            case "subscribe_button":
            case "subscribe_button_container":
                if (hasChannelPageAncestor(v)) return true;
                // 订阅按钮挂上了但页头祖先对不上：记警告带祖先 id 链，
                // 下一份日志能分清是普通视频页的订阅按钮，还是别人
                // 主页页头层级变了，不再整段无声掉回首页分类。
                Glass.warnOnce("yt-subscribe-no-header-" + name,
                        "YouTube:订阅按钮出现但没认到频道页头祖先 id=" + name
                                + " 祖先id链=" + ancestorIdChain(v)
                                + "，这一颗不算别人主页信号");
                return false;
            default:
                return false;
        }
    }

    /** 祖先 id 链（只往上走 12 层，给订阅按钮未认到页头时记日志）。 */
    private static String ancestorIdChain(View v) {
        StringBuilder sb = new StringBuilder();
        Object p = v.getParent();
        for (int i = 0; i < 12 && p instanceof View; i++) {
            String name = idName((View) p);
            if (sb.length() > 0) sb.append('/');
            sb.append(name == null ? "-" : name);
            p = ((View) p).getParent();
        }
        return sb.length() == 0 ? "无" : sb.toString();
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
     * Shorts 界面信号：只认播放根层，信号本身不收圆。id 和布局出处
     * 核对官方包 21.51.370：reel_watch_fragment_root 是
     * layout/reel_watch_fragment 的根 FrameLayout，
     * reel_watch_pager_view_pager 是 layout/reel_watch_pager_fragment
     * 里的播放页 ViewPager。首页里的 Shorts 入口点进去不是切 tab，
     * 选中格仍停在首页、底层 PivotBar 可能仍 VISIBLE，所以靠根层
     * 认人正在 Shorts 界面；刚进去 Dock 保持展开，上滑才收圆、
     * 下滑展开，评论面板/搜索打开仍先全藏，关掉评论恢复打开前
     * 状态，退出 Shorts 根层消失后恢复原页面显隐。首页 Shorts
     * 横排预览没有这两个根层，不会误认界面。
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
     * 首页/别人主页列表信号：首页、首页来源和 Shorts 来源别人
     * 主页上滑收圆后下滑不自动展开，只有实测到列表真正滑回
     * 最顶部才自动展开；首页本身判据不变（山口：首页就是这样
     * 的没问题，只是返回到顶部慢一拍）。别人主页不分首页/
     * Shorts 来源同方式，严格实测第一项位置为 0、顶边贴住
     * 列表顶边且不能再往上滚；初始位置严格认顶部、页头初始
     * 基准和顶栏小频道名那套已删。候选 id 全部按 :id/ 类型
     * 核对官方包 21.51.370（aapt dump resources）：
     * results_recycler_view / results / results_view 是浏览结果
     * 列表一族。登记时日志记 id/类名/能不能上下滚，真机日志能
     * 核对认到的是不是当前列表；实测不到显示中的列表时记警告、
     * 不假装到顶。只在首页、首页来源和 Shorts 来源别人主页
     * 收圆状态下受理，Shorts 本身和其它来源别人主页不走这条。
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

    /** 只往上走 32 层认频道页头祖先，不扫页面。 */
    private static boolean hasChannelPageAncestor(View v) {
        Object p = v.getParent();
        for (int i = 0; i < 32 && p instanceof View; i++) {
            String name = idName((View) p);
            if ("channel_header".equals(name)
                    || "channel_header_v2_layout_inflated".equals(name)
                    || "channel_header_info".equals(name)
                    || "channel_header_info_v2".equals(name)
                    || "channel_header_info_with_sponsorship".equals(name)
                    || "channel_header_info_with_sponsorship_v2".equals(name)
                    || "channel_page_navigation_view".equals(name)
                    || "channel_container".equals(name)
                    || "channel_buttons".equals(name)
                    || "channel_with_sponsorship_container".equals(name)) return true;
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
