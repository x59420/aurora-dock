package com.hoverbar.app.apps.douyin;

import com.hoverbar.app.apps.HostAdapter;

/** 抖音素材与文案：包名、格数、标签、品牌色、设置页名字与描述。只放数据。 */
public final class DouyinAssets {

    public static final String PKG = "com.ss.android.ugc.aweme";
    public static final String LABEL = "抖音";
    /** 原生品牌红。 */
    public static final int ACCENT = -119723;

    private DouyinAssets() {
    }

    public static String category() { return HostAdapter.CAT_VIDEO; }
    public static String sortKey() { return "DY"; }
    public static String desc() { return "底部五格"; }
    public static String shortName() { return "DY"; }
    public static int tabs() { return 5; }
    public static String[] tabLabels() {
        return new String[]{"首页", "朋友", "＋", "消息", "我"};
    }
    public static String[] fixedLabels() { return tabLabels(); }
    /** 抖音红 #FE2C55：中间＋红影与选中（实心）图标/文字同色（用户2026-12-20同意改红色，推翻2026-12-19黑白口径）。 */
    public static int accent() { return ACCENT; }

    /** 选中（实心）四格标签统一抖音红，与实心图标同色；未选中不变，中间＋无文字。 */
    public static int selectedLabelColor() { return ACCENT; }
}
