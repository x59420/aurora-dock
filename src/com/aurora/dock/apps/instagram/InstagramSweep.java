package com.aurora.dock.apps.instagram;

/**
 * Instagram 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 Instagram 是谁。
 * 真实底栏（非虚拟）：开关按同类信息流应用（小红书）起步，真机验证后在本文件内调整。
 */
public final class InstagramSweep {

    private InstagramSweep() {}

    /** 「底栏那一带」按几何硬扫（不用管它挂在谁的树里）。 */
    public static boolean bandHardClear() { return true; }
    /** 底栏这一条上的底色要清干净。 */
    public static boolean forceBandClear() { return true; }
    /** 逐帧薄层守卫：宿主重建的实例第一帧就被压住。 */
    public static boolean stripGuard() { return false; }
    /** 允许「只装着底栏的包装容器」也摘背景。 */
    public static boolean bandColorFix() { return false; }
    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public static boolean zeroBarHeight() { return true; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /** 不给内容让位（不改宿主任何布局）。 */
    public static boolean noContentPull() { return false; }
    /** 走「让位」老流程。 */
    public static boolean legacyLayout() { return true; }
    /** 底栏不是 View 的宿主：需要虚拟底栏。Instagram 是真实底栏，不需要。 */
    public static boolean needsVirtual() { return false; }
}
