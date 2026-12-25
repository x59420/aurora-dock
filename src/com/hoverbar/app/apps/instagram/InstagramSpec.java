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
    // 长按拖动高亮跟手指：整条 Dock 长按拖（用户 2026-12-26 点名
    // Instagram 长按高亮不跟手）。默认只拖选中胶囊那一格，手指不在
    // 胶囊上就拖不动；开了整条 Dock 长按后高亮按手指位置走、
    // 松手切落点格，点按切页不变，Reels 收成圆时不拖。
    @Override public boolean longPressDragWholeBar() { return true; }
    /**
     * 评论/分享/更多/左上角+ 弹层出现时 Dock 全藏（2026-12-26 用户真机：
     * 首页和 Reels 点评论区、分享、更多 Dock 都在，左上角+ 也一样；
     * 0.2.143 补认 action_sheet/universal_creation 三个真 id 后首页
     * 左上角+ 时 Dock 还是在，用户问「没找到？」）。判据和日志识别
     * 都在 InstagramPlusProbe：已认 id 扩到同类 sheet 容器，认不到
     * 的候选容器记「Instagram:加号识别」日志行（id/类名/父链/实测
     * 位置），点 + 后按日志定位菜单实际容器，不再猜。空容器在
     * UnifiedDock.hideSignalVisible 里按无子 View 排除，常驻空容器
     * 不误藏；关掉弹层按正常显隐回来（首页回 Dock、Reels 回圆）。
     */
    @Override public boolean isHideSignal(View v) {
        return InstagramPlusProbe.isHideSignal(v);
    }
    @Override public boolean collapseOnHide() { return true; }
    /** Reels 收圆期间导航栏也透明（用户点名 Reels 底色去除）。 */
    @Override public boolean transparentNavOnCollapse() { return true; }
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        InstagramReelsLift.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        InstagramReelsLift.restoreAll();
    }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "IG"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "IG"; }
    @Override public int accent() { return 0; }
}
