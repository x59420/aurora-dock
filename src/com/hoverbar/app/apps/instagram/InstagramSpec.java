package com.hoverbar.app.apps.instagram;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * Instagram规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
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
    /** 原生底栏只有图标没文字：不许拿无障碍描述顶标签。 */
    @Override public boolean noLabels() { return true; }
    /**
     * 评论/分享/更多弹层出现时 Dock 全藏，判据在 InstagramPlusProbe
     * 的已认 sheet 容器 id，候选容器记「Instagram:加号识别」日志行。
     * 左上角+ 创建菜单不再靠容器 id（0.2.143/0.2.152 猜 id 真机都
     * 没藏住），改认加号按钮点击信号在 InstagramPlus：点 + 全藏，
     * 菜单证据消失恢复。空容器在 UnifiedDock.hideSignalVisible 里
     * 按无子 View 排除，常驻空容器不误藏；关掉弹层按正常显隐回来
     * （首页回 Dock、Reels 回打开前的展开或圆）。
     */
    @Override public boolean isHideSignal(View v) {
        return InstagramPlusProbe.isHideSignal(v);
    }
    @Override public boolean collapseOnHide() { return true; }
    // Reels 进入先展开：人在 Reels 里上滑才收圆，下滑/点圆展开。
    // 选中 Reels 格本身不收圆；方向旁观在 InstagramReels。
    @Override public boolean swipeDirectionCollapseTab() { return true; }
    // 宿主会把原生栏 alpha 写回 1：展开 Dock 盖着看不见，Reels
    // 收成圆后原生底栏图标跑出来。只 Instagram 开 alpha 写回拦截，
    // 原生栏本身保持隐藏，展开/收圆都不露原生。
    @Override public boolean keepNativeBarAlphaZero() { return true; }
    // 拖动高亮低刷新（只丝目/腾讯先锋/YouTube/Instagram 四家，Muse 不走统一控制器）。
    @Override public boolean lowRefreshDrag() { return true; }
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        InstagramLog.onBarSeen(bar, decor, selected);
        InstagramReels.onSelectedChanged(bar, decor, selected);
        InstagramPlus.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        InstagramReels.restoreAll();
        InstagramPlus.restoreAll();
    }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "IG"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "IG"; }
    @Override public int accent() { return 0; }
}
