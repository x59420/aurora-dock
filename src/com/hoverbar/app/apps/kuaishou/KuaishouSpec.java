package com.hoverbar.app.apps.kuaishou;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 快手规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class KuaishouSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.smile.gifmaker";
    public static final KuaishouSpec INSTANCE = new KuaishouSpec();

    private KuaishouSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "快手"; }
    @Override public String anchorClass() { return "com.google.android.material.tabs.BottomActionBarTabLayout"; }
    @Override public String anchorId() { return "tab_layout"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    // 底色本家复查：只压透明，不动高度、不动内容位置。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        KuaishouBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        KuaishouBaseColor.onTeardown(bar);
    }
    // 原生栏 alpha 写回拦截：宿主把 alpha 写回时吞掉，保持藏栏。
    @Override public boolean keepNativeBarAlphaZero() { return true; }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "KS"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "KS"; }
    @Override public int accent() { return 0; }
}
