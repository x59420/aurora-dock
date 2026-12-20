package com.hoverbar.app.apps.alipay;

/**
 * 支付宝 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 支付宝 是谁。
 */
public final class AlipaySweep {

    private AlipaySweep() {}

    /** 「底栏那一带」按几何硬扫（不用管它挂在谁的树里）。 */
    public static boolean bandHardClear() { return false; }
    /** 底栏这一条上的底色要清干净。 */
    public static boolean forceBandClear() { return true; }
    /**
     * 逐帧薄层守卫开（日志 2026-12-17 01:11：底色摘掉 FrameLayout
     * 1280x241 后切页宿主又写回、反复摘，用户看到底色没去除）：
     * 宿主重建/写回的底色层第一帧就被压住，不再闪回。
     */
    public static boolean stripGuard() { return true; }
    /** 允许「只装着底栏的包装容器」也摘背景（底栏外壳 FrameLayout 同宽装饰层）。 */
    public static boolean bandColorFix() { return true; }
    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public static boolean zeroBarHeight() { return false; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /** 不给内容让位（不改宿主任何布局）。 */
    public static boolean noContentPull() { return true; }
    /** 走「让位」老流程。 */
    public static boolean legacyLayout() { return false; }
}
