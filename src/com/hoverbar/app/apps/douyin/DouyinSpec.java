package com.hoverbar.app.apps.douyin;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 抖音规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class DouyinSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.ss.android.ugc.aweme";
    public static final DouyinSpec INSTANCE = new DouyinSpec();

    private DouyinSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "抖音"; }
    @Override public String anchorClass() { return "android.widget.LinearLayout"; }
    @Override public String anchorId() { return "root_view"; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查（2026-12-27 对比旧扫描恢复，只动抖音）。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        DouyinBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        DouyinBaseColor.onTeardown(bar);
    }
    // 原生栏 alpha 写回拦截（旧版每帧复压的钩子版，只动抖音）。
    @Override public boolean keepNativeBarAlphaZero() { return true; }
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
