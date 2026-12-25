package com.hoverbar.app.apps.telecom;

import com.hoverbar.app.NativeBarDock;

/**
 * 中国电信规格：加固壳动态加载，锚点未定（anchorClass=null，不改造、不猜）。
 * 单独报进展，不挡其余 21 家；不拆模块。
 */
public final class TelecomSpec implements NativeBarDock.Spec {
    public static final String PKG = "com.ct.client";
    public static final TelecomSpec INSTANCE = new TelecomSpec();
    private TelecomSpec() {}
    @Override public String pkg() { return PKG; }
    @Override public String label() { return "中国电信"; }
    @Override public String anchorClass() { return null; }
    @Override public String anchorId() { return null; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "DX"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "ZGDX"; }
    @Override public int accent() { return 0xFF395AF8; }
}
