package com.aurora.dock.apps.instagram;

/**
 * Instagram 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 Instagram 是谁。
 * 真实底栏：开关按同类信息流应用（小红书）起步，真机验证后在本文件内调整。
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
    /** 不归零：归零会把内容容器拉长，信息流图片被放大、Reels 全屏页被拉伸下沉
     *  （2026-12-16 用户反馈）。原生栏靠 alpha 遮罩隐藏，布局原样不动。 */
    public static boolean zeroBarHeight() { return false; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /** 不给内容让位（不改宿主任何布局）：内容保持原尺寸原位置，Dock 盖在原生栏带上。 */
    public static boolean noContentPull() { return true; }
    /** 不走「让位」老流程（同上，防内容被负边距拉伸/下沉）。 */
    public static boolean legacyLayout() { return false; }
}
