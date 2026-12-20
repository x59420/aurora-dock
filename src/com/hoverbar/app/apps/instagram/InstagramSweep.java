package com.hoverbar.app.apps.instagram;

/**
 * Instagram 的「让位与底色」开关：底栏归零、逐帧守卫、硬扫、内容让位、原生布局。
 *
 * 这里只声明这家走哪几条路，具体动作由平台层按这些开关执行；
 * 改这家不会影响别家，平台层也不知道 Instagram 是谁。
 * 真实底栏：开关按同类信息流应用（小红书）起步，真机验证后在本文件内调整。
 */
public final class InstagramSweep {

    private InstagramSweep() {}

    /** 不硬扫（2026-12-17 用户：首页帖子下方点赞/评论/简介经过 Dock 时被误删）。
     *  硬扫按几何认「整宽+贴底+不高」，feed 帖子下方滚过底栏带时正中判据：
     *  先被摘背景登记，宿主重绑刷回后 reclear 又改压 alpha，整块消失。
     *  这两个开关原是按小红书起步抄的、从没真机证明 IG 需要，关掉。 */
    public static boolean bandHardClear() { return false; }
    /** 不强清：force 会放行「滚动容器里的层也摘底色」（clearBandBgsUnder），
     *  IG 的帖子下方就在 RecyclerView 里，放行等于误删。同上关掉。 */
    public static boolean forceBandClear() { return false; }
    /** 只许动底栏自己那一支，页面节点一个都不碰（同抖音口径）。
     *  IG 首页是整宽信息流，任何按几何扫底栏带的清扫都会把滚过 Dock 的
     *  帖子下方（点赞/评论/简介）当底色层摘掉；底栏本体靠 alpha 遮罩+
     *  延伸链铺底，不需要扫页面。清扫入口 maskBgOnly/maskOnce 与
     *  LiquidTabPort 扫带、navStrip 直达摘背景都认这一条。 */
    public static boolean onlyOwnBar() { return true; }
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
