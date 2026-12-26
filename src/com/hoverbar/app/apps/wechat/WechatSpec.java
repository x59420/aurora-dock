package com.hoverbar.app.apps.wechat;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * 微信规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class WechatSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.tencent.mm";
    public static final WechatSpec INSTANCE = new WechatSpec();

    private WechatSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "微信"; }
    @Override public String anchorClass() { return "com.tencent.mm.ui.LauncherUIBottomTabView"; }
    @Override public String anchorId() { return null; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查（2026-12-27 对比旧扫描恢复，只动微信）。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        WechatBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        WechatBaseColor.onTeardown(bar);
    }
    // 原生栏 alpha 写回拦截（旧版每帧复压的钩子版，只动微信）。
    @Override public boolean keepNativeBarAlphaZero() { return true; }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "WX"; }
    @Override public String desc() { return "原生四格"; }
    @Override public String sortKey() { return "WX"; }
    @Override public int accent() { return 0xFF07C160; }
}
