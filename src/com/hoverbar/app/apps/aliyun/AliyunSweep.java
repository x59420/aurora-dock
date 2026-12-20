package com.hoverbar.app.apps.aliyun;

/**
 * 阿里云盘 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 阿里云盘 是谁。
 */
public final class AliyunSweep {

    private AliyunSweep() {}

    /**
     * 0.2.38 用户反馈：底色已去除，但有点影响原生内容。日志（21:27 上传，
     * 含反馈时段）实证平台几套机制在重复动原生布局/内容：内容负底边距
     * 163px 让位、bandFill 把非整宽 WRAP_CONTENT 的 LinearLayout
     * （1176x-2）强制补高到 1735、硬扫/强清/逐帧守卫按几何摘底栏带
     * 薄层（文件行滚过 Dock 带正中判据，同 Instagram/YouTube 误删病）。
     * 这家的底色其实只靠三件自家精确动作就成立：AliyunChrome 把
     * fragment_container 改锚父底、壳层（tabBarContainer+bottomLine）
     * guardBackground 预登记、zeroNavInset 内容铺物理屏底。
     * 平台按几何扫页面节点的机制全部关掉，只动底栏自己那一支。
     */
    public static boolean bandHardClear() { return false; }
    public static boolean forceBandClear() { return false; }
    public static boolean stripGuard() { return false; }
    public static boolean bandColorFix() { return false; }
    /** 只许动底栏自己那一支，页面节点一个都不碰（同抖音/Instagram 口径）。 */
    public static boolean onlyOwnBar() { return true; }
    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public static boolean zeroBarHeight() { return false; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /**
     * 不给内容让位：平台负底边距 / bleedContent 清列表下内边距 /
     * bandFill 补高整段不跑（见上，日志实证它们在动原生内容）。
     * 内容铺底只走 AliyunChrome 改锚这一条自家路。
     */
    public static boolean noContentPull() { return true; }
    /** 走「让位」老流程。 */
    public static boolean legacyLayout() { return false; }
}
