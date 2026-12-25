package com.hoverbar.app.apps.wechat;

import com.hoverbar.app.NativeBarDock;

/**
 * 微信规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class WechatSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.tencent.mm";
    public static final WechatSpec INSTANCE = new WechatSpec();

    private WechatSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "微信"; }
    @Override public String anchorClass() { return "com.tencent.mm.ui.LauncherUIBottomTabView"; }
    @Override public String anchorId() { return null; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "WX"; }
    @Override public String desc() { return "原生四格"; }
    @Override public String sortKey() { return "WX"; }
    @Override public int accent() { return 0xFF07C160; }
}
