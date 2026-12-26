package com.hoverbar.app.apps.simu;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 丝目规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class SimuSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.wuhui.magpie";
    public static final SimuSpec INSTANCE = new SimuSpec();

    private SimuSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "丝目"; }
    @Override public String anchorClass() { return "android.widget.LinearLayout"; }
    @Override public String anchorId() { return "layoutTabs"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 拖动高亮低刷新（只丝目/腾讯先锋/YouTube/Instagram 四家，Muse 不走统一控制器）。
    @Override public boolean lowRefreshDrag() { return true; }
    // 底色老铺底在 SimuBaseColor；press 只停统一层归零/铺底。
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "SM"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "SM"; }
    @Override public int accent() { return 0xFFFFFFFF; }
    // 底色老铺底：切页复查（SimuBaseColor），只动丝目。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        SimuBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        SimuBaseColor.onTeardown(bar);
    }
}
