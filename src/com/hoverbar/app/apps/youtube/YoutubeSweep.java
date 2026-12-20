package com.hoverbar.app.apps.youtube;

/**
 * YouTube 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 YouTube 是谁。
 */
public final class YoutubeSweep {

    private YoutubeSweep() {}

    /** 「底栏那一带」按几何硬扫（不用管它挂在谁的树里）。 */
    public static boolean bandHardClear() { return false; }
    /** 底栏这一条上的底色要清干净。 */
    public static boolean forceBandClear() { return false; }
    /** 不跑逐帧薄层守卫（2026-12-17 用户：「你」页隐私政策/服务条款被删）。
     *  守卫按几何认「整宽+薄+贴底栏带+有背景」的层：页脚链接行滚过 Dock
     *  带时正中判据，先被摘背景登记，宿主重绑刷回后 reclear 又改压 alpha，
     *  整行消失（同 Instagram 帖子下方误删）。YouTube 首页/「你」页都是
     *  整宽信息流，几何清扫只会误伤内容，关掉；底栏本体靠 alpha 遮罩。 */
    public static boolean stripGuard() { return false; }
    /** bandColorFix 只给 stripGuard 放行容器，守卫已关，一并关（不留死开关）。 */
    public static boolean bandColorFix() { return false; }
    /** 只许动底栏自己那一支，页面节点一个都不碰（同抖音/Instagram 口径）。
     *  maskBgOnly/maskOnce、LiquidTabPort 扫带、navStrip 直达摘背景都认
     *  这一条；滚动列表里误登记的层由 SelfMask 救援注销+还原 alpha。 */
    public static boolean onlyOwnBar() { return true; }
    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public static boolean zeroBarHeight() { return false; }
    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public static boolean minimalSweep() { return false; }
    /** 不给内容让位（不改宿主任何布局）。 */
    public static boolean noContentPull() { return true; }
    /** 走「让位」老流程。 */
    public static boolean legacyLayout() { return false; }
}
