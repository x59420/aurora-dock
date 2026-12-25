package com.hoverbar.app.apps.douyin;

import com.hoverbar.app.NativeBarDock;

/**
 * 抖音规格（干净重写）：只写锚点和几何。
 * 图标/文字/角标/选中/点击/显隐全是原生栏自己的，本家不再有控制器/图标/角标代码。
 */
public final class DouyinSpec implements NativeBarDock.Spec {

    public static final String PKG = "com.ss.android.ugc.aweme";
    public static final DouyinSpec INSTANCE = new DouyinSpec();

    private DouyinSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "抖音"; }
    @Override public String anchorClass() { return "android.widget.LinearLayout"; }
    @Override public String anchorId() { return "root_view"; }
    @Override public int clusterDp() { return 16; }
    @Override public int liftDp() { return 8; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "DY"; }
    @Override public String desc() { return "底部五格"; }
    @Override public String sortKey() { return "DY"; }
    @Override public int accent() { return 0; }
        @Override public boolean validate(android.view.ViewGroup bar) {
            // root_view 太通用：五格且至少三格是 BottomTab 才认（探针实测结构）。
            if (bar.getChildCount() != 5) return false;
            int tabs = 0;
            for (int i = 0; i < bar.getChildCount(); i++) {
                String n = bar.getChildAt(i).getClass().getSimpleName();
                if (n != null && n.contains("BottomTab")) tabs++;
            }
            return tabs >= 3;
        }
}
