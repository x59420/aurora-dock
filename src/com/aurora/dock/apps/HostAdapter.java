package com.aurora.dock.apps;

/**
 * 单个宿主的「差异表」（0.2.0）。
 *
 * 这一版把「如果是某家 App 就…」从共用代码里彻底搬出来了：
 * 每一家一个包（hosts/&lt;app&gt;），自己那份 {@link HostAdapter} 只写自己的差异，
 * 通用值的默认实现就是「一个普通宿主」。
 *
 * 加一家 = 在 hosts/ 下建一个包 + 一个 Profile + {@link Profiles} 里登记一行，
 * 不用碰任何别家的文件，也不会因为改一家把另一家改坏。
 */
public abstract class HostAdapter {

    // ---- 设置页分类 ----
    public static final String CAT_SOCIAL = "社交聊天";
    public static final String CAT_VIDEO = "视频内容";
    public static final String CAT_SHOP = "购物二手";
    public static final String CAT_TOOL = "工具其它";

    /** 包名。 */
    public abstract String pkg();

    /** 界面上显示的名字。 */
    public abstract String label();

    public String category() { return CAT_TOOL; }

    public String sortKey() { return label(); }

    /** 设置页每行右边那句小字。 */
    public String desc() { return ""; }

    /** 日志里的短名。 */
    public String shortName() { return "?"; }

    // ---------------------------------------------------------------- 识别 / 结构

    /** 这家有没有自己的专用控制器（微信 / QQ）。 */
    public boolean dedicated() { return false; }

    /** 底栏默认格数（虚拟底栏与兜底用）。 */
    public int tabs() { return 5; }

    /** 读不到真实文字时的兜底文案。 */
    public String[] tabLabels() { return new String[]{"1", "2", "3", "4", "5"}; }

    /** 结构固定：读出来的格子少了，按这个数画。0 = 不强制。 */
    public int forcedTabs() { return 0; }

    /** 底栏顺序写死（格数对上就直接按表画）。 */
    public String[] fixedLabels() { return null; }

    /** 「四格一排 + 右边独立＋」的固定顺序。 */
    public String[] splitLabels() { return null; }

    /** 中间那颗「＋」单独拆到右边，自己是独立一颗。 */
    public boolean splitPlus() { return false; }

    /** 中间那颗＋留在格子里，但画成实色块。 */
    public boolean inlinePlus() { return false; }

    /** 中间那一格永远不是发布键。 */
    public boolean noCenterPlusSlot() { return false; }

    /** 发布键在底栏外面，必须按几何无条件去找。 */
    public boolean centerPlusAlways() { return false; }

    /** 点格子优先 performClick（不做假触摸）。 */
    public boolean clickFirst() { return false; }

    /** 品牌色兜底（宿主自己的底栏取不到强调色时用）。 */
    public int accent() { return 0; }

    // ---------------------------------------------------------------- 底栏透明 / 底色

    /** 「底栏那一带」按几何硬扫（不用管它挂在谁的树里）。 */
    public boolean bandHardClear() { return false; }

    /** 底栏这一条上的底色要清干净。 */
    public boolean forceBandClear() { return true; }

    /** 逐帧薄层守卫：宿主重建的实例第一帧就被压住。 */
    public boolean stripGuard() { return false; }

    /** 允许「只装着底栏的包装容器」也摘背景。 */
    public boolean bandColorFix() { return false; }

    /** 原生底栏从布局里拿掉（高度归零，内容铺到屏底）。 */
    public boolean zeroBarHeight() { return false; }

    /** 只摘底栏自己的背景，底栏以外一个层都不碰。 */
    public boolean minimalSweep() { return false; }

    /** 不给内容让位（不改宿主任何布局）。 */
    public boolean noContentPull() { return true; }

    /** 走「让位」老流程（退回各自点名的那一版）。 */
    public boolean legacyLayout() { return false; }

    /** 需要虚拟底栏（底栏不是 View 的宿主）。 */
    public boolean needsVirtual() { return false; }

    // ---------------------------------------------------------------- 显隐判据

    /** 点开二级页（评论 / 转发 / 全屏播放）时跟着收。 */
    public boolean collapsesOnFullPage() { return false; }

    /** 「底栏被一整页盖住」这条判据算数。 */
    public boolean coversBarHides() { return true; }

    /** 「原生底栏被宿主隐藏」这条判据算数。 */
    public boolean ignoresBarVisibility() { return false; }

    /** 顶部出现返回键 / 订阅 / 作品，就算压了新的一页。 */
    public boolean backMeansPushed() { return false; }

    /** 底部评论 / 分享 / 更多面板打开就收。 */
    public boolean sheetsHide() { return false; }

    /** 二级页压在内容区上（不是带底栏的新页面）。 */
    public boolean swapsInContent() { return false; }

    /** 二级页塞在同一个分页容器里，换页判据照跑。 */
    public boolean pagedPushCounts() { return false; }

    /** 「内容区换了一整页」这条判据不算数。 */
    public boolean noContentSwap() { return false; }

    /** 一律显示优先，软判据不参与。 */
    public boolean stickyDisplay() { return false; }

    // ---------------------------------------------------------------- 视频 / 页面

    /** 视频流宿主（底栏背后是视频画面）。 */
    public boolean isVideoHost() { return false; }

    /** 视频页不采背景。 */
    public boolean skipsBackdropInVideo() { return false; }

    /** 看整屏视频时收起 Dock。 */
    public boolean hidesInVideo() { return false; }

    /** 整屏视频只对某一格生效时的下标；-1 = 不限。 */
    public int videoTabIndex() { return -1; }

    /** 视频那一格的名字（读不到下标时按名字兜）。 */
    public String[] videoTabNames() { return new String[0]; }

    /** 走 LiquidTab 移植层的专用页面规则。 */
    public boolean hasLiquidTabRules() { return false; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public boolean selfDrawn() { return false; }

    /** 图标优先取宿主原生那一格。 */
    public boolean nativeFirst() { return false; }

    // ---------------------------------------------------------------- 渲染策略

    /** 这家的渲染 / 让位策略（默认就是通用宿主那套）。 */
    public HostPolicy policy() { return HostPolicy.GENERIC_POLICY; }
}
