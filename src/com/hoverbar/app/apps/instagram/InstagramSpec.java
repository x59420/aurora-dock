package com.hoverbar.app.apps.instagram;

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
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "IG"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "IG"; }
    @Override public int accent() { return 0; }
}
