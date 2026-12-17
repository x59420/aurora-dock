package com.aurora.dock.apps.telecom;

/**
 * 中国电信 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 中国电信 是谁。
 *
 * 0.2.24 真机：底色已去除，但「会有东西消失」。收窄原则：布局改动只由
 * TelecomChrome 一家负责（单链补高 + padding 补偿 + 还原），平台层的
 * 通用让位/硬扫容器摘背景全部关掉，避免叠加延伸和误摘带内容容器；
 * 只保留底栏带薄叶子层的清扫（forceBandClear / stripGuard），底色不回闪。
 *
 * 0.2.25 真机：底色还是没有去除——薄叶子清扫 + TelecomChrome 铺底盖不住，
 * 底色是「只装着底栏的包装容器」画的。按原计划优先只重开 bandColorFix
 * 这一条（见下），bandHardClear / 平台让位继续关着，「东西消失」的
 * 叠加延伸机制不回来。
 */
public final class TelecomSweep {

    private TelecomSweep() {}

    /**
     * 「底栏那一带」按几何硬扫。关掉：killBandHard 会摘掉底栏带内高达
     * 2.6 倍底栏的整宽容器背景/前景，带内容的底部条（横幅/按钮条）会被摘秃，
     * 宿主刷回两次还会整层压 alpha ——「东西消失」的嫌疑之一。
     * 底色改由内容铺底（TelecomChrome）+ 薄叶子/包装容器清扫（bandColorFix）保证。
     */
    public static boolean bandHardClear() { return false; }
    /**
     * 关掉（2026-12-17 12:47 日志）：forceBandClear 的全树扫
     * clearBottomBandBgs 按几何摘底色，把页面底部 1116 宽的内容
     * 卡片（ConstraintLayout 1116x235 / LinearLayout 1116x439/463）
     * 反复摘秃——那是页面内容不是底色带，摘完露 #f8f8f8 正是
     * 用户看到的「底色还在」。底栏自身/伴生层由 TelecomChrome
     * guardBarTree + clearBandLayers + stripGuard 负责。
     */
    public static boolean forceBandClear() { return false; }
    /** 逐帧薄层守卫：宿主重建的薄叶子层第一帧就被压住（防底色闪回）。 */
    public static boolean stripGuard() { return true; }
    /**
     * 允许「只装着底栏的包装容器」也摘背景。0.2.25 真机底色仍在，重开：
     * stripGuard 的容器口子只放行整宽、高度 <=1.4 倍底栏、孩子 <=4 个、
     * 贴底栏带的容器，且只摘背景/前景 drawable，不动 alpha、不动子 View，
     * 视频/列表/RN 等受保护类一律跳过——不会吃掉内容元素。
     * 与 bandHardClear（2.6 倍高容器硬扫 + 整层压 alpha）不同，那条继续关。
     */
    public static boolean bandColorFix() { return true; }
    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public static boolean zeroBarHeight() { return false; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /**
     * 不给内容让位（平台层不改宿主任何布局）。
     *
     * 0.2.1 起这里是 false：平台 pullContentUnder（负底边距）+ bleedContent
     * （列表 paddingBottom 归零）+ growContentToBottom（多容器补高）一起跑，
     * 再叠 TelecomChrome 自己的 expand，延伸量成倍、锚底元素被推到屏外，
     * 就是 0.2.24「东西消失」的主要机制。现在改 true：平台只还原它以前
     * 改过的布局，铺底只由 TelecomChrome 的单链补高负责（见该文件）。
     */
    public static boolean noContentPull() { return true; }
    /** 走「让位」老流程。 */
    public static boolean legacyLayout() { return false; }
}
