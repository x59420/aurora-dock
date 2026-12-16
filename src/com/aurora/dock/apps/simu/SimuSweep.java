package com.aurora.dock.apps.simu;

/**
 * 丝目 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 丝目 是谁。
 */
public final class SimuSweep {

    private SimuSweep() {}

    /** 「底栏那一带」按几何硬扫（不用管它挂在谁的树里）。 */
    public static boolean bandHardClear() { return false; }
    /** 底栏这一条上的底色要清干净。 */
    public static boolean forceBandClear() { return true; }
    /** 逐帧薄层守卫：宿主重建的实例第一帧就被压住。 */
    // 逐帧守卫开：原生底栏底 #1f1f2f 在 Dock 正下方露一条
    // （2026-12-16 截图取色 #211f2a），宿主写回要当帧压掉，
    // 系统导航栏那一条的薄层也靠它清。
    public static boolean stripGuard() { return true; }
    /** 允许「只装着底栏的包装容器」也摘背景。 */
    public static boolean bandColorFix() { return true; }
    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public static boolean zeroBarHeight() { return false; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /**
     * 不走通用内容让位：通用路把 container 铺到屏底，卡片底/列表末项
     * 就沉进 Dock 带点不到。丝目自己的让位在 SimuChrome——container
     * 下边距从原生 55dp 抬到 Dock 上方 4dp，内容底边完整露在 Dock
     * 上方（2026-12-16 用户：卡片底进 Dock 后点不到）。
     */
    public static boolean noContentPull() { return true; }
    /** 走「让位」老流程。 */
    public static boolean legacyLayout() { return false; }
}
