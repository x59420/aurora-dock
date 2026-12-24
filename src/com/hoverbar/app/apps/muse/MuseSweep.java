package com.hoverbar.app.apps.muse;

/**
 * Muse 的「让位与底色」开关。
 *
 * Compose 宿主：没有独立 View 的底栏，去底色/让位都不走宿主 View 树。
 * 这一版只做钩子探针，所有清扫/让位开关保持关闭（不动宿主任何布局）。
 */
public final class MuseSweep {

    private MuseSweep() {}

    public static boolean bandHardClear() { return false; }
    public static boolean forceBandClear() { return false; }
    public static boolean stripGuard() { return false; }
    public static boolean bandColorFix() { return false; }
    public static boolean zeroBarHeight() { return false; }
    public static boolean minimalSweep() { return false; }
    public static boolean noContentPull() { return true; }
    public static boolean legacyLayout() { return false; }
}
