package com.hoverbar.app.apps.aliyun;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 阿里云盘规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class AliyunSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.alicloud.databox";
    public static final AliyunSpec INSTANCE = new AliyunSpec();

    private AliyunSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "阿里云盘"; }
    @Override public String anchorClass() { return "com.google.android.material.tabs.TabLayout"; }
    @Override public String anchorId() { return "tabBar"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查（2026-12-27 对比旧扫描恢复，只动阿里云盘）。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        AliyunBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        AliyunBaseColor.onTeardown(bar);
    }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "ALI"; }
    @Override public String desc() { return "底部四格"; }
    @Override public String sortKey() { return "ALYP"; }
    @Override public int accent() { return -14782465; }
}
