package com.hoverbar.app.apps.instagram;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * Instagram 规格：只写锚点和收圆总规则所需的本家判据。
 * 只留原生图标进统一悬浮 Dock：藏原生栏，图标/角标/选中实时取原生
 * 格子，点击转发原生，显隐跟原生。Instagram 不去底色（山口
 * 2026-12-27 定）。Reels 是视频区：进界面不直接收圆、上滑收圆、
 * 下滑展开，方向信号见 InstagramReels。
 */
public final class InstagramSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.instagram.android";
    public static final InstagramSpec INSTANCE = new InstagramSpec();

    private InstagramSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "Instagram"; }
    // 拆官方包 460.0.0.45.74 主布局（layout/tab_bar）核对：底栏是
    // TouchInterceptorLinearLayout#tab_bar（横向、贴底，格子程序添加）。
    // FixedTabBar 是带文字和指示条的通用页签控件，不是底栏——旧锚点写它，
    // 底栏永远认不到（2026-12-26 用户真机：Instagram 认不到栏）。
    @Override public String anchorClass() {
        return "com.instagram.common.ui.widget.touchinterceptorlayout.TouchInterceptorLinearLayout";
    }
    @Override public String anchorId() { return "tab_bar"; }
    @Override public boolean noBaseColor() { return true; }
    /** 原生底栏只有图标没文字：不许拿无障碍描述顶标签。 */
    @Override public boolean noLabels() { return true; }
    @Override public boolean collapseOnHide() { return true; }
    // Reels 进入先展开：人在 Reels 里上滑才收圆，下滑/点圆展开。
    // 选中 Reels 格本身不收圆；方向旁观在 InstagramReels。
    @Override public boolean swipeDirectionCollapseTab() { return true; }
    // 视频区展开停留 30 秒自动收圆（收圆总规则）。
    @Override public long scrollSurfaceAutoCollapseMs() { return 30000L; }
    // 宿主会把原生栏 alpha 写回 1：展开 Dock 盖着看不见，Reels
    // 收成圆后原生底栏图标跑出来。只 Instagram 开 alpha 写回拦截，
    // 原生栏本身保持隐藏，展开/收圆都不露原生。
    @Override public boolean keepNativeBarAlphaZero() { return true; }
    // 长按拖动高亮低刷新（拖动保留项）。
    @Override public boolean lowRefreshDrag() { return true; }
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        InstagramLog.onBarSeen(bar, decor, selected);
    }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "IG"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "IG"; }
    @Override public int accent() { return 0; }
}
