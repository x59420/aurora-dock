package com.hoverbar.app.apps.muse;

/** Muse 素材：包名与五格标签。图标运行时取宿主官方资源 aura_tab_*，不自绘。 */
public final class MuseAssets {
    public static final String PKG = MuseSpec.PKG;
    public static final String LABEL = "Muse";
    private MuseAssets() {}
    public static int tabs() { return 5; }
    public static String[] tabLabels() {
        return new String[]{"对话", "动态", "构想", "目标", "资料库"};
    }
    /** 官方图标资源名（21.0.0.28.138 拆包实测），顺序与标签对齐。 */
    public static String[] iconNames() {
        return new String[]{"aura_tab_chat", "aura_tab_feed", "aura_tab_ideas",
                "aura_tab_goals", "aura_tab_library"};
    }
}
