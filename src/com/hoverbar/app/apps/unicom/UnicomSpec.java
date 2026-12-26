package com.hoverbar.app.apps.unicom;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 中国联通规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class UnicomSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.sinovatech.unicom.ui";
    public static final UnicomSpec INSTANCE = new UnicomSpec();

    private UnicomSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "中国联通"; }
    @Override public String anchorClass() { return "com.sinovatech.unicom.basic.ui.view.MainTabView"; }
    @Override public String anchorId() { return "main_tab_layout"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查：只压透明，不动高度、不动内容位置。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        UnicomBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        UnicomBaseColor.onTeardown(bar);
    }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "LT"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "ZGLT"; }
    @Override public int accent() { return -1703918; }
}
