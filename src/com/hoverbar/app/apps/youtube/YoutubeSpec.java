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
 * 都收成圆，别人主页从任意格点进去、原生栏藏掉时也收成圆；
 * Shorts 评论打开、首页点搜索时 Dock 全藏（不收圆）；
 * 首页普通视频评论是同一个 engagement_panel，不许跟着藏，靠
 * Shorts 专属评论层 id 和 engagement_panel 的 reel 祖先区分，
 * 不靠选中格——从首页点进 Shorts 时选中格还停在首页(0)，
 * 上一版限定 Shorts 格(1)就把评论信号挡掉、Dock 只收成圆。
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
    /** 第四格（末格）头像：圆形头像 View 直取，抓空保留上一份。 */
    @Override public Bitmap iconOverride(int index, int count, View cell) {
        return index == count - 1 && count >= 3 ? YoutubeAvatar.capture(cell) : null;
    }
    /**
     * Dock 全藏信号（不收圆），id 全部核对官方包 21.51.370 resources.arsc：
     * Shorts 评论层 reel_engagement_panel_overlay(_root) 是 Shorts 专属；
     * engagement_panel 首页普通视频和 Shorts 共用，只认它在 reel_ 祖先
     * 里面时（Shorts 评论），首页评论不藏、恢复之前正常；
     * 搜索页 search_fragment / search_edit_text 只在点搜索打开搜索页时
     * 出现，search_results_chip_bar 在搜索结果页，期间 Dock 全藏，
     * 退出搜索跟原生回来。不限定选中格：从首页点进 Shorts 选中格还
     * 停在首页，限定格会把信号挡掉（2026-12-26 用户真机：Shorts 点
     * 评论还是收成圆、首页点搜索也收成圆）。
     */
    @Override public boolean isHideSignal(View v) {
        String name = idName(v);
        if (name == null) return false;
        switch (name) {
            case "reel_engagement_panel_overlay_root":
            case "reel_engagement_panel_overlay":
            case "search_fragment":
            case "search_edit_text":
            case "search_results_chip_bar":
                return true;
            case "engagement_panel":
                return hasReelAncestor(v);
            default:
                return false;
        }
    }

    /**
     * 别人主页收圆信号：只认频道页头里面的订阅按钮。id 全部核对官方包
     * 21.51.370 resources.arsc。首页/Shorts 靠选中格(0/1)收圆已经区分，
     * 但别人主页能从订阅、Shorts、普通视频等任意位置点进去，选中格
     * 不一定在 0/1，原生栏藏掉时旧判据只会让 Dock 消失。订阅按钮在
     * 普通视频页也会出现，所以必须同时有频道页头/频道导航祖先；
     * 自己主页是编辑频道按钮、没有订阅按钮，不进这条。信号只决定
     * 原生藏栏时收圆还是消失，评论/搜索隐藏信号仍优先全藏。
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

    /** 只往上走 16 层认 reel_ 祖先（Shorts 根/评论层），不扫页面。 */
    private static boolean hasReelAncestor(View v) {
        Object p = v.getParent();
        for (int i = 0; i < 16 && p instanceof View; i++) {
            String name = idName((View) p);
            if (name != null && name.startsWith("reel_")) return true;
            p = ((View) p).getParent();
        }
        return false;
    }
    /** 只往上走 16 层认频道页头/频道导航祖先，不扫页面。 */
    private static boolean hasChannelPageAncestor(View v) {
        Object p = v.getParent();
        for (int i = 0; i < 16 && p instanceof View; i++) {
            String name = idName((View) p);
            if ("channel_header".equals(name)
                    || "channel_header_v2_layout".equals(name)
                    || "channel_navigation_container".equals(name)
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
