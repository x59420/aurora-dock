package com.hoverbar.app.apps.unicom;

import com.hoverbar.app.NativeBarDock;

/**
 * 中国联通规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class UnicomSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.sinovatech.unicom.ui";
    public static final UnicomSpec INSTANCE = new UnicomSpec();

    private UnicomSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "中国联通"; }
    @Override public String anchorClass() { return "com.sinovatech.unicom.basic.ui.view.MainTabView"; }
    @Override public String anchorId() { return "main_tab_layout"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "LT"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "ZGLT"; }
    @Override public int accent() { return -1703918; }
}
