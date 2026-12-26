package com.hoverbar.app.apps.tencentpioneer;

import android.view.View;
import android.view.ViewGroup;

import java.util.List;

import com.hoverbar.app.UnifiedDock;

/**
 * 腾讯先锋规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class TxfSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.tencent.gamereva";
    public static final TxfSpec INSTANCE = new TxfSpec();

    private TxfSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "腾讯先锋"; }
    @Override public String anchorClass() { return "com.tencent.gamermm.ui.widget.tablayout.GamerBottomTabLayout"; }
    @Override public String anchorId() { return "home_bottom_tab"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 拖动高亮低刷新（只丝目/腾讯先锋/YouTube/Instagram 四家，Muse 不走统一控制器）。
    @Override public boolean lowRefreshDrag() { return true; }
    // 底色老办法（负边距让位+孪生层+长高）在 TxfBaseColor；press 只停统一层归零/铺底。
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "TXF"; }
    @Override public String desc() { return "底部四格"; }
    @Override public String sortKey() { return "TXXF"; }
    @Override public int accent() { return 0xFFCCFE4F; }
    // 选中读原生 getCurrentTab，图标/文字色取原生实测。
    // 各页底色：切页复查根容器背景/Pager铺底/当前页预留（TxfBaseColor）。
    // 高亮跟原生：选中读 getCurrentTab 实测，文字色读 tv_tab_title 实测
    // （TxfHighlight），不扫 isSelected、不按图标主色猜文字色。
    @Override public int selectedIndex(View bar, List<View> cells) {
        return TxfHighlight.selectedIndex(bar, cells.size());
    }
    @Override public int[] labelColors(View bar, List<View> cells, int selected) {
        return TxfHighlight.labelColors(cells, selected);
    }
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        TxfBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        TxfBaseColor.onTeardown(bar);
    }
}
