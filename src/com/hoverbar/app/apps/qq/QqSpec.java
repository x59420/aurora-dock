package com.hoverbar.app.apps.qq;

import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.UnifiedDock;

/**
 * QQ规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class QqSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.tencent.mobileqq";
    public static final QqSpec INSTANCE = new QqSpec();

    private QqSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "QQ"; }
    @Override public String anchorClass() { return "com.tencent.mobileqq.widget.QQTabLayout"; }
    @Override public String anchorId() { return null; }
    @Override public boolean pressTransparentBase() { return true; }
    @Override public boolean collapseOnHide() { return false; }
    // 底色本家复查（2026-12-27 山口纠正补上，只补去底色）。
    @Override public void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        QqBaseColor.onSelectedChanged(bar, decor, selected);
    }
    @Override public void onTeardown(View bar) {
        QqBaseColor.onTeardown(bar);
    }
    @Override public String category() { return "社交"; }
    @Override public String shortName() { return "QQ"; }
    @Override public String desc() { return "原生底栏"; }
    @Override public String sortKey() { return "QQ"; }
    @Override public int accent() { return 0xFF0099FF; }
}
