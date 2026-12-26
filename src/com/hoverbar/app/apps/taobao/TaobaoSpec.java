package com.hoverbar.app.apps.taobao;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 淘宝规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class TaobaoSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.taobao.taobao";
    public static final TaobaoSpec INSTANCE = new TaobaoSpec();

    private TaobaoSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "淘宝"; }
    @Override public String anchorClass() { return "com.taobao.tao.navigation.TBFragmentTabHost"; }
    @Override public String anchorId() { return "tabhost"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    // 底色本家复查：只压透明，不动高度、不动内容位置。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        TaobaoBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        TaobaoBaseColor.onTeardown(bar);
    }
    // 淘宝栏内套 TabWidget#tabs 五格，取格下钻到它（旧探针实证，只动淘宝）。
    @Override public String cellContainerId() { return "tabs"; }
    // 淘宝选中真值读锚点 getCurrentTab()（格子 isSelected 扫描不可靠）。
    @Override public int selectedIndex(View bar, java.util.List<View> cells) {
        try {
            Object v = bar.getClass().getMethod("getCurrentTab").invoke(bar);
            if (v instanceof Number) {
                int i = ((Number) v).intValue();
                if (i >= 0 && i < cells.size()) return i;
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "TB"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "TB"; }
    @Override public int accent() { return -45056; }
}
