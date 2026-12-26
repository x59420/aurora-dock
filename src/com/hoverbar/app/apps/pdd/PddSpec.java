package com.hoverbar.app.apps.pdd;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 拼多多规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class PddSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.xunmeng.pinduoduo";
    public static final PddSpec INSTANCE = new PddSpec();

    private PddSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "拼多多"; }
    @Override public String anchorClass() { return "com.xunmeng.pinduoduo.ui_home_activity.widget.tab.PddTabView"; }
    @Override public String anchorId() { return "pdd"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    // 底色本家复查（2026-12-27 对比旧扫描恢复，只动拼多多）。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        PddBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        PddBaseColor.onTeardown(bar);
    }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "PDD"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "PDD"; }
    @Override public int accent() { return -2085340; }
}
