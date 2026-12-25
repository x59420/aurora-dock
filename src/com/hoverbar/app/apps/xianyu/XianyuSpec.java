package com.hoverbar.app.apps.xianyu;

import com.hoverbar.app.NativeBarDock;

/**
 * 闲鱼规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class XianyuSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.taobao.idlefish";
    public static final XianyuSpec INSTANCE = new XianyuSpec();

    private XianyuSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "闲鱼"; }
    @Override public String anchorClass() { return "android.widget.LinearLayout"; }
    @Override public String anchorId() { return "indicator_itmes"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "XY"; }
    @Override public String desc() { return "底部四格"; }
    @Override public String sortKey() { return "XY"; }
    @Override public int accent() { return 0xFFFFE500; }
}
