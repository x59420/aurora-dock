package com.hoverbar.app.apps.youtube;

import com.hoverbar.app.UnifiedDock;

/**
 * YouTube规格（干净重写）：只写锚点和几何。
 * 只留原生图标进统一悬浮Dock：藏原生栏去底色，图标/文字/角标/选中实时取原生格子，点击转发原生，显隐跟原生。本家不再有控制器/图标/角标代码。
 */
public final class YoutubeSpec implements UnifiedDock.Spec {

    public static final String PKG = "com.google.android.youtube";
    public static final YoutubeSpec INSTANCE = new YoutubeSpec();

    private YoutubeSpec() {}

    @Override public String pkg() { return PKG; }
    @Override public String label() { return "YouTube"; }
    @Override public String anchorClass() { return "com.google.android.libraries.youtube.rendering.ui.pivotbar.PivotBar"; }
    @Override public String anchorId() { return null; }
    @Override public boolean collapseOnHide() { return true; }
    @Override public int collapseTab() { return 1; }
    @Override public String category() { return "视频"; }
    @Override public String shortName() { return "YT"; }
    @Override public String desc() { return "PivotBar 四格"; }
    @Override public String sortKey() { return "YT"; }
    @Override public int accent() { return 0xFFFF0033; }
}
