package com.aurora.dock;

/**
 * 适配的宿主清单。
 *
 * 微信 / QQ 走各自那套专用识别（结构已知、页面语义明确），其余按几何 + 结构认：
 * 屏幕下方、整宽、够矮、里面有一排等宽可点格子。
 *
 * 这份清单是**唯一**的宿主来源：设置页按它生成、作用域按它写、注入按它放行。
 * 加宿主只改这里（外加 app/resources/META-INF/xposed/scope.list 与清单里的 queries，
 * 两处都是给 LSPosed / 系统的静态声明，没法在运行时生成），三处不会走散。
 *
 * 0.1.6 调整：
 *   · 去掉 Play 商店 / X / Threads / GitHub / Spotify —— 这五个整屏 Compose，
 *     原生底栏不是 View，只能靠「虚拟底栏」画一条替身，图标取不到、和原生永远对不上，
 *     不如不做；
 *   · 加入小红书 / 闲鱼 / 淘宝 / 拼多多 / 得物 / 百度贴吧 —— 都是原生 View 底栏，
 *     几何识别直接可用。
 */
final class Hosts {

    static final String WX = "com.tencent.mm";
    static final String QQ = "com.tencent.mobileqq";

    static final String YT = "com.google.android.youtube";

    static final String XHS = "com.xingin.xhs";
    static final String XIANYU = "com.taobao.idlefish";
    static final String TAOBAO = "com.taobao.taobao";
    static final String PDD = "com.xunmeng.pinduoduo";
    static final String DEWU = "com.shizhuang.duapp";
    static final String TIEBA = "com.baidu.tieba";
    static final String DOUYIN = "com.ss.android.ugc.aweme";
    static final String KUAISHOU = "com.smile.gifmaker";

    /** 阿里云盘 6.22.0（官方包解析确认：包名 com.alicloud.databox，BottomNavigationView）。 */
    static final String ALIYUN = "com.alicloud.databox";
    /** 腾讯先锋（官方包解析确认：包名 com.tencent.gamereva，自绘 LinearLayout 底栏）。 */
    static final String TXF = "com.tencent.gamereva";
    /** 番茄小说 7.4.7.32（包名 com.dragon.read，原生 View 底栏）。 */
    static final String FANQIE = "com.dragon.read";

    /** 京东（包名 com.jingdong.app.mall；MainFrameActivity，五格：首页 / 逛 / 消息 / 购物车 / 我的）。 */
    static final String JD = "com.jingdong.app.mall";
    /** 中国联通营业厅（包名 com.sinovatech.unicom.ui）。 */
    static final String UNICOM = "com.sinovatech.unicom.ui";
    /** 中国电信营业厅（包名 com.ct.client）。 */
    static final String TELECOM = "com.ct.client";

    // 0.1.20：按用户要求去掉 Instagram / 闲鱼 / 百度贴吧 / 抖音 / 快手 五个宿主。
    // 常量本身留着 —— 各条判据里还有 `X.equals(pkg)` 的引用，删常量只会换来一堆编译错误，
    // 从 ALL 里摘掉就够了：作用域、设置页、注入放行、日志短名全部以 ALL 为准。
    private static final String[] ALL = {
            WX, QQ, YT, XHS, XIANYU, TAOBAO, PDD, DEWU, TIEBA, ALIYUN, TXF, FANQIE,
            DOUYIN, KUAISHOU, JD, UNICOM, TELECOM };

    private static final String[] LABELS = {
            "微信", "QQ", "YouTube", "小红书", "闲鱼", "淘宝", "拼多多", "得物",
            "百度贴吧", "阿里云盘", "腾讯先锋", "番茄小说", "抖音", "快手",
            "京东", "中国联通", "中国电信" };

    private Hosts() {
    }

    static String[] all() {
        return ALL.clone();
    }

    static int count() {
        return ALL.length;
    }

    static boolean isHost(String pkg) {
        if (pkg == null) return false;
        for (int i = 0; i < ALL.length; i++) if (ALL[i].equals(pkg)) return true;
        return false;
    }

    static boolean isWechat(String pkg) {
        return WX.equals(pkg);
    }

    /**
     * 图标一律用我们自己按原生画的那套（{@link HostIcons}）。
     *
     * 0.1.27：用户要求**所有宿主**的 Dock 图标都改成自绘，不再从宿主底栏上截图取图。
     * 原因是截下来的图各家线宽 / 圆角 / 大小都不一样，缩到 24dp 还会发虚、缺角、
     * 偶尔抓到过渡帧；一排摆在一起明显不是一套。
     * 现在只保留自绘这一条路：形状按各家原生那一颗的真实语义画，
     * 颜色交给渲染层（未点击跟玻璃内容色、点击 / 拖动用宿主强调色）。
     */
    static boolean drawnIcons(String pkg) {
        return true;
    }

    /**
     * 这几家的图标**完全不碰原生**，两套全部由 {@link HostIcons} 照原生一比一画。
     *
     * 用户 0.1.29 的要求：微信 / YouTube 这两家已经完美（保持原样，一行不动）；
     * 其余的 QQ / 小红书 / 淘宝 / 拼多多 / 得物「做得很敷衍」——要么线框和实心不一致，
     * 要么长按拖动时实心不跟手。
     *
     * 根因就在取图那条路上：这几家的原生 drawable 大多只有一套（选中只换颜色、不换图），
     * 抓不到第二套就把线性版复制给实心版 → 拖动时根本没有实心图可跟；
     * 偶尔抓到的两张又压根不是一个图形（淘宝首页未选中是小房子、选中是「淘」logo）。
     * 所以这五家一律走自绘：一个形状两种画法，线框描边、实心填色，细节天然对得上。
     */
    static boolean selfDrawn(String pkg) {
        if (pkg == null) return false;
        return QQ.equals(pkg) || XHS.equals(pkg) || TAOBAO.equals(pkg)
                || PDD.equals(pkg) || DEWU.equals(pkg);
    }

    static boolean isQq(String pkg) {
        return QQ.equals(pkg);
    }

    /** 微信 / QQ 有自己的专用控制器；其余走通用识别。 */
    static boolean isDedicated(String pkg) {
        return isWechat(pkg) || isQq(pkg);
    }

    /**
     * 点开二级页（评论 / 转发 / 全屏播放）时，Dock 要不要跟着收。
     *
     * 只给内容型宿主开：Instagram / YouTube 的这些页面是整块换掉的，底栏节点还在原位，
     * 几何判据一律判"该显示"，可放在那一页就是挡路（用户报的就是这个）。
     * 电商那几个（淘宝 / 拼多多 / 闲鱼 / 得物 / 贴吧）的二级页仍然带底栏，
     * 收掉反而像"模块又失效了"，所以不开。
     */
    static boolean collapsesOnFullPage(String pkg) {
        return YT.equals(pkg);
    }

    /**
     * 「底栏被一整页盖住」这条判据对它是误报（拼多多）。
     *
     * 拼多多切 tab / 开「点我领券」时，整页内容会铺到底栏上方（SwipeLayerParent 那种
     * 透明整屏容器、领券页顶上还有一块自动播放的预览视频），五个采样点能摸到四个「整页」，
     * 判据连续两轮成立就把 Dock 收掉，几百毫秒后又自愈放回 —— 用户看到的就是
     * 「点我领券一直闪」。这家真正的二级页都是新的 Activity，交给 onPageStarted 就够。
     */
    static boolean coversBarHides(String pkg) {
        // 0.1.54（用户点名「抖音还有好多界面都不对劲，重来，只替换底栏」）：
        // 抖音退出这条判据。它的内容（视频流、详情、直播）本来就铺满全屏、压在底栏那一带，
        // 五个采样点几乎每一页都能摸到「一整页」，判据于是随页面来回成立 / 失效 ——
        // 用户看到的就是「好多界面 Dock 位置和显隐都不对」。
        // 现在这一家只看原生底栏自己：底栏在就显示、底栏不在就收（外加换 Activity）。
        if (DOUYIN.equals(pkg)) return false;
        return !PDD.equals(pkg);
    }

    /**
     * 「原生底栏被宿主隐藏」这条判据对它是误报，不能拿它收 Dock。
     *
     * 拼多多切 tab 时会把 PddTabView 自己 setVisibility 一下（换页动画 / 重建），
     * 底栏其实还在原位。我们一看到它 GONE 就收 Dock，几百毫秒后又看到它回来，
     * 用户看到的就是「点我领券这个 tab 一直在闪」。这家的页面切换靠「上面压了另一页」
     * 那条判据就够（进商品详情是新的 Activity），底栏可见性不用管。
     */
    static boolean ignoresBarVisibility(String pkg) {
        // 0.1.52（用户点名）：拼多多也交还给原生。
        //
        // 用户的原话是「一直闪的那个界面的逻辑全部按它的来（PddLG），它等于是完全
        // 交给官方自己来控制」。PddLG 的 README 里写得很清楚：它只做布局手术 +
        // 清底栏背景，**不动窗口、不动页面、不做任何页面级判据** —— 显隐就是
        // 底栏自己什么时候在、什么时候不在。
        //
        // 以前这一家被单独排除掉（忽略底栏可见性），等于我们自己替它决定显隐，
        // 所以「多多视频」这类页面只能靠猜视频格。现在不猜了。
        return false;
    }

    /**
     * 顶部出现「返回 / 订阅 / 作品」这类标记，就说明压上了新的一页（不是主页面）。
     *
     * 用户报的：YouTube 首页 / Shorts 进别人主页、抖音进别人主页、快手进别人主页，
     * Dock 都不收。这几家的二级页是「同一个底栏 + 上面换一页」，底栏节点还在原位，
     * 几何判据全判「该显示」；而它们的分页容器又会把内容层的实例换掉，
     * 换页判据要么跳过、要么认不出来。这几家的二级页有一个共同点：
     * 顶部一定有返回键；YouTube 频道页还有「订阅」，抖音 / 快手的个人主页有「作品」。
     */
    static boolean backMeansPushed(String pkg) {
        // 0.1.52：抖音退出（同上，只认原生底栏）。
        return YT.equals(pkg) || KUAISHOU.equals(pkg);
    }

    /**
     * 底部评论 / 分享 / 更多面板打开就收起。
     *
     * 以前只有 Instagram / YouTube 吃这条，抖音「视频区点评论」、快手「精选点评论」
     * 就一直不收 —— 它们的面板和 YouTube 一样是从下面升上来的整宽面板。
     */
    static boolean sheetsHide(String pkg) {
        // 0.1.52：抖音退出（同上）。
        return YT.equals(pkg) || KUAISHOU.equals(pkg);
    }

    /**
     * 「四格一排 + 右边独立＋」宿主的固定顺序（原生标签认不出来 / 认成角标数字时兜底）。
     *
     * 抖音原生是 首页 / 朋友 / ＋ / 消息 / 我；快手是 首页 / 精选 / ＋ / 消息 / 我。
     * 用户报「消息那一格变成了一个人头图标、文字也没了」—— 那一格读出来的名字是角标数字，
     * 认不出语义就退回原生位图，图标和文字就一起跑了。按这张表兜住就不会再错。
     */
    static String[] splitLabels(String pkg) {
        if (KUAISHOU.equals(pkg)) return new String[]{"首页", "精选", "消息", "我"};
        return null;
    }

    /**
     * 这几家的底栏顺序是**固定的**，直接按这张表画，不再看读出来的文字。
     *
     * 用户 0.1.49 点名：「抖音 dock 顺序为 首页 / 朋友 / 消息 / 我（现在消息那格显示的是我）」，
     * 「贴吧顺序为 首页 / 进吧 / 小卖部 / 消息 / 我的」。
     *
     * 根因在抖音：玻璃里那五格里有一颗是发布键，某一版没认出来 → 没拆 → 五格都在，
     * 兜底表却按四格填，于是第 3 格拿到「消息」、第 4 格拿到「我」—— 消息变成了人像。
     * 与其继续猜，不如把这三家的顺序写死：格数一对上就直接按表画。
     */
    static String[] fixedLabels(String pkg) {
        if (KUAISHOU.equals(pkg)) return new String[]{"首页", "精选", "消息", "我"};
        if (TIEBA.equals(pkg)) return new String[]{"首页", "进吧", "小卖部", "消息", "我的"};
        // 0.1.76（用户第 5 条）：京东固定五格。接管那一轮只读出三格时按这张表补齐，
        // 否则后两格没有文字、图标和名字也对不上。
        if (JD.equals(pkg)) return new String[]{"首页", "逛", "消息", "购物车", "我的"};
        return null;
    }

    /**
     * 底栏那一条必须**硬扫**干净的宿主（用户 0.1.49 点名）。
     *
     * 闲鱼 / 番茄小说 / 小红书 / 阿里云盘：日志里都能看到「和底栏同框的兄弟层」——
     * 尺寸和底栏一模一样、自己带一个 ColorDrawable、没有子 View，就是它把那条底色
     * 画在已经铺到底的内容上面。普通清扫会因为它挂在列表 / 分页里、或者「类名像内容控件」
     * 而被跳过；这一条只按几何认，摘背景 + 必要时压 alpha，不动子 View。
     */
    static boolean bandHardClear(String pkg) {
        if (pkg == null) return false;
        // 0.1.52（用户点名）：抖音从这里退出 —— 用户要「只替换 dock，其它逻辑全部交官方」，
        // 那就连底栏这一带的强行清扫也不做，只摘底栏自己的背景。
        // 0.1.76（用户第 6 条）：补上中国电信 / 中国联通 —— 这两家和阿里云盘同构，
        // 底栏外面那层「和底栏同框、自己画底色」的兄弟层以前根本没进这条硬扫。
        // 0.1.78（用户：拼多多底色要回到去掉了的那一版）：把拼多多也放进硬扫。
        // 它那条底色其实是「和底栏同框、自己画 ColorDrawable」的兄弟层，
        // 普通清扫会因为挂在列表 / 分页里被跳过 —— 0.1.69 那会儿能去掉正是走了按几何硬扫。
        // 硬扫只摘背景 drawable、不动子 View、不改布局，所以不会把页面顶重排（闪的根子是改布局）。
        return XHS.equals(pkg) || XIANYU.equals(pkg) || FANQIE.equals(pkg)
                || ALIYUN.equals(pkg) || KUAISHOU.equals(pkg)
                || TELECOM.equals(pkg) || UNICOM.equals(pkg) || PDD.equals(pkg);
    }

    /**
     * 底栏这一条上的底色必须清干净（小红书 / 闲鱼 / 快手）。
     *
     * 这三家的底栏底色是「底栏 + 系统导航栏」一整块容器画的，而且常常挂在列表 / 分页里，
     * 以前被「不在滚动容器里」这条整段跳过 —— 用户看到的就是「四个 tab 的原生底色又回来了」。
     * 只摘背景 drawable、不动子 View，所以放行是安全的。
     */
    static boolean forceBandClear(String pkg) {
        // 0.1.45：不再一家一家点名。
        //
        // 用户连着几版都在问「为什么这几个软件的底色还是去不掉」——根因不在名单，
        // 而在两件事：① 清完又把同一个颜色「下沉」回窗口根，等于原地铺了一遍；
        // ② 只有名单里的宿主才跑强行清扫，名单外的（淘宝 / 拼多多 / 得物）那条色带
        //    只有普通清扫，宿主一刷回来就留着。
        // 现在凡是走通用识别、又要底栏透明的宿主，一律走强行清扫那一条路。
        if (pkg == null) return false;
        // 0.1.52（用户点名抖音）：「只替换 dock，其它所有逻辑全部交给官方控制」。
        // 抖音不再做底栏那一带的强行清扫 —— 只摘底栏自己的背景。
        if (WX.equals(pkg) || QQ.equals(pkg) || YT.equals(pkg) || DOUYIN.equals(pkg)) return false;
        return true;
    }

    /**
     * 底栏那一带的「逐帧守卫」（0.1.58）。
     *
     * 报的这几家（番茄 / 闲鱼 / 拼多多 / 阿里云盘 / 快手 / 抖音消息页）在日志里是同一个形状：
     * 我们确实摘过那层底色（`底栏底色摘掉 … View 1280x143`），可**宿主过一两秒就把那一层
     * 建成一个新的实例**（或者换页时整层重建），新一轮的真实实例不在 SelfMask 的登记表里，
     * 于是那一帧又画出了颜色。600ms / 1.8s 轮询永远比它慢半拍。
     *
     * 这里不再按「谁的哪一层」猜，改成每一帧绘制前扫一遍**底栏这一条里、整宽、很薄的叶子层**：
     * 有底色的当场摘掉并登记，宿主下一帧再建新的也无所谓，下一帧还在同一个位置压住。
     * 只认几何 + 叶子 + 薄，容器 / 列表 / 视频 / 内容控件一律不碰。
     */
    static boolean stripGuard(String pkg) {
        if (pkg == null) return false;
        // 0.1.76（用户第 6 条）：电信 / 联通也接进逐帧守卫。
        return FANQIE.equals(pkg) || XIANYU.equals(pkg) || PDD.equals(pkg)
                || ALIYUN.equals(pkg) || KUAISHOU.equals(pkg)
                || TELECOM.equals(pkg) || UNICOM.equals(pkg);
    }

    /**
     * 这些宿主「点开二级页」是压在内容区上面的一整页（不是带底栏的新页面），
     * 底栏那一带量不出「被盖住」（内容已经铺到底栏下面了），只能从内容区判。
     *
     * 用户报的：抖音首页左上角菜单 / 我 tab 右上角菜单 / 进别人主页、YouTube 从首页或
     * Shorts 进别人主页、Instagram 点分享 —— 都是这种。判断时会跳过「分页容器里的 tab 页」
     * 和「刚点过玻璃格子」的那一下，所以换 tab 不会被误收。
     */
    static boolean swapsInContent(String pkg) {
        // 0.1.52（用户点名）：抖音退出所有“自己猜页面”的判据，显隐只跟原生底栏。
        return KUAISHOU.equals(pkg) || YT.equals(pkg);
    }

    /**
     * 二级页也塞在同一个分页容器（ViewPager / ViewPager2）里的宿主：换页判据要照跑。
     *
     * 用户报「YouTube 首页和 Shorts 进别人主页 Dock 不收」：YouTube 把频道页当一个新的
     * 分页页面塞进主容器里，几何上看和「切 tab」一模一样，旧判据一律跳过 —— 于是永远不收。
     * 现在允许认，但「刚切过 tab」那一下由底栏选中态变化挡掉（见 refreshTabs）。
     */
    static boolean pagedPushCounts(String pkg) {
        return YT.equals(pkg);
    }

    /**
     * 视频流宿主：底栏背后是正在播的视频画面。
     *
     * 抖音 / 快手这类宿主，底栏那一带背后是 VideoView / TextureView 的实时画面，
     * 玻璃要透出的是视频的模糊与折射，而不是页面底色 —— 所以取景必须走窗口直采
     * （PixelCopy 会把视频层一起采进来），内容也要真的铺到底栏下面。
     */
    static boolean isVideoHost(String pkg) {
        return DOUYIN.equals(pkg) || KUAISHOU.equals(pkg);
    }

    /**
     * 「＋」从中间那一格拆出来，放到右边当一颗独立悬浮按钮。
     *
     * 用户明确要的就是抖音 / 快手这个形状：左边四格是一整条胶囊，
     * ＋ 紧挨着它右边、自己是单独一颗。宿主原生是「四格 + 中间发布键」，
     * 玻璃这边只画四格，中间那格交给右边那颗按钮转发。
     */
    static boolean splitPlus(String pkg) {
        // 0.1.49：贴吧从这里拿掉。
        //
        // 用户这回说得很具体：「贴吧 dock 不需要右边那个＋，顺序是 首页 / 进吧 /
        // 小卖部 / 消息 / 我的」。它的底栏本来就是五个 tab（中间那格是「小卖部」*），
        // 上一版把中间那格当成发布键拆掉了 —— 于是 4 格 + 右边凭空多一颗＋。
        // 现在贴吧不拆：五格原样画，原生那颗浮动＋照旧单独压掉。
        // 0.1.76（用户第 8 条）：抖音退出 —— 不再做「四格 + 右边独立＋」，
        // 抖音的五格 / 中间发布键原样交给 LiquidTab 那份控制器与 adapter。
        return KUAISHOU.equals(pkg);
    }

    /**
     * 「＋」还留在原来那一排里，但画成一块实色（贴近宿主原生那颗按钮）。
     * 贴吧原生那颗＋就是一块蓝色实心圆角块。
     */
    static boolean inlinePlus(String pkg) {
        // 小红书（0.1.36 用户点名）：中间那颗＋要**固定红**那一套，不跟选中态走 ——
        // 交给渲染层画成一块实色圆角块 + 白加号。
        //
        // 贴吧 0.1.48 从这里拿掉了：它的＋现在跟抖音一样拆到右边当独立一颗（见 splitPlus），
        // 中间那一格不再是＋，所以不需要「在格子里画实色块」这条。
        //
        // 0.1.52（用户点名闲鱼）：中间那一格「卖闲置」原生就是一颗黄色圆按钮，
        // 用户要「dock 中间的『卖』图标默认为黄色」。渲染层现在会按「这一格自带图标」
        // 画成黄底 + 白色图标（不是加号），所以这一家只需要进这张表。
        return XHS.equals(pkg) || XIANYU.equals(pkg);
    }

    /**
     * 扇形 Dock：平时只剩一颗玻璃球贴在右边，点开五个控件沿弧线散开。
     *
     * 只对抖音开。其它宿主仍然是一排胶囊 —— 用户明确说过「只动抖音，别的地方不要动」。
     */
    static boolean fanDock(String pkg) {
        // 0.1.47：用户点名「抖音 dock 恢复到原来的悬浮完整 dock」——
        // 扇形（一颗球点开散开五个）从这一版起不再启用，抖音和别家一样是一排玻璃胶囊，
        // 左边四个 tab、右边一颗独立的＋。方法留着（渲染器还认这个开关），只是不再对谁为 true。
        return false;
    }

    /**
     * 这一页是视频流：不采背景，只用玻璃本身的半透明 + 动态深浅色。
     *
     * 抖音的首页 / 朋友、快手的精选，底栏背后是视频画面，窗口直采经常只能拿到黑帧
     * （受保护 / SurfaceView 抓不到），采回来的图反而让玻璃发黑、还不稳。
     * 用户要的是「视频区就别采背景了，玻璃样式就行」。
     */
    static boolean skipsBackdropInVideo(String pkg) {
        return DOUYIN.equals(pkg) || KUAISHOU.equals(pkg);
    }

    /**
     * 看整屏视频时把 Dock 收起来（滑走再出来）。
     *
     * 用户点名的是拼多多「多多视频」：那块视频占满整屏，Dock 压在上面挡字幕 / 进度条。
     * 抖音 / 快手不在这里 —— 它们首页就是视频流，Dock 必须一直在。
     */
    static boolean hidesInVideo(String pkg) {
        // 0.1.42：淘宝也走这条。用户报「点视频 tab 后 Dock 还挂着，得开始翻视频才收」——
        // 两家的视频页都是「底栏不动、上面那一格换成视频流」，按选中的格子判最直接。
        // 0.1.52（用户点名）：拼多多从这里拿出去 —— 它现在整条显隐都交给原生底栏，
        // 不再按「视频格」自己猜（见 PddLG：它完全不判页面）。淘宝保持原样。
        //
        // 0.1.58（用户第 3 条，说得很清楚）：拼多多要回来。
        //   「多多视频我就是要点进去就隐藏 dock，点左上角箭头返回或者系统两侧的返回
        //     就可以恢复显示 dock 了（现在也是这个逻辑，等于不用动）」——
        //   恢复靠的就是「回到别的 tab → 不在视频格 → 显示」这条，本来就有，
        //   缺的只是「进多多视频那一格就收起」。
        //   0.1.57 担心的「收起来就没有出口」也不成立：原生底栏只是被压透明、
        //   点击照样转发给宿主，返回一步就回到首页那一格。
        return TAOBAO.equals(pkg) || PDD.equals(pkg);
    }

    /**
     * 「整屏视频自动收起」只对某一格生效时，返回那一格的下标；<0 = 不限。
     *
     * 拼多多的问题是：领券页顶上那块自动播放的预览视频按几何看也够大、也盖住底栏，
     * 于是判据每轮都成立 → 收起、2 秒后放开、再收起，用户看到的就是「一直闪」。
     * 真正的整屏视频只出现在「多多视频」那一格（底栏第 2 格），按选中的格子卡住即可。
     */
    static int videoTabIndex(String pkg) {
        // 淘宝：首页 / 视频 / 消息 / 购物车 / 我的；拼多多：首页 / 多多视频 / 聊天 / 领券 / 个人中心。
        // 两家都在第 2 格（下标 1）。
        if (TAOBAO.equals(pkg)) return 1;
        // 0.1.58：拼多多回到这张表（名字读得到时仍以名字为准，见 onVideoTabOf）。
        if (PDD.equals(pkg)) return 1;
        return -1;
    }

    /** 视频那一格的名字（读不到下标时按名字兜）。 */
    static String[] videoTabNames(String pkg) {
        if (PDD.equals(pkg)) return new String[]{"多多视频", "视频"};
        if (TAOBAO.equals(pkg)) return new String[]{"视频", "逛逛"};
        return new String[0];
    }

    /** 中间那颗「＋」不在底栏格子里、必须无条件按几何去找的宿主（贴吧）。 */
    static boolean centerPlusAlways(String pkg) {
        return TIEBA.equals(pkg);
    }

    /**
     * 底栏中间那一格**永远不是发布键**的宿主（贴吧）。
     *
     * 用户报：「贴吧 dock 中间怎么还是＋的图标，不是已经改为小卖部了吗，文字和图标没有同步」。
     * 根因：贴吧底栏中间那格是宿主自己画的蓝色圆＋（没有文字、没有 contentDescription），
     * 被判成「发布键」→ 那一格的文字被改成「＋」、图标也跟着画＋，把「小卖部」顶掉了。
     *
     * 实际上贴吧的发布键是**浮在底栏外面**的一颗独立按钮，五个格子就是五个真 tab：
     * 首页 / 进吧 / 小卖部 / 消息 / 我的。所以这一家不认中间格，浮动那颗交给
     * {@link #centerPlusAlways(String)} 单独按几何压掉。
     */
    static boolean noCenterPlusSlot(String pkg) {
        // 0.1.76（用户第 8 条）：抖音也进来 —— 它中间那格是原生发布键，
        // 我们不再把中间那格当「＋」拆 / 压（那套是我们自己的适配，已经删掉）。
        // 五格原样画，点击原样转发给它自己。
        return TIEBA.equals(pkg) || DOUYIN.equals(pkg);
    }

    /**
     * 直接让原生底栏「从布局里消失」的宿主（高度归零）。
     *
     * 用户连着几版都在问「小红书 / 闲鱼 / 番茄 / 阿里云盘那条底色到底能不能去掉」。
     * 以前试过的是：摘底栏背景、摘外层容器、摘同框兄弟、摘底栏带叶子、压 alpha、
     * 内容负边距让位、放开父容器裁剪……全都没有真正解决 —— 因为**那条色根本不是
     * 某一层画的，而是「底栏还占着布局」这个事实本身**：页面内容到它上沿就结束了，
     * 它下面没有任何像素，把底栏画透明，露出来只能是窗口底色。
     *
     * 这一版换的是另一条路：把底栏自己的 LayoutParams.height 改成 0。
     * 宿主会当作「这一页没有底栏」重新布局，内容区自然长到屏幕最底；玻璃仍在原来的
     * 高度上画（几何用归零前记下来的矩形还原），点击照旧转发给原生格子。
     *
     * 拼多多不在里面（布局一动它就闪），抖音 / 快手也不在（视频画面不能被拽）。
     */
    static boolean zeroBarHeight(String pkg) {
        if (pkg == null) return false;
        // 0.1.76（用户第 3、4 条）：闲鱼 / 小红书回到 0.1.70 的行为 ——
        // 那个版本这两家走的是「底栏高度归零 + 内容铺到屏底」，底栏位置和底色都是对的；
        // 0.1.73 把整条路线关掉之后，它们的 Dock 位置跟着原生底栏一起落到了手势条上。
        // 只放这两家，其它宿主保持 0.1.75 的做法（阿里云盘 queda 在下沉那条投诉里，不放）。
        return XHS.equals(pkg) || XIANYU.equals(pkg);
    }

    static String label(String pkg) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].equals(pkg)) return LABELS[i];
        return pkg == null ? "" : pkg;
    }

    /**
     * 需要「虚拟底栏」（画一条替身底栏）的宿主。
     *
     * 0.1.6 起一个都不留：整屏 Compose 的那五个已经从这个模块里去掉了，
     * 现在这七个宿主底栏都是原生 View，几何识别能直接认到真节点。
     * 方法保留，是因为接管逻辑里还有这条分支，留一个统一的开关比到处删干净更安全。
     */
    static boolean needsVirtual(String pkg) {
        // 0.1.76：Spotify 按用户要求取消，现在一个宿主都不走虚拟底栏。
        return false;
    }

    /**
     * 这一格必须用宿主自己的图标，不要换成我们画的那套线稿。
     *
     * 0.1.20：用户要求「dock 图标改为原生图标（只改图标）」—— 现在是**所有宿主每一格**
     * 都取宿主底栏里那一格自己的图标位图；取不到（还没布局 / 是自绘 View）才退回线稿。
     * 颜色仍由玻璃层统一着色：选中那颗是强调色，其余跟随玻璃内容色，所以选中态不会丢。
     */
    static boolean nativeIconAt(String pkg, int index, int count) {
        return true;
    }

    /**
     * 图标**先取宿主原生那一格**，取不到才用我们自绘。
     *
     * 0.1.47 曾经对贴吧开过：想「移植原生图标」。结果翻车 ——
     * 贴吧原生只给出一套图（选中态或未选中态之一），另一套只能由 ShapeKit
     * 从这套图反推「轮廓 + 内部」；推不出来的时候整个轮廓被填成一块实色，
     * 孔洞全糊死，五格图标就是「实心铺满」的样子（用户这版的截图）。
     * 现在关掉，贴吧回到 HostIcons 自绘线稿，选中态用强调色描。
     */
    static boolean nativeFirst(String pkg) {
        return false;
    }

    /**
     * 点玻璃格子时优先走 performClick，而不是先送一轮假触摸。
     *
     * YouTube 的 PivotBar 是「父容器接管点击」，假触摸会被它当成滑动手势的起点，
     * 第一下经常不切页 —— 得等 300ms 后的补点，用户感觉就是「点 tab 有延迟」。
     * 直接 performClick 一次到位；没切过去再走触摸 + 比例兜底。
     */
    static boolean clickFirst(String pkg) {
        return YT.equals(pkg);
    }

    /**
     * 「内容区换了一整页」这条判据对它不算数（拼多多）。
     *
     * 拼多多的页面切换会成批换掉内容层的实例，领券那页还有个自动播放的预览视频，
     * 于是这条判据在那页反复成立：收起 → 1.6 秒自愈放回 → 再收起，用户看到的就是
     * 「点我领券一直闪」。它的二级页都是新的 Activity，走 onPageStarted 那条收起就够。
     */
    static boolean noContentSwap(String pkg) {
        return PDD.equals(pkg);
    }

    /**
     * 这个宿主的 Dock 一律「显示优先」：只认最硬的那几条（换 Activity / 整屏视频），
     * 页面级软判据（左侧抽屉 / 内容区换页 / 底栏被盖住）一律不参与。
     *
     * 拼多多「点我领券」那一页会成批换内容层实例，软判据在同一页上反复成立又失效，
     * 结果就是「收 1.6 秒 → 自愈放回 → 再收」，用户看到的是页面一直在闪。
     * 这家本来就没有靠软判据的场景（二级页都是新 Activity），直接把它排除掉最干净。
     */
    /**
     * 这一家不给内容让位（0.1.45）。
     *
     * 拼多多「点我领券」一直闪，最后一条可能的路就是「让位」本身：
     * 那一页的内容层每轮都会被重建，我们每次给它套一个负底边距，
     * 父容器就要重新测量一次 —— 页面就抖一下。底色清扫照跑，只不做布局改动。
     */
    static boolean noContentPull(String pkg) {
        // 0.1.73（用户第 5、6、9 条）：**所有宿主都不给内容让位**。
        //
        // 参照的 LiquidTab 从头到尾只有一条原则：原生底栏留在原位（尺寸 / 层级 /
        // padding / insets 全不动），alpha 归零把像素压掉，玻璃叠在上面，
        // 页面一个像素都不动，insets 交给宿主自己算。
        //
        // 我们以前按宿主分别开关「让位」（底栏归零、负 topMargin、内容负 bottomMargin、
        // 列表 paddingBottom 归零、导航栏补铺），每一样都在改宿主布局 ——
        // 结算栏被顶下去、评论框被压住、视频画面被拽长、拼多多自激闪烁，全是它带来的。
        // 现在无条件返回 true：所有让位分支一律不执行。
        //
        // 0.1.76（用户第 1~4 条）：贴吧 / 淘宝 / 闲鱼 / 小红书这四家按用户要求退回到
        // 各自点名的那一版（贴吧/闲鱼/小红书 0.1.70、淘宝 0.1.71）—— 那几版它们是走
        // 「内容给底栏让位」这条路的，底部那一条才是它们的正常样子。这里只对四家放行，
        // 其它宿主（拼多多 / 抖音 / 番茄 / 阿里云盘 …）保持 0.1.75 的「页面零改动」。
        if (XHS.equals(pkg) || XIANYU.equals(pkg) || TIEBA.equals(pkg)
                || TAOBAO.equals(pkg)) return false;
        return true;
    }

    /** 历史分支保留（不再被调用），仅用于对照旧行为。 */
    private static boolean noContentPullLegacy(String pkg) {
        // 0.1.47：抖音也进来。
        //
        // 用户点名「抖音 dock 恢复到原来的悬浮完整 dock，视频区画面不要下沉」——
        // 以前为了玻璃能透出画面，会给内容套负底边距 + 把列表下内边距归零，
        // 视频画面就被拽长了。现在这一家只做透明、玻璃背后用窗口实时画面，
        // 画面本身一个像素都不动。
        //
        // 0.1.52（用户点名）：拼多多回来，而且是“整条路彻底不动”。
        //
        // 用户的原话：「一直闪的那个界面的逻辑全部按它的来（PddLG）……它等于是完全
        // 交给官方自己来控制」。PddLG 的做法是：底栏搬进自己的容器、清掉背景，
        // **不动窗口、不动页面**（README 里写着“拼多多自己管理 insets，页面已铺满并
        // 自带底部预留”）。我们以前给内容套负底边距（日志里那条
        // 「内容铺到底栏下面（负底边距 276px）」），每套一次它就要重排一次 ——
        // 看起来就是那一页一直在闪。现在拼多多和抖音一样：布局一个像素都不动。
        return DOUYIN.equals(pkg) || PDD.equals(pkg);
    }

    static boolean stickyDisplay(String pkg) {
        // 0.1.52：拼多多的“显示优先”撤掉。显示优先等于我们自己替它决定显隐，
        // 而用户要的是「完全交给官方控制」。现在它和别家一样走原生底栏那条路。
        return false;
    }

    /**
     * 这一家只做「底栏自己透明」，其它清扫一律不跑（0.1.47）。
     *
     * 拼多多「点我领券」从 0.1.37 报到现在的「一直闪」：那一页的内容层是 Yoga 布局、
     * 每轮都在重建实例，我们每 200ms 去摘它身上某一层底色 / 给它记账，
     * 宿主就跟着重排一次 —— 一遍一遍就是闪。用户截图上那一页连排版都散了，就是这么来的。
     *
     * 现在这一家只保留两件事：把底栏自己的背景摘掉、把底栏压透明。
     * 底栏以外的层一个都不碰，页面就再没有「被我们动过」的地方。
     */
    static boolean minimalSweep(String pkg) {
        // 0.1.51（用户从 0.1.37 报到现在的「点我领券一直闪」）：
        // 这一家只做「底栏自己透明」，底栏以外一个层都不碰。
        //
        // 前面试过的十条路（关整页盖住判据、关底栏隐藏判据、关内容换页、显示优先、
        // 只做底栏透明、不让位、节流改 padding、收紧整屏视频、走选中格、连续 4 轮才认没了）
        // 都只治了「收放判据」，没治到这一层：它的页面是 RN(Yoga) 渲染的，
        // 宿主自己每帧成批重建实例 —— 我们每 600ms 去它的树里摘一次、压一次，
        // 它就要重排重绘一次，屏幕上看就是一直在闪。
        //
        // 现在它整棵页面树一次都不碰：只摘底栏自己的背景、把底栏压透明。
        // Dock 显隐也跟着简化了（只认原生底栏），这一页不会再出现「收一下放一下」。
        return PDD.equals(pkg);
    }

    /** 虚拟底栏的默认格数（Compose 语义树读不到时用）。 */
    static int tabs(String pkg) {
        if (YT.equals(pkg)) return 5;
        // 0.1.71：拼多多是五格（首页 / 多多视频 / 点我领券 / 聊天 / 个人中心）。
        // 以前写 4，读不到真实文字时兜底的标签就整体错位一格 ——
        // 「点我领券 / 聊天 / 个人中心」三页的底色识别（按文字 / 下标）跟着一起错。
        if (PDD.equals(pkg)) return 5;
        if (DEWU.equals(pkg)) return 4;
        if (WX.equals(pkg)) return 4;
        if (QQ.equals(pkg)) return 4;
        if (ALIYUN.equals(pkg)) return 4;
        if (TXF.equals(pkg)) return 4;
        if (FANQIE.equals(pkg)) return 4;
        // 京东（照 LiquidTab 的 jd TargetSpec）：首页 / 逛 / 消息 / 购物车 / 我的
        if (JD.equals(pkg)) return 5;
        // 联通 / 电信营业厅：五格
        if (UNICOM.equals(pkg) || TELECOM.equals(pkg)) return 5;
        return 5;
    }

    /**
     * 0.1.76（用户第 6 条）：这四家要「彻底去掉底色」。
     *
     * 只有它们允许「包装容器也摘背景」这条放宽（容器里只装底栏、孩子 ≤4、高 ≤1.4×底栏）；
     * 其它宿主保持原来的「只摘叶子层」，不多碰一个 View。
     */
    static boolean bandColorFix(String pkg) {
        if (pkg == null) return false;
        // 0.1.78：拼多多也放行「只装着底栏的包装容器」—— 它那条底色有时不是叶子画的，
        // 而是 PddTabView 外面那层 1~4 个子 View 的壳。只摘背景，不动 alpha、不动子 View。
        return ALIYUN.equals(pkg) || TELECOM.equals(pkg)
                || UNICOM.equals(pkg) || FANQIE.equals(pkg) || PDD.equals(pkg);
    }

    /**
     * 这四家按用户要求退回各自点名的那一版（贴吧 / 闲鱼 / 小红书 0.1.70、淘宝 0.1.71）。
     *
     * 0.1.73 撤掉的「让位」流程只对它们重新启用；其它宿主保持 0.1.75 的「页面零改动」。
     */
    static boolean legacyLayout(String pkg) {
        if (pkg == null) return false;
        return XHS.equals(pkg) || XIANYU.equals(pkg) || TIEBA.equals(pkg) || TAOBAO.equals(pkg);
    }

    /**
     * 结构固定、格数已知的宿主：读出来的格子比这个少，就按这个数画。
     *
     * 0.1.76（用户第 5 条「京东 dock 怎么只有三个 tab」）：京东 MainFrameActivity 的
     * 底栏是五格（首页 / 逛 / 消息 / 购物车 / 我的），但它有两格在接管那一轮
     * 还没铺出尺寸 / 被红点层挡着读成不可见，我们的「认到几格画几格」就只剩三格。
     * 这一家结构是死的，读少了就按 5 格等分画，点击也按 5 等分转发。
     */
    static int forcedTabs(String pkg) {
        if (JD.equals(pkg)) return 5;
        return 0;
    }

    /** 虚拟底栏的默认文案（读不到宿主的真实文字时用）。 */
    static String[] tabLabels(String pkg) {
        if (YT.equals(pkg)) return new String[]{"首页", "Shorts", "＋", "订阅", "资料库"};
        if (XHS.equals(pkg)) return new String[]{"首页", "热门", "＋", "消息", "我"};
        // 闲鱼 7.29.50（用户截图核对）：闲鱼 / 同城 / 卖闲置 / 消息 / 我的 —— 五格，中间那颗是「卖」。
        if (XIANYU.equals(pkg)) return new String[]{"闲鱼", "同城", "卖闲置", "消息", "我的"};
        if (TAOBAO.equals(pkg)) return new String[]{"首页", "逛逛", "消息", "购物车", "我的"};
        if (PDD.equals(pkg)) return new String[]{"首页", "多多视频", "点我领券", "聊天", "个人中心"};
        if (DEWU.equals(pkg)) return new String[]{"得物", "购买", "社区", "我"};
        // 贴吧 0.1.49（用户点名）：首页 / 进吧 / 小卖部 / 消息 / 我的 —— 五格，中间不是＋。
        if (TIEBA.equals(pkg)) return new String[]{"首页", "进吧", "小卖部", "消息", "我的"};
        // 0.1.76：文案按 LiquidTab 的 douyin TargetSpec#entryLabels（首页 / 朋友 / 发布 / 消息 / 我）。
        if (DOUYIN.equals(pkg)) return new String[]{"首页", "朋友", "发布", "消息", "我"};
        if (KUAISHOU.equals(pkg)) return new String[]{"首页", "发现", "＋", "消息", "我"};
        // 阿里云盘的底栏是服务端下发的 menu（首页 / 文件 / 订阅 / 视频 / 我的 里挑几个），
        // 格数不固定 —— 这里只是「读不到真实文字」时的兜底，真实文字优先。
        if (ALIYUN.equals(pkg)) return new String[]{"首页", "文件", "相册", "我的"};
        if (TXF.equals(pkg)) return new String[]{"首页", "游戏", "发现", "我的"};
        // 番茄小说：书城 / 书架 / 短剧 / 我的（真实文字优先，这里是兜底）
        if (FANQIE.equals(pkg)) return new String[]{"书城", "书架", "短剧", "我的"};
        // 京东：首页 / 逛 / 消息 / 购物车 / 我的（真实文字优先，这是兜底）
        if (JD.equals(pkg)) return new String[]{"首页", "逛", "消息", "购物车", "我的"};
        // 中国联通 / 中国电信营业厅：五格，真实文字优先
        if (UNICOM.equals(pkg)) return new String[]{"首页", "服务", "发现", "商城", "我的"};
        if (TELECOM.equals(pkg)) return new String[]{"首页", "服务", "商城", "消息", "我的"};
        // Play 商店底栏：游戏 / 应用 / 优惠 / 图书（各家版本会调顺序，真实文字优先）
        return new String[]{"1", "2", "3", "4", "5"};
    }

    /**
     * 宿主的品牌色：宿主自己没给出可用的选中色时，用它兜底。
     *
     * 用户报「有些软件没有高亮色」—— 那些宿主的底栏文字 / 图标全是黑白灰，
     * 从里面根本取不到强调色，于是长按拖动时一个格子都不变色。
     * 这里按 App 自己的品牌色补一个，保证每个宿主都有高亮色可看。
     */
    static int accent(String pkg) {
        if (WX.equals(pkg)) return 0xFF07C160;
        if (QQ.equals(pkg)) return 0xFF12B7F5;
        if (YT.equals(pkg)) return 0xFFFF0033;
        if (XHS.equals(pkg)) return 0xFFFF2E4C;
        if (XIANYU.equals(pkg)) return 0xFFFFB300;
        if (TAOBAO.equals(pkg)) return 0xFFFF5000;
        if (PDD.equals(pkg)) return 0xFFE02E24;
        if (DEWU.equals(pkg)) return 0xFF00BFA5;
        // 0.1.71：贴吧的强调色改成图标那套紫 #7859FF。
        // 用户报「贴吧 tab 文字怎么还是蓝色，把蓝色换成同样的紫色」——
        // 图标实心态本来就是贴吧紫（原色保留），只有文字/线框还在跟宿主原生的蓝。
        if (TIEBA.equals(pkg)) return 0xFF7859FF;
        if (DOUYIN.equals(pkg)) return 0xFFFE2C55;
        if (KUAISHOU.equals(pkg)) return 0xFFFF4906;
        if (ALIYUN.equals(pkg)) return 0xFF1E6FFF;
        if (TXF.equals(pkg)) return 0xFFFF6A00;
        if (FANQIE.equals(pkg)) return 0xFFF8463C;
        // 京东红（照 LiquidTab 的 defaultAccentColor 0xFFE2231A）
        if (JD.equals(pkg)) return 0xFFE2231A;
        // 联通红 / 电信蓝
        if (UNICOM.equals(pkg)) return 0xFFE60012;
        if (TELECOM.equals(pkg)) return 0xFF0066CC;
        return 0;
    }

    /**
     * 设置页「宿主」那一页的分类（0.1.49）。
     *
     * 用户要求：宿主按类别归好，每类上面一个能展开 / 收起的小标题。
     * 分类只影响设置页的排版，和注入、作用域、识别逻辑一律无关。
     */
    static final String CAT_SOCIAL = "社交聊天";
    static final String CAT_VIDEO = "视频内容";
    static final String CAT_SHOP = "购物二手";
    static final String CAT_TOOL = "工具其它";

    static String[] categories() {
        return new String[]{CAT_SOCIAL, CAT_VIDEO, CAT_SHOP, CAT_TOOL};
    }

    static String categoryOf(String pkg) {
        if (pkg == null) return CAT_TOOL;
        if (WX.equals(pkg) || QQ.equals(pkg)) return CAT_SOCIAL;
        if (YT.equals(pkg) || DOUYIN.equals(pkg) || KUAISHOU.equals(pkg)
                || XHS.equals(pkg) || FANQIE.equals(pkg)) return CAT_VIDEO;
        if (TAOBAO.equals(pkg) || PDD.equals(pkg) || XIANYU.equals(pkg)
                || DEWU.equals(pkg) || JD.equals(pkg)) return CAT_SHOP;
        return CAT_TOOL;
    }

    /**
     * 分类里各家的排序键（0.1.49：用户要求「应用按首字母顺序排序」）。
     *
     * 界面上的名字是中文，取的是拼音首字母；英文名直接用自己。
     * 两个字的用全拼首字母（抖音 DY / 得物 DW），这样同首字母时也有稳定次序。
     */
    static String sortKey(String pkg) {
        if (pkg == null) return "ZZ";
        if (WX.equals(pkg)) return "WX";          // 微信
        if (QQ.equals(pkg)) return "QQ";          // QQ
        if (YT.equals(pkg)) return "YT";          // YouTube
        if (XHS.equals(pkg)) return "XHS";        // 小红书
        if (XIANYU.equals(pkg)) return "XY";      // 闲鱼
        if (TAOBAO.equals(pkg)) return "TB";      // 淘宝
        if (PDD.equals(pkg)) return "PDD";        // 拼多多
        if (DEWU.equals(pkg)) return "DW";        // 得物
        if (TIEBA.equals(pkg)) return "BDTB";     // 百度贴吧
        if (ALIYUN.equals(pkg)) return "ALYP";    // 阿里云盘
        if (TXF.equals(pkg)) return "TXXF";       // 腾讯先锋
        if (FANQIE.equals(pkg)) return "FQXS";    // 番茄小说
        if (DOUYIN.equals(pkg)) return "DY";      // 抖音
        if (KUAISHOU.equals(pkg)) return "KS";    // 快手
        if (JD.equals(pkg)) return "JD";          // 京东
        if (UNICOM.equals(pkg)) return "ZGLT";    // 中国联通
        if (TELECOM.equals(pkg)) return "ZGDX";   // 中国电信
        return label(pkg);
    }

    /** 按分类排好的宿主，分类里按拼音 / 字母首字母排（A→Z）。 */
    static java.util.List<String> hostsOf(String cat) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (String p : ALL) if (categoryOf(p).equals(cat)) out.add(p);
        java.util.Collections.sort(out, new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int c = sortKey(a).compareToIgnoreCase(sortKey(b));
                return c != 0 ? c : label(a).compareTo(label(b));
            }
        });
        return out;
    }

    /** 设置页里每行右边那句小字：这个宿主的底栏长什么样。 */
    static String desc(String pkg) {
        if (isWechat(pkg)) return "原生四格";
        if (isQq(pkg)) return "原生底栏";
        if (YT.equals(pkg)) return "PivotBar 四格";
        if (XHS.equals(pkg)) return "底部五格";
        if (XIANYU.equals(pkg)) return "底部四格";
        if (TAOBAO.equals(pkg)) return "底部五格";
        if (PDD.equals(pkg)) return "底部五格";
        if (DEWU.equals(pkg)) return "底部四格";
        if (TIEBA.equals(pkg)) return "底部五格";
        if (DOUYIN.equals(pkg)) return "底部五格";
        if (KUAISHOU.equals(pkg)) return "底部五格";
        if (ALIYUN.equals(pkg)) return "底部四格";
        if (TXF.equals(pkg)) return "底部四格";
        if (FANQIE.equals(pkg)) return "底部四格";
        if (JD.equals(pkg)) return "底部五格";
        if (UNICOM.equals(pkg)) return "底部五格";
        if (TELECOM.equals(pkg)) return "底部五格";
        return "";
    }

    /** 日志里用：包的短名。 */
    static String shortName(String pkg) {
        if (isWechat(pkg)) return "WX";
        if (isQq(pkg)) return "QQ";
        if (YT.equals(pkg)) return "YT";
        if (XHS.equals(pkg)) return "XHS";
        if (XIANYU.equals(pkg)) return "XY";
        if (TAOBAO.equals(pkg)) return "TB";
        if (PDD.equals(pkg)) return "PDD";
        if (DEWU.equals(pkg)) return "DW";
        if (TIEBA.equals(pkg)) return "TIEBA";
        if (DOUYIN.equals(pkg)) return "DY";
        if (KUAISHOU.equals(pkg)) return "KS";
        if (ALIYUN.equals(pkg)) return "ALI";
        if (TXF.equals(pkg)) return "TXF";
        if (FANQIE.equals(pkg)) return "FQ";
        if (JD.equals(pkg)) return "JD";
        if (UNICOM.equals(pkg)) return "LT";
        if (TELECOM.equals(pkg)) return "DX";
        return "?";
    }

    /**
     * 用户 0.1.70：抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube 这几家**也要**走 LiquidTab 的
     * 那套逻辑（去底色、占位回收、页面特例），**只有底栏外观和交互还是我们自己的 dock**。
     *
     * 原话：「上一版的意思是这几个也要按照那个仓库做，只是 dock 依旧是我的 dock，
     * 其它逻辑按照它的」。所以这一条现在是**空名单**，只留一个方法名给调用点用，
     * 免得以后再加回排除项时又要改一堆地方。
     */
    static boolean keepsOwnDock(String pkg) {
        return false;
    }

    /**
     * 走 LiquidTab 移植层（{@link LiquidTabPort}）的宿主。
     *
     * 0.1.70 起 = 全部宿主（含上面那五家）。微信 / QQ 有各自的专用控制器
     * （WxDockController / QqDockController），用户多轮明确「微信一行不动」，所以不进这条。
     */
    static boolean liquidPorted(String pkg) {
        if (pkg == null) return false;
        if (isDedicated(pkg)) return false;
        return isHost(pkg);
    }

    /**
     * 这几家的页面结构在 LiquidTab 里有专用适配，移植层要按它单独处理。
     * 番茄小说不在 LiquidTab 的适配清单里（它没有这家），但「我的」那一页的底色
     * 跟闲鱼是同一个毛病（页面根留着底栏高度的占位），所以让它也走一遍专用钩子。
     */
    static boolean hasLiquidTabRules(String pkg) {
        if (pkg == null) return false;
        // 0.1.75：补上用户点名却一直没进这一层的五家 —— 小红书 / 百度贴吧 / 阿里云盘 /
        // 中国电信 / 中国联通。前两家在 LiquidTab 里有专用实现（XhsAdapter 的导航栏 inset
        // 归零、TiebaNativeChrome 的窗口链拉满），后三家结构相同，走同一条通用路径。
        // 它们以前只能靠旧的几何清扫，所以「别人那边去掉了、我们这边去不掉」。
        // 0.1.76（用户第 1、4 条）：小红书 / 百度贴吧退回 0.1.70 —— 这两家不进移植层的
        // 窗口链拉伸 / 导航栏 inset 归零（0.1.75 才加进来的，正是它把 Dock 拽低了）。
        return DOUYIN.equals(pkg) || TAOBAO.equals(pkg) || PDD.equals(pkg)
                || XIANYU.equals(pkg) || YT.equals(pkg) || FANQIE.equals(pkg)
                || ALIYUN.equals(pkg) || TELECOM.equals(pkg) || UNICOM.equals(pkg);
    }

    /** 作用域字符串（manifest 的 xposedscope 与 scope.list 用同一份，别手改）。 */
    static String scope() {
        StringBuilder sb = new StringBuilder();
        for (String p : ALL) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        return sb.toString();
    }
}
