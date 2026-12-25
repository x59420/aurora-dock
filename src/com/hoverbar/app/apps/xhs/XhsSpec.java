package com.hoverbar.app.apps.xhs;

import com.hoverbar.app.NativeBarDock;

/**
 * 小红书规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class XhsSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.xingin.xhs";
    public static final XhsSpec INSTANCE = new XhsSpec();

    private XhsSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "小红书"; }
    @Override public String anchorClass() { return "com.xingin.xhs.homepage.tabbar.TabBarView"; }
    @Override public String anchorId() { return null; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "XHS"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "XHS"; }
    @Override public int accent() { return 0; }
}
