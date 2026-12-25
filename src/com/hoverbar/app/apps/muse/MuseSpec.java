package com.hoverbar.app.apps.muse;

import com.hoverbar.app.NativeBarDock;

/** Muse 规格：Compose 宿主没有原生 View 底栏，锚点为空，走 MuseBarHook 钩子路。 */
public final class MuseSpec implements NativeBarDock.Spec {
    public static final String PKG = "com.facebook.aura";
    public static final MuseSpec INSTANCE = new MuseSpec();
    private MuseSpec() {}
    @Override public String pkg() { return PKG; }
    @Override public String label() { return "Muse"; }
    @Override public String anchorClass() { return null; }
    @Override public String anchorId() { return null; }
    @Override public int clusterDp() { return 0; }
    @Override public int liftDp() { return 0; }
    @Override public boolean collapseOnHide() { return false; }
    @Override public String category() { return "工具"; }
    @Override public String shortName() { return "MU"; }
    @Override public String desc() { return "五格"; }
    @Override public String sortKey() { return "MU"; }
    @Override public int accent() { return 0xFF0082FB; }
}
