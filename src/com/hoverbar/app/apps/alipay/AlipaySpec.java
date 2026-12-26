package com.hoverbar.app.apps.alipay;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 支付宝规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class AlipaySpec implements UnifiedDock.Spec {

    public static final String PKG = "com.eg.android.AlipayGphone";
    public static final AlipaySpec INSTANCE = new AlipaySpec();

    private AlipaySpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "支付宝"; }
    @Override public String anchorClass() { return "android.widget.TabWidget"; }
    @Override public String anchorId() { return "tabs"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 2; }
    // 底色本家复查：只压透明，不动高度、不动内容位置。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        AlipayBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        AlipayBaseColor.onTeardown(bar);
    }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "ZFB"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "ZFB"; }
    @Override public int accent() { return 0xFF1677FF; }
}
