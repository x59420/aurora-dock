package com.hoverbar.app.apps.pdd;

import com.hoverbar.app.NativeBarDock;

/**
 * 拼多多规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class PddSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.xunmeng.pinduoduo";
    public static final PddSpec INSTANCE = new PddSpec();

    private PddSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "拼多多"; }
    @Override public String anchorClass() { return "com.xunmeng.pinduoduo.ui_home_activity.widget.tab.PddTabView"; }
    @Override public String anchorId() { return "pdd"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "PDD"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "PDD"; }
    @Override public int accent() { return -2085340; }
}
