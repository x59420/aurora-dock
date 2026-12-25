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
 * 都收成圆，Shorts 评论面板打开时 Dock 全藏；首页评论面板是同一个
 * engagement_panel，不许跟着藏，靠 hideSignalTab 只认 Shorts 格区分。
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
    /** 第四格（末格）头像：圆形头像 View 直取，抓空保留上一份。 */
    @Override public Bitmap iconOverride(int index, int count, View cell) {
        return index == count - 1 && count >= 3 ? YoutubeAvatar.capture(cell) : null;
    }
    /** 评论面板只在 Shorts 格(1)算数：首页(0)同名面板不藏，恢复之前正常。 */
    @Override public int hideSignalTab() { return 1; }
    /** 评论面板：资源 id engagement_panel，Shorts 可见期间 Dock 全藏，关掉回来。 */
    @Override public boolean isHideSignal(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return false;
            return "engagement_panel".equals(
                    v.getResources().getResourceEntryName(id));
        } catch (Throwable t) {
            return false;
        }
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
