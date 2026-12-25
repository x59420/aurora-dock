package com.hoverbar.app.apps.simu;

import com.hoverbar.app.NativeBarDock;

/**
 * 丝目规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class SimuSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.wuhui.magpie";
    public static final SimuSpec INSTANCE = new SimuSpec();

    private SimuSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "丝目"; }
    @Override public String anchorClass() { return "android.widget.LinearLayout"; }
    @Override public String anchorId() { return "layoutTabs"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "SM"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "SM"; }
    @Override public int accent() { return 0xFFFFFFFF; }
}
