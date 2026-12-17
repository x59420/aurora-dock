package com.aurora.dock.apps;

/**
 * 单个宿主的「差异表」（0.2.0）。
 *
 * 这一版把「如果是某家 App 就…」从共用代码里彻底搬出来了：
 * 每一家一个包（apps/&lt;app&gt;），自己那份 {@link HostAdapter} 只写自己的差异，
 * 通用值的默认实现就是「一个普通宿主」。
 *
 * 加一家 = 在 apps/ 下建一个包（Assets / Pages / Sweep / Adapter）+ {@link HostRegistry}
 * 里登记一行，不用碰任何别家的文件，也不会因为改一家把另一家改坏。
 */
public abstract class HostAdapter {

    // ---- 设置页分类 ----
    public static final String CAT_SOCIAL = "社交";
    public static final String CAT_VIDEO = "视频";
    public static final String CAT_SHOP = "购物";
    public static final String CAT_TOOL = "工具";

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

    /** 底栏默认格数（兜底用）。 */
    public int tabs() { return 5; }

    /** 读不到真实文字时的兜底文案。 */
    public String[] tabLabels() { return new String[]{"1", "2", "3", "4", "5"}; }

    /** 结构固定：读出来的格子少了，按这个数画。0 = 不强制。 */
    public int forcedTabs() { return 0; }

    /** 原生底栏带不带文字标签（只有图标的宿主返回 false）。 */
    public boolean nativeLabels() { return true; }

    /** 底栏顺序写死（格数对上就直接按表画）。 */
    public String[] fixedLabels() { return null; }

    /** 「四格一排 + 右边独立＋」的固定顺序。 */
    public String[] splitLabels() { return null; }

    /** 中间那颗「＋」单独拆到右边，自己是独立一颗。 */
    public boolean splitPlus() { return false; }

    /** 中间那颗＋留在格子里，但画成实色块。 */
    public boolean inlinePlus() { return false; }

    /** 原生底栏只有 4 格、发布键是栏外浮动按钮，但显示要五格：
     *  中间合成一格＋（tabMap 记 -1，点击转发给那颗原生浮动按钮），
     *  其余四格按原生下标映射（快手，用户决定放中间）。 */
    public boolean syntheticCenterPlus() { return false; }

    /** 中间那一格永远不是发布键。 */
    public boolean noCenterPlusSlot() { return false; }

    /** 发布键在底栏外面，必须按几何无条件去找。 */
    public boolean centerPlusAlways() { return false; }

    /** 点格子优先 performClick（不做假触摸）。 */
    public boolean clickFirst() { return false; }

    /**
     * 点格子「只点真实控件一次」（0.2.3）。
     *
     * 闲鱼 / 番茄：按 LiquidTab 的做法 —— 找真实控件 performClick 一次就结束，
     * 不派合成触摸、不补点、更不 setCurrentItem 翻页。以前是「触摸 + 240ms 后读不到页
     * 就强制翻页」，原生那一下其实已经响应了（动画还没走完），于是用户看到「点一下动两次」。
     */
    public boolean tapRealCellOnly() { return false; }

    /**
     * 铺底判据放宽（0.2.3，番茄）。
     *
     * 它的内容容器高度普遍是「屏高 − 底栏 − 顶部标签行」，跟「短了正好一个底栏」永远差一截，
     * 卡死这条判据就一次都铺不上；书架页是 Compose 瀑布流，顶部锚点会跟入场动画一起位移，
     * 被「挤走」误判还原之后那一页就永远铺不到底栏后面。
     */
    public boolean looseGrow() { return false; }

    /**
     * 铺底的「顶部锚点校验」豁免（0.2.7，联通 / 电信）。
     *
     * 校验是防「补高把顶部控件挤走」的，但运营商首页顶部轮播 / 公告 / 倒计时一直在动，
     * 锚点位移是常态 —— 校验每轮都把刚补好的高度还原、三振后 15 秒不再补，
     * 表现就是「底色偶尔去掉、立马又恢复」。这类宿主的补高只动内容容器高度、
     * 顶部控件不在被补容器里被挤，豁免校验、保留补高本身。
     */
    public boolean growAnchorExempt() { return false; }

    /** 显隐由每帧 preDraw 的原生行状态驱动（抖音，照 LiquidTab 原版），不走 200ms 轮询确认。 */
    public boolean frameVisibility() { return false; }

    /** 帧级原生行状态：true = 行在原位可显示，false = 行不在/被盖住，null = 不表态（走轮询判据）。 */
    public Boolean frameRowReady(android.app.Activity act) { return null; }

    /** 显隐走缩放收起动画（抖音：照 LiquidTab 的场景动画参数），而不是瞬时 alpha。 */
    public boolean collapseAnimation() { return false; }

    /** 正在翻页/滑动（抖音 feed 翻视频）：Dock 临时收成紧凑态，停稳后展开。 */
    public boolean scrollFlipping(android.app.Activity act) { return false; }

    /** 这一家的视频帧采样器（SurfaceControl 抓帧通道）；null = 走平台通用采样。 */
    public com.aurora.dock.VideoSampler videoSampler() { return null; }

    /** 视频已切 TextureView 且 painter 画树能实时带出视频纹理：玻璃走
     *  painter 实时采样（40fps），抓帧位图只垫底，不再压过 painter
     *  （位图泵只在 200ms 轮询里跑，5fps 就是用户说的采样延迟）。 */
    public boolean textureLiveBackdrop() { return false; }

    /** 采样泵自驱 40ms 一泵（不等 200ms 轮询 tick）：抓帧位图类宿主在
     *  采样页的玻璃背景只有 5fps、还叠一帧异步旧帧，就是用户说的采样
     *  延迟。是否真泵仍由 policy.needsBackdropPump() 每拍把关（拼多多
     *  只在多多视频/点我领券两页开，其它页不泵防 RN 闪）。 */
    public boolean fastBackdropPump() { return false; }

    /** 当前页禁止采视频帧（抖音商城页：只停视频采样，普通内容照常采）。 */
    public boolean videoSamplingBlocked(android.app.Activity act) { return false; }


    /** 右侧竖玻璃条（iPhone Duo 式，抖音点赞/评论/收藏/分享）：各家在自己
     *  分类里认原生控件并抓位图，null = 这一页没有竖条。平台只扩采样区+转发。 */
    public com.aurora.dock.SideRail sideRail(android.app.Activity act,
                                              android.view.ViewGroup bar) { return null; }

    /** 自绘图标保留原色，不按强调色再染一遍（贴吧那套实心态本身就是品牌紫）。 */
    public boolean keepsIconFill() { return false; }

    /** 未选中图标也保留官方原色（腾讯先锋未选中是灰色多层填充路径，tint 会压成黑剪影）。 */
    public boolean keepsIconLine() { return false; }

    /** 只有中间格保留原色两态（抖音双色＋/快手橙块＋），其余格照常着色。 */
    public boolean keepsCenterIcon() { return false; }

    /** 选中时图标弹一下（陌陌原生 SVGA 选中动画就是缩放回弹）。 */
    public boolean iconBounce() { return false; }

    /** 末格原生是用户头像（Instagram 个人主页 / YouTube「你」）：Dock 末格显示
     *  从原生底栏抓到的头像位图（裁圆、保留原色），抓不到退回自绘/内建图标。 */
    public boolean lastTabAvatar() { return false; }

    /** 这一格是不是「弹出型」的中间键（点了弹面板，不切 tab、选中态也不变）。 */
    public boolean popupSlot(int index) { return policy().popupSlot(index); }

    /** 二级页判据要不要「多验一轮」才认定（YouTube：返回键会一闪而过）。 */
    public boolean slowPushConfirm() { return false; }

    /** 「内容区整页换掉」就算压了新页、要收起 Dock（内容型宿主）。 */
    public boolean contentSwapCollapses() { return false; }

    /** 选中态是自绘的，`isSelected` 经常读不出来（闲鱼 / 番茄）—— 补点判据不能因读不到就放弃。 */
    public boolean selectionSelfDrawn() { return false; }

    /** 宿主自认选中格（快手/京东：靠标签颜色），返回显示格序号（声明格数坐标）；-1 = 不表态。探针表态时优先于 isSelected 扫描。 */
    public int selectedTabProbe(android.app.Activity act, android.view.ViewGroup bar,
                                java.util.List<android.view.View> tabs) { return -1; }

    /** 强调色直接用品牌色，不去读原生那一格（贴吧：原生是蓝，用户要的是紫）。 */
    public boolean brandAccentFirst() { return false; }

    /** 左侧抽屉（左上角菜单）打开时要收起 Dock。 */
    public boolean leftSheetHides() { return false; }

    /** 这家有一整屏竖版视频页（番茄「短剧」）：那一页不许下沉 / 不许让位。 */
    public boolean hasDramaPage() { return false; }

    /** 点格子直接对着宿主的真实控件发一次（找具名 View performClick），不走坐标触摸。 */
    public boolean directTapCell() { return false; }

    /** 中间那一格有自己的名字（「卖闲置」），画实色块时不要把文字改成「＋」。 */
    public boolean keepsPlusName() { return false; }

    /** 中间格不显示文字标签（闲鱼「卖闲置」用户定：只要图标，名字仅内部识别用）。 */
    public boolean plusNoLabel() { return false; }

    /** 中间格图标尺寸 dp（0 = 跟其他格恒 24dp）；闲鱼卖闲置去文字后放大填格。 */
    public float plusIconSizeDp() { return 0f; }

    /** 这一家的「底栏带」走它自己的那条流程（不走通用 takeOverBand）。 */
    public boolean separateBandPath() { return false; }

    /** 原生底栏的下内边距不许动（图标位置是从宿主抓的，动了整排图标会往上跳）。 */
    public boolean keepsBarPadding() { return false; }

    /** 布局一动就整页重排的宿主（RN / Yoga 渲染）：不走「回收占位」和「扫底栏带」这两条路。 */
    public boolean layoutSensitive() { return false; }


    /** 这一家的页面逻辑由 LiquidTab 移植层控制器驱动（抖音）：需要把胶囊高度喂给它。 */
    public boolean liquidTabPort() { return false; }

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

    /** 看整屏视频时收起 Dock。 */
    public boolean hidesInVideo() { return false; }

    /** 整屏视频只对某一格生效时的下标；-1 = 不限。 */
    public int videoTabIndex() { return -1; }

    /** 视频那一格的名字（读不到下标时按名字兜）。 */
    public String[] videoTabNames() { return new String[0]; }

    /**
     * 直接全屏视频流界面收起（用户 2026-12-16 定范围）：只有这类界面
     * （Reels / Shorts / 短剧 / 京东逛 / 淘宝逛逛 / 拼多多视频）上滑翻页时
     * Dock 收成左下角一颗按钮，回滑 / 点按钮 / 切 tab 展开。
     * 卡片点进去的不算（小红书），微信不需要，快手后面单独处理；
     * 抖音 2026-12-16 加入（朋友格 + 首页推荐/关注/同城/直播/热点频道）。
     * 返回视频流那一格下标；-1 = 这家不开。
     */
    public int feedCollapseTab() { return -1; }

    /** 视频流那一格的名字（下标读不到时按名字兜）。 */
    public String[] feedCollapseNames() { return new String[0]; }

    /**
     * 视频区保留原生（用户 2026-12-17 定：Instagram Reels / YouTube Shorts /
     * 番茄短剧 / 淘宝逛逛 / 京东逛 / 拼多多视频 / 支付宝视频，抖音快手排除）：
     * 这一格不抬控件、不去底色、不延伸铺底，页面布局原样交给宿主；
     * Dock 本体与上滑收起、采样照常。平台层在视频格跳过底色清扫/让位/
     * 占位回收并还原已摘的非底栏层，各家在自己分类里停自家抬高/延伸。
     * 默认 false = 照旧处理。
     */
    public boolean videoPageKeepNative() { return false; }

    /**
     * 选中态自绘、平台读不到格号的宿主（番茄短剧）自己判「现在是不是
     * 视频流界面」。返回 true 时平台直接认，且触摸旁观不再要求按下点
     * 下方有可滚动容器（Compose 竖版 pager 两条都读不到）。
     * 默认 false = 走平台下标/名字判定。
     */
    public boolean onFeedCollapsePage(android.app.Activity act,
                                      android.view.ViewGroup bar) { return false; }

    /** 走 LiquidTab 移植层的专用页面规则。 */
    public boolean hasLiquidTabRules() { return false; }

    /**
     * 这个候选节点不是真底栏、找栏时直接跳过（支付宝首页信息流的
     * MultiTabBarLayout：类名含 tabbar、整宽一排格子，几何判据会把它
     * 当底栏接管，真五格 TabWidget 反被顶掉）。默认不拒绝；
     * 哪家有这种「长得像底栏的假栏」哪家在自己分类里声明。
     */
    public boolean rejectBarCandidate(android.view.ViewGroup candidate) { return false; }

    /**
     * 这一家的页面规则（0.2.1）。
     *
     * 0.2.0 的 {@code HostChrome} 是按**日志短名**分派的，于是「联通」的短名是 LT、
     * switch 里写的是 UNICOM（永远进不去），快手 KS 根本没写（掉到 default）——
     * 这就是「重构完但没收尾」的那一处。现在改成每家自己实现这个方法，
     * 平台层只问一句，不再认识任何一家的短名 / 类名。
     */
    public void applyChrome(android.app.Activity act, android.view.ViewGroup bar, int origBarH) {
        if (hasLiquidTabRules()) com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
    }

    /**
     * 这一家**只许动底栏自己那一支**（抖音）。
     *
     * 用户的原始要求是「抖音只替换 dock，别的逻辑全部交官方」：它的列表 / 播放器 /
     * 浮层和底栏那一带是同一批节点，我们任何一次底色清扫都可能把画面扒掉。
     * 打开这一条之后，所有清扫入口（{@code maskBgOnly} / {@code maskOnce}）
     * 只要目标不在底栏子树里就直接返回 —— 页面一个节点都不碰。
     */
    public boolean onlyOwnBar() { return false; }

    /** 绘制前那一刀（SelfMask.enforceFrame）要不要上。微信 / YouTube 已经是「很完美」的两家，不往上加。 */
    public boolean frameEnforce() { return true; }

    /** 跳过「底栏父链三层逐层清背景」这条结构化压制（0.1.73 新增，自绘底栏的宿主会被它刷回来）。 */
    public boolean skipStructuralChrome() { return false; }

    /** 中间那颗「＋」画成方形底座（小红书）。 */
    public boolean plusSquareGlyph() { return false; }

    /** 中间那颗「＋」是宽形原色图标（抖音官方双色错位块），不裁圆、不垫底色。 */
    public boolean plusWideGlyph() { return false; }

    /** 底栏只有 4 格、里面没有＋（贴吧：发布键浮在底栏外面）。 */
    public boolean fourTabsWithoutPlus() { return false; }

    /** 每 12 秒把「底栏这一带」的层清单打进日志（底色定位用）。 */
    public boolean dumpsBand() { return false; }

    /**
     * 让位铺不成时，把「比屏底短一截的内容容器」按高度补到屏底（0.2.2）。
     *
     * 只给这几家用：番茄 / 腾讯先锋 / 联通 / 电信 / 阿里云盘。它们的底栏是自绘 /
     * Compose / 整屏 ConstraintLayout，**没有背景可摘**；内容容器的高度又是宿主自己
     * 算死的「屏高 − 底栏高」，底栏那一带压根没有像素 —— 摘谁都不画，玻璃透过去
     * 就是那条去不掉的底色。唯一没试过的一招就是把这个死高度补回屏底。
     *
     * 实现见 {@code GlassDockController#growContentToBottom}：只改 LayoutParams.height，
     * 原值记着、换页 / 拆 Dock 时原样还回去，改完 140ms 还会校验顶部锚点有没有被挤走。
     */
    public boolean bandFill() { return false; }
    /** 标签字号 sp（全宿主恒 12；个别家原生字小、看着大时自家声明调小）。 */
    public float labelTextSizeSp() { return 12f; }

    /**
     * 把 content 的「系统导航栏下内边距」归零（0.2.1）。
     *
     * 只给**窗口比屏幕短一截**的那家用：阿里云盘的底栏底边在 2687，屏底 2772，
     * 中间那 85px 是它自己按导航栏 inset 留出来的占位 —— 那一带没有任何页面像素，
     * 摘谁都不画，玻璃透过去就是那条死色。归零之后宿主会自己把内容铺下去，
     * 那一截就变成真画面（Dock 位置另有「屏底 − 导航栏」的钳制，不会被拽进手势条）。
     */
    public boolean zeroNavInset() { return false; }

    /** 图标两套都自绘（不碰原生 drawable）。 */
    public boolean selfDrawn() { return false; }

    /** 图标优先取宿主原生那一格。 */
    public boolean nativeFirst() { return false; }

    /** 底栏外壳像素压制（闲鱼的 id_indicator 外壳）：平台层按节拍调用，实现在各家 Chrome。 */
    public void suppressShellChrome(android.view.View bar) {}

    /** 直发点击：直接点目标格、只点一次（闲鱼）。返回 true = 已处理。 */
    public boolean directTap(android.view.View bar, int index, int barOrigH, int barZeroBottom) { return false; }

    /** 弹出格的真实点击目标 View（闲鱼的 post_wrapper 浮层），null = 没有。 */
    public android.view.View popupTarget(android.view.View bar) { return null; }

    /** 侧边抽屉 / 展开菜单是不是开着（快手首页左上角、我右上角）：开着就收 Dock，
     *  不碰宿主布局。默认不表态，各家在自己分类里按几何认。 */
    public boolean drawerOpen(android.app.Activity act, android.view.View decor, android.view.View bar,
                              android.view.View shield, android.view.View layerView) { return false; }

    /** 推入的二级页（别人主页等）是不是开在最上面：原生底栏原地不动、
     *  几何判据全不成立的那类，各家在自己分类里认（Instagram 返回键）。 */
    public boolean pushedPageOpen(android.app.Activity act, android.view.View decor,
                                  android.view.View bar, android.view.View shield,
                                  android.view.View layerView) { return false; }

    /** 评论区 / 底部弹层是不是开在最上面（YouTube 的 engagement_panel）。 */
    public boolean sheetOpen(android.app.Activity act, android.view.View decor, android.view.View bar,
                             android.view.View shield, android.view.View layerView) { return false; }

    /** 原生底栏被宿主藏起时是否仍保留玻璃（YouTube Shorts / Home）。null = 不表态。 */
    public Boolean retainWhenNativeHidden(android.view.View decor, android.view.View bar) { return null; }

    /** 这一页要整页冻结、一个像素都不碰（拼多多领券页）。 */
    public boolean onFrozenPage(com.aurora.dock.GlassDockController.Holder h) { return false; }

    /** 底栏让位整条自己管（拼多多 / 腾讯先锋）。返回 true = 平台层不再走通用让位。 */
    public boolean takeOverBand(android.app.Activity act, com.aurora.dock.GlassDockController.Holder h) { return false; }

    /** stripGuard 每帧扫（拼多多：同帧摘，不隔帧）。 */
    public boolean stripGuardEveryFrame() { return false; }

    /** 底色清扫的节拍除数（拼多多每 3 拍一次，其余每拍）。 */
    public int bandSweepTickMod() { return 1; }

    /** 导航栏只做轻量透明、不下沉页面（拼多多）。 */
    public boolean navBarLightOnly() { return false; }

    /**
     * Dock 收起时不还原系统导航栏（联通）。
     *
     * 默认收起就把导航栏颜色/窗口 flags 还给宿主、显示再压回透明 —— 显隐一翻转，
     * 还原那一帧系统按不透明画导航栏那一条、下一帧又透，用户看到的就是
     * 「导航栏那里闪一下再消失」。声明这条的宿主在 Holder 存活期间恒透明，
     * 只在拆除（teardown）时真正还原；代价是同 Activity 二级页导航栏也保持透明。
     */
    public boolean keepNavTransparentOnHide() { return false; }

    /**
     * 整家恒深色、玻璃恒深色（丝目）。
     *
     * 平台 hostDark 先看底栏文字色平均亮度：丝目未选中字 #5e5e68、
     * 选中白，平均过不了深色阈值，深页被判浅色，浅表面压深页成
     * 灰板、图标黑字，看着像视频区停采（2026-12-16 截图，官方包
     * 5.18.0 colors 实证：window #100e1c / mainTabBg #1f1f2f /
     * mainTabDefaultColor #5e5e68 / mainTabSelectColor 白，整家深色）。
     * 这类宿主在自己分类声明，平台不再猜。
     */
    public boolean darkGlass() { return false; }

    /** 内容让位确认（拼多多的 contentInset：只在值不同时写布局）。 */
    public void contentInset(android.app.Activity act, com.aurora.dock.GlassDockController.Holder h) {}

    /** 大促页（拼多多「错过等一年」：painter 不画内容）。 */
    public boolean onPromoPage(com.aurora.dock.GlassDockController.Holder h) { return false; }

    /** 挂自家专属 hook（贴吧发布键实验开关）。平台层在入口与 Application 建好后各调一次。 */
    public void installOwnHooks(ClassLoader cl) {}

    /** 设置变更后刷新自家控制器（微信 / QQ 的专用控制器）。 */
    public void applySettings() {}

    /** 内建原生图标资源·线框（R.drawable 数组，null = 这家没有内建资源）。表在各家 Assets。 */
    public int[] nativeIconLine() { return null; }

    /** 内建原生图标资源·实心（与线框同序）。 */
    public int[] nativeIconFill() { return null; }

    /** 格子数与官方不一致时，第 index 格用第几个内置图标；null = 平台层按 {0,1,2,3} 兜底。 */
    public int[] nativeIconSlots(int count) { return null; }

    /** 自绘图标顺序表·显式档：这个格子数下每格画什么形状（IconKind 编号）；null = 走 iconKindTable 比例兜底。 */
    public int[] iconKinds(int count) { return null; }

    /** 自绘图标顺序表·兜底表：格子数对不上显式档时按比例映射；null = 这家没有顺序表。 */
    public int[] iconKindTable() { return null; }

    /** 「购物/商城」画购物车而不是购物袋（小红书市集）。 */
    public boolean shopIconIsCart() { return false; }

    /** 「联系人」画通讯录本子而不是两个人（微信）。 */
    public boolean contactsIconIsBook() { return false; }

    /** 「同城/会玩」画定位针（闲鱼第二格）。 */
    public boolean cityIconIsPin() { return false; }

    /** 「消息」画单气泡带眼睛而不是通用气泡（闲鱼）。 */
    public boolean messageIconIsBubble() { return false; }

    /**
     * 本家标签→图标的覆盖表：同名标签在不同宿主画不同形状时用。
     * 认不出返回 -1，走平台通用映射。
     */
    public int iconKindForLabel(String label) { return -1; }

    /** 中间发布键画「卖」字圆钮而不是加号（闲鱼）。 */
    public boolean plusIconIsSell() { return false; }

    /** 中间发布键画圆角方块加号而不是圆圈加号（小红书）。 */
    public boolean plusIconIsSquare() { return false; }

    /** 「我的」画圆脸笑弧而不是人像剪影（闲鱼）。 */
    public boolean personIconIsFace() { return false; }

    /** 「首页」画五边形标记而不是房子（闲鱼）。 */
    public boolean homeIconIsXy() { return false; }

    // ---------------------------------------------------------------- 渲染策略

    /** 这家的渲染 / 让位策略（默认就是通用宿主那套）。 */
    public HostPolicy policy() { return HostPolicy.GENERIC_POLICY; }
}
