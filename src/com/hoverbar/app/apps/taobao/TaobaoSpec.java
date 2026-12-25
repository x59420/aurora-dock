package com.hoverbar.app.apps.taobao;

import com.hoverbar.app.NativeBarDock;

/**
 * 淘宝规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class TaobaoSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.taobao.taobao";
    public static final TaobaoSpec INSTANCE = new TaobaoSpec();

    private TaobaoSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "淘宝"; }
    @Override public String anchorClass() { return "com.taobao.tao.navigation.TBFragmentTabHost"; }
    @Override public String anchorId() { return "tabhost"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "TB"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "TB"; }
    @Override public int accent() { return -45056; }
}
