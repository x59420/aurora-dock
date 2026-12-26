package com.hoverbar.app.apps.xhs;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 小红书规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class XhsSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.xingin.xhs";
    public static final XhsSpec INSTANCE = new XhsSpec();

    private XhsSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "小红书"; }
    @Override public String anchorClass() { return "com.xingin.xhs.homepage.tabbar.TabBarView"; }
    @Override public String anchorId() { return null; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查（2026-12-27 对比旧扫描恢复，只动小红书）。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        XhsBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        XhsBaseColor.onTeardown(bar);
    }
    // 原生栏 alpha 写回拦截（旧版每帧复压的钩子版，只动小红书）。
    @Override public boolean keepNativeBarAlphaZero() { return true; }
    @Override public boolean popupSlot(int index) { return index == 2; }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "XHS"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "XHS"; }
    @Override public int accent() { return 0; }
}
