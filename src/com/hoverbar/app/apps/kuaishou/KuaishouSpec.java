package com.hoverbar.app.apps.kuaishou;

import com.hoverbar.app.NativeBarDock;

/**
 * 快手规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class KuaishouSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.smile.gifmaker";
    public static final KuaishouSpec INSTANCE = new KuaishouSpec();

    private KuaishouSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "快手"; }
    @Override public String anchorClass() { return "com.google.android.material.tabs.BottomActionBarTabLayout"; }
    @Override public String anchorId() { return "tab_layout"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "KS"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "KS"; }
    @Override public int accent() { return 0; }
}
