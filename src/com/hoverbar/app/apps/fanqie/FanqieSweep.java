package com.hoverbar.app.apps.fanqie;

/**
 * 番茄小说 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 番茄小说 是谁。
 */
public final class FanqieSweep {

    private FanqieSweep() {}

    /** 「底栏那一带」按几何硬扫（不用管它挂在谁的树里）。 */
    public static boolean bandHardClear() { return true; }
    /** 底栏这一条上的底色要清干净。 */
    public static boolean forceBandClear() { return true; }
    /** 逐帧薄层守卫：宿主重建的实例第一帧就被压住。 */
    public static boolean stripGuard() { return true; }
    /** 逐帧扫不隔帧（2026-12-22 用户：底色容易出现）：宿主切格/退出
     *  编辑会重建伴生层，隔帧扫最多晚一帧上屏露底色；遍历被几何
     *  裁到底栏带，开销几十节点。 */
    public static boolean stripGuardEveryFrame() { return true; }
    /** 允许「只装着底栏的包装容器」也摘背景。 */
    public static boolean bandColorFix() { return true; }
    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public static boolean zeroBarHeight() { return false; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /**
     * 不给内容让位（不改宿主任何布局）。
     *
     * 0.2.1：这一家改成**允许让位**。用户从 0.1.30 报到现在的「底色一直没去掉」，
     * 根子就在这儿：玻璃要透出画面，底栏那一带后面就必须有真像素。别家（小红书 /
     * 闲鱼 / 贴吧 / 淘宝）一直是靠让位解决的，这家从 0.1.73 起被一刀切成「页面零改动」，
     * 于是那条底色只能去求各种摘背景 —— 而它的底栏是自绘 / Compose 画的，没有背景可摘。
     */
    public static boolean noContentPull() { return false; }
    /** 走「让位」老流程。 */
    public static boolean legacyLayout() { return false; }
}
