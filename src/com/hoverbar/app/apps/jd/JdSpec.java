package com.hoverbar.app.apps.jd;

import com.hoverbar.app.NativeBarDock;

/**
 * 京东规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class JdSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.jingdong.app.mall";
    public static final JdSpec INSTANCE = new JdSpec();

    private JdSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "京东"; }
    @Override public String anchorClass() { return "com.jingdong.app.mall.navigationbar.refactor.view.AINavigationGroup"; }
    @Override public String anchorId() { return "fl"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "JD"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "JD"; }
    @Override public int accent() { return 0xFFFF0F23; }
        // 京东只留三件：认栏替换（本规格）、角标（原生栏自带）、京东逛收起（collapseOnHide）。
        // 其余京东机制已整套删除。
}
