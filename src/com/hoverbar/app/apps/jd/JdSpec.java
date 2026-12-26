package com.hoverbar.app.apps.jd;

import com.hoverbar.app.UnifiedDock;

/**
 * 京东规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏（京东不需要去底色，山口2026-12-27定），图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class JdSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.jingdong.app.mall";
    public static final JdSpec INSTANCE = new JdSpec();

    private JdSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "京东"; }
    @Override public String anchorClass() { return "com.jingdong.app.mall.navigationbar.refactor.view.AINavigationGroup"; }
    @Override public String anchorId() { return "fl"; }
    @Override public boolean noBaseColor() { return true; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "JD"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "JD"; }
    @Override public int accent() { return 0xFFFF0F23; }
    // 京东只留三件：认栏替换（本规格）、角标（取原生格子）、京东逛收起（collapseOnHide）。
    // 其余京东机制已整套删除。
}
