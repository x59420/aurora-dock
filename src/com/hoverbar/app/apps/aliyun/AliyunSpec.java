package com.hoverbar.app.apps.aliyun;

import com.hoverbar.app.NativeBarDock;

/**
 * 阿里云盘规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class AliyunSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.alicloud.databox";
    public static final AliyunSpec INSTANCE = new AliyunSpec();

    private AliyunSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "阿里云盘"; }
    @Override public String anchorClass() { return "com.google.android.material.tabs.TabLayout"; }
    @Override public String anchorId() { return "tabBar"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "ALI"; }
    @Override public String desc() { return "底部四格"; }
    @Override public String sortKey() { return "ALYP"; }
    @Override public int accent() { return -14782465; }
}
