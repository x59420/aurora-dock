package com.hoverbar.app.apps.tencentpioneer;

import com.hoverbar.app.NativeBarDock;

/**
 * 腾讯先锋规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class TxfSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.tencent.gamereva";
    public static final TxfSpec INSTANCE = new TxfSpec();

    private TxfSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "腾讯先锋"; }
    @Override public String anchorClass() { return "com.tencent.gamermm.ui.widget.tablayout.GamerBottomTabLayout"; }
    @Override public String anchorId() { return "home_bottom_tab"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "TXF"; }
    @Override public String desc() { return "底部四格"; }
    @Override public String sortKey() { return "TXXF"; }
    @Override public int accent() { return 0xFFCCFE4F; }
        // 选中图标框动画：原生栏不藏，动画由原生自己播，不复刻、不另做。
}
