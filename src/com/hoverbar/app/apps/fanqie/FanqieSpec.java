package com.hoverbar.app.apps.fanqie;

import com.hoverbar.app.NativeBarDock;

/**
 * 番茄小说规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class FanqieSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.dragon.read";
    public static final FanqieSpec INSTANCE = new FanqieSpec();

    private FanqieSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "番茄小说"; }
    @Override public String anchorClass() { return "com.dragon.read.widget.BottomTabBarLayout"; }
    @Override public String anchorId() { return "bc"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "FQ"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "FQXS"; }
    @Override public int accent() { return -506308; }
}
