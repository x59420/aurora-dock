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
    @Override public String anchorClass() { return "com.instagram.ui.widget.fixedtabbar.FixedTabBar"; }
    @Override public String anchorId() { return null; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "IG"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "IG"; }
    @Override public int accent() { return 0; }
}
