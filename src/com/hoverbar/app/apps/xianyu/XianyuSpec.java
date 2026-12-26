package com.hoverbar.app.apps.xianyu;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 闲鱼规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class XianyuSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.taobao.idlefish";
    public static final XianyuSpec INSTANCE = new XianyuSpec();

    private XianyuSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "闲鱼"; }
    @Override public String anchorClass() { return "android.widget.LinearLayout"; }
    @Override public String anchorId() { return "indicator_itmes"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查：只压透明，不动高度、不动内容位置。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        XianyuBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        XianyuBaseColor.onTeardown(bar);
    }
    @Override public String category() { return "购物"; }
    @Override public String shortName() { return "XY"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "XY"; }
    @Override public int accent() { return 0xFFFFE500; }
}
