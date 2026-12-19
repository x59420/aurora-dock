package com.aurora.dock.apps.douyin;

import com.aurora.dock.apps.HostAdapter;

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
    /** 抖音实心图标白/黑，不是品牌粉；文字跟图标走黑白，中间双色块用 ACCENT（用户2026-12-19定：文字跟随图标实际颜色，取消品牌强调色文字）。 */
    public static int accent() { return 0; }
}
