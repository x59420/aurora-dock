/*
 * 番茄专属 Dock 控制器（2026-12-17 平台层一家一家拆：番茄）。
 *
 * 用户定：不能有通用、一个一个弄、弄完验证、不影响现在的功能。
 * 本文件由拆分时点的平台 GlassDockController 逐行复制而来（只改包名/类名、
 * 入口引用 HostEntry->FanqieEntry，以及 Holder 型门面调用按番茄声明内联），
 * 行为与拆分前等价；番茄的认栏/显隐/几何/收起从此只走这里，平台
 * GlassDockController 不再处理番茄。以后番茄的控制器改动只落本文件，
 * 不要再回平台层加番茄分支。
 *
 * 仍共用的只是机制件（玻璃渲染 IsoDock、采样 Backdrop、遮罩 SelfMask、
 * 布局守卫 LayoutGuard、图标 HostIcons 等），与微信/QQ/得物/小红书专属
 * 控制器同口径；能力位数值仍由本家 Adapter/Pages/Sweep 声明、经 Hosts
 * 门面读取，本批未改任何能力值。
 */
package com.hoverbar.app.apps.fanqie;
import com.hoverbar.app.Reload;

import com.hoverbar.app.DockLayer;
import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.FallbackDock;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hosts;
import com.hoverbar.app.IsoDock;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * QQ 底部导航栏 → 液态玻璃 Dock。
 *
 * 和微信那套（WxDockController）同一套思路：找原生底栏 → 藏掉它 → 盖一层玻璃 →
 * 点击转发回原生导航项。区别只在"怎么认 QQ 的底栏"。
 *
 * QQ 9.x（QQNT 架构）主界面的底栏是 **QQTabLayout**（
 * com.tencent.mobileqq.widget.QQTabLayout extends Material TabLayout），
 * 布局在 TabFrameLayout 里：
 *
 *   TabFrameLayout
 *     └ DragFrameLayout
 *         ├ ViewPager2            内容
 *         ├ QQBlurViewWrapper     底栏下面那层原生模糊底（不藏掉，玻璃后面就是一块灰）
 *         └ QQTabLayout           底栏本体
 *
 * 这个类名是公开 API、没有混淆，从 QQ 9.0 到 9.3 都在，所以按类名认，不认资源 id
 * （资源名被混淆成 yt0 这类，跨版本会变）。
 *
 * 三条硬约束（和微信一致）：
 *   1. 原生底栏只把 alpha 归零（SelfMask 记原值），绝不 setVisibility(GONE)，
 *      否则会触发 QQ 重新布局；
 *   2. 位置量一次钉住，只在窗口尺寸变化时重量，不跟着每帧漂；
 *   3. 玻璃必须走隔离类加载器（IsoDock）——QQ 进程自带一整套 androidx / compose，
 *      用宿主加载器 new ComposeView 会被顶包，异常被护栏吞掉，表现就是"装了没反应"。
 */
public final class FanqieDockController {

    /** 底栏特征类名（有就优先，没有就纯按几何找）。 */
    private static final String[] BAR_HINTS = {
            "pivotbar", "bottomnavigation", "bottomnav", "bottomtab", "bottomtabbar",
            "bottomtablayout", "bottomtabwidget", "bottom_bar", "bottom_bar_layout",
            "tabbar", "tab_bar", "tablayout", "tabhost", "navbar", "navigationbar",
            "navigation_bar", "bottombar", "bottom_nav"
    };

    /** 认不到真实格子时的兜底文案。 */
    private static final String[] FALLBACK_LABELS = {"1", "2", "3", "4"};

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /**
     * 轮询间隔：只作兜底，不再是认栏/显隐的第一反应。
     *
     * 第一反应已经交给框架信号（setContentView/addContentView、decor attach/
     * layout/尺寸变化、底栏 attach/detach、窗口焦点，见 onFrameworkSignal）：
     * 信号即时触发 coalesced discovery/tick。轮询保留 200ms 不拉长，原因是
     * tick 内分频与连判全部以「拍」校准（%2=400ms、%3=600ms、%4=800ms、
     * %10=2s、心跳 %50=10s、hideStreak 连判 2 拍、geoBadStreak 4 拍……），
     * 拉长轮询等于把这些语义整体成倍放慢；信号负责快，轮询负责「没有任何
     * 信号的宿主自发变化」（alpha/背景刷回、选中态、采样、Fragment 内换页）
     * 不漏。两者分工，不互相替代。
     */
    private static final long POLL_MS = 200L;
    /** 信号驱动的 discovery 两次扫描最小间隔（trailing edge 合并，见 expediteAttempt）。 */
    private static final long SIGNAL_SCAN_MIN_MS = 90L;
    /** 信号驱动的 tick 两次最小间隔（强信号稀有，只防旋转/重排风暴连打 tick）。 */
    private static final long SIGNAL_TICK_MIN_MS = 50L;
    /** 图标位图的栅格化边长：24dp 在 3.x 屏上约 80~90px，这里按 2 倍以上画，避免锯齿。 */
    private static final int ICON_RASTER_PX = 192;
    private static final int ICON_RASTER_MIN = 96;
    private static final int ICON_RASTER_MAX = 256;
    /** 找底栏的重试次数与间隔。通用宿主的底栏要等首屏 / 首页数据回来才建。 */
    private static final int MAX_TRIES = 40;
    private static final long RETRY_MS = 300L;
    private static final WeakHashMap<Activity, Holder> ALL = new WeakHashMap<>();
    /** 玻璃层被宿主反复摘出窗口时，告警一分钟最多一条，免得把日志刷爆。 */
    private static long orphanWarnAt;
    /**
     * 正在重试安装的页面及其状态机：onCreate / onResume 会重复叫 attach，
     * 这里去重；框架信号到达时把已排队的下一次 attempt 提前（expedite），
     * 不另起一条重试链、不多耗重试次数。
     */
    private static final WeakHashMap<Activity, AttemptState> TRYING = new WeakHashMap<>();
    /** 已经挂过「底栏晚到」监听（decor layout/attach/尺寸）的页面。 */
    private static final WeakHashMap<Activity, Boolean> DISCOVER = new WeakHashMap<>();
    /** 信号 tick 的合并状态（每页一份：已排队标记 + 上次信号 tick 时刻）。 */
    private static final WeakHashMap<Activity, SignalState> SIGNALS = new WeakHashMap<>();
    /** 已经挂过 attach/detach 监听的底栏节点（同一节点只挂一次）。 */
    private static final WeakHashMap<View, Boolean> BAR_WATCHED = new WeakHashMap<>();
    /** Compose 隔离层在番茄本页画不出来时，整页改走 Canvas 兜底（只记本家页面）。 */
    private static final WeakHashMap<Activity, Boolean> FORCE_FALLBACK = new WeakHashMap<>();

    /** 一条 attempt 重试链的状态：当前第几次、已排队的 runnable、上次真跑时刻。 */
    private static final class AttemptState {
        int n;
        Runnable pending;
        long lastRunAt;
    }

    /** 信号 tick 合并状态。 */
    private static final class SignalState {
        boolean tickQueued;
        long lastTickAt;
    }
    /**
     * 每个宿主只让「主页面」挂 Dock。
     *
     * 之前是「哪个 Activity 认得出底栏就在哪个页面装」——YouTube 点「创作」会开一个新
     * Activity，那个页面底部本身也有一排等宽可点的格子，于是被当成底栏接管，整条 Dock
     * 跟着跑到创作页上。同一个 App 只允许一个页面挂 Dock，第二个页面一律不接。
     */
    private static final WeakHashMap<String, java.lang.ref.WeakReference<Activity>> HOME =
            new WeakHashMap<>();

    public static final class Holder {
        /** 宿主会重建底栏节点：换节点时在线换掉，不拆整个 Dock（拆了就有几百毫秒空窗）。 */
        public ViewGroup bar;
        public View blur;
        /** 压在原生底栏那一条上的透明挡板：原生已经透明了，但绝不能再让它吃到点击。 */
        public View shield;
        public DockLayer layer;
        /** 本次挂的是 Canvas 兜底层（Compose 已判定画不出来，不再反复重装它）。 */
        public boolean fallbackUsed;
        public FanqieBackdrop backdrop;
        /** 竖玻璃条自己的采样器（与 Dock 条带分开采，不拼大矩形拉变形画面）。 */
        public FanqieBackdrop railBackdrop;
        /** 竖条采样区（覆盖层坐标）与快跟所需的几何快照（applyGeometry 刷新）。 */
        public Rect railRegion;
        public final int[] railOverlayLoc = new int[2];
        public int railTop;
        public float railDensity = 3f;
        public int railOverlayWidth;
        public int railPad;
        public boolean railFastRunning;
        public final List<View> tabs = new ArrayList<>();
        /** 轮询还活着吗。 */
        public boolean live = true;
        public Runnable poll;
        /** 上一次量到的窗口尺寸，变了就重量位置。 */
        public int lastW = -1;
        public int lastH = -1;
        /** 日志去抖：同一句只在值变化时打一次。 */
        public String lastSig = "";
        /** 竖玻璃条上次推给渲染层的签名，没变不重推。 */
        public String sideRailSig = "";
        /** 竖条/Dock 采样路诊断签名（状态变化才打日志）。 */
        public String railBackdropSig = "";
        public String dockBackdropSig = "";
        /** 上次画图标那批格子的身份签名：没换人就不重画位图（200ms 一轮，重画太费）。 */
        public int tabsSig = 0;
        /**
         * 原生图标是**两套**：选中那颗是实心填色版，其余是线框版（深浅色模式还各有一套）。
         * 所以选中态一变、或者主题变了，就得重新从宿主那一格取一次 drawable ——
         * 否则选中那颗还顶着上一态的线框图标，看着就是「图标不对」。
         */
        public int iconSelIndex = -1;
        /** 这段时间内每轮都重取一次图标：抓宿主切完态之后换上的那套。 */
        public long iconRefreshUntil;
        /**
         * 图标「稳定下来」的时刻。
         *
         * 刚切 tab 的头几百毫秒宿主还在换图标的过程中，这时候抓到的可能仍是上一态那一份
         * （实心版）。这段窗口内抓到的一律只当临时垫用（state=0），过了再抓才算数 ——
         * 否则会把实心版当成本格子的常驻图标，切走之后那一格永远是实心的。
         */
        public long iconSettleUntil;
        public Bitmap[] icons;
        /**
         * 每格图标是在什么状态下取的。
         *   1 = 取的时候那一格**没被选中**，拿到的是线框版 —— 可以一直留着用；
         *   0 = 取的时候那一格正被选中，拿到的是实心版 —— 只是先垫上，等它变回未选中要重取。
         *
         * 用户报的「选中实心后长按拖到别处，原来那一格还是实心」就是这条没有：
         * 以前选中态一换就整批重取，但只要有一次取到实心版就一直留着，
         * 切走之后那一格该是线框，画面上却还是实心。现在只认「未选中时取的」那一份。
         */
        public int[] iconState;
        /** 高亮（选中 / 拖动跟随）那一格的原生实心图标：和 icons（线性版）一一对应。 */
        public Bitmap[] iconFills;
        /** 照片型图标（头像这种）不要着色。 */
        public boolean[] iconKeep;
        /** 末格头像标记：两态都原色显示，选中加描边环。 */
        public boolean[] iconAvatar;
        /** 未选中图标保留官方原色标记。 */
        public boolean[] iconKeepLine;
        /** 每格图标尺寸 dp：恒 24（用户定统一大小），仅中间格例外
         *  （闲鱼 60 / 抖音宽形＋）写规格值，其余格 0 = 渲染层 24。 */
        public float[] iconSizes;
        /** 标签字号 sp（全宿主恒 12）。 */
        public float labelTextSizeSp = 12f;
        /** 头像下一次重试时刻：没抓到时短间隔重试（头像异步加载），抓到后 60 秒刷新一次。 */
        public long avatarRetryAt;
        /** 头像重试间隔（退避：1s 起翻倍、10s 封顶，抓到/重建底栏重置）。 */
        public long avatarRetryGap = 1000L;
        public boolean avatarWasOk;
        /** 图标诊断日志打过没有（每个 tabsSig 只打一次，别刷屏）。 */
        public int iconLoggedSig = Integer.MIN_VALUE;
        /** 最少显示到什么时候：页面判据自激时不许「出一下就没了」（拼多多领券页那种闪）。 */
        public long showGuardUntil;
        /**
         * 底栏几何判据连续失败了几轮。
         *
         * 换页动画 / 底栏重建的那一两百毫秒里，底栏会被挪走、getHeight() 会变 0，
         * 以前当轮就判「底栏不在了」把 Dock 收掉 —— 拼多多「点我领券」一直在闪，
         * 有一半就是这条。现在连续 4 轮（≈800ms）都失败才算数。
         */
        public int geoBadStreak;
        /** 0.2.7 收起动画：当前是不是紧凑态（翻视频时），以及收起动画是否已把玻璃缩走。 */
        public boolean compact;
        public boolean collapsedByAnim;
        /** 抗抖动锁：这段时间内显隐直接按 flapLockShow 走，不再跟着判据来回切。 */
        public long flapLockUntil;
        public boolean flapLockShow;
        /** 同一页上第几次进锁：越锁越久，页面/选中格变了才清零。 */
        public int flapStick;
        /** 上一次推给渲染层的 label / 选中 / 图标签名：没变就不推，省掉每 200ms 一次重组。 */
        public int tabsPushSig;
        public int fillPushSig;

        /** Activity 已经 pause（被别的窗口盖住 / 切后台）：轮询不许再把玻璃拉回来。 */
        public boolean paused;
        /** 连续几轮判定「首页在前」：抖一下不算，稳两轮再显示。 */
        public int okStreak;
        /** 连续几轮判定「不该显示」：单帧误判不许把玻璃打掉。 */
        public int hideStreak;
        /** 最近一次收起的时间 + 短时间内来回收放了几次：用来发现判据自激。 */
        public long lastFlipAt;
        public int flips;
        /** 判据自激熔断：这段时间内只按底栏可见性判断，到点自动恢复（绝不再永久停用）。 */
        public boolean deepDisabled;
        public long deepDisabledUntil;
        /** 「整页压上来」连续命中的轮数：一帧不算，稳两轮再收。 */
        public int pageHits;
        /** 「内容区换成新的一页」连续命中的轮数（抖音菜单 / 别人主页用）。 */
        public int pageSwapHits;
        /** 「转发 / 分享面板盖上来」连续命中的轮数。 */
        public int sheetHits;
        /** 「底部弹层（更多 / 选项面板）升上来」连续命中的轮数 + 那一层的类名（进日志用）。 */
        public int bottomSheetHits;
        public String lastSheetName = "";
        /** 上一轮扫出来的结论（隔轮扫，中间那轮沿用）。 */
        public boolean bottomSheetHeld;
        /** 上一次重装玻璃层的时间：底栏节点抖动时不许连续重装。 */
        public long lastAttachAt;
        /** 底栏那几个采样点能不能用来判「被页面盖住」（装上时先量一次，量不准就整条不用）。 */
        public boolean hitReliable = true;
        /** 轮询计数：给「隔几轮才做一次的活」用。 */
        public int tick;
        /** 强信号（换 content/底栏 detach/窗口尺寸变）要求下一 tick 立刻复查底栏节点，不等 %10。 */
        public boolean barCheckDue;
        /** 性能优化（2026-12-19 用户：刚进软件/点 Dock tab 会钝）：冷启动挂载后
         * 1.8s 与切格后 450ms 内为沉降期，重活（全树扫/采样泵/角标扫/图标重建）
         * 延后到沉降后补；显隐判据/逐帧底色守卫/选中同步不降。 */
        public long perfSettleUntil;
        /** 底色急扫窗（2026-12-19 21家慢一拍审计恢复，同支付宝/淘宝）：番茄此前没有，
         *  摘底色/铺底被沉降 1.8s+takeOver 每 8 拍+mask 每 6 拍挡住慢一拍；
         *  挂载 2.5s/切格 1.5s 内豁免沉降与 tick 分频每拍跑，deep 前 4 拍强制。 */
        public long baseUrgentUntil;
        public int baseUrgentDeepLeft;
        /** 切格/打开后 preDraw 急扫剩余帧数：带内层在画出来前摘。 */
        public int baseUrgentFrames;
        public int lastBaseSel = -2;
        /** 格子列表缓存时刻/底栏子数（结构没变不重扫 tabItems）。 */
        public long lastTabsScanAt;
        public int lastBarChildCount = -1;
        /** 角标缓存：沉降期沿用上一轮结果，不逐格扫子树。 */
        public int[] perfBadgeCache;
        public String[] perfBadgeTextCache;
        public Bitmap[] perfBadgeImageCache;
        /** 这一次判定的原因，进日志用。 */
        public String lastWhy = "";
        /** 侧栏/聊天页/被盖住这三条比较费，隔一轮算一次，结果缓存在这。 */
        public boolean deepHide;
        /** 导航栏原状态，收起 / 拆除的时候还回去。 */
        public boolean navSaved;
        public int navColor;
        public int navFlags;
        public boolean navContrast;
        /** 窗口 flags 原值（导航栏透明要动到 DRAWS_SYSTEM_BAR_BACKGROUNDS）。 */
        public boolean navWinSaved;
        public int navWinFlags;
        /** 底栏那一条上被我们压掉的伴生层 / 容器（拆除时逐个还原）。 */
        final List<View> bandMasked = new ArrayList<>();
        /** 只被我们摘掉背景的容器（拆除时把原来的 drawable 还回去）。 */
        final List<View> bgCleared = new ArrayList<>();
        /** 侧边栏打开这种「一定是整页压上来」的信号：不走 600ms 去抖，当轮就收。 */
        public boolean hardHide;
        /** 底栏那一条还有几个采样点归底栏自己占着（-1 = 量不出来）。 */
        public int spotHits;
        /** 采样点上"盖着底栏的整页"有几个。 */
        public int spotBig;
        /** 侧栏候选诊断是不是已经打过（限频，别刷屏）。 */
        public long drawerLoggedAt;
        /** 绘制前抽屉复核的节流时间戳（leftSheetHides 宿主专用）。 */
        public long lastSheetCheckAt;
        /** 「底栏位置被占住」连续成立的轮数。 */
        public int spotStreak;
        /** 占住底栏的是谁（进日志用）。 */
        public String spotWhy = "";
        /** 每次绘制前把原生底栏压回去的钩子：宿主自己刷回 alpha 也来不及露脸。 */
        public android.view.ViewTreeObserver.OnPreDrawListener guard;
        public View guardDecor;
        /** 最近一次「发起新页面、提前收起」的时间。 */
        public long lastLeavingAt;
        /** 底栏那一条扫过几轮（给"每 N 轮做一次的活"用）。 */
        public int bandSweeps;
        /**
         * 原生底栏让位：高度压成 0，把它占的那一块交给页面内容。
         *
         * 只把底栏画透明是没用的 —— 底栏那一条背后本来就没有像素（页面内容到那里就停了），
         * 露出来的是宿主窗口底色，所以怎么调透明度都是一条死色带。
         * 让它让位以后内容会真正铺到屏幕最底，玻璃背后才是画面，折射也才有东西可折。
         */
        public boolean barCollapsed;
        /** 用「负 topMargin」让位（内容垫到底栏下面）而不是把高度压成 0。 */
        public boolean barNegativeMargin;
        public int barOrigH;
        public int barOrigLpHeight = Integer.MIN_VALUE;
        public int barOrigTopMargin = Integer.MIN_VALUE;
        /** 原生底栏被我们「高度归零」了（不是负边距那种让位，是真的不占布局）。 */
        public boolean barZeroed;
        /** 归零前它在窗口里的上下边：玻璃几何按这个还原，位置不会被 65px 的差带跑。 */
        public int barZeroTop = Integer.MIN_VALUE;
        public int barZeroBottom = Integer.MIN_VALUE;
        /** 上一次把高度重新压成 0 的时刻（宿主会把 LayoutParams 改回去，限频重压）。 */
        public long lastZeroAt;
        /** 拼多多领券页：已经把我们动过的层全部还原、这一页不再插手（止闪）。 */
        public boolean couponFrozen;
        /** 当前在「视频区保留原生」的那一格（能力位 + feedCollapse 格判定，tick 刷新）。 */
        public boolean videoKeepNative;
        /** 进视频格时已把非底栏的摘底色/压 alpha/让位还原过一次。 */
        public boolean videoNativeRestored;
        /** 冻结原因（日志用）：文字 / 下标 / 文案，哪一条命中的。 */
        public String couponWhy;
        /** 拼多多「错过等一年」文案探测的缓存（1 秒一次）。 */
        public long pddCouponProbeAt;
        public boolean pddCouponProbeHit;
        /** 这家宿主的布局不适合让位（会让底栏飘走）：不再尝试，只做透明。 */
        public boolean bleedSkip;
        /** 为了把内容铺到底而改过的 padding / 裁剪（拆的时候原样还回去）。 */
        final java.util.IdentityHashMap<View, int[]> padSaved = new java.util.IdentityHashMap<>();
        final java.util.IdentityHashMap<ViewGroup, int[]> clipSaved = new java.util.IdentityHashMap<>();
        /**
         * 为了让页面内容铺到底栏下面，改过的 sibling 外边距（[bottom, top]）。
         *
         * 为什么需要它：底栏外层不是竖排 LinearLayout 的那几家（淘宝 / 拼多多 / 闲鱼 /
         * 小红书 / 得物 / 贴吧 / Instagram），负 topMargin 那招用不上，底栏又一直占着
         * 屏幕最下面那一条，页面内容永远到它上沿就停 —— 于是底栏画透明之后露出来的是
         * 窗口底色，一条死色带，怎么调透明度都"去不掉底色"。
         * 改成给内容 sibling 一个负的 bottomMargin（-底栏高度），内容就真正铺到屏幕底，
         * 玻璃背后是画面本身。
         */
        final java.util.IdentityHashMap<View, int[]> marginSaved = new java.util.IdentityHashMap<>();
        /** 已经给内容做过"铺到底"（找到位置后就每轮复查一次，不重复遍历全树）。 */
        public boolean contentPulled;
        /** 这一页「铺底」铺了几次 / 第一次的时刻：用来识别宿主每轮重建内容层导致的页面闪。 */
        public int pullCount;
        public long pullFirstAt;
        /** 铺底抖动后的冷却截止时刻（这段时间不再改布局参数，页面才不会一直抖）。 */
        public long pullSkipUntil;
        /** 上一次放开列表下内边距的时刻：全树遍历很贵，而且每轮改一次布局会让页面抖。 */
        public long lastBleedAt;
        /** 上一次把「内容层的父链」放开裁剪的时刻（只做一次，宿主换了会重来）。 */
        public long lastUnclipAt;
        /** 上一次把「比屏底少一截的内容容器」拉满了的时刻（限频，别每帧改布局）。 */
        public long lastGrowAt;
        /**
         * 用户正在点格子：这段时间里 applyZeroBar 不许把高度重新压回 0。
         * 0.1.52 新增 —— 上一版「点 tab 没反应」的第二个原因就在这里：点之前把高度还原了，
         * 可 200ms 后的轮询又按「高度不是 0 就重压」把它改回 0，派发时格子又没尺寸了。
         */
        public long barTapUntil;
        /**
         * 为了让内容真的铺到屏底，改过高度的那些容器（原值）。
         * 0.1.52 新增：前面几版只把**底栏**拿掉，可内容容器自己的高度是宿主写死的
         * 「屏高 - 底栏高」，底栏没了它也不会变长 —— 底栏那一块还是没像素，
         * 露出来的还是窗口底色。这就是「改了十几版底色都去不掉」的最后一道门。
         */
        final java.util.IdentityHashMap<View, int[]> growSaved = new java.util.IdentityHashMap<>();
        /**
         * 底栏外面那几层「纯包装容器」被压掉的透明度（原值）。
         *
         * 0.1.55 新增：阿里云盘 / 闲鱼这类宿主的底栏外面还套着 1~2 层整宽、只有底栏高的
         * 包装 FrameLayout，底色画在那层上。摘背景它会每帧刷回来（看着一直闪），
         * 压透明度它管不到 —— 但拆 Dock 的时候必须还回去，否则宿主那条底栏永远消失。
         */
        final java.util.IdentityHashMap<View, Float> alphaSaved = new java.util.IdentityHashMap<>();
        /**
         * 铺底时「一改高度就把页面顶部控件挤走」的容器（0.1.56）。
         *
         * 改一个容器的高度，它内部按父高算位置的东西（小红书首页那排「关注 / 发现 / 附近」）
         * 就会整体位移。改完校验一次，位移了就还原高度、并记在这里永远不再碰它。
         */
        // 0.1.59：值从 Boolean 改成分量 —— {连续判定次数, 最后一次判定时刻}。
        // 以前一次判定就永久拉黑，闲鱼那种「切页有入场动画」的宿主会被误伤，
        // 表现正是「首页底色去掉了，消息和我的底色还在」。
        final java.util.IdentityHashMap<View, int[]> growTopBad = new java.util.IdentityHashMap<>();
        /**
         * 拼多多是不是已经铺过一次底（0.1.56）。
         *
         * 它那一页的内容层每轮重建，反复改边距就是「一直闪」的来源。用户要的是
         * 「底色去掉，但别动那个会闪的东西」—— 所以只铺一次，之后宿主写回也不再改。
         */
        public boolean pddPulledOnce;
        /**
         * 拼多多「这一页」的标识（0.1.57）。
         *
         * 0.1.56 是全局只铺一次，结果只有当时那一页铺上了 —— 换到聊天 / 个人中心 /
         * 错过等一年，宿主重建了内容层，我们不再管，底栏那一条底色就原样回来了。
         * 现在按「这一页的内容容器」记账：换页了（容器换了实例）就再铺一次，
         * 同一页第二次一律不碰 —— 既铺上底，也不会因为反复改边距而闪。
         */
        public Object pddPullKey;
        public long pddPullAt;
        /** 0.1.81：拼多多铺底状态诊断日志的上一次时间（10 秒一行，用来在没有截图时判断）。 */
        public long pddDiagAt;
        /** 0.1.81：这一页「铺不成」只报一次，别把日志刷满。 */
        public boolean pddPullFailLogged;
        /** 0.1.97：拼多多底栏只压一次 alpha，之后不再每帧碰它。 */
        public boolean pddBarMaskedOnce;
        /** 0.1.124：painter 用的 RenderNode 缓存（内容变了才重录）。 */
        public Object pddNode;
        public long pddNodeAt;
        /** 0.1.126：上次重录时间 —— 重录一次就是一次整页重绘，必须限频。 */
        public long pddNodeRecAt;
        /** 0.1.131：这一份显示列表是照着哪个 View 录的（换页才重录）。 */
        public Object pddPaintingView;
        /** 0.1.132：录制时的底栏窗口原点 + 录制时的选中格（换页要重录）。 */
        public int pddNodeBaseX;
        public int pddNodeBaseY;
        public int pddNodeSel = -1;
        /** 0.1.133：切页时间 / 是否已录过 / 缓存的模糊效果。 */
        public long pddSelChangedAt;
        public boolean pddNodeRecorded;
        public Object pddEffect;
        /** 0.1.137：腾讯先锋让位记账（哪一页、是否已铺）。 */
        public Object txfPageKey;        /** 0.1.134：场景签名（选中格 + 内容滚动位置），变了才重录。 */
        public int pddNodeSig = Integer.MIN_VALUE;
        public int pddNodeW;
        public int pddNodeH;
        /** 0.1.121：让位低频确认用 —— 发现没覆盖的起始时间 / 上次写布局时间。 */
        public long pddGapSince;
        public long pddInsetWriteAt;
        /** 0.1.108：painter 被调用 / 抛异常的次数（判断「画不上背景」到底卡在哪）。 */
        public int pddPaintCalls;
        public int pddPaintFails;
        /**
         * 0.1.100：拼多多「当前多半在哪一格」的投票（0~4）。
         *
         * `shownSelected` 本身在拼多多上是抖的，但它只用来决定「玻璃要不要取景上移」——
         * 不改布局、不触发重绘，所以抖一下最多是取景跳一下。用投票把多数结果取出来，
         * 首页（下面本来就有内容）就不上移，其它格上移。
         */
        public final int[] pddSelVotes = new int[5];
        public boolean pddShift;
        /** 0.1.83：铺底「补边距」的节流时间 —— RN 页每帧写布局就是每帧重绘。 */
        public long pddReapplyAt;
        /** 0.1.84：同一页最多铺几次。每次铺都是一次 relayout，RN 页就整块重绘一次。 */
        public int pddPullTries;
        /**
         * 0.1.87（照 LiquidTab `PddAdapter.usesCommittedSelection`）：只认「稳定下来的选中格」。
         *
         * 21:28 的日志：`内容让位 开(3) → 关(4) → 开(3) → 关(4)` 每 1~2 秒翻一次 ——
         * 拼多多换页会把底栏成批重建，`shownSelected` 那几拍读到的是旧值 / 别的格子，
         * 我们每翻一次就 setLayoutParams + 两次 requestLayout，等于每 1~2 秒整页重绘一次。
         * 现在连续 3 拍读到同一个格子才认，抖的一律当没看见。
         */
        public int pddPendingSel = -1;
        public int pddSelHits;
        public int pddSettledSel = -1;
        public long pddInsetAt;
        /** 0.1.86（照 LiquidTab PddNavigationState）：主内容容器 + 有没有做过让位。 */
        public View pddMainContent;
        public int pddOrigHeight;
        public int pddOrigBottomMargin;
        public boolean pddInsetApplied;
        /** 0.1.72：拼多多「不动布局」这条只打一次日志。 */
        public boolean pddNoLayoutLogged;
        /** 番茄短剧页：这一页上的布局改动已经还回去了（0.1.57）。 */
        public boolean dramaRestored;
        /** 导航栏那一条当前这一页的标识 / 这一页是不是已经补铺过（0.1.57）。 */
        public String navStripKey;
        public boolean navStripPulled;
        /** 导航栏那一位 systemUiVisibility 是我们改的（收起时要还回去）。 */
        public boolean navFlagsSaved;
        /** 底栏底边 → 屏底那一条是不是已经补过一次（0.1.56）。 */
        public boolean stripPulled;
        /** 底栏中间那颗原生浮动按钮（闲鱼的发布、贴吧的 + 之类），去掉它、点击转发给它。 */
        public View centerAction;
        /** 中间那颗按钮是不是已经被我们压掉（宿主会重建，每轮复查）。 */
        public boolean centerMasked;
        /** 底栏中间那格是不是「发布 / +」这种特殊格：只有这种宿主才去找那颗浮动按钮。 */
        public boolean centerPlusSlot;
        /**
         * 玻璃条顶边在屏幕上的 Y 坐标（0.1.73）。
         *
         * 淘宝购物车那一页的结算栏钉在 Weex 视口底边，要把它排到玻璃上方，
         * 就得知道玻璃真正的顶边在哪 —— 用这个值算要留多少底部内边距。
         */
        public int glassTopOnScreen;
        /** 胶囊本身的高度（px）。抖音移植层的「清除线」要的就是它，不是到窗口底的距离。 */
        public int glassPillPx;
        /** 只做「导航栏透明」、完全不动 systemUiVisibility 的宿主（抖音 / 拼多多）。 */
        public boolean navLight;
        /** 导航栏那条的候选诊断是不是已经打过（每页只打一次，别刷屏）。 */
        public boolean navLogged;
        public long navLoggedAt;
        /**
         * 装上那一刻，底栏采样点最顶层「这一页」都是谁。
         *
         * QQ 有些版本在底栏上面常驻一层透明装饰（触摸层、浮层），按几何采样会一直被算成
         * 「有页面盖住底栏」，Dock 就会永久收着不出来。装上那一刻已经存在的层记成基线，
         * 之后只有「新压上来的层」才算遮挡 —— 头像侧栏、二级页都是新层，一定会被认出来，
         * 而常驻装饰不会再把 Dock 判死。
         */
        final List<View> baselineLayers = new ArrayList<>();
        /** 有没有见过窗口拿到焦点：从没拿到过焦点的机型，不能用"失焦"当收起判据。 */
        public boolean sawFocus;
        /** 连续失焦的轮数。 */
        public int blurStreak;
        /** 收起时刻：连续收着太久要自愈，绝不让 Dock 永久消失。 */
        public long hiddenSince;
        /** 这一轮快速判据认到的聊天页（每轮都算，不等隔轮）。 */
        public boolean fastChat;
        /** 布局监听的节流时间。 */
        public long lastLayoutAt;
        public android.view.ViewTreeObserver.OnGlobalLayoutListener layout;
        public View layoutDecor;

        /** 最近一次收起的时刻：刚收起来的 300ms 内先等一轮（防转场闪），之后第一轮 ok 就立刻摆回来。 */
        public long lastHideAt;
        public long manageProbeAt;
        public boolean managePage;
        /** 点「编辑」/长按书本同帧收起的闩锁到期时刻：判据确认前不许放回来。 */
        public long manageLatchUntil;
        public boolean manageLatchLogged;
        public long manageRowSig;
        /** 书架长按判定：按下时刻/位置/代次（抬手或移动超 slop 就作废）。 */
        public long shelfDownAt;
        public float shelfDownX;
        public float shelfDownY;
        public int shelfDownGen;
        public long expandProbeAt;
        public boolean expandLayer;
        /** 右上三横杠按下同帧收起的闩锁到期时刻：展开层动画/判据确认前不许放回来。 */
        public long expandLatchUntil;
        public long bornAt;
        /** 基线层各自的位置：侧栏 / 抽屉滑进来之后位置变了，就不再算「常驻装饰」。 */
        final List<Rect> baselineRects = new ArrayList<>();
        /** 页面内容容器（android.R.id.content）：判「有整页盖在内容上」（头像侧栏、二级页）。 */
        public View content;
        /** 正在显示的弹层 / 对话框个数：有的话 Dock 一直收着，全部关掉才放回来。 */
        public int popups;
        /** 最近一次弹层打开的时间：用来兜「dismiss 钩子没吃到」的僵尸计数。 */
        public long popupAt;
        /** 这个弹层期间窗口真的失焦过（PopupWindow 不抢焦点，靠这个区分）。 */
        public boolean popupLostFocus;
        /** 内容区被判成「被整页盖住」的连续轮数。 */
        public int overlayStreak;
        /** 最近一次弹层收起的时间：收起后给一轮缓冲，别让 Dock 在关闭动画中间冒出来。 */
        public long popupClosedAt;
        /** 宿主当前是不是深色（按它自己的底色算，不只看系统）。 */
        public boolean dark;
        public long darkAt;
        /** 「底栏被整屏页面盖住」连续命中的轮数（YouTube 首页点开 Shorts 就是这种）。 */
        public int coverStreak;
        /**
         * 基线是不是真的量到了。
         *
         * 装上那一刻底栏常常还没布局完（尺寸 0），这时 captureBaseline 量出来是空的 ——
         * 以前就这么带着一份空基线跑，首页本来就有的常驻层（YouTube / Instagram 都是
         * 一整层 FrameLayout 垫在下面）会被当成「整屏页面盖上来」，Dock 挂上就收，
         * 用户看到的就是「这版直接不显示了」。现在等底栏真的有尺寸了再量一次。
         */
        public boolean baselineReady;

        /**
         * 刚挂上那几秒：这几秒里每一轮都把「内容区此刻看到的层」补进基线。
         *
         * 装上那一刻底栏经常还没布局完，内容区采样摸到的是空的，于是基线里只有底栏那几个点
         * （日志里就是「底栏采样基线 2 层」）。之后首页自己的内容层一出现，就不在基线里，
         * 被判成「内容区换成了新的一页」——抖音 / 快手挂上两三轮就收起、再也不回来。
         * 这几秒里补进来的层就是这个页面本来就该有的东西，不算「压上来的新页」。
         */
        public long baselineWarmUntil;

        /** 「让位之后底栏不在屏幕底」连续命中了几轮（用来挡布局中途量歪那一两帧）。 */
        public int offBottomHits;

        /**
         * 「上一次 Dock 正常显示时，内容区那一页长什么样」的指纹（类名 + 父类 + id + 子节点数）。
         *
         * 换页判据只认「没见过的页」。以前没有这个锚：YouTube 从 Shorts 回首页、首页
         * 内容层一重建，就又成了「不在基线里的新页」，判据一直成立 —— Dock 收起后再也不回来；
         * 反过来把判据放宽，进别人主页又不收了。有了这个指纹，回首页（同一类页）能认出来。
         */
        public String goodPageKey;

        /**
         * 「显示的格子 → 原生格子下标」。
         *
         * 抖音 / 快手的原生底栏是「四格 + 中间一颗发布键」，用户在玻璃上要的是
         * 「左边四格 + 右边一颗独立的＋」。所以玻璃只画四格，点击时再按这张表
         * 映射回原生那一格去转发；那半张表同时用来同步选中态。
         */
        public int[] tabMap;
        /** 玻璃上画几格（splitPlus 时 = 原生格数 - 1）。 */
        public int shownCount;
        /** 「读出的格数比固定结构少、已按声明补齐」这条日志只打一次。 */
        public boolean forcedTabsLogged;
        /** 玻璃上的选中项（已经映射过；-1 = 这一页没有选中格）。 */
        public int shownSelected;
        /**
         * 当前选中那一格的原生文字（「视频」「多多视频」这种）。
         *
         * 0.1.42：淘宝 / 拼多多报「点了视频 tab 还得翻一下才收」—— 有些版本 tab 顺序
         * 会调、下标不可靠，文字是能直接读到的，两条一起判才稳。
         */
        public String shownName = null;
        /** 为「底色下沉」铺到窗口根上的那个颜色（宿主会定期重置，每帧补一次）。 */
        public Integer rootSunk = null;
        /** 上一轮看到的那一格：变了就说明刚切过 tab（用来挡「换页」误判）。 */
        public int lastShownSelected = -1;
        /** 原生底栏里那颗「＋」是第几格（-1 = 没有）。点我们那格 / 压原生按钮都用它。 */
        public int plusNativeIndex = -1;
        /** 当前这一页是视频流（抖音首页 / 快手精选这类）：不采背景，只用玻璃本身的颜色。 */
        public boolean videoPage;
        /** 玻璃上是不是「一排 + 右边独立＋」的形状（抖音 / 快手）。 */
        public boolean splitPlusUi;
        /**
         * 扇形 Dock（只抖音）：平时一颗玻璃球贴在右边，点开五个控件沿弧线散开。
         *
         * 用户要的就是这个形状 —— 一条横胶囊再透明也占满屏幕最下面一整条，
         * 一颗球只占一个点，视频和信息流最底下那一块就不会被压着。
         */
        public boolean fanUi;
        /** 扇形当前是展开着的。 */
        public boolean fanOpen;
        /** 视频流收起态：整条收成左下角一颗圆按钮（六家直接全屏视频界面）。 */
        public boolean feedCollapsed;
        /** 收起/展开后的几何重算已排队到下一帧（合并多次切换）。 */
        public boolean geometryPostPending;
        /** 触摸旁观记账：按下点、是否已确认在刷视频流、是否已判定方向。 */
        public float feedDownX;
        public float feedDownY;
        public boolean feedArmed;
        public boolean feedDecided;
        /** 刚点过 Dock 的格子 / ＋：这段时间内不武装视频收起（点 tab 不是刷视频）。 */
        public long feedSuppressUntil;
        /** 玻璃条左边缘（overlay 坐标）：收起圆与挡板收缩都锚它。 */
        public int glassLeftPx;
        /** 最近一次开 / 合的时刻：用来自动收起（展开后没人点就缩回去）。 */
        public long fanOpenAt;
        /** 当前那颗球的位置：点它的时候要当场就用，不能等下一轮轮询。 */
        public Rect fanAnchorRect;
        /** 上一次同步的角标签名：没变就不重传。 */
        public int badgeSig = -1;
        /** 上一帧玻璃里有没有真实背景（视频页 / 采不到时为 true）。 */
        public boolean lastBackdropEmpty;
        /** 显隐在抖时锁住显示的截止时刻（0 = 没锁）。 */
        public long holdUntil;
        /** 上一次把 Dock 摆出来的时刻：用来判「刚显示就又被收掉」。 */
        public long lastShowAt;
        /**
         * 「确认不在这一页」从什么时候开始算。
         *
         * 以前自愈逻辑只要收着 1.6 秒就无条件放回来 —— 用户进了别人主页 / 点开菜单 /
         * 点开整屏视频，Dock 收一下又被这条放回来，看着就是「怎么都不收」。
         * 现在收起原因还成立就一直收着，只有连续成立超过 25 秒才当判据卡死处理。
         */
        public long awaySince;
        /** 这一次收起是硬判据（整页 / 视频 / 弹层 / 另一页）：不走去抖，也不许被自愈抢回来。 */
        public String hardWhy;
        /** 用户刚点过玻璃上的格子：这段时间内「换了一页」不算压上来的新页（切 tab 会换页实例）。 */
        public long tabSwitchUntil;
        /** 「新压上一页」连续命中的轮数（顶部返回 / 订阅 / 作品）。 */
        public int pushedHits;
        /** 上一轮的推送页判定结果（隔轮扫，中间那轮沿用）。 */
        public boolean pushedHeld;
        /** 连续几次扫描没再看到「二级页标记」（YouTube 用：看不到就很快放回来）。 */
        public int pushedMiss;
        /** 推送页判定的保持截止：二级页往下滑、标记滚出屏幕时也不会立刻把 Dock 放回来。 */
        public long pushedKeepUntil;
        /**
         * 底部弹层的粘滞截止时刻。
         *
         * Instagram 的分享 / 评论面板、抖音的评论面板，一滑动里面的内容就换节点，
         * 扫描那一轮可能什么都摸不到 —— 以前就按「面板关了」处理，Dock 弹回来，
         * 用户看到的就是「翻一下分享界面 Dock 又出现了」。认到之后粘住 2 秒。
         */
        public long sheetHoldUntil;
        /** 番茄启动落地页（0.1.71）：只做一次。 */

        /** YouTube 评论区 / 底部弹层的粘滞状态（0.1.71）。 */
        public boolean ytSheetHeld;
        public int ytSheetHits;
        public long ytSheetHoldUntil;
        public long ytSheetScanAt;
        /**
         * 整屏视频的粘滞截止时刻（拼多多多多视频）。
         *
         * 上下滑切换视频那一两帧里 SurfaceView 会被拆掉重建，扫描正中空档就判「没视频」，
         * Dock 冒出来又收回去 —— 用户报的「翻看视频的时候 Dock 又出来了」。认到之后粘住 2 秒。
         */
        public long videoHoldUntil;
        /** 整屏视频连续命中的轮数（挡转场那一帧的误判）。 */        /**
         * 0.1.51：底栏高度归零时，那个「只包着底栏」的父容器也一起归零。
         *
         * 只把底栏自己设成 0 高的时候，宿主很多是「按父容器高度布局」的：
         * 父容器还占着那一条的高度，内容照样停在上沿 —— 用户看到的就是
         * 「高度归零了，底色还是去不掉」。所以父容器（只包这一条底栏的那种）也一起收掉。
         */
        public java.lang.ref.WeakReference<ViewGroup> barParentRef;
        public int barParentOrigLpHeight = Integer.MIN_VALUE;
        public boolean barParentZeroed;

        Holder(ViewGroup bar) {
            this.bar = bar;
            this.bornAt = SystemClock.uptimeMillis();
        }
    }

    private FanqieDockController() {
    }

    /** 这一页能不能挂 Dock：同包已经有活着的「主页面」时，别的页面一律不接。 */
    private static boolean isHomeFor(Activity act) {
        // 精确信号优先：主页面 Activity 类名（官方包类型表实证）完全相等才算主页。
        // 以前是「同包第一个 attach 的 Activity 当主页」——二级页 / 悬浮页抢先
        // attach 就把 Dock 挂到那一页上。类名没挂上（resolved=false）退回旧逻辑。
        if (FanqieNativePages.mainResolved()) {
            return FanqieNativePages.isMainClass(act);
        }
        try {
            String pkg = act.getPackageName();
            synchronized (HOME) {
                java.lang.ref.WeakReference<Activity> ref = HOME.get(pkg);
                Activity home = ref == null ? null : ref.get();
                if (home == null || home == act) return true;
                if (home.isFinishing() || home.isDestroyed()) {
                    HOME.remove(pkg);
                    return true;
                }
                return false;
            }
        } catch (Throwable t) {
            return true;
        }
    }

    private static void markHome(Activity act) {
        if (act == null) return;
        try {
            String pkg = act.getPackageName();
            synchronized (HOME) {
                java.lang.ref.WeakReference<Activity> ref = HOME.get(pkg);
                Activity home = ref == null ? null : ref.get();
                if (home != null && home != act && !home.isFinishing() && !home.isDestroyed()) {
                    return;
                }
                HOME.put(pkg, new java.lang.ref.WeakReference<Activity>(act));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void clearHome(Activity act) {
        if (act == null) return;
        try {
            String pkg = act.getPackageName();
            synchronized (HOME) {
                java.lang.ref.WeakReference<Activity> ref = HOME.get(pkg);
                if (ref != null && ref.get() == act) HOME.remove(pkg);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 宿主此刻是不是深色。
     *
     * 不能只看 Configuration.uiMode —— 那反映的是**系统**深浅色。YouTube 等
     * 能在 App 里单独切主题（跟随系统 / 浅色 / 深色），用户在 App 里切成深色、系统还是
     * 浅色时，旧判据就一直给浅色，玻璃跟 App 对不上。这里改按宿主自己的底色算：
     * 底栏 → 内容容器 → 采样画面，三层里第一个拿到不透明底色的说了算。
     */
    private static boolean hostDark(Activity act, Holder h) {
        long now = SystemClock.uptimeMillis();
        if (h.darkAt != 0L && now - h.darkAt < 700L) return h.dark;
        // 整家恒深色的宿主（丝目）在自己分类声明：底栏字色平均亮度
        // 对它必然判错（未选中中灰 + 选中白），不再猜。
        try {
            if (act != null && Hosts.darkGlass(act.getPackageName())) {
                if (h != null) {
                    if (!h.dark) h.lastSig = "";
                    h.dark = true;
                    h.darkAt = now;
                }
                return true;
            }
        } catch (Throwable ignored) {
        }
        boolean dark;
        try {
            // ① 先看底栏自己的文字色：这一条最诚实。
            //    YouTube 夜间模式把底栏文字刷成浅色、白天是深色，而它的底栏背景是透明的，
            //    以前按「背景纯色」判，一路往上摸到窗口那层白底 —— 夜间就还是白玻璃黑字。
            Boolean byInk = darkByBarInk(h);
            if (byInk != null) {
                dark = byInk;
            } else {
                // 纯图标宿主（IG）没有文字色可判：先看玻璃背后采样帧的明暗，
                // 再看底栏纯色底。底栏背景透明时 solidBg 会往上摸到窗口白底，
                // Reels 黑页也会判成浅色，浅表面压黑视频就是灰板。
                Boolean fromFrame = frameDark(h);
                Integer solid = solidBg(h == null ? null : h.bar);
                if (solid == null && h != null) solid = solidBg(h.content);
                Boolean byShell = darkByStatusBar(act);
                if (fromFrame != null) {
                    dark = fromFrame;
                } else if (solid != null) {
                    dark = luma(solid) < 0.5f;
                } else if (byShell != null) {
                    dark = byShell;
                } else {
                    int night = act.getResources().getConfiguration().uiMode
                            & Configuration.UI_MODE_NIGHT_MASK;
                    dark = night == Configuration.UI_MODE_NIGHT_YES;
                }
            }
        } catch (Throwable t) {
            dark = false;
        }
        if (h != null) {
            if (h.dark != dark) h.lastSig = "";
            h.dark = dark;
            h.darkAt = now;
        }
        return dark;
    }

    /**
     * 按底栏文字颜色判深浅：文字是浅色 = 宿主在用深色主题。
     *
     * 只看文字、不看背景 —— 国内这些宿主和 YouTube 的底栏背景常常是全透明或带模糊，
     * 往上找纯色底会摸到窗口那一层，而那一层经常和当前主题不是一回事
     * （YouTube 夜间就是典型：窗口底还是白的，底栏和文字已经翻了）。
     */
    private static Boolean darkByBarInk(Holder h) {
        if (h == null || h.tabs.isEmpty()) return null;
        float sum = 0f;
        int n = 0;
        for (int i = 0; i < h.tabs.size() && n < 6; i++) {
            int c = anyTextColor(h.tabs.get(i));
            if (c == 0) continue;
            sum += luma(c);
            n++;
        }
        if (n == 0) return null;
        return (sum / n) > 0.55f;
    }

    /** 取这一格（子树）里第一个带可见文字的 TextView 颜色；不排除灰阶，黑白也要。 */
    private static int anyTextColor(View v) {
        if (v == null) return 0;
        try {
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (!TextUtils.isEmpty(t)) {
                    int c = ((TextView) v).getCurrentTextColor();
                    if (android.graphics.Color.alpha(c) > 160) return c;
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    int c = anyTextColor(g.getChildAt(i));
                    if (c != 0) return c;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /**
     * 系统栏图标颜色：宿主切主题时会把「浅色状态栏 / 浅色导航栏」这两个标志翻过来。
     * 设了浅色状态栏（深色图标）= 它在用浅色主题。没设就返回 null，交给别的判据。
     */
    private static Boolean darkByStatusBar(Activity act) {
        try {
            Window w = act == null ? null : act.getWindow();
            if (w == null) return null;
            View decor = w.getDecorView();
            if (decor == null) return null;
            int flags = decor.getSystemUiVisibility();
            boolean lightStatus = (flags & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0;
            boolean lightNav = Build.VERSION.SDK_INT >= 26
                    && (flags & View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) != 0;
            if (lightStatus || lightNav) return false;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 这一层（或往上三层）有没有一块不透明的纯色底。 */
    private static Integer solidBg(View v) {
        try {
            View cur = v;
            for (int i = 0; i < 4 && cur != null; i++) {
                android.graphics.drawable.Drawable d = cur.getBackground();
                if (d instanceof android.graphics.drawable.ColorDrawable) {
                    int c = ((android.graphics.drawable.ColorDrawable) d).getColor();
                    if (android.graphics.Color.alpha(c) >= 200) return c;
                }
                ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 采样画面整体是亮还是暗（底色拿不到时的兜底）。 */
    private static Boolean frameDark(Holder h) {
        if (h == null || h.backdrop == null) return null;
        try {
            Bitmap b = h.backdrop.bitmap();
            if (b == null || b.isRecycled() || b.getWidth() <= 0 || b.getHeight() <= 0) return null;
            int w = b.getWidth();
            int ht = b.getHeight();
            long sum = 0L;
            int n = 0;
            for (int i = 1; i <= 5; i++) {
                for (int j = 1; j <= 5; j++) {
                    int px = b.getPixel(Math.min(w - 1, w * i / 6), Math.min(ht - 1, ht * j / 6));
                    sum += (long) (luma(px) * 1000f);
                    n++;
                }
            }
            if (n == 0) return null;
            float avg = (sum / (float) n) / 1000f;
            // 灰区（0.42~0.58）不表态，保持上一次的判断，避免视频画面一亮一暗就翻。
            if (avg < 0.42f) return Boolean.TRUE;
            if (avg > 0.58f) return Boolean.FALSE;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static float luma(int color) {
        return (0.2126f * android.graphics.Color.red(color)
                + 0.7152f * android.graphics.Color.green(color)
                + 0.0722f * android.graphics.Color.blue(color)) / 255f;
    }

    // ------------------------------------------------------------ 生命周期

    /** 页面回到前台：已经有玻璃就只显示，没有就重新装。 */
    public static void attach(final Activity act) {
        if (act == null) return;
        if (!DockPrefs.enabled(act) || !DockPrefs.hostEnabled(act, act.getPackageName())) {
            detach(act);
            return;
        }
        // 同一个 App 已经在别的页面挂了 Dock：这一页是后开的二级页，不接管。
        if (!isHomeFor(act)) {
            Holder other;
            synchronized (ALL) { other = ALL.get(act); }
            if (other != null) detach(act);
            return;
        }
        Glass.setVerbose(DockPrefs.logEnabled(act));
        Holder h;
        synchronized (ALL) { h = ALL.get(act); }
        if (h != null && h.live) {
            View lv = h.layer == null ? null : h.layer.view();
            boolean orphan = lv == null || lv.getParent() == null || !lv.isAttachedToWindow();
            if (!orphan) {
                h.paused = false;
                h.okStreak = 0;
                show(act, h);
                return;
            }
            // 切后台再回来时宿主有时会把玻璃整层摘掉：holder 还在、底栏也还在，
            // 但画面上的玻璃没了 —— 用户看到的就是「退后台回来 Dock 消失了」。
            // 这种情况直接拆了重装，别让一个没挂在窗口上的层继续假装显示。
            Glass.log("Dock:回来时玻璃层已经不在窗口里，重装");
            detach(act);
        }
        ensureDiscover(act);
        // attempt 内部按状态机去重：已有重试链时不另起一条，
        // 只把已排队的那次提前到现在（生命周期本身就是强信号）。
        attempt(act, 0);
    }

    /**
     * 页面切走（进了别的页面 / 切到后台）。
     *
     * 不再主动隐藏：切到最近任务卡片时系统截的就是当前这一帧，一 pause 就 hide
     * 的话卡片里就没有 Dock 了。进别的 Activity 的那次收起由 onPageStarted /
     * onLeaving 在转场前完成。
     */
    public static void pause(Activity act) {
        if (act == null) return;
        Holder h;
        synchronized (ALL) { h = ALL.get(act); }
        if (h != null) {
            h.paused = true;
        }
    }

    /**
     * 「底栏晚到」+ 框架信号认栏。
     *
     * 有些宿主首屏先出内容/骨架，底栏要过几秒才建出来。旧版靠 decor 布局
     * 监听 + 900ms 节流扫描，底栏建好的那一帧也要等节流窗口，认栏慢半拍
     * 到近一秒。现在信号驱动、coalesced：
     *
     *   - decor global layout：还没装上时即时 expedite attempt（两次扫描
     *     最小间隔 90ms、trailing edge 合并，布局风暴不连扫）；已装上时只做
     *     便宜的不变量检查（底栏被摘/玻璃层孤儿/decor 尺寸变），破了才
     *     触发信号 tick——滚动引发的 layout 回调不会连打重 tick；
     *   - decor attach / 尺寸变化：窗口重建、旋转、折叠屏展开即时信号；
     *   - 底栏节点 attach/detach（watchBar）：底栏被宿主摘掉/换掉当场信号，
     *     tick 排队到 looper 执行，同步 remove+add 的临时摘挂在 tick 真跑时
     *     已经恢复，不会误拆；
     *   - Activity.setContentView/addContentView/onContentChanged/窗口焦点
     *     （FanqieEntry 框架钩子）走 onFrameworkSignal 同一条路。
     *
     * 覆盖 FanqieEntry 的 19 家（微信/QQ 专用控制器不走这里）；平台层
     * 无包名分支。200ms 轮询只作无信号变化的兜底（理由见 POLL_MS）。
     */
    private static void ensureDiscover(final Activity act) {
        if (act == null) return;
        synchronized (DISCOVER) {
            if (DISCOVER.containsKey(act)) return;
        }
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            // decor 还没建好时不标记已监听，下一次信号/attach 再补挂，
            // 否则这一页永远没有 decor 信号、只剩轮询。
            if (decor == null) return;
            synchronized (DISCOVER) {
                if (DISCOVER.containsKey(act)) return;
                DISCOVER.put(act, Boolean.TRUE);
            }
            decor.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            try {
                                Holder h;
                                synchronized (ALL) { h = ALL.get(act); }
                                if (h != null && h.live) {
                                    // 已装上：只查便宜不变量，破了才信号 tick。
                                    if (signalInvariantBroken(act, h)) {
                                        h.barCheckDue = true;
                                        queueSignalTick(act, h);
                                    }
                                    return;
                                }
                                onFrameworkSignal(act);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    // 窗口（重）挂上：content 可能已经换了一整套。
                    onFrameworkSignal(act);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    // decor 摘下多半是销毁/窗口重建中途，生命周期 + 轮询兜底，
                    // 这里不抢跑拆 holder，避免临时摘挂误拆。
                }
            });
            decor.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if (right - left != oldRight - oldLeft
                            || bottom - top != oldBottom - oldTop) {
                        onFrameworkSignal(act);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * 已装上时 decor layout 回调里的便宜不变量检查：底栏还在树上吗、
     * 玻璃层还挂在 decor 上吗、decor 尺寸变了吗。任一破了就值得立刻
     * tick 一次（不等 200ms 轮询）；全好就什么都不做，滚动/动画的
     * layout 风暴只付几次字段读。
     */
    private static boolean signalInvariantBroken(Activity act, Holder h) {
        try {
            if (h.bar == null || h.bar.getParent() == null || !h.bar.isAttachedToWindow()) {
                return true;
            }
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor == null) return false;
            if (decor.getWidth() != h.lastW || decor.getHeight() != h.lastH) {
                // 当场记账：tick 提前 return 时 lastW 不更新的话，
                // 之后每次 layout 回调都会重复报「尺寸变了」连打信号 tick。
                h.lastW = decor.getWidth();
                h.lastH = decor.getHeight();
                return true;
            }
            if (h.layer != null) {
                View lv = h.layer.view();
                if (lv == null || lv.getParent() != decor) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 框架信号入口（FanqieEntry 的 setContentView/addContentView/
     * onContentChanged/窗口焦点钩子 + 本类 decor/底栏监听共用）。
     *
     * 没装上：即时 discovery——已有 attempt 重试链就把下一次提前，
     * 没有就立刻起链（首次 attempt 不再固定等 250ms）。
     * 已装上：coalesced 信号 tick（最小间隔 50ms，trailing 合并），
     * 并标记 barCheckDue 让 tick 立刻复查底栏节点是否被换掉。
     * 全部排队到主 looper 执行，绝不在信号回调里同步扫描/拆装。
     */
    public static void onFrameworkSignal(final Activity act) {
        if (act == null) return;
        try {
            if (act.isFinishing() || act.isDestroyed()) return;
            Holder h;
            synchronized (ALL) { h = ALL.get(act); }
            if (h != null && h.live) {
                h.barCheckDue = true;
                queueSignalTick(act, h);
                return;
            }
            if (!DockPrefs.enabled(act) || !DockPrefs.hostEnabled(act, act.getPackageName())) {
                return;
            }
            // 二级页的 content 信号不许把 Dock 装到二级页上（与 attach 同闸）。
            if (!isHomeFor(act)) return;
            ensureDiscover(act);
            attempt(act, 0);
        } catch (Throwable ignored) {
        }
    }

    /** coalesced 信号 tick：已排队就合并；距上次太近就排到最小间隔的 trailing edge。 */
    private static void queueSignalTick(final Activity act, final Holder h) {
        final SignalState st;
        synchronized (SIGNALS) {
            SignalState found = SIGNALS.get(act);
            if (found == null) {
                found = new SignalState();
                SIGNALS.put(act, found);
            }
            st = found;
            if (st.tickQueued) return;
            st.tickQueued = true;
        }
        long now = SystemClock.uptimeMillis();
        long delay = Math.max(0L, st.lastTickAt + SIGNAL_TICK_MIN_MS - now);
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                synchronized (SIGNALS) { st.tickQueued = false; }
                st.lastTickAt = SystemClock.uptimeMillis();
                try {
                    if (!h.live) return;
                    Holder cur;
                    synchronized (ALL) { cur = ALL.get(act); }
                    if (cur != h) return;
                    tick(act, h);
                } catch (Throwable t) {
                    Glass.warnOnce("dock-signal-tick", "Dock:信号 tick 出错 " + t);
                }
            }
        }, delay);
    }

    /**
     * 给底栏节点挂 attach/detach 监听：宿主摘掉/换掉底栏当场信号，
     * 不等轮询发现。信号 tick 排队执行，同步 remove+add 的临时摘挂
     * 到 tick 真跑时已恢复，tick 里的 isAttached 检查不会误拆。
     * 同一节点只挂一次；retarget 后旧节点的监听靠 h.bar 身份检查失效。
     */
    private static void watchBar(final ViewGroup bar) {
        if (bar == null) return;
        synchronized (BAR_WATCHED) {
            if (BAR_WATCHED.containsKey(bar)) return;
            BAR_WATCHED.put(bar, Boolean.TRUE);
        }
        try {
            bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    signalBarEvent(bar);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    signalBarEvent(bar);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void signalBarEvent(ViewGroup bar) {
        try {
            List<Activity> list = new ArrayList<>();
            synchronized (ALL) { list.addAll(ALL.keySet()); }
            for (int i = 0; i < list.size(); i++) {
                Activity a = list.get(i);
                Holder h;
                synchronized (ALL) { h = ALL.get(a); }
                if (h != null && h.live && h.bar == bar) {
                    h.barCheckDue = true;
                    queueSignalTick(a, h);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 宿主弹了一个弹层 / 对话框。
     *
     * QQ 的头像侧栏、个人中心、二级菜单很多是**另一个 window**（PopupWindow / Dialog），
     * 它们压根不在主界面的视图树里 —— 几何采样、内容区采样，全都看不到它们。
     * 所以「点了头像 Dock 不收起」这件事，光靠采样是修不好的，必须在 show 的那一刻记账。
     */
    public static void onPopupShown(Activity act) {
        List<Activity> list = popupTargets(act);
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < list.size(); i++) {
            Activity a = list.get(i);
            Holder h;
            synchronized (ALL) { h = ALL.get(a); }
            if (h == null || !h.live) continue;
            h.popups++;
            h.popupAt = now;
            h.popupLostFocus = false;
            h.hardHide = true;
            if (isVisible(h)) {
                hide(a, h);
                Glass.log("Dock:Dock 收起（宿主弹层 / 对话框打开）");
            }
        }
    }

    /** 弹层关掉了：记账减一，全关完把 Dock 还回去。 */
    public static void onPopupDismissed(Activity act) {
        List<Activity> list = popupTargets(act);
        for (int i = 0; i < list.size(); i++) {
            Activity a = list.get(i);
            Holder h;
            synchronized (ALL) { h = ALL.get(a); }
            if (h == null || !h.live) continue;
            if (h.popups > 0) h.popups--;
            h.popupClosedAt = SystemClock.uptimeMillis();
        }
    }

    /** 弹层记在哪几个页面上：认得出宿主就只记它，认不出就全记（宁多收一会儿，不许多露）。 */
    private static List<Activity> popupTargets(Activity act) {
        List<Activity> list = new ArrayList<>();
        synchronized (ALL) {
            if (act != null && ALL.containsKey(act)) list.add(act);
            else list.addAll(ALL.keySet());
        }
        return list;
    }

    /**
     * 这个窗口现在要不要强制透明导航栏。
     *
     * 挂在 Window#setNavigationBarColor 上：QQ 切到联系人 / 动态页时会自己把不透明底色
     * 写回窗口，我们每 200ms 去改一次，总有不到 200ms 的空档，看起来就是"一条色带"。
     * 干脆在它写进去之前就改成透明 —— 没有比赛，就没有空档。
     */
    public static boolean wantsTransparentNav(Window w) {
        try {
            Activity act = activityOf(w == null ? null : w.getContext());
            if (act == null) return false;
            Holder h;
            synchronized (ALL) { h = ALL.get(act); }
            return h != null && h.live && !h.paused;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 从任意 Context 往上找 Activity。 */
    public static Activity activityOf(Context ctx) {
        try {
            while (ctx instanceof ContextWrapper) {
                if (ctx instanceof Activity) return (Activity) ctx;
                ctx = ((ContextWrapper) ctx).getBaseContext();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 任何一个 QQ 页面「开始启动」时先看一眼。
     *
     * 聊天 / 群聊这些是独立页面，它们的 onResume 要等窗口真正显示才来，
     * 转场那几百毫秒里 Dock 还挂在主界面上 —— 用户看到的就是「进聊天收得不及时」。
     * onActivityStarted 比 onResume 早，而且跟宿主有没有调 super 无关，在这里先收掉。
     */
    public static void onPageStarted(Activity act) {
        if (act == null) return;
        Holder self;
        synchronized (ALL) { self = ALL.get(act); }
        // 主界面自己启动：不动自己的 Dock。
        if (self != null && self.live) return;
        List<Activity> list = new ArrayList<>();
        synchronized (ALL) { list.addAll(ALL.keySet()); }
        for (Activity a : list) {
            if (a == act) continue;
            final Holder h;
            synchronized (ALL) { h = ALL.get(a); }
            if (h == null || !h.live || h.paused) continue;
            h.paused = true;
            hide(a, h);
            Glass.log("Dock:Dock 收起（" + act.getClass().getSimpleName() + " 启动）");
            // 这个 pause 是"先收着"的临时标记：新页面要是半透明弹层 / 独立窗口，
            // 主界面根本不会 pause，也就不会有人把它解掉 —— Dock 会永久消失。
            // 1.6 秒后复查一次，主界面已经回到前台就放回来。
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!h.live || !h.paused) return;
                        // 新页面还在最上面就不放回来（哪怕它没抢焦点）。
                        Activity topNow = FanqieEntry.topActivity();
                        if (topNow != null && topNow != a && !topNow.isFinishing()) return;
                        if (hostBackInFront(a, h)) {
                            h.paused = false;
                            Glass.log("Dock:Dock 自愈（新页面没盖住主界面）");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, 1600L);
        }
    }

    /**
     * 宿主自己要开新页面时（点会话进聊天、点设置、点扫一扫…），在 startActivity 那一刻就收。
     *
     * 上一版全靠新页面的 onStart 回调：QQ 从点到 onStart 中间还要序列化 Intent、走一遍
     * 页面栈、转场动画，用户看到的就是"Dock 还挂在上面慢慢收"。这里在发车那一刻就先收掉。
     *
     * 只 hide 不置 paused —— 万一这个 Intent 最后没起来（被拦/被替换），轮询会自己把它放回来。
     */
    public static void onLeaving(final Activity from) {
        if (from == null) return;
        // 0.1.75（用户第 2 条：「dock 显隐的逻辑也没有搬过来」）：
        // LiquidTab 的抖音适配里 pageAllowsNavigation 恒为 true、也没有「提前收」这一手 ——
        // 显隐只跟原生底栏走：底栏在就显示、底栏不在 / 换 Activity 才收。
        // 这条「发起新页面提前收」本来是给 QQ 点会话用的，落到抖音上就变成
        // 「收一下 → 1.6 秒后没起来 → 自愈放回来」，用户看到的就是闪。
        final Holder h;
        synchronized (ALL) { h = ALL.get(from); }
        if (h == null || !h.live || h.paused) return;
        long now = SystemClock.uptimeMillis();
        if (now - h.lastLeavingAt < 400L) return;
        h.lastLeavingAt = now;
        h.paused = true;
        hide(from, h);
        Glass.log("Dock:Dock 收起（发起新页面，提前收）");
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!h.live || !h.paused) return;
                    // 新页面真起来了：焦点不在本页，保持收起。
                    if (!from.hasWindowFocus()) return;
                    if (from.isFinishing() || from.isDestroyed()) return;
                    Activity topNow = FanqieEntry.topActivity();
                    if (topNow != null && topNow != from && !topNow.isFinishing()) return;
                    h.paused = false;
                    show(from, h);
                    Glass.log("Dock:Dock 恢复显示（新页面没起来）");
                } catch (Throwable ignored) {
                }
            }
        }, 1600L);
    }

    /**
     * 每次绘制之前把原生底栏 / 模糊底按回 alpha 0。
     *
     * 只靠 200ms 轮询有一个躲不掉的空档：QQ 自己把底栏 alpha 刷回 1 之后、下一轮轮询之前
     * 画出来的那一帧，就是用户看到的"原生栏闪一下"。挂在 preDraw 上，那一帧画不出来。
     */
    private static void ensureGuard(Activity act, final Holder h) {
        if (h.guard != null) {
            // 宿主换过 window / decor 之后老的监听会跟着没了，这里补挂一次。
            if (h.guardDecor != null && h.guardDecor.isAttachedToWindow()) return;
            removeGuard(h);
        }
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor == null || decor.getViewTreeObserver() == null) return;
            // 微信 / YouTube 已经是「很完美」的两家，绘制前这一刀不往它们身上加，
            // 免得把它们的还原时机也一起压住。
            final boolean frameEnforce = Hosts.frameEnforce(act.getPackageName());
            android.view.ViewTreeObserver.OnPreDrawListener l =
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            try {
                                if (!h.live) return true;
                                // 这一帧还没画：先把宿主刚刷回来的底色 / alpha 压住。
                                // 200ms 轮询只能发现，救不了「刷回 -> 立刻画出来」的那几帧
                                // （拼多多领券页整页闪白就是这么来的）。
                                if (frameEnforce) FanqieSelfMask.enforceFrame();
                                // 布局守卫兜底网：分发点钩子是主路（setter/
                                // requestLayout 在 measure 前改回），这里接
                                // 「直接改字段+祖先链外 requestLayout」的漏网，
                                // 绘制前改回并 requestLayout，不等轮询。
                                FanqieLayoutGuard.enforceAll();
                                // 0.1.130：拼多多让位回到「绘制前每帧确认」（0.1.105 的速度）。
                                // contentInset 只在值真的不同时才写布局。
                                if (!h.videoKeepNative
                                        && new FanqieAdapter().policy().insetInPreDraw()) {
                                    try {
                                        /* 番茄未声明 contentInset（默认空实现），拆分后自家 Holder 不再走门面 */
                                    } catch (Throwable ignored) {
                                    }
                                }
                                // 0.1.105（用户：底色消失还要快一点）：
                                // 让位原来最快也要等一轮 200ms 的 tick；宿主把高度写回之后，
                                // 那一轮之间的每一帧都在露底色。挂到绘制前：这一帧还没画，
                                // 先确认主内容有没有铺到底栏下面，不对就当场补（只在值不同时才写）。

                                // 0.1.58：底栏那一条的「逐帧薄层守卫」。
                                //
                                // 番茄 / 闲鱼 / 拼多多 / 阿里云盘 / 快手 / 抖音消息页这几家，
                                // 那条底色不是「同一层被刷回来」，而是宿主每隔一两秒把那一层
                                // 重新 new 一个 —— 新实例不在登记表里，轮询永远慢半拍，
                                // 用户看到的就是「摘了又回来」。这里每帧按几何认一遍：
                                // 整宽 + 很薄 + 落在底栏这一带 + 叶子层 + 自带底色，摘掉并登记。
                                try {
                                    String gp = act.getPackageName();
                                    if (Hosts.stripGuard(gp) && h.bar != null && isVisible(h)
                                            && stripGuardOn(h, gp)) {
                                        View gr = h.bar.getRootView();
                                        if (gr != null) {
                                            android.graphics.Rect gb = windowRectOf(h.bar);
                                            int gsw = gr.getWidth();
                                            int gsh = gr.getHeight();
                                            if (gb.height() > 0 && gsw > 0 && gsh > 0) {
                                                // 0.1.82：拼多多每帧扫（同帧摘，不再等隔帧），
                                                // 别家照旧隔帧 —— 开销只加在这一家身上。
                                                FanqieSelfMask.stripGuard(gr, gb, h.barOrigH, gsw, gsh,
                                                        Hosts.bandColorFix(gp),
                                                        Hosts.stripGuardEveryFrame(gp));
                                            }
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                                // 切格/打开急扫帧：带内底色层在这一帧画出来
                                // 之前摘掉，不等 200ms tick 的 maskBandLayers。
                                // 只跑急扫窗头 8 帧，deep 只用急扫配额前 4 次。
                                if (h.baseUrgentFrames > 0 && isVisible(h)
                                        && !h.videoKeepNative && !h.managePage) {
                                    h.baseUrgentFrames--;
                                    boolean deep = h.baseUrgentDeepLeft > 0;
                                    if (deep) h.baseUrgentDeepLeft--;
                                    maskBandLayers(h, deep);
                                }
                                // 底色下沉之后，宿主偶尔会把窗口根的背景重置掉 ——
                                // 每帧补一次，回落的那一帧也不会闪出透明底。
                                if (h.rootSunk != null && h.bar != null) {
                                    View rk = h.bar.getRootView();
                                    if (rk != null && rk.getBackground() == null) {
                                        rk.setBackgroundColor(h.rootSunk);
                                    }
                                }
                                // 原生底栏一旦被接管就一直是透明的：不因为 Dock 收起就还原。
                                // 还原会出现「先闪一下原生底栏」的观感，也不是彻底替换。
                                if (h.bar != null && h.bar.getAlpha() > 0.01f) {
                                    // 0.1.97 诊断：拼多多只在第一次压，之后不再每帧碰它。
                                    if (!new FanqieAdapter().policy().maskBarOnce() || !h.pddBarMaskedOnce) {
                                        FanqieSelfMask.mask(h.bar);
                                        h.pddBarMaskedOnce = true;
                                    }
                                }
                                if (h.blur != null && h.blur.getAlpha() > 0.01f) {
                                    FanqieSelfMask.mask(h.blur);
                                }
                                // 左侧抽屉当帧收（小红书「我」左上角菜单，用户 2026-12-16
                                // 报收起太慢）：抽屉滑入动画本身要两三百毫秒，判据只在
                                // 200ms 轮询里跑、还要连判两轮才收，Dock 能在抽屉上面
                                // 多挂四五百毫秒。绘制前每 32ms 复核一次几何判据，认到
                                // 就在这一帧画出来之前收掉；关抽屉后的恢复仍走轮询。
                                if (isVisible(h)
                                        && Hosts.leftSheetHides(act.getPackageName())) {
                                    long sheetNow = SystemClock.uptimeMillis();
                                    if (sheetNow - h.lastSheetCheckAt >= 32L) {
                                        h.lastSheetCheckAt = sheetNow;
                                        if (leftSheetOpen(decor, h)) {
                                            h.lastWhy = "左侧侧边栏打开";
                                            hide(act, h);
                                            h.hiddenSince = 0L;
                                            noteFlip(h);
                                            Glass.log("Dock:Dock 收起（左侧侧边栏打开，当帧收）");
                                        }
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            return true;
                        }
                    };
            decor.getViewTreeObserver().addOnPreDrawListener(l);
            h.guard = l;
            h.guardDecor = decor;
        } catch (Throwable t) {
            Glass.warnOnce("dock-guard", "QQ:绘制前压底栏的钩子没挂上 " + t);
        }
    }

    private static void removeGuard(Holder h) {
        if (h == null || h.guard == null) return;
        try {
            if (h.guardDecor != null && h.guardDecor.getViewTreeObserver() != null) {
                h.guardDecor.getViewTreeObserver().removeOnPreDrawListener(h.guard);
            }
        } catch (Throwable ignored) {
        }
        h.guard = null;
        h.guardDecor = null;
    }

    /**
     * 布局监听：聊天页一铺开就收，不等 200ms 轮询。
     *
     * QQ 有些版本把私聊 / 群聊做在同一个 Activity 里换页（不走 onStart、不 pause），
     * 光靠轮询最快也要 200ms 才认得到，用户看到的就是「Dock 慢慢才收」。
     * 这里在每次布局跑一次很便宜的判据，认到聊天页就当场收掉。
     */
    private static void ensureLayoutWatcher(Activity act, final Holder h) {
        if (h.layout != null) {
            if (h.layoutDecor != null && h.layoutDecor.isAttachedToWindow()) return;
            removeLayoutWatcher(h);
        }
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor == null) return;
            final View decorRef = decor;
            android.view.ViewTreeObserver.OnGlobalLayoutListener l =
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            try {
                                if (!h.live) return;
                                long now = SystemClock.uptimeMillis();
                                if (now - h.lastLayoutAt < 60L) return;
                                h.lastLayoutAt = now;
                                // 「聊天页」本来是微信 / QQ 的语义。通用宿主上任何一页都可能有
                                // 输入框，套这条会来回摆（抖音首页的评论框就是这种）。
                                //
                                // 0.1.50（用户点名）：抖音消息页点进私聊 / 群聊，输入框就在
                                // 下半屏、Dock 却压在它上面 —— 玻璃挡住了输入框，用户看到的是
                                // 「输入框被隐藏了」。抖音 / 快手现在也走这条：判据本身要求
                                // 「下半屏的 EditText + 长得像聊天输入框」，评论区那种
                                // （有内容、有发送按钮、紧贴底栏）不会命中。
                                if (!Hosts.isDedicated(act.getPackageName())
                                        && !Hosts.isVideoHost(act.getPackageName())) return;
                                // 0.1.72（用户第 1 条）：抖音 / 快手不再走「聊天页」这条。
                                //
                                // 照 LiquidTab 的 douyin 适配：它的 `pageAllowsNavigation` 恒为
                                // true —— 显隐只有一条依据，就是原生底栏自己在不在
                                // （进私聊 / 群聊时抖音自己会把底栏收走，玻璃跟着收）。
                                //
                                // 我们以前额外加了一条 EditText 判据，而它只在布局回调里算：
                                // tick 每轮把 fastChat 清成 false（显示），下一帧布局回调又
                                // 判成聊天页（收起）—— 日志里那一串
                                // 「Dock 收起（聊天页已铺开）」→「Dock 恢复显示」的抖动就是它。
                                if (Hosts.isVideoHost(act.getPackageName())) return;
                                boolean chat = fastChatLayer(decorRef);
                                h.fastChat = chat;
                                if (chat && isVisible(h)) {
                                    hide(act, h);
                                    Glass.log("Dock:Dock 收起（聊天页已铺开，当帧收）");
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    };
            decor.getViewTreeObserver().addOnGlobalLayoutListener(l);
            h.layout = l;
            h.layoutDecor = decor;
        } catch (Throwable t) {
            Glass.warnOnce("dock-layout-watch", "QQ:布局监听没挂上 " + t);
        }
    }

    private static void removeLayoutWatcher(Holder h) {
        if (h == null || h.layout == null) return;
        try {
            if (h.layoutDecor != null && h.layoutDecor.getViewTreeObserver() != null) {
                h.layoutDecor.getViewTreeObserver().removeOnGlobalLayoutListener(h.layout);
            }
        } catch (Throwable ignored) {
        }
        h.layout = null;
        h.layoutDecor = null;
    }

    /** 页面销毁：整层释放，把原生底栏还回去。 */
    public static void detach(Activity act) {
        if (act == null) return;
        doneTrying(act);
        Holder h;
        synchronized (ALL) { h = ALL.remove(act); }
        if (h == null) return;
        h.live = false;
        try {
            if (h.poll != null) MAIN.removeCallbacks(h.poll);
        } catch (Throwable t) {
            Glass.warn("Dock:拆除未完成 停轮询 " + t);
        }
        removeGuard(h);
        removeLayoutWatcher(h);
        // 0.2.3：淘宝结算栏那条内边距已经交给移植层（apps/taobao/TaobaoChrome），
        // 这里的第二份实现（adjustTaobaoCart / restoreTaobaoCart）连同两个静态表一起删掉了。
        try {
            if (h.layer != null) h.layer.dispose();
        } catch (Throwable t) {
            Glass.warn("Dock:拆除未完成 释放玻璃层 " + t);
        }
        try {
            if (h.backdrop != null) h.backdrop.setActive(false);
        } catch (Throwable t) {
            Glass.warn("Dock:拆除未完成 关背景 " + t);
        }
        removeShield(h);
        restoreNavBar(act, h);
        restoreZeroBar(h);
        restoreBand(h);
        for (int i = 0; i < h.bandMasked.size(); i++) {
            try {
                FanqieSelfMask.restore(h.bandMasked.get(i));
            } catch (Throwable t) {
                Glass.warn("Dock:拆除未完成 还原带状遮罩 " + t);
            }
        }
        h.bandMasked.clear();
        for (int i = 0; i < h.bgCleared.size(); i++) {
            try {
                FanqieSelfMask.restoreBackground(h.bgCleared.get(i));
            } catch (Throwable t) {
                Glass.warn("Dock:拆除未完成 还原背景 " + t);
            }
        }
        h.bgCleared.clear();
        try {
            FanqieSelfMask.restore(h.bar);
        } catch (Throwable t) {
            Glass.warn("Dock:拆除未完成 还原底栏 " + t);
        }
        try {
            if (h.blur != null) FanqieSelfMask.restore(h.blur);
        } catch (Throwable t) {
            Glass.warn("Dock:拆除未完成 还原模糊层 " + t);
        }
        // 布局守卫整表注销兜底：还原路径逐条注销之外，漏掉的登记
        // 不许留到下一任 holder 继续改宿主布局。
        FanqieLayoutGuard.releaseAll();
        Glass.log("Dock:玻璃层已拆除");
        clearHome(act);
    }

    /** 设置页改了开关：关掉的那个进程立刻复原。 */
    public static void applySettings() {
        List<Activity> list = new ArrayList<>();
        synchronized (ALL) { list.addAll(ALL.keySet()); }
        for (Activity a : list) {
            try {
                if (!DockPrefs.enabled(a) || !DockPrefs.hostEnabled(a, a.getPackageName())) detach(a);
                else attach(a);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void show(Activity act, Holder h) {
        h.lastShowAt = SystemClock.uptimeMillis();
        // 拼多多：摆出来之后这一段时间内不许被软判据收掉（抗闪）。
        if (Hosts.noContentSwap(act.getPackageName())) {
            h.showGuardUntil = h.lastShowAt + 1500L;
        }
        // 这一页是「能显示 Dock 的正常页」：把它的形状记下来，换页判据之后按它对照。
        rememberGoodPage(act, h);
        try {
            View gv = h.layer.view();
            gv.setVisibility(View.VISIBLE);
            if (Hosts.collapseAnimation(act.getPackageName()) && h.collapsedByAnim) {
                // 0.2.7：照 LiquidTab 场景动画展开 —— 先轻微 overshoot 再 settle。
                h.collapsedByAnim = false;
                gv.animate().cancel();
                gv.setPivotX(gv.getWidth() / 2f);
                gv.setPivotY(gv.getHeight());
                gv.animate().alpha(1f).scaleX(1.018f).scaleY(1.01f)
                        .translationY(-dp(gv, 1f)).setDuration(300L)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.16f, 0.82f, 0.24f, 1f))
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                gv.animate().scaleX(1f).scaleY(1f).translationY(0f)
                                        .setDuration(300L)
                                        .setInterpolator(new android.view.animation.PathInterpolator(0.16f, 0.82f, 0.24f, 1f))
                                        .start();
                            }
                        }).start();
            } else {
                gv.animate().cancel();
                gv.setAlpha(1f);
                gv.setScaleX(1f);
                gv.setScaleY(1f);
                gv.setTranslationY(0f);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (h.backdrop != null) h.backdrop.setActive(true);
        } catch (Throwable ignored) {
        }
        // 挡板跟玻璃一起显隐：玻璃收着的时候绝不能留一层吃触摸的透明区 ——
        // 上一版就是这样，头像侧栏打开 / 进了别的页面之后，底栏那一条还在吃点击，
        // 侧栏底部的「设置」正好压在那一带上，怎么点都进不去。
        try {
            if (h.shield != null) h.shield.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {
        }
        // 底栏那一带透明了，系统导航栏那条也得跟着透，不然四个 tab 里总有两个下面挂一条色带。
        applyNavBar(act, h);
        // 显示这一帧就把原生底栏压掉并让位，别等下一轮轮询（会露出一下原生栏）。
        try {
            {
                FanqieSelfMask.mask(h.bar);
                if (h.blur != null) FanqieSelfMask.mask(h.blur);
                takeOverBand(act, h);
            }
        } catch (Throwable ignored) {
        }
        // 收起期间挂起的布局守卫解除：takeOverBand 已按当前页登记最新
        // 目标，resumeAll 当场 enforce，宿主在二级页/弹层期间改掉的值
        // 回到让位目标，不等下一轮 tick reapply。
        // 视频区保留原生时 takeOverBand 提前返回、让位登记已被还原注销，
        // 底栏高度守卫是单条挂起，resumeAll 只解整表挂起、不碰单条。
        FanqieLayoutGuard.resumeAll();
    }

    /**
     * 把扇形当前的开 / 合状态立刻推给渲染层。
     *
     * 轮询是 200ms 一轮，点完要等下一轮才动的话，那半拍就是「点了没反应」。
     */
    private static void pushFan(Holder h) {
        try {
            if (h == null || h.layer == null || h.fanAnchorRect == null) return;
            if (!h.layer.supportsFan()) return;
            h.layer.setFan(true, h.fanAnchorRect, h.fanOpen);
        } catch (Throwable t) {
            Glass.warnOnce("dock-fan-push", "Dock:扇形状态推送失败 " + t);
        }
    }

    private static void hide(Activity act, Holder h) {
        // Dock 收起期间布局守卫整表挂起：二级页/聊天页/弹层上宿主改
        // padding/margin（键盘、弹层、页面自身布局）不许被守卫挡住；
        // 轮询的 takeOverBand 本就只在可见时跑，守卫与它同语义。
        FanqieLayoutGuard.suspendAll();
        try {
            h.lastHideAt = SystemClock.uptimeMillis();
            // 扇形跟着一起合上：下次出来先从一颗球开始。
            h.fanOpen = false;
            h.fanOpenAt = 0L;
            // 收起态跟着显隐一起复位：回来先是整条，不许一回来就是一颗圆。
            if (h.feedCollapsed) {
                h.feedCollapsed = false;
                try { h.layer.setFeedCollapsed(false); } catch (Throwable ignored) {}
            }
            View v = h.layer.view();
            v.animate().cancel();
            h.compact = false;
            if (Hosts.collapseAnimation(act.getPackageName())) {
                // 0.2.7：照 LiquidTab 场景动画收起 —— 缩到 1/3 宽、0.72 高、下沉、300ms，
                // pivot 在底部中心，动画结束再置 INVISIBLE（仍不用 GONE，回来不重测）。
                h.collapsedByAnim = true;
                v.setPivotX(v.getWidth() / 2f);
                v.setPivotY(v.getHeight());
                float sink = Math.max(v.getHeight() * 0.72f, dp(v, 48f));
                v.animate().alpha(0f).scaleX(1f / 3f).scaleY(0.72f).translationY(sink)
                        .setDuration(300L)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 1f, 1f))
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                // show() 取消收起动画时 endAction 也会被触发：
                                // 已经重新显示（collapsedByAnim 已清）就不许再藏。
                                if (h.collapsedByAnim) v.setVisibility(View.INVISIBLE);
                            }
                        }).start();
            } else {
                v.setAlpha(0f);
                // 用 INVISIBLE 不用 GONE：GONE 会把这一层退出布局/绘制，从聊天页回来时
                // 要重新测量、重画第一帧，那一帧就是空的（"Dock 回来慢半拍"）。
                v.setVisibility(View.INVISIBLE);
            }
        } catch (Throwable ignored) {
        }
        // 挡板跟着一起让开，否则玻璃都收了它还在底栏那一条上吃触摸。
        // 盖带同理：收起时不许把移位内容画在二级页底下。
        try {
            if (h.shield != null) h.shield.setVisibility(View.GONE);
        } catch (Throwable ignored) {
        }
        // 页面在后台就别再采了：采样是这一层最费电的部分。
        try {
            if (h.backdrop != null) h.backdrop.setActive(false);
        } catch (Throwable ignored) {
        }
        // 我们改过的窗口底色不留在宿主页面上，收起来就还它原样。
        // 例外：声明 keepNavTransparentOnHide 的宿主（联通）收起不还原 ——
        // 还原窗口 flags 那一帧系统按不透明画导航栏、显示再压回透明，
        // 显隐翻转就是用户看到的「导航栏闪一下再消失」；拆除时照常还原。
        if (!Hosts.keepNavTransparentOnHide(act.getPackageName())) restoreNavBar(act, h);
        // 让位宿主（内容已经铺到底栏下面）在玻璃收起时要把底栏 alpha 还回去，
        // 否则二级页 / 弹层底下一片空。下次玻璃出来时 maskBandLayers 会再压一次。
        // 只对让位宿主做：普通宿主的底栏显隐仍然完全跟随宿主自己的判据。
        try {
            if (h.contentPulled && h.bar != null) FanqieSelfMask.restore(h.bar);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 0.2.7：翻视频时 Dock 收成紧凑态（抖音）。
     *
     * 原版没有滑动触发的收起（显隐只看原生行），但用户明确要「翻动视频 dock 收起来的动画」，
     * 这里用原版场景动画的参数做紧凑态：缩到 0.62 宽、0.78 高、下沉 0.3 高，
     * 翻页停稳（350ms 无滚动变化）后展开。只对 collapseAnimation 宿主生效。
     */
    private static void updateCompact(Activity act, Holder h) {
        try {
            if (h == null || h.layer == null) return;
            if (!Hosts.collapseAnimation(act.getPackageName())) return;
            View v = h.layer.view();
            if (v.getVisibility() != View.VISIBLE) return;
            // 视频流收起页不做紧凑缩放：上滑已经收成左下角圆，
            // 再叠 0.62 缩放两个动画打架（抖音加入收起后）。
            boolean want = Hosts.scrollFlipping(act.getPackageName(), act)
                    && !onFeedTabOf(act, h);
            if (want == h.compact) return;
            h.compact = want;
            v.animate().cancel();
            v.setPivotX(v.getWidth() / 2f);
            v.setPivotY(v.getHeight());
            if (want) {
                v.animate().scaleX(0.62f).scaleY(0.78f)
                        .translationY(v.getHeight() * 0.30f).alpha(0.95f)
                        .setDuration(180L)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 1f, 1f))
                        .start();
            } else {
                v.animate().scaleX(1f).scaleY(1f).translationY(0f).alpha(1f)
                        .setDuration(260L)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.16f, 0.82f, 0.24f, 1f))
                        .start();
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 视频流收起

    /**
     * 当前是不是声明的直接全屏视频流界面（Reels / Shorts / 短剧 / 逛 / 逛逛 / 多多视频）。
     * 下标优先（新鲜读一遍，轮询没跑时 shownSelected 是旧值），名字兜底。
     */
    private static boolean onFeedTabOf(Activity act, Holder h) {
        if (act == null || h == null) return false;
        String pkg = act.getPackageName();
        int idx = Hosts.feedCollapseTab(pkg);
        if (idx < 0) return false;
        // 选中态自绘的宿主（番茄）格号恒读不到（currentTab 兜底 0），
        // 下标/名字判定永远判不在视频格，收起从没触发过；这类宿主
        // 自己判页面（短剧整屏视频），平台只问一句。
        try {
            if (Hosts.onFeedCollapsePage(pkg, act, h.bar)) return true;
        } catch (Throwable ignored) {
        }
        try {
            int count = tabCountOf(h);
            int declared = Hosts.forcedTabs(pkg);
            if (declared > count) count = declared;
            int fresh = selectedIndexOf(h.bar, count);
            if (fresh >= 0) return fresh == idx;
            if (h.shownSelected >= 0) return h.shownSelected == idx;
            String nm = h.shownName == null ? "" : h.shownName.trim();
            if (nm.length() == 0) return false;
            for (String want : Hosts.feedCollapseNames(pkg)) {
                if (want != null && nm.contains(want)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 当前是不是「视频区保留原生」的那一格：宿主声明了 videoPageKeepNative
     * 且选中格正是它的视频流格（feedCollapseTab，与收起同一证据）。
     * 抖音/快手没声明，恒 false，一个字节不受影响。
     */
    private static boolean keepNativeVideoPage(Activity act, Holder h) {
        if (act == null || h == null) return false;
        try {
            return Hosts.videoPageKeepNative(act.getPackageName())
                    && onFeedTabOf(act, h);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 进视频格时把我们动过的东西还回去（只一次）：非底栏层的背景/alpha
     * 登记、内容让位边距/内边距、补过的容器高度。原生底栏本身的 alpha
     * 遮罩与背景摘除保留——Dock 还在替换它，还原会出现双底栏。
     */
    private static void restoreVideoNativeOnce(Activity act, Holder h) {
        try {
            View root = h.bar == null ? null : h.bar.getRootView();
            FanqieSelfMask.restoreBackgroundsIn(root, h.bar);
            FanqieSelfMask.restoreAlphasIn(root, h.bar, h.blur);
        } catch (Throwable ignored) {
        }
        h.bandMasked.clear();
        h.bgCleared.clear();
        try { restoreLayoutPulls(h); } catch (Throwable ignored) {}
        try { restoreGrow(h); } catch (Throwable ignored) {}
        try {
            if (h.barNegativeMargin) restoreTopMargin(h);
        } catch (Throwable ignored) {}
        // 底栏高度归零不还原（Dock 还在替换它，见上），但守卫挂起：
        // 视频区保留原生期间轮询停跑 takeOverBand、宿主写回高度本就不会被
        // 立刻压回，守卫不许比轮询更严。出视频格时 tick 里 resume。
        FanqieLayoutGuard.suspend(h.bar);
        try {
            ViewGroup barPar = h.barParentRef == null ? null : h.barParentRef.get();
            if (barPar != null) FanqieLayoutGuard.suspend(barPar);
        } catch (Throwable ignored) {}
        Glass.log("Dock:视频区保留原生（不抬控件/不去底色/不延伸，"
                + Hosts.shortName(act.getPackageName()) + "）");
    }

    private static void setFeedCollapsed(Activity act, Holder h, boolean collapsed, String why) {
        if (h == null || h.layer == null) return;
        if (h.feedCollapsed == collapsed) return;
        h.feedCollapsed = collapsed;
        try {
            h.layer.setFeedCollapsed(collapsed);
        } catch (Throwable ignored) {
        }
        // 挡板尺寸跟着变：收起后其余区域触摸穿透回页面控件。
        // 不在触摸 MOVE 里同步做：applyGeometry 含竖条扫描/采样泵/挡板
        // LayoutParams，同步跑会触发 decor 重新布局，正撞宿主翻页动画
        // （日志 21:45 收起连环切换时频道延伸一趟扩 81 处、视频层随即
        // 消失只剩纯色）。排到下一帧合并执行，挡板晚一帧收缩无感。
        if (!h.geometryPostPending) {
            h.geometryPostPending = true;
            MAIN.post(new Runnable() {
                @Override public void run() {
                    h.geometryPostPending = false;
                    try {
                        if (h.live) applyGeometry(act, h);
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
        Glass.log("Dock:视频流" + (collapsed ? "收起成按钮" : "展开") + "（" + why + "）");
    }

    /** 轮询复核：切走视频格 / 横屏自动展开。 */
    private static void updateFeedCollapse(Activity act, Holder h) {
        try {
            if (h == null || !h.feedCollapsed) return;
            View decor = decorOf(act);
            boolean landscape = decor != null && decor.getWidth() > decor.getHeight();
            if (landscape) {
                setFeedCollapsed(act, h, false, "横屏");
            } else if (!onFeedTabOf(act, h)) {
                setFeedCollapsed(act, h, false, "切走视频格");
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 触摸旁观（FanqieEntry hook Activity.dispatchTouchEvent，只看不拦）：
     * 视频流界面上滑翻页收起成按钮，回滑展开。横滑占优放弃判定（防误触
     * 切 tab / 拖进度条），按下点在 Dock 本体上不判定。
     */
    public static void onHostTouch(Activity act, android.view.MotionEvent e) {
        try {
            if (act == null || e == null) return;
            if (Hosts.feedCollapseTab(act.getPackageName()) < 0) return;
            Holder h;
            synchronized (ALL) { h = ALL.get(act); }
            if (h == null || h.layer == null || !isVisible(h)) return;
            int action = e.getActionMasked();
            // 番茄「我的」右上角三横杠（2026-12-20 用户：点后 Dock 收起来，
            // 不能有延迟）：旧路要等展开层动画起来、400ms 节流判据认到、
            // 再等 200ms 轮询 tick 才收，最坏慢大半秒。手指按下那一刻
            // （本钩子在宿主收到触摸之前）就同帧收起，展开层随后打开时
            // Dock 已经不在画面里。只认「我的」格右上角那颗钮的落点带
            // （图 9691：三横杠在最右、月亮钮在其左，x>=88% 屏宽把月亮
            // 排除；y 在状态栏之下、顶栏带内），别的格/别的钮不碰。
            // 闩锁 1.2 秒桥接展开层动画与判据确认：判据确认到就清闩锁
            // 转正常判据管关闭；始终没确认（误触滑开没打开）闩锁到期
            // 判据翻 0，tick 把 Dock 放回来，不会永久消失。
            if (action == android.view.MotionEvent.ACTION_DOWN
                    && h.shownSelected == 4 && fanqieExpandButtonDown(act, e)) {
                long nowDown = SystemClock.uptimeMillis();
                h.expandLayer = true;
                h.expandLatchUntil = nowDown + 1200L;
                h.expandProbeAt = nowDown;
                h.lastWhy = "我的页展开层打开";
                h.hardHide = true;
                h.hardWhy = h.lastWhy;
                Glass.log("Dock:番茄我的右上三横杠按下，Dock 同帧收起");
                hide(act, h);
                h.hiddenSince = 0L;
                return;
            }
            // 番茄书架编辑（2026-12-20 用户：点右上「编辑」/长按书本进
            // 编辑状态，Dock 收起、原生操作栏恢复，不能有延迟）：与三横杠
            // 同口径，手指按下同帧收起+闩锁桥接判据确认。编辑钮落点带
            // （图 9693：右上「编辑」在搜索行之下、筛选行之上，x>=86% 屏宽、
            // y 11%~16% 屏高，避开搜索/三点与筛选）；长按书本在按下 450ms
            // 仍未抬手/未滑动时同帧收起（宿主长按触发编辑的同一时刻）。
            if (h.shownSelected == 3) {
                if (action == android.view.MotionEvent.ACTION_DOWN
                        && fanqieEditButtonDown(act, e)) {
                    enterFanqieManage(act, h, "点编辑");
                    return;
                }
                if (action == android.view.MotionEvent.ACTION_DOWN
                        && !downOnDockBand(act, h, e.getRawY())) {
                    final int gen = ++h.shelfDownGen;
                    h.shelfDownAt = SystemClock.uptimeMillis();
                    h.shelfDownX = e.getRawX();
                    h.shelfDownY = e.getRawY();
                    View decorLp = decorOf(act);
                    if (decorLp != null) {
                        decorLp.postDelayed(new Runnable() {
                            @Override public void run() {
                                try {
                                    if (h.shelfDownGen != gen || h.shelfDownAt == 0L) return;
                                    if (h.shownSelected != 3 || !isVisible(h)) return;
                                    enterFanqieManage(act, h, "长按书本");
                                } catch (Throwable ignored) {
                                }
                            }
                        }, 450L);
                    }
                } else if (action == android.view.MotionEvent.ACTION_MOVE) {
                    float slopLp = android.view.ViewConfiguration.get(act)
                            .getScaledTouchSlop();
                    if (Math.abs(e.getRawX() - h.shelfDownX) > slopLp
                            || Math.abs(e.getRawY() - h.shelfDownY) > slopLp) {
                        h.shelfDownGen++;
                        h.shelfDownAt = 0L;
                    }
                } else if (action == android.view.MotionEvent.ACTION_UP
                        || action == android.view.MotionEvent.ACTION_CANCEL
                        || action == android.view.MotionEvent.ACTION_POINTER_DOWN) {
                    h.shelfDownGen++;
                    h.shelfDownAt = 0L;
                }
            }
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                h.feedDownX = e.getRawX();
                h.feedDownY = e.getRawY();
                h.feedDecided = false;
                // 按在 Dock 本体上（拖胶囊/点格子）不算刷视频。判定不能只靠
                // 缓存的 glassTopOnScreen：它在 applyGeometry 里按窗口坐标算，
                // 换页/键盘/设置变化后一 stale，点 tab 的手指滚动（>1.5 倍
                // slop）就被当上滑翻页，Dock 点一下就收起来。按下时实测
                // 挡板/原生底栏的屏幕位置兜底，取两者算出的更靠上的顶边。
                boolean onDock = downOnDockBand(act, h, e.getRawY());
                boolean suppressed = SystemClock.uptimeMillis() < h.feedSuppressUntil;
                boolean probe = false;
                try {
                    probe = Hosts.onFeedCollapsePage(act.getPackageName(), act, h.bar);
                } catch (Throwable ignored) {
                }
                // 探针认定的视频页（番茄短剧 Compose pager）按下点下方
                // 读不到可滚动容器/视频面，不再拿 scrollableUnder 卡它。
                h.feedArmed = !onDock && !suppressed && onFeedTabOf(act, h)
                        && (probe || scrollableUnder(act, h, e.getRawX(), e.getRawY()));
            } else if (action == android.view.MotionEvent.ACTION_POINTER_DOWN) {
                // 多指不是刷视频：第二根手指落下就解除武装。
                h.feedArmed = false;
                h.perfSettleUntil = Math.max(h.perfSettleUntil, SystemClock.uptimeMillis() + 450L);
                h.feedDecided = true;
            } else if (action == android.view.MotionEvent.ACTION_MOVE) {
                if (!h.feedArmed || h.feedDecided) return;
                float dx = e.getRawX() - h.feedDownX;
                float dy = e.getRawY() - h.feedDownY;
                float slop = android.view.ViewConfiguration.get(act)
                        .getScaledTouchSlop();
                if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > slop) {
                    h.feedDecided = true;
                    h.feedArmed = false;
                    h.perfSettleUntil = Math.max(h.perfSettleUntil, SystemClock.uptimeMillis() + 450L);
                    return;
                }
                // 阈值 2 倍 slop：1.5 倍时点按的手指滚动就能跨过，点 tab
                // 也收起；快手不灵敏的根因是判定没武装、不是阈值，恢复 2 倍。
                if (dy < -2f * slop) {
                    h.feedDecided = true;
                    setFeedCollapsed(act, h, true, "上滑翻页");
                } else if (dy > 2f * slop) {
                    h.feedDecided = true;
                    setFeedCollapsed(act, h, false, "回滑");
                }
            } else if (action == android.view.MotionEvent.ACTION_UP
                    || action == android.view.MotionEvent.ACTION_CANCEL) {
                // 快速甩页 MOVE 事件可能只有一两帧、没跨过阈值就抬手了：
                // 抬手时按总位移兜底判定，别让收起显得不灵敏。
                if (h.feedArmed && !h.feedDecided
                        && action == android.view.MotionEvent.ACTION_UP) {
                    float dx = e.getRawX() - h.feedDownX;
                    float dy = e.getRawY() - h.feedDownY;
                    float slop = android.view.ViewConfiguration.get(act)
                            .getScaledTouchSlop();
                    if (Math.abs(dy) > Math.abs(dx) && dy < -2.5f * slop) {
                        setFeedCollapsed(act, h, true, "上滑翻页");
                    } else if (Math.abs(dy) > Math.abs(dx) && dy > 2.5f * slop) {
                        setFeedCollapsed(act, h, false, "回滑");
                    }
                }
                h.feedArmed = false;
                h.perfSettleUntil = Math.max(h.perfSettleUntil, SystemClock.uptimeMillis() + 450L);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 按下点是不是落在 Dock 本体那一条带上（点格子 / 拖胶囊）。
     * 顶边取三路实测里最靠上的：缓存的玻璃顶边、挡板底边往上推一个
     * 胶囊高、原生底栏底边往上推一个胶囊高；再往上留 4dp 余量。
     * 任一路量歪都不会把 Dock 上的点按放进刷视频判定。
     */
    private static boolean downOnDockBand(Activity act, Holder h, float rawY) {
        try {
            float density = act.getResources().getDisplayMetrics().density;
            int pill = h.glassPillPx > 0 ? h.glassPillPx
                    : (int) (DockPrefs.HEIGHT_DP * density);
            int top = Integer.MAX_VALUE;
            if (h.glassTopOnScreen > 0) top = Math.min(top, h.glassTopOnScreen);
            int[] loc = new int[2];
            if (h.shield != null && h.shield.getVisibility() == View.VISIBLE
                    && h.shield.getHeight() > 0) {
                h.shield.getLocationOnScreen(loc);
                // 收起态挡板只剩左下角圆：它的底边仍是 Dock 底边量级。
                if (loc[1] > 0) {
                    top = Math.min(top, loc[1] + h.shield.getHeight() - pill
                            - (int) (16f * density));
                }
            }
            if (h.bar != null) {
                h.bar.getLocationOnScreen(loc);
                // 底栏被压零高时它贴在父容器底边，loc 本身就是底边；
                // 没归零时底边 = loc + 高度。没布局（loc=0）不参与。
                int barBottom = h.bar.getHeight() > 0
                        ? loc[1] + h.bar.getHeight() : loc[1];
                if (loc[1] > 0 && barBottom > pill) {
                    top = Math.min(top, barBottom - pill - (int) (16f * density));
                }
            }
            if (top == Integer.MAX_VALUE) return false;
            return rawY >= top - 4f * density;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 按下点下方有没有可纵向滚动的大容器（视频流 pager 本体），或整屏视频面。
     * 认不到就当不是刷视频——宁可不收，也不误收（评论区/弹层滑动不触发）。
     */
    private static boolean scrollableUnder(Activity act, Holder h, float rawX, float rawY) {
        try {
            View decor = decorOf(act);
            if (!(decor instanceof ViewGroup)) return false;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            int[] decorLoc = new int[2];
            decor.getLocationOnScreen(decorLoc);
            float x = rawX - decorLoc[0];
            float y = rawY - decorLoc[1];
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 900;
            int[] loc = new int[2];
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == h.shield || v == h.bar) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                if (v.getVisibility() != View.VISIBLE || v.getWidth() <= 0) continue;
                v.getLocationOnScreen(loc);
                int left = loc[0] - decorLoc[0];
                int top = loc[1] - decorLoc[1];
                boolean contains = x >= left && x < left + v.getWidth()
                        && y >= top && y < top + v.getHeight();
                if (contains && v.getWidth() >= sw / 2 && v.getHeight() >= sh / 3) {
                    if (v.canScrollVertically(1) || v.canScrollVertically(-1)) return true;
                    if ((v instanceof android.view.SurfaceView
                            || v instanceof android.view.TextureView)
                            && v.getHeight() >= sh * 0.8f) return true;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isVisible(Holder h) {
        // 评论 / 弹层面板精确信号（Fragment 最近 resume，类名含 comment）：
        // 面板刚开 / 翻动那一下先让开，治「评论区一翻 Dock 冒出来闪一下」。
        // 1.5 秒后自动失效，不会把 Dock 永久压住。
        if (FanqieNativePages.commentPanelForeground()) return false;
        try {
            return h.layer != null && h.layer.view().getVisibility() == View.VISIBLE;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------ 安装

    /**
     * 起一条 attempt 重试链（或把已有链的下一次提前）。
     *
     * 首次 attempt 不固定等 250ms：立刻排到主 looper 下一拍真跑——
     * attach/onFrameworkSignal 到达时 content 多半已就位，认得到就当场装，
     * 认不到（decor 还没量出尺寸等）由重试链 + 后续框架信号 expedite 兜底，
     * 不再人为加一段固定延迟。已有链时只提前、不另起链、不多耗次数：
     * 信号风暴下两次真扫描最小间隔 SIGNAL_SCAN_MIN_MS，trailing edge 合并，
     * 最后一次信号的状态不会被吞。
     */
    private static void attempt(final Activity act, final int n) {
        if (act == null) return;
        AttemptState st;
        synchronized (TRYING) {
            st = TRYING.get(act);
            if (st == null) {
                st = new AttemptState();
                st.n = n;
                TRYING.put(act, st);
                scheduleAttempt(act, st, 0L);
                return;
            }
        }
        expediteAttempt(act, st);
    }

    /** 把已排队的下一次 attempt 提前（框架信号到达时）。 */
    private static void expediteAttempt(final Activity act, final AttemptState st) {
        synchronized (TRYING) {
            if (TRYING.get(act) != st || st.pending == null) return;
            long now = SystemClock.uptimeMillis();
            long earliest = st.lastRunAt == 0L ? now : st.lastRunAt + SIGNAL_SCAN_MIN_MS;
            if (earliest <= now) {
                MAIN.removeCallbacks(st.pending);
                scheduleAttempt(act, st, 0L);
            } else {
                // 距上次真扫描太近：排到最小间隔的 trailing edge，
                // 比原重试间隔（300ms）早，又不连扫布局风暴。
                MAIN.removeCallbacks(st.pending);
                scheduleAttempt(act, st, earliest - now);
            }
        }
    }

    /** 调用方须持有 TRYING 锁，或 st 刚创建尚未发布。 */
    private static void scheduleAttempt(final Activity act, final AttemptState st, long delay) {
        Runnable r = new Runnable() {
            @Override
            public void run() {
                runAttempt(act, st);
            }
        };
        st.pending = r;
        if (delay <= 0L) MAIN.post(r);
        else MAIN.postDelayed(r, delay);
    }

    private static void runAttempt(final Activity act, final AttemptState st) {
        synchronized (TRYING) {
            if (TRYING.get(act) != st) return;
            st.pending = null;
            st.lastRunAt = SystemClock.uptimeMillis();
        }
        try {
            if (act.isFinishing() || act.isDestroyed()) {
                doneTrying(act);
                return;
            }
            Holder h;
            synchronized (ALL) { h = ALL.get(act); }
            if (h != null && h.live) {
                doneTrying(act);
                return;
            }
            if (st.n == 0) {
                Glass.log("Dock:认栏调用 页=" + act.getClass().getName());
            }
            if (install(act)) {
                doneTrying(act);
                return;
            }
            if (st.n + 1 >= triesFor(act)) {
                doneTrying(act);
                Glass.warn("Dock:重试 " + triesFor(act) + " 次仍未认到底栏（"
                        + act.getClass().getName() + "）"
                        + describeCandidates(act));
                return;
            }
            synchronized (TRYING) {
                if (TRYING.get(act) != st) return;
                st.n++;
                scheduleAttempt(act, st, RETRY_MS);
            }
        } catch (Throwable t) {
            // 抛异常也必须把「正在装」的标记放掉（或者接着重试）。
            // 上一版这里是直接吞掉、标记一直挂着 —— 这个页面之后就永远不会再试，
            // 用户看到的就是「拼多多进多多视频再返回，Dock 没了 / 变回原生底栏」。
            Glass.warn("Dock:安装出错 " + t);
            if (st.n + 1 < triesFor(act)) {
                synchronized (TRYING) {
                    if (TRYING.get(act) != st) return;
                    st.n++;
                    scheduleAttempt(act, st, RETRY_MS);
                }
            } else {
                doneTrying(act);
            }
        }
    }

    /**
     * 找底栏最多试几次。
     *
     * 通用宿主不能像聊天页那样 2.5 秒就放弃：YouTube / Instagram 等
     * 的首屏底栏常常要等数据回来、甚至等欢迎页过完才建出来；限时一到就不装了，
     * 用户看到的就是「这个 App 根本没生效」。这里给满 12 秒，期间有就装上。
     */
    private static int triesFor(Activity act) {
        return MAX_TRIES;
    }

    private static void removeShield(Holder h) {
        try {
            if (h == null || h.shield == null) return;
            ViewParent p = h.shield.getParent();
            if (p instanceof ViewGroup) ((ViewGroup) p).removeView(h.shield);
            h.shield = null;
        } catch (Throwable ignored) {
        }
    }

    private static void doneTrying(Activity act) {
        AttemptState st;
        synchronized (TRYING) { st = TRYING.remove(act); }
        if (st != null && st.pending != null) {
            MAIN.removeCallbacks(st.pending);
            st.pending = null;
        }
    }

    private static boolean install(final Activity act) {
        View decorV;
        try {
            decorV = act.getWindow() == null ? null : act.getWindow().getDecorView();
        } catch (Throwable t) {
            decorV = null;
        }
        if (!(decorV instanceof ViewGroup)) return false;
        final ViewGroup decor = (ViewGroup) decorV;
        final View content = act.findViewById(android.R.id.content);
        if (content == null) return false;
        if (decor.getWidth() < 50 || decor.getHeight() < 50) return false;

        final ViewGroup bar = findTabLayout(decor, act.getPackageName());
        if (bar == null) return false;

        List<View> items = tabItems(bar);
        if (items.size() < 3) {
            // 格子还没布局完：底栏本身认到了就先接管，位置按等分算，后面轮询会换成真格子。
            Glass.log("Dock:底栏已认出，格子暂只 " + items.size() + " 个，先按等分接管");
        }

        // 先把原生底栏和它下面那层原生模糊底藏掉，再建玻璃；失败的话下面会还原。
        FanqieSelfMask.mask(bar);
        final View blur = findBlur(bar);
        if (blur != null) FanqieSelfMask.mask(blur);

        final Holder h = new Holder(bar);
        h.blur = blur;
        h.content = content;
        h.lastAttachAt = SystemClock.uptimeMillis();
        h.perfSettleUntil = h.lastAttachAt + 1800L;
        h.baseUrgentUntil = h.lastAttachAt + 2500L;
        h.baseUrgentDeepLeft = 4;

        // 采样可行性只当诊断用：底栏还没量出尺寸时量一次必然落空，
        // 上一版就是把这个结果当成"永久关闭遮挡判据"的开关，于是侧栏怎么开都不收。
        h.hitReliable = bar.getWidth() > 0 && barCoversSamples(decor, bar);
        if (!h.hitReliable) {
            Glass.log("Dock:装上那一刻底栏采样没落准（底栏还没布局完），判据照旧按实时采样走");
        }

        final FanqieBackdrop backdrop = new FanqieBackdrop();
        backdrop.setTextureLive(Hosts.textureLiveBackdrop(act.getPackageName()));
        // 抓帧位图宿主（拼多多视频/领券）自驱 40ms 快泵，policy 门把关
        // 采样页：只靠 200ms tick 泵是 5fps + 一帧旧帧的采样延迟。
        final String fastPkg = act.getPackageName();
        backdrop.setFastPump(Hosts.fastBackdropPump(fastPkg),
                () -> new FanqieAdapter().policy().needsBackdropPump());
        backdrop.setContent(content);
        backdrop.setSampleScale();

        // 31+ 把内容树画进 GraphicsLayer，玻璃直接采样纹理（滚动/视频都是实时的）；
        // 老系统退回窗口直采。
        // 0.1.110（用户：以前的获取背景方法能不能用）：以前拼多多走的是「把内容树画进位图、
        // 玻璃用这张位图当背景」—— 日志里 `采样=有帧 亮度=39 说明=ok` 就是那条，是通的。
        // 0.1.97 把它关掉、只留 painter，结果 painter 在这家上静默画不出东西。
        // 现在拼多多回到位图这条路：不给 painter，让玻璃用 backdrop 的帧。
        final boolean livePaint = Build.VERSION.SDK_INT >= 31
                && new FanqieAdapter().policy().usesPainter();
        Consumer<Canvas> painter = null;
        if (livePaint) {
            painter = new Consumer<Canvas>() {
                @Override
                public void accept(Canvas canvas) {
                    h.pddPaintCalls++;
                    try {
                        // 0.1.109（日志：画=8/失败0，但玻璃里是纯色）：painter 有被调用，
                        // 只是 `content.draw()` 在拼多多上画不出东西 —— RN 的根容器画不进这层，
                        // 而且是静默失败。参照实现画的是它自己的 mainContent，不是 content：
                        //   `resolveBackdropScene(host) = mainContent`
                        // 我们本来就记着这个容器（h.pddMainContent），改成优先画它。
                        View paintTarget = content;
                        if (new FanqieAdapter().policy().paintMainContentFirst()) {
                            View mc = h.pddMainContent;
                            if (mc != null && mc.isAttachedToWindow() && mc.isShown()
                                    && mc.getWidth() > 0 && mc.getHeight() > 0) {
                                paintTarget = mc;
                            }
                        }
                        if (!paintTarget.isAttachedToWindow() || !paintTarget.isShown()) return;
                        int[] loc = new int[2];
                        paintTarget.getLocationInWindow(loc);
                        int save = canvas.save();
                        // 不在这里裁剪：调用方（IsoOverlay）已把画布裁到各自
                        // 采样区（Dock 条带 / 竖条区）。旧版在这里再裁一刀
                        // Dock 条带，竖条调用时两区交集为空、painter 什么都
                        // 画不出，竖条只剩垫底位图里控件列的黑色渐变 scrim，
                        // 整条发黑（截图 8347：Dock 有画面、竖条黑，日志竖条
                        // 帧 alpha215/luma136 是 pad 区亮、条内黑的平均）。
                        // QQ/微信 painter 本就不自裁，口径统一。
                        // 0.1.99（用户：底色还是没去掉）：底栏背后本来就没有内容 ——
                        // 列表在底栏上沿就结束了，那一块是页面自己的底色，采也只能采到它。
                        // 拼多多改成「取景上移一个底栏高度」：画的是玻璃**上方**那一条真实内容，
                        // 视觉上等于内容延伸到底栏下面。纯取景，不动页面，不会触发重绘。
                        // 0.1.101：取景上移（0.1.99/0.1.100）把玻璃画空了 ——
                        // 位移量超过玻璃自身高度，可见区域整块落到内容上方，什么也画不出来，
                        // 用户看到的就是「dock 取不到背景」。先退回 0，恢复 0.1.98 的显示。
                        int shiftUp = 0;
                        canvas.translate(loc[0], loc[1] + shiftUp);
                        // 部分覆盖（左视频右图片）：挖掉 Surface 视频区，
                        // 垫底位图的真视频帧透出来，painter 只画其余内容，
                        // 同一图层统一模糊，不出竖分界/发白补丁。
                        for (android.graphics.Rect sr : backdrop.surfaceWindowRects()) {
                            canvas.clipOutRect(sr.left - loc[0], sr.top - loc[1],
                                    sr.right - loc[0], sr.bottom - loc[1]);
                        }
                        // 0.1.124：用 RenderNode 缓存内容 —— 内容没变就只画上次录好的显示列表，
                        // 不再每帧重放视图树（每帧重放 = 整页重绘 = 闪）。
                        // 0.1.135（用户：只有「错过等一年」那一页闪）：按页分流 ——
                        // 那一页不画内容（玻璃用自身磨砂色），其它页完全走闲鱼那条直接绘制的路。
                        if (new FanqieAdapter().policy().skipPainterOnPromo()
                                && false /* 番茄未声明 onPromoPage */) {
                            canvas.restoreToCount(save);
                            return;
                        }
                        boolean drawnByNode = false;
                        if (android.os.Build.VERSION.SDK_INT >= 29
                                && new FanqieAdapter().policy().usesRenderNode()) {
                            try {
                                android.graphics.RenderNode node = (android.graphics.RenderNode) h.pddNode;
                                View rv = paintTarget.getRootView();
                                int nw = rv != null ? rv.getWidth() : paintTarget.getWidth();
                                int nh = rv != null ? rv.getHeight() : paintTarget.getHeight();
                                long at = paintTarget.getDrawingTime();
                                long nowRec = android.os.SystemClock.uptimeMillis();
                                long nowRec0 = nowRec;
                                if (nw > 0 && nh > 0) {
                                    // 0.1.131（照参照实现）：**只录一次**。它的重录条件是
                                    // 「场景签名变了」，默认适配器永不强制每帧重录；录完只重放
                                    // drawRenderNode —— 子视图自己的显示列表是活的，滚动照样更新。
                                    // 我们之前拿 getDrawingTime() 当条件，而拼多多每帧都失效，
                                    // 于是每帧重录 = 每帧整页重绘 = 闪。
                                    // 现在只在「没有节点 / 尺寸变了 / 画源换了（换页）」时录。
                                    // 0.1.132：换页也要重录 —— 拼多多各 tab 共用同一个内容容器实例，
                                    // 只看实例会一直用首页那份（其它页就没背景）。
                                    // 0.1.133：① 切页后延迟 200ms 再重录 —— 立刻录正好撞在转场动画里，
                                    // 那一下就是「微闪」。② 选中格变了只记时间，不马上录。
                                    if (h.pddNodeSel != h.shownSelected) {
                                        h.pddSelChangedAt = nowRec0;
                                        // 换页要清掉「已录」，否则永远不重录 —— 各 tab 只看到首页那份。
                                        h.pddNodeRecorded = false;
                                    }
                                    boolean settled = nowRec0 - h.pddSelChangedAt > 200L;
                                    // 0.1.134：跟手 —— 除了换页，滚动位置变了也要重录（照参照实现的
                                    // 「场景签名」思路），但加 300ms 冷却，避免快速滚动时每帧重录。
                                    int sceneSig = h.shownSelected * 31 + scrollSig(paintTarget);
                                    boolean sceneChanged = sceneSig != h.pddNodeSig;
                                    boolean cooled = nowRec0 - h.pddNodeRecAt > 300L;
                                    boolean needRec = node == null || h.pddNodeW != nw || h.pddNodeH != nh
                                            || h.pddPaintingView != paintTarget
                                            || (!h.pddNodeRecorded && settled)
                                            || (sceneChanged && cooled);
                                    if (needRec) {
                                        if (node == null) {
                                            node = new android.graphics.RenderNode("hoverbar-pdd");
                                            h.pddNode = node;
                                        }
                                        node.setPosition(0, 0, nw, nh);
                                        // 0.1.131（照参照实现）：模糊/折射挂在 GPU 效果上，
                                        // 不再依赖「每帧把页面画一遍」—— 这是它不闪的关键。
                                        // 0.1.133：effect 只建一次。以前每次重录都新建一个 RenderEffect，
                                        // 等于每次重编译着色器 —— 那一下就是「微闪」。
                                        if (android.os.Build.VERSION.SDK_INT >= 31) {
                                            try {
                                                if (h.pddEffect == null) {
                                                    float r = 18f;
                                                    h.pddEffect = android.graphics.RenderEffect.createBlurEffect(
                                                            r, r, android.graphics.Shader.TileMode.CLAMP);
                                                }
                                                // RenderNode 没有 getRenderEffect()，只在「本次重录」时设一次。
                                                node.setRenderEffect((android.graphics.RenderEffect) h.pddEffect);
                                            } catch (Throwable ignored) {
                                            }
                                        }
                                        // 0.1.132：位置对不上 —— 之前录的是窗口坐标，画 node 时
                                        // 又落在玻璃画布原点，等于多偏了一个玻璃原点。
                                        // 现在统一按「底栏窗口原点」为基准录，画的时候再补回同一个原点。
                                        int[] bl = new int[2];
                                        h.bar.getLocationInWindow(bl);
                                        android.graphics.RecordingCanvas rc = node.beginRecording(nw, nh);
                                        rc.translate(loc[0] - bl[0], loc[1] - bl[1] + shiftUp);
                                        paintTarget.draw(rc);
                                        node.endRecording();
                                        h.pddNodeBaseX = bl[0];
                                        h.pddNodeBaseY = bl[1];
                                        h.pddNodeW = nw;
                                        h.pddNodeH = nh;
                                        h.pddNodeAt = at;
                                        h.pddNodeRecAt = nowRec;
                                        h.pddPaintingView = paintTarget;
                                        h.pddNodeSel = h.shownSelected;
                                    }
                                    // 把「底栏窗口原点」换回到当前画布坐标系（画布此刻已平移过 loc）。
                                    int sx = canvas.save();
                                    canvas.translate(h.pddNodeBaseX - loc[0], h.pddNodeBaseY - loc[1]);
                                    canvas.drawRenderNode(node);
                                    canvas.restoreToCount(sx);
                                    drawnByNode = true;
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                        if (!drawnByNode) paintTarget.draw(canvas);
                        canvas.restoreToCount(save);
                    } catch (Throwable t) {
                        h.pddPaintFails++;
                        Glass.warnOnce("dock-painter", "Dock:内容画进玻璃图层失败 " + t);
                    }
                }
            };
        } else if (Build.VERSION.SDK_INT < 31) {
            // 0.1.117（用户：有个屁的背景）：这里原来无条件设窗口，于是「没有 painter」的宿主
            // 会走窗口 PixelCopy —— 而我们的玻璃层就在同一个窗口里，等于把玻璃自己拍进玻璃，
            // 画面当然是一片死色。只有系统真没有 PAG 能力（<31）时才退回窗口直采；
            // 其余情况不设窗口，交给 pump() 走「画内容树」那条（它把玻璃层排除在外）。
            backdrop.setWindow(act.getWindow());
        }
        wireSampler(act, backdrop);

        final Consumer<String> glassLog = new Consumer<String>() {
            @Override
            public void accept(String message) {
                Glass.log("[QQ玻璃] " + message);
            }
        };
        final IntConsumer onTab = new IntConsumer() {
            @Override
            public void accept(int index) {
                try {
                    // 点 tab 不是刷视频：解除触摸武装并短暂抑制收起判定，
                    // 防点按的手指滚动 / 切页后的第一下被误判成上滑翻页。
                    h.feedArmed = false;
                    h.perfSettleUntil = Math.max(h.perfSettleUntil, SystemClock.uptimeMillis() + 450L);
                    h.feedSuppressUntil = SystemClock.uptimeMillis() + 700L;
                    // 点 tab 直接不见（2026-12-21 用户 05:40）：番茄选中格自绘
                    // 常读不到/滞后，shownSelected 停在书架(3)/我的(4) 时点去
                    // 别格，manage/expand 判据的格门槛还按旧格放行、在新页上
                    // 误判收 Dock，且收起后 refreshTabs 不跑、旧格永远刷不掉。
                    // 点击当帧先把选中格同步成点的这格，清 manage/expand
                    // 闩锁与判据缓存，切页窗内软判据不收（见 hostShowsDockSimple）。
                    if (index >= 0 && index < 5) h.shownSelected = index;
                    // 底色同帧去除：点击当帧就开急扫窗+帧急扫，不等
                    // 200ms tick 检出选中变化（旧路新页先露几帧底色）。
                    h.baseUrgentUntil = Math.max(h.baseUrgentUntil,
                            SystemClock.uptimeMillis() + 1500L);
                    h.baseUrgentDeepLeft = Math.max(h.baseUrgentDeepLeft, 12);
                    h.baseUrgentFrames = Math.max(h.baseUrgentFrames, 48);
                    com.hoverbar.app.apps.fanqie.FanqieChrome.requestUrgentPass(
                            act, h.bar, h.barOrigH, 12);
                    Glass.log("Dock:番茄底色急扫 格=" + index + " 点击当帧");
                    if (index >= 0 && index < 5) h.lastBaseSel = index;
                    h.managePage = false;
                    h.manageLatchUntil = 0L;
                    h.manageProbeAt = 0L;
                    h.expandLayer = false;
                    h.expandLatchUntil = 0L;
                    h.expandProbeAt = 0L;
                    h.tabSwitchUntil = SystemClock.uptimeMillis() + 1800L;
                    // 扇形模式下点了任何一颗球都收回去：选完就该让位给画面。
                    h.fanOpen = false;
                    h.fanOpenAt = 0L;
                    pushFan(h);
                    // 实测一把当下的格子：宿主换页 / 换 tab 之后经常把底栏里的格子换一批新
                    // 实例，拿着上一轮抓到的旧节点去 dispatch，sendTouch 给了也没人接 ——
                    // 用户看到的就是「切到别的 tab 以后再点首页，点了没反应」。
                    List<View> list = freshTabs(h);
                    // 玻璃上的第几格 ≠ 原生第几格：抖音 / 快手把中间的＋拆到了右边，
                    // 一排只剩四格。这里按宿主算好的映射表转回原生下标，再走原生那一下。
                    final int nativeIndex;
                    if (h.tabMap != null && index >= 0 && index < h.tabMap.length
                            && h.tabMap[index] < list.size()) {
                        nativeIndex = h.tabMap[index];
                    } else {
                        nativeIndex = index;
                    }
                    // 中间那颗原生的浮动按钮（闲鱼的发布、贴吧的 +）被我们画掉了，
                    // 点我们这格就得让它接住 —— 它是独立的一颗按钮，不在底栏的格子里。
                    // 以前这里是「原生下标 == 格数一半」就算＋，快手把消息排在中间那格时，
                    // 点消息就会去点拍摄（用户报的那条）。现在按真正认出来的＋下标判。
                    // 中间那颗＋：只要认到了原生那颗浮动按钮，这一下就一律交给它。
                    //
                    // 0.1.36：以前只认「plusNativeIndex」这一个下标，小红书那颗红圆＋
                    // 常常认不出下标（它是浮在格子上的一层 Lottie），于是走的是「点中间那一格」——
                    // 而那一格根本不是发布键（原生那颗不在格子里），点了当然没反应。
                    // 现在中间这几格（弹出型）只要认到 centerAction 就直接点它。
                    String hp = pkgOfView(h.bar);
                    // 0.1.73（用户第 1 条）：闲鱼按参照实现直发 —— 找 post_wrapper / indicator_itmes
                    // 的第 index 个，一次 performClick，不补点、不按比例兜底。
                    if (Hosts.directTapCell(hp) && Hosts.directTap(hp, h.bar, nativeIndex, h.barOrigH, h.barZeroBottom)) {
                        h.tabSwitchUntil = SystemClock.uptimeMillis() + 1800L;
                        h.pageSwapHits = 0;
                        applyNavBar(act, h);
                        return;
                    }
                    boolean plusSlotHit = nativeIndex == h.plusNativeIndex
                            || nativeIndex < 0
                            || (Hosts.inlinePlus(hp) && nativeIndex == 2
                                    && !Hosts.syntheticCenterPlus(hp));
                    if (h.centerAction != null && plusSlotHit) {
                        // 0.1.40：以前这里只点「认到的那颗」（日志里的 AppCompatImageView 65x65）。
                        // 那颗在很多版本上只是＋的**装饰图**，真正的发布逻辑挂在底栏自己那条
                        // 触摸链上（小红书就是 TabBarView 自绘 + 自己接手指），点图什么都不会发生
                        // —— 用户看到的正是「点＋没触发原生发帖」。
                        // 现在先按原生那条路点中间那一格，没反应再退回点被压掉的那颗。
                        // 合成＋（nativeIndex<0）没有原生格子可点：只点那颗
                        // 浮动发布键，不许退回点原生中间格（那是消息）。
                        int mid = nativeIndex < 0 ? -1
                                : (list != null && nativeIndex < list.size())
                                ? nativeIndex
                                : (list == null || list.isEmpty() ? -1 : list.size() / 2);
                        if (mid >= 0 && list != null && mid < list.size()) {
                            h.tabSwitchUntil = SystemClock.uptimeMillis() + 1800L;
                            h.pageSwapHits = 0;
                            tapTabRobust(h, list.get(mid), mid, 0);
                        }
                        // 0.1.73（用户第 1 条）：闲鱼这颗「卖」只发第一下，绝不补点。
                        // 0.1.71 只是把它加进了 isPopupSlot（关掉 tapTabRobust 内部的重试），
                        // 这一段 420ms 的补点还在：用户看到的仍然是「点一次弹两个窗口」。
                        // 这一家到这里就结束，不再 tapMaskedCenter、不再 tapRatio。
                        if (Hosts.directTapCell(hp)) return;
                        MAIN.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    if (!h.live || h.popups > 0) return;
                                    // 页面真换了说明原生那条路走通了，别再补一下把它点掉。
                                    if (h.pageSwapHits > 0) return;
                                    if (tapMaskedCenter(h)) return;
                                    // 两条路都没人接（宿主把点击挂在自己的自绘区域上）：
                                    // 最后按比例直接往底栏中间送一次按下 / 抬起。
                                    List<View> fresh = freshTabs(h);
                                    int n = fresh == null ? 0 : fresh.size();
                                    if (n >= 3 && h.bar != null) tapRatio(h.bar, n / 2, n);
                                } catch (Throwable ignored) {
                                }
                            }
                        }, 420L);
                        return;
                    }
                    if (list != null && nativeIndex >= 0 && nativeIndex < list.size()) {
                        View tab = list.get(nativeIndex);
                        // 用户点玻璃上的格子 = 手指点在原生那一格上。
                        //
                        // 日志里那句「切页兜底失败 NoSuchMethodException: ...setCurrentTab [int]」
                        // 说的是：performClick 在这些宿主上根本没走通（它们把点击挂在父容器的
                        // 触摸链上，格子自己没挂监听），反射又没有 setCurrentTab 这个方法 ——
                        // 点了就是没反应（快手「消息」tab、各类「＋」都是这个）。
                        // 现在先送一次真实的按下 / 抬起（和手指一模一样），160ms 后还没切过去
                        // 才补一次 performClick。
                        h.tabSwitchUntil = SystemClock.uptimeMillis() + 1800L;
                        h.pageSwapHits = 0;
                        // 真实按下 / 抬起（分两帧，别同一个 loop 里连发）+ 失败重试。
                        tapTabRobust(h, tab, nativeIndex, 0);
                        // 切页之后 QQ 会给新页面重设导航栏底色（联系人 / 动态这两页最明显），
                        // 这里立刻压一次、120ms 后再补一次，别等下一轮 200ms 轮询露出色带。
                        applyNavBar(act, h);
                        MAIN.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (h.live) applyNavBar(act, h);
                            }
                        }, 120L);
                        return;
                    }
                    // 格子没认全：按比例点到底栏对应位置，走 QQ 自己的触摸链。
                    int n = (list == null || list.size() < 3) ? tabCountOf(h) : list.size();
                    // 0.1.76：格数补齐过（京东 3 → 5）时按补齐后的格数转发比例，
                    // 否则第 4、5 格的比例落到 1.0 以外，点哪格都没反应。
                    if (h.tabMap != null && h.tabMap.length > n) n = h.tabMap.length;
                    tapRatio(h.bar, index, n);
                } catch (Throwable t) {
                    Glass.warnOnce("dock-tab-click", "QQ:转发导航点击失败 " + t);
                }
            }
        };

        // 右边那颗独立的＋：转发给原生中间那颗发布键（就是被我们拆掉的那一格）。
        // 找不到浮动按钮就直接点中间格 —— 拍摄页是宿主自己开的，我们只传这一下。
        final Runnable onPlus = new Runnable() {
            @Override
            public void run() {
                try {
                    h.feedArmed = false;
                    h.perfSettleUntil = Math.max(h.perfSettleUntil, SystemClock.uptimeMillis() + 450L);
                    h.feedSuppressUntil = SystemClock.uptimeMillis() + 700L;
                    h.tabSwitchUntil = SystemClock.uptimeMillis() + 1800L;
                    h.pageSwapHits = 0;
                    if (h.centerAction != null) {
                        // 小红书那颗「＋」（发帖）点了没反应，根因在这里：
                        // 原生那颗按钮是被我们压成 alpha=0 的，而宿主的命中检测会直接跳过
                        // alpha≈0 的层 —— 我们照常把 DOWN/UP 递过去，落到的是它背后的东西。
                        // 现在点之前先把它临时还原成不透明，点完 400ms 再压回去。
                        final View act2 = h.centerAction;
                        final ViewParent p = act2.getParent();
                        final View parent = p instanceof View ? (View) p : null;
                        final boolean wasMasked = FanqieSelfMask.masked(act2);
                        final boolean parentMasked = parent != null && FanqieSelfMask.masked(parent);
                        if (wasMasked) FanqieSelfMask.restore(act2);
                        if (parentMasked) FanqieSelfMask.restore(parent);
                        // 真实按下 / 抬起 + 命中检测到最深那一层，两条一起走：
                        // 有的宿主把点击挂在里面那张图上，有的挂在外面那层容器上。
                        boolean hit = tapDeepestAt(h.bar, act2);
                        if (!hit) {
                            if (parent != null) tapCenterIn2(act2, parent);
                            else tapCenterIn2(act2, h.bar);
                        }
                        MAIN.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    if (!h.live) return;
                                    // 400ms 还没起来（没弹层、没换页）：按坐标再点一次底栏中间那一格。
                                    if (h.popups == 0) {
                                        List<View> fresh = freshTabs(h);
                                        int n = fresh == null ? 0 : fresh.size();
                                        if (n >= 3) {
                                            View midTab = fresh.get(n / 2);
                                            if (midTab != null) {
                                                boolean ok2 = tapDeepestAt(h.bar, midTab);
                                                if (!ok2) tapCenterIn2(midTab, h.bar);
                                            }
                                        }
                                    }
                                } catch (Throwable ignored) {
                                } finally {
                                    try {
                                        if (wasMasked && act2.isAttachedToWindow()) FanqieSelfMask.mask(act2);
                                        if (parentMasked && parent != null && parent.isAttachedToWindow()) {
                                            FanqieSelfMask.mask(parent);
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }
                        }, 400L);
                        return;
                    }
                    List<View> list = h.tabs;
                    int n = list == null ? 0 : list.size();
                    if (n >= 3) {
                        int mid = n / 2;
                        View tab = list.get(mid);
                        if (tab != null) {
                            tapCenterIn(tab, h.bar);
                            tab.performClick();
                        } else {
                            tapRatio(h.bar, mid, n);
                        }
                    } else {
                        tapRatio(h.bar, Math.max(0, tabCountOf(h) / 2), Math.max(1, tabCountOf(h)));
                    }
                } catch (Throwable t) {
                    Glass.warnOnce("dock-plus-click", "Dock:转发＋点击失败 " + t);
                }
            }
        };

        // 扇形 Dock 的基座球：点一下展开 / 收回。展开状态记在 Holder 上，
        // 几何（球放在哪、展开区多大）下一轮 setGeometry 会跟着重算。
        final Runnable onFanToggle = new Runnable() {
            @Override
            public void run() {
                try {
                    h.fanOpen = !h.fanOpen;
                    h.fanOpenAt = SystemClock.uptimeMillis();
                    // 当场把状态推给渲染层：等下一轮 200ms 轮询的话，
                    // 用户点一下要愣一下才散开，手感就是「点了没反应」。
                    pushFan(h);
                } catch (Throwable t) {
                    Glass.warnOnce("dock-fan-toggle", "Dock:扇形开关失败 " + t);
                }
            }
        };

        final Runnable onFeedExpand = new Runnable() {
            @Override public void run() {
                setFeedCollapsed(act, h, false, "点圆展开");
            }
        };
        boolean forceFallback;
        synchronized (FORCE_FALLBACK) {
            forceFallback = Boolean.TRUE.equals(FORCE_FALLBACK.get(act));
        }
        DockLayer layer = forceFallback ? null : IsoDock.create(act, glassLog, onTab, onPlus,
                new Runnable() { @Override public void run() { } }, onFanToggle,
                onFeedExpand, painter);
        if (layer == null) {
            if (!forceFallback) Glass.warn("番茄:Compose 渲染器没起来，改用兜底玻璃层");
            layer = FallbackDock.create(act, glassLog, onTab);
            h.fallbackUsed = layer != null;
        }
        if (layer == null) {
            Glass.warn("Dock:两套渲染器都没起来，保留 QQ 原生底栏");
            FanqieSelfMask.restore(bar);
            if (blur != null) FanqieSelfMask.restore(blur);
            return true;
        }
        h.layer = layer;
        h.backdrop = backdrop;
        // 0.1.49：把玻璃层排除在「画内容树」之外。
        //
        // 贴吧日志里有一行致命错误：
        //   [QQ玻璃] Compose 在 draw 阶段出错：Software rendering doesn't support RuntimeShader
        //   Dock:玻璃层已拆除
        // 原因是宿主某些页面走软件渲染，我们为了采样会把整棵视图树（包括自己的玻璃层）
        // 画进一张软件位图 —— Compose 的着色器在软件画布上直接抛异常，
        // 玻璃层就被拆掉重挂，看着就是「dock 闪一下没了」。
        // 采样时跳过自己，这条错就没了。
        try {
            if (backdrop != null && layer != null) backdrop.setExcluded(layer.view());
        } catch (Throwable ignored) {
        }

        // 挡板：盖住原生底栏那一条，吃掉落在这里的触摸。
        // 玻璃只在自己的胶囊上消费事件，其余区域是穿透的 —— 没有这层，
        // 用户点到胶囊外面就会点中「看不见的原生 tab」而莫名其妙切页。
        try {
            View shield = new View(act);
            shield.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            shield.setClickable(true);
            shield.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, android.view.MotionEvent e) {
                    // 收起态挡板只剩左下角那颗圆，点它展开。
                    if (h.feedCollapsed
                            && e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                        setFeedCollapsed(act, h, false, "点圆展开");
                    }
                    return true;
                }
            });
            FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(0, 0);
            decor.addView(shield, slp);
            h.shield = shield;
        } catch (Throwable t) {
            Glass.warn("Dock:挡板挂不上，继续用玻璃层 " + t);
        }

        try {
            decor.addView(layer.view(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) {
            Glass.error("QQ:玻璃层挂不上窗口", t);
            layer.dispose();
            removeShield(h);
            FanqieSelfMask.restore(bar);
            if (blur != null) FanqieSelfMask.restore(blur);
            return true;
        }

        if (items.size() >= 3) {
            h.tabs.clear();
            h.tabs.addAll(items);
        }
        h.lastW = decor.getWidth();
        h.lastH = decor.getHeight();

        backdrop.setOnFrame(new Runnable() {
            @Override
            public void run() {
                if (h.live) pushBackdrop(h);
            }
        });
        backdrop.setActive(true);

        synchronized (ALL) { ALL.put(act, h); }
        FanqieLayoutGuard.resetSuspend();
        watchBar(bar);
        ensureGuard(act, h);
        ensureLayoutWatcher(act, h);

        // 先把外观 / 格子 / 位置刷一遍，再起轮询。
        // 顺序有讲究：先同步格子（定下画几格、＋是不是拆出去），几何才知道该怎么摆。
        refreshTabs(act, h);
        applyGeometry(act, h);
        pushBackdrop(h);
        // 0.1.91（日志：`采样=无帧 … 说明=换区域`，从来不是 `ok`）：
        // 采集泵以前只有微信那条路在调，原生宿主没人驱动 —— `capture()` 一次都没跑，
        // 玻璃永远没有背景帧，只能画回退色（#EFF1F5 近白）→ 用户看到的那条「底色」。
        // pump() 自带节流（UI_GAP_MS + 变化检测），这里每拍叫一次即可。
        if (h.backdrop != null) {
            try {
                // 0.1.94（用户：0.1.92 帧稳了但还在闪）：闪来自「把宿主内容树画进软件画布」——
                // View.draw(software Canvas) 会让带硬件图层的页面整块重绘，采一次闪一次。
                // 拼多多改成窗口直采（PixelCopy 合成后的像素），并且取景上移一个底栏高度，
                // 抓的是玻璃上方那块内容，不会把玻璃自己拍进去。
                // 0.1.118：按策略决定要不要驱动位图采集。用 painter 的宿主（含拼多多）不采 ——
                // 位图采集要把页面重绘一遍，那正是闪的来源。
                FanqieHostPolicy pol = new FanqieAdapter().policy();
                if (pol.needsBackdropPump()) {
                    if (pol.bitmapBackdrop()) h.backdrop.setActive(true);
                    // 0.1.128：采集要重绘页面，按宿主给节奏；拼多多 10 拍（≈2 秒）一次。
                    if (h.tick % Math.max(1, pol.backdropPumpEveryTicks()) == 0) h.backdrop.pump();
                } else {
                    h.backdrop.setActive(false);
                }
            } catch (Throwable ignored) {
            }
        }
        applyNavBar(act, h);
        // 这一步必须在底栏已经压透明、玻璃已经挂上之后：记的是"首页本来就该有的样子"。
        // 底栏这时常常还没布局完（尺寸 0），量不到就留空，交给 tick 在底栏有尺寸后补量。
        captureBaseline(decor, h);
        h.baselineReady = !h.baselineLayers.isEmpty();

        h.poll = new Runnable() {
            @Override
            public void run() {
                if (!h.live) return;
                try {
                    tick(act, h);
                } catch (Throwable t) {
                    Glass.warnOnce("dock-poll", "QQ:轮询出错 " + t);
                }
                if (h.live) MAIN.postDelayed(this, POLL_MS);
            }
        };
        MAIN.postDelayed(h.poll, POLL_MS);

        Glass.log("Dock:Dock 已挂上（" + describe(bar) + "）");
        com.hoverbar.app.Evidence.ok("替换", 0L, "attach", describe(bar));
        // 0.1.156：把这家走的是哪条策略写进日志。联通 / 电信这种「装上去没反应」的宿主，
        // 有这一行就能一眼看出是没认到底栏，还是认到了但走的路线不对。
        try {
            String pk = act.getPackageName();
            Glass.log("Dock:宿主策略 " + Hosts.shortName(pk)
                    + "（底栏归零=" + Hosts.zeroBarHeight(pk)
                    + " · 逐帧守卫=" + Hosts.stripGuard(pk)
                    + " · 硬扫=" + Hosts.bandHardClear(pk)
                    + " · 让位=" + (!Hosts.noContentPull(pk)) + "）");
        } catch (Throwable ignored) {
        }
        if (Hosts.isVideoHost(act.getPackageName())) {
            Glass.log("Dock:视频流宿主，玻璃取窗口实时画面（含视频层）");
        }
        markHome(act);
        return true;
    }

    /**
     * 宿主把底栏节点重建了（切 tab / 换页面 / 主题变化都会）。
     *
     * 以前是 detach + attach：等于把玻璃层拆掉再重新装一遍，中间那几百毫秒
     * 原生底栏会被还原、Dock 消失 —— 用户看到的就是「用着用着 Dock 突然没了」。
     * 现在只把 holder 的底栏 / 格子换成新的，玻璃层一直挂着。
     */
    private static void retarget(Activity act, Holder h, ViewGroup latest) {
        try {
            ViewGroup old = h.bar;
            try {
                FanqieSelfMask.restore(old);
            } catch (Throwable ignored) {
            }
            // 换节点前先把旧底栏的让位还回去，新节点按它自己的高度重新让位。
            // 旧底栏的布局守卫先注销，还原写回不许被守卫改回目标值。
            if (old != null) {
                FanqieLayoutGuard.release(old, FanqieLayoutGuard.TOP_MARGIN | FanqieLayoutGuard.HEIGHT);
            }
            // 旧底栏父容器的高度守卫一并注销（值保持现状与旧逻辑一致，
            // 但不许守卫把旧父容器高度永久钉在 0、宿主复用时改不回来）。
            try {
                ViewGroup oldPar = h.barParentRef == null ? null : h.barParentRef.get();
                if (oldPar != null) FanqieLayoutGuard.release(oldPar, FanqieLayoutGuard.HEIGHT);
            } catch (Throwable ignored) {
            }
            try {
                if (old != null && h.barNegativeMargin) {
                    ViewGroup.LayoutParams olp = old.getLayoutParams();
                    if (olp instanceof ViewGroup.MarginLayoutParams
                            && h.barOrigTopMargin != Integer.MIN_VALUE) {
                        ((ViewGroup.MarginLayoutParams) olp).topMargin = h.barOrigTopMargin;
                        old.setLayoutParams(olp);
                    }
                }
                if (h.barCollapsed && old != null && h.barOrigLpHeight != Integer.MIN_VALUE) {
                    ViewGroup.LayoutParams olp = old.getLayoutParams();
                    if (olp != null && olp.height == 0) {
                        olp.height = h.barOrigLpHeight;
                        old.setLayoutParams(olp);
                    }
                }
            } catch (Throwable ignored) {
            }
            // 0.1.59：换底栏节点＝换页。把「这个容器铺底会挤走顶部」的判断、以及
            // 已经补过的高度全部作废，新页面从干净状态重新试一次。
            // 以前这些状态一路留到 Holder 销毁，闲鱼切到「消息」「我的」之后
            // 那两个容器永远补不上，看起来就是「首页好了，这两页底色还在」。
            try {
                restoreGrow(h);
            } catch (Throwable ignored) {
            }
            h.growTopBad.clear();
            h.lastGrowAt = 0L;
            h.barCollapsed = false;
            h.barNegativeMargin = false;
            h.barZeroed = false;
            h.barZeroTop = Integer.MIN_VALUE;
            h.barZeroBottom = Integer.MIN_VALUE;
            h.barOrigH = 0;
            h.barOrigLpHeight = Integer.MIN_VALUE;
            h.barOrigTopMargin = Integer.MIN_VALUE;
            h.bar = latest;
            watchBar(latest);
            h.blur = findBlur(latest);
            FanqieSelfMask.mask(latest);
            // 换底栏节点＝新的一轮：移植层立刻按新节点的几何做一遍，不等下一轮轮询。
            {
                try {
                    FanqieLiquidTabPort.maintain(act, latest, 0, h.videoKeepNative);
                } catch (Throwable ignored) {
                }
            }
            if (h.blur != null) FanqieSelfMask.mask(h.blur);
            h.tabs.clear();
            List<View> items = tabItems(latest);
            if (items.size() >= 3) h.tabs.addAll(items);
            h.tabsSig = 0;
            h.icons = null;
            h.iconFills = null;
            h.iconKeep = null;
            h.iconAvatar = null;
            h.avatarRetryAt = 0;
            h.avatarRetryGap = 1000L;
            h.avatarWasOk = false;
            h.hitReliable = true;
            h.spotHits = -1;
            h.spotBig = 0;
            h.spotStreak = 0;
            h.pageHits = 0;
            h.deepHide = false;
            h.hardHide = false;
            h.baselineLayers.clear();
            h.baselineRects.clear();
            h.baselineReady = false;
            h.lastW = -1;
            h.lastH = -1;
            h.lastWhy = "";
            refreshTabs(act, h);
            applyGeometry(act, h);
            pushBackdrop(h);
            applyNavBar(act, h);
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor != null) {
                captureBaseline(decor, h);
                h.baselineReady = !h.baselineLayers.isEmpty();
            }
            Glass.log("Dock:已接管新的底栏节点（" + describe(latest) + "）");
        } catch (Throwable t) {
            Glass.warnOnce("dock-retarget", "Dock:换底栏节点失败 " + t);
        }
    }

    /**
     * 新认到的「底栏」和旧的还在不在同一块地方。
     *
     * 页面上经常有比真底栏更像「一排等宽格子」的东西（信息流一屏三张卡片、
     * 搜索页的筛选条）。上一版一认到就整层接管，于是 Instagram 点搜索之后
     * 玻璃跟到内容区去、跟着又拆掉，用户看到的就是「变成原生底栏了」。
     * 这里要求新节点：宽度过半个屏、贴着屏幕最下面、竖向和旧底栏差不太多。
     */
    private static boolean sameBarPlace(ViewGroup old, ViewGroup latest) {
        try {
            if (old == null || latest == null) return false;
            View root = latest.getRootView();
            int sh = root == null ? 0 : root.getHeight();
            int sw = root == null ? 0 : root.getWidth();
            if (sh <= 0 || sw <= 0) return false;
            if (latest.getWidth() < sw * 0.5f) return false;
            int[] nl = new int[2];
            latest.getLocationInWindow(nl);
            // 必须在屏幕里：Instagram 的分页把下一页摆在 x = 屏宽的位置上（日志里
            // 「NestableRecyclerView 1280x657 @1280,1164」就是），那一页根本看不见，
            // 却被当成新底栏接管 —— 一进一出把真底栏的玻璃拆了又装，用户看到的就是闪烁。
            if (nl[0] < -sw * 0.05f || nl[0] > sw * 0.55f) return false;
            if (nl[0] + latest.getWidth() > sw * 1.05f) return false;
            if (nl[1] + latest.getHeight() < sh * 0.80f) return false;
            // 新节点必须真的"长在屏幕底那一条上"：
            //   · 底边不能跑到屏幕外面 —— 拼多多的多多视频页在底栏上面浮一块
            //     YogaLayoutV8（1203x143 @39,2663，底边 2806 > 屏高 2772），
            //     旧判据只卡了"够靠下"，于是把它当成新底栏接管，玻璃就画到视频那一层上；
            //   · 不能太高（超过屏高 28% 就不是底栏）；
            //   · 不能缩成一窄条（真正的底栏都是整屏宽）。
            if (nl[1] + latest.getHeight() > sh + dp(latest, 6)) return false;
            if (latest.getHeight() > sh * 0.28f) return false;
            if (latest.getWidth() < sw * 0.8f) return false;
            // 一排格子至少 3 个：闲鱼 / 淘宝的商品详情页底部是「加入购物车 / 立即购买」两颗
            // 按钮条 —— 同样整屏宽、同样贴屏幕底，以前的判据拦不住，用户就会看到
            // 「进商品信息，底部那两颗按钮被当成 dock」。
            if (clickableRow(latest).size() < 3) return false;
            int[] ol = new int[2];
            old.getLocationInWindow(ol);
            return Math.abs(nl[1] - ol[1]) <= sh * 0.25f;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void tick(Activity act, Holder h) {
        final long tickT0 = SystemClock.uptimeMillis();
        if (act.isFinishing() || act.isDestroyed()) {
            detach(act);
            return;
        }
        // 宿主重建底栏（切深色 / 换主题 / 频道页重建）会让节点换掉：旧的作废重装。
        if (!isAttached(h.bar) || h.bar.getParent() == null) {
            detach(act);
            attempt(act, 0);
            return;
        }
        // 视频区保留原生（用户 2026-12-17 定七家，抖音快手排除）：进格先
        // 还原一次，之后本 tick 的清扫/让位/占位回收全部跳过（各入口看
        // h.videoKeepNative）；Dock 显隐/收起/采样不走这些入口，照常。
        {
            boolean keepNative = keepNativeVideoPage(act, h);
            if (keepNative && !h.videoNativeRestored) {
                h.videoNativeRestored = true;
                restoreVideoNativeOnce(act, h);
            }
            if (!keepNative && h.videoNativeRestored) {
                // 出视频格：底栏高度守卫解除挂起并当场 enforce 回目标值，
                // 让位/铺底/补高由下面 takeOverBand 重新登记（与进格还原对称）。
                FanqieLayoutGuard.resume(h.bar);
                // 父容器归零后 barParentOf 按高度判据认不出它，用记账引用。
                ViewGroup barPar = h.barParentRef == null ? null : h.barParentRef.get();
                if (barPar != null) FanqieLayoutGuard.resume(barPar);
            }
            if (!keepNative) h.videoNativeRestored = false;
            h.videoKeepNative = keepNative;
        }
        // 整棵树找一遍新的底栏很贵，2 秒查一次足够：
        // 宿主真重建底栏时，上面那条 isAttachedToWindow 检查多半已经先把它逮住了。
        View decorV = act.getWindow() == null ? null : act.getWindow().getDecorView();
        // 强信号（换 content/底栏 detach/尺寸变）标记 barCheckDue 时立刻复查
        // 底栏节点，不等 %10 的 2 秒轮询；无信号时照旧 %10 兜底。
        boolean perfSettling = SystemClock.uptimeMillis() < h.perfSettleUntil;
        long baseNow = SystemClock.uptimeMillis();
        if (h.shownSelected >= 0 && h.shownSelected != h.lastBaseSel) {
            // 切格（含滑动切页）与打开首检都开帧急扫：旧路只清节流、
            // 等 tick 内 maintain，新页第一帧底色露着。帧急扫在
            // 遍历前逐帧铺底，preDraw 急扫在画前摘带内层。
            h.baseUrgentUntil = Math.max(h.baseUrgentUntil, baseNow + 1500L);
            h.baseUrgentDeepLeft = Math.max(h.baseUrgentDeepLeft, 12);
            h.baseUrgentFrames = Math.max(h.baseUrgentFrames, 48);
            com.hoverbar.app.apps.fanqie.FanqieChrome.requestUrgentPass(
                    act, h.bar, h.barOrigH, 12);
            Glass.log("Dock:番茄底色急扫 格=" + h.shownSelected
                    + (h.lastBaseSel == -2 ? " 打开首检" : " tick检出"));
            h.lastBaseSel = h.shownSelected;
        }
        boolean baseUrgent = baseNow < h.baseUrgentUntil || baseNow < h.tabSwitchUntil;
        boolean barCheck = (h.tick % 25 == 0 && !perfSettling) || h.barCheckDue;
        h.barCheckDue = false;
        if (decorV instanceof ViewGroup && barCheck) {
            ViewGroup latest = findTabLayout((View) decorV, act.getPackageName());
            if (latest != null && latest != h.bar
                    && latest.isAttachedToWindow() && latest.getWidth() > 0
                    && SystemClock.uptimeMillis() - h.lastAttachAt > 3000L
                    && sameBarPlace(h.bar, latest)) {
                Glass.log("Dock:底栏节点换了（" + h.bar.getClass().getSimpleName()
                        + " → " + latest.getClass().getSimpleName() + "），在线接管");
                retarget(act, h, latest);
                return;
            }
        }

        // 宿主有时会把我们挂在 decor 上的玻璃整层摘掉（切后台再回来、窗口重建、主题切换）。
        // 这时底栏节点还是好的、holder 也还活着，但玻璃层已经不在窗口里了 —— 表现就是
        // 「切后台再回来 Dock 直接没了」，而所有判据都以为它还在。这里每轮核一遍。
        if (h.layer != null) {
            View lv = h.layer.view();
            boolean orphan = lv == null || lv.getParent() == null || !lv.isAttachedToWindow()
                    || (decorV instanceof ViewGroup && lv.getParent() != decorV);
            if (orphan) {
                long orphanNow = SystemClock.uptimeMillis();
                if (orphanNow - orphanWarnAt > 60000L) {
                    orphanWarnAt = orphanNow;
                    Glass.warn("Dock:玻璃层被宿主摘出窗口（tick=" + h.tick
                            + "；若频繁出现会变成每 200ms 拆装一次）");
                }
                // 层本身没坏、只是被宿主移出了窗口：挂回 decor 最上层就行。
                // 原来一律走 detach + attempt（重建 drawable、重算遮罩，几十毫秒），
                // 宿主一踢就重装，就成了 200ms 一次的拆装循环，表现是整机发烫。
                boolean rehung = false;
                if (lv != null && decorV instanceof ViewGroup && lv.getParent() != decorV) {
                    try {
                        ViewParent oldParent = lv.getParent();
                        if (oldParent instanceof ViewGroup) ((ViewGroup) oldParent).removeView(lv);
                        ((ViewGroup) decorV).addView(lv, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT));
                        rehung = true;
                    } catch (Throwable t) {
                        Glass.warn("Dock:玻璃层挂不回去，改成整套重装 " + t);
                    }
                }
                if (rehung) {
                    if (orphanNow - orphanWarnAt > 60000L) {
                        orphanWarnAt = orphanNow;
                        Glass.warn("Dock:玻璃层被宿主移出窗口，已直接挂回（tick=" + h.tick + "）");
                    }
                    return;
                }
                // 挂不回去（层已经坏了 / 整个窗口都不在）：才整套重装，且 3 秒内只放一次，
                // 免得宿主每轮都摘、我们每轮都装。最坏情况晚 3 秒恢复。
                if (orphanNow - h.lastAttachAt < 3000L) return;
                Glass.log("Dock:玻璃层已不在窗口里（宿主移出），重新挂一次");
                detach(act);
                attempt(act, 0);
                return;
            }
        }

        // 渲染层自己挂了 / 一直没画出来：拆掉重装一次。
        // 用户报的「偶尔会崩溃 dock 直接没了」就是这一路：渲染层一旦异常，
        // 玻璃就再也不会自己回来，只能靠重装。
        if (h.layer != null && h.tick > 12
                && SystemClock.uptimeMillis() - h.lastAttachAt > 8000L) {
            boolean broken = false;
            try {
                // 只有「该显示却没画出来」才算挂；收起状态下不画是正常的。
                broken = h.layer.isBroken() || (isVisible(h) && !h.layer.hasDrawn());
            } catch (Throwable ignored) {
            }
            if (broken) {
                // 此前这里无条件重装同一套 Compose 玻璃：隔离层在本进程
                // 画不出来时（模块更新后旧类加载器失效等）就每 8 秒拆装
                // 一次、永远没有 Dock（2026-12-18 番茄真机反馈，与微信/QQ
                // 同类）。改同微信/QQ 口径：第一次坏切 Canvas 兜底重装，
                // 兜底也坏只 detach 还原原生底栏，不循环。
                boolean wasFallback = h.fallbackUsed;
                Glass.warn("番茄:玻璃层异常或没画出来（兜底=" + (wasFallback ? 1 : 0)
                        + "），拆掉" + (wasFallback ? "还原原生底栏" : "改走 Canvas 兜底重装"));
                detach(act);
                if (!wasFallback) {
                    synchronized (FORCE_FALLBACK) { FORCE_FALLBACK.put(act, Boolean.TRUE); }
                    attempt(act, 0);
                }
                return;
            }
        }

        // 模块设置页改的东西从文件里兜一次（广播没收到 / 宿主冷启动时靠这条）。
        if (h.tick % 25 == 0 && !perfSettling) {
            try {
                DockPrefs.syncFromModule(act);
            } catch (Throwable ignored) {
            }
        }

        // 基线没量到（装上那一刻底栏还没布局完）就在这里补一次：量到了再参与遮挡判断。
        if (!h.baselineReady && h.bar.getWidth() > 0 && h.bar.getHeight() > 0
                && decorV instanceof ViewGroup) {
            captureBaseline((View) decorV, h);
            h.baselineReady = !h.baselineLayers.isEmpty();
        }
        // 预热期：内容区的层每一轮补一次（抖音 / 快手刚挂上就收起的根因）。
        if (h.baselineReady && h.baselineWarmUntil != 0L
                && SystemClock.uptimeMillis() < h.baselineWarmUntil
                && decorV instanceof ViewGroup) {
            extendBaseline((View) decorV, h);
        }

        // 宿主自己会时不时把底栏 alpha / 背景刷回来，这里每轮压一次。
        {
            FanqieSelfMask.mask(h.bar);
            if (h.blur != null) FanqieSelfMask.mask(h.blur);
            // 宿主换页时会把我们摘掉的底色重新写回来（淘宝的个人中心 / 拼多多的领券页 /
            // 闲鱼的聊天页都是这种），每轮再摘一次，否则那几条底栏看起来就是不透明。
            // 0.1.49：拼多多领券页冻结 —— 那一页是 RN(Yoga) 渲染，宿主每帧成批重建实例，
            // 我们每轮「刷回就再摘一次」它的某一层，它就要跟着重绘一次 = 一直闪。
            // 这一页干脆一次都不碰（既不扫也不补摘），Dock 显示完全不受影响。
            // 0.1.86：拼多多不再做「刷回就再摘一次」——宿主(或 RN)每写回一次就换我们一次
            // invalidate，整页跟着重绘。LiquidTab 对这家完全不摘页面背景。
            boolean pddNoSweep = new FanqieAdapter().policy().skipBandSweeps();
            if ((!perfSettling || baseUrgent) && (h.tick % 2 == 0 || baseUrgent) && DockPrefs.bottomTransparent(act) && !pddNoSweep
                    && !h.videoKeepNative) {
                FanqieSelfMask.reclearBackgrounds();
            }
        }
        ensureGuard(act, h);
        // 0.1.59（用户报「消息 / 我的页底下那条底色还在」）：底栏那一条到底透出的是什么，
        // 光看截图分不清是「列表已到底、下面本来就空白的白底」还是「列表内边距没归零」。
        // 每 12 秒把带内的关键 View 打一遍（类名 / 尺寸 / 位置 / paddingBottom / clipToPadding
        // / 有没有背景 / alpha / 子数），下次日志一到就能定死是哪一种。
        if (isVisible(h) && h.tick % 120 == 0
                && (Hosts.zeroBarHeight(pkgOfView(h.bar)) || Hosts.dumpsBand(pkgOfView(h.bar)))) {
            // 0.1.142：把腾讯先锋也纳入「每 12 秒把底栏这一带的层打一遍」，
            // 底色到底由哪一层画，日志直接给出类名/尺寸/背景/alpha。
            dumpBand(h);
        }
        // 原生底栏让位（内容才铺得到屏幕最底），每轮确认一次：换页后宿主会重建底栏。
        if (isVisible(h) && (!perfSettling || baseUrgent) && (h.tick % 8 == 0 || baseUrgent)) takeOverBand(act, h);
        // 0.1.103（用户：底色能去但有延迟）：拼多多的让位改成每拍确认 ——
        // 宿主随时可能把高度写回去，等 4 拍才有一次机会，肉眼看就是「顿一下才去掉」。
        // 这个函数只在值真的不同时才写布局，每拍调用不会额外触发重绘。
        if (isVisible(h) && !h.videoKeepNative
                && new FanqieAdapter().policy().insetEveryTick()) {
            try {
                /* 番茄未声明 contentInset（默认空实现），拆分后自家 Holder 不再走门面 */
            } catch (Throwable ignored) {
            }
        }
        // 淘宝购物车：把结算栏排到玻璃上方（0.1.73，只动那一个视口的 paddingBottom）。
        // 0.1.76（用户第 2 条）：淘宝结算栏的内边距只由 LiquidTabHosts 那一处写（0.1.71 的做法）。
        // 这里是 0.1.73 加的同一件事的第二份实现 —— 两边各写一次，结算栏被顶了两次。
        // 外壳 chrome 压像素（闲鱼，0.1.73 照参照实现搬；实现已回各家 Chrome）。
        if (isVisible(h) && !h.videoKeepNative && (!perfSettling || baseUrgent) && (h.tick % 8 == 0 || baseUrgent)) {
            Hosts.suppressShellChrome(pkgOfView(h.bar), h.bar);
        }
        // LiquidTabPort：通用三手（清原生 chrome / 回收底栏占位 / 扫底栏带）
        // 只对 Hosts.liquidPorted 为真的宿主生效；抖音不走这里，通用三手一手不碰。
        // 里面每一步都带节流、都是幂等的，失败只吞掉不抛。
        // 书架编辑状态（2026-12-20 用户报原生操作栏没了）：编辑期整段停
        // 带内清扫——旧路清扫不看显隐每轮都跑，判据还原一次下一轮又把
        // 原生操作栏压回去，enforceFrame 再逐帧守住。编辑期只做还原：
        // 带内登记层每轮还回去，原生栏完整显示；退出编辑清扫自动恢复。
        boolean manageNow = fanqieManagePage(act, h)
                && (SystemClock.uptimeMillis() >= h.tabSwitchUntil
                        || SystemClock.uptimeMillis() < h.manageLatchUntil);
        // 编辑期布局整段恢复原生（页根扩高/insets/抬高），退出重新铺底。
        FanqieChrome.setManageMode(act, manageNow);
        if (manageNow) restoreManageLayout(h);
        if (manageNow && h.bar != null) {
            restoreBandMaskedOnly(h);
            restoreManageActions(act, h);
            try {
                View mroot = h.bar.getRootView();
                Rect mband = windowRectOf(h.bar);
                if (mroot != null && mband.height() > 0) {
                    FanqieSelfMask.restoreBandIn(mroot,
                            mband.top - dp(h.bar, 16), h.bar, h.shield);
                }
            } catch (Throwable ignored) {
            }
        }
        // 书城停留急扫（2026-12-22 用户：书城底色得切走再切回才消失；
        // 日志 03:13:40 急扫触发、03:13:42 才摘 AndroidView、03:13:47
        // 才摘 AndroidScrollView 三层）：书城是打开默认格，没有切格
        // 事件时旧路被冷启动 2.5s/沉降 1.8s 挡住，之后 mask 每 6 拍
        // (1.2s)、deep 每 3 趟(3.6s)，Compose 晚建的底色层就露几秒。
        // 书城停留期间 maintain/mask 豁免沉降与冷启动、提高到每
        // 2~4 拍，晚建层 400ms 内被摘；离开书城恢复原节流。
        // 2026-12-22 用户：番茄底色容易出现（不只书城）。日志实证伴生层
        // 在切格/退出编辑后被宿主重建（20:56:14 三层重压、20:56:17
        // tab4 才摘底色），非书城格 mask 每6拍(1.2s)/伴生每5拍(1s)
        // 的空窗就是底色露着的时间。停留提频扩到所有非视频非编辑格：
        // mask 每2拍、伴生每3拍、deep 每6拍；短剧/编辑整段停扫不变。
        boolean bookstoreStay = h.shownSelected >= 0 && isVisible(h)
                && !manageNow && !h.videoKeepNative;
        if (bookstoreStay && h.shownSelected == 0 && h.tick % 4 == 0) {
            com.hoverbar.app.apps.fanqie.FanqieChrome.requestUrgentPass(act);
        }
        if (!manageNow && (!perfSettling || baseUrgent || bookstoreStay)
                && (h.tick % 4 == 0 || baseUrgent) && h.bar != null) {
            FanqieLiquidTabPort.maintain(act, h.bar, h.barOrigH, h.videoKeepNative, baseUrgent);
        }
        h.tick++;
        // 每 10 秒一条心跳：下次出问题时，日志里能直接看到"当时是哪条判据把它按住的"。
        if (h.tick % 50 == 0) {
            boolean hasFocus = false;
            try { hasFocus = act.hasWindowFocus(); } catch (Throwable ignored) { }
            Glass.log("Dock:心跳 显示=" + (isVisible(h) ? 1 : 0)
                    + " 暂停=" + (h.paused ? 1 : 0)
                    + " 深判=" + (h.deepHide ? 1 : 0)
                    + " 采样=" + h.spotHits + "/5 大层=" + h.spotBig
                    + " 聊天=" + (h.fastChat ? 1 : 0)
                    + " 焦点=" + (hasFocus ? 1 : 0)
                    + " 原因=" + h.lastWhy);
        }
        // 上面那些压不住的伴生层（频道页那块灰、导航栏那条底色）600ms 扫一遍：
        // 频道页在顶部用力下拉时那层半透明是跟着手势出来的，900ms 一轮会明显慢半拍。
        //
        // 0.1.51（用户报「番茄小说点 tab 有点卡顿」）：以前是每 400ms 一轮，
        // 每一轮里串着十来趟全树遍历（每趟预算 900 节点）—— 页面树一大就是几百毫秒的主线程活，
        // 点 tab 当然卡。现在整条降成 600ms，并且把里面最贵的那几趟再单独降到 1.8 秒一轮
        // （见 maskBandLayers 里的 bandSweeps 分频）。
        // 0.1.54（用户点名「抖音只替换底栏」）：这一家除了底栏自己，宿主树一个节点都不碰。
        // 以前这一趟会去压「底栏同一条」的兄弟层（分隔线、渐变、装饰壳、内容底板），
        // 抖音这些层同时被它的列表 / 播放器复用 —— 压掉就是「有些界面不对劲」。
        // 冷启动头 2.5 秒不跑全树清扫（2026-12-18 用户报刚打开好卡）：
        // 首屏布局风暴期十来趟 900 节点遍历叠主线程，底色晚 2.5 秒清无碍。
        boolean coldGrace = SystemClock.uptimeMillis() - h.bornAt < 2500L;
        if (!manageNow && (!perfSettling || baseUrgent || bookstoreStay)
                && (h.tick % 6 == 0 || baseUrgent || (bookstoreStay && h.tick % 2 == 0))
                && (!coldGrace || baseUrgent || bookstoreStay)) {
            boolean forceDeep = (baseUrgent && h.baseUrgentDeepLeft > 0)
                    || (bookstoreStay && h.tick % 6 == 0);
            if (baseUrgent && h.baseUrgentDeepLeft > 0) h.baseUrgentDeepLeft--;
            maskBandLayers(h, forceDeep);
        }
        // 0.1.38：和底栏同一条的那层底色（快手 / 淘宝 / 贴吧 / 阿里云盘 / 拼多多）
        // 每一轮都压一遍。宿主每帧都在重写自己的背景，隔轮跑就正好隔一帧漏出来 ——
        // 用户看到的「闪一下又没了」就是这么来的。
        // 0.1.47：拼多多除外 —— 它每轮被我们动一下页面就抖，这条正是「一直闪」的推手之一。
        // 0.1.51：隔一轮跑（400ms），不再每轮 —— 它也是一趟全树遍历，跟着上面一起降。
        // 0.1.52（用户点名抖音）：这一家“只替换 dock”，底栏旁边那些伴生层（分隔线、
        // 渐变、装饰壳）也交给宿主管，我们不压。别的宿主照旧。
        if (!manageNow && (!perfSettling || baseUrgent || bookstoreStay) && (h.tick % 5 == 0 || baseUrgent || (bookstoreStay && h.tick % 3 == 0)) && (!coldGrace || baseUrgent || bookstoreStay) && !h.videoKeepNative
                && !Hosts.minimalSweep(pkgOfView(h.bar))) purgeBandCompanions(h);

        // 暂停标记自己会失效：QQ 有些页面（半透明弹层、独立窗口的抽屉）起来了却没有把
        // 主界面 pause 掉，标记一挂就再也不复位，Dock 会永久消失。宿主重新拿到焦点的
        // 那一刻就把它解掉，后面交给正常判据。
        if (h.paused) {
            if (hostBackInFront(act, h)) {
                h.paused = false;
                Glass.log("Dock:Dock 自愈（宿主回到前台）");
            } else {
                // 0.1.36：同一个 App 的另一个页面压在上面时必须收起。
                //
                // 淘宝点「视频」tab 起的就是这样的页面：主界面被 pause 掉，那一页在前面，
                // 以前 tick 走到这儿直接 return —— 玻璃就一直挂在人家页面上，用户看到的是
                // 「淘宝点了视频 tab，Dock 没按原生逻辑收起」。日志里那句
                // 「心跳 显示=1 暂停=1 原因=原生底栏被宿主隐藏」就是这个现场。
                // 回桌面 / 最近任务时最上面是别的包（launcher / systemui），这时不能收：
                // 任务卡片截的就是当前这一帧。
                if (sameAppPageInFront(act)) {
                    if (isVisible(h)) {
                        Glass.log("Dock:Dock 收起（同一 App 的另一页在前台）");
                        hide(act, h);
                    }
                    h.hiddenSince = 0L;
                }
                return;
            }
        }

        // 通用宿主没有「聊天页」这个概念：搜索页 / 评论区里到处都是 EditText，
        // 这套判据只会把 Dock 误收掉。
        h.fastChat = false;

        // 窗口焦点：QQ 的头像侧栏、设置弹层、独立窗口的抽屉都会让主界面失焦。
        // 只有"这个页面本来拿到过焦点"时才用这条（有些机型 / 页面永远不给焦点）。
        boolean focused = false;
        try {
            focused = act.hasWindowFocus();
        } catch (Throwable ignored) {
        }
        if (focused) {
            h.sawFocus = true;
            h.blurStreak = 0;
        } else if (h.sawFocus) {
            h.blurStreak++;
        }

        // 弹层记账的兜底：dismiss 钩子万一没吃到（有些弹层是直接 removeView 的），
        // 记账会一直挂着，Dock 就再也不出来了。按超时自动复位一次。
        if (h.popups > 0) {
            // 清账两条件：窗口把焦点拿回来了（弹层关了），或者记太久（dismiss 钩子没吃到）。
            // 以前只按 8 秒硬清：用户开着一个底部弹层看十几秒，第 9 秒 Dock 就自己回来了。
            //
            // 0.1.18：必须「真的失焦过」才按焦点复位。PopupWindow（IG 的「更多」面板、
            // 各种底部弹层）根本不抢焦点 —— 主窗口一直是 focused，以前每一轮都判成
            // 「弹层关了」，记账刚加上就被清掉，于是那些面板点了 Dock 永远不收。
            boolean regained = false;
            try {
                regained = act.hasWindowFocus();
            } catch (Throwable ignored) {
            }
            if (!regained) h.popupLostFocus = true;
            if ((regained && h.popupLostFocus)
                    || SystemClock.uptimeMillis() - h.popupAt > 30000L) {
                h.popups = 0;
                h.popupLostFocus = false;
            }
        }

        h.hardHide = false;
        // 0.1.51：通用宿主的显隐只由「原生底栏自己」决定（见 hostShowsDockSimple）。
        // 以前那一大套自造判据（内容换页 / 顶部返回键 / 视频格 / 分享面板 / 弹层记账 /
        // 左侧抽屉 / 抗抖动锁……）互相打架，用户看到的「该收不收、不该收乱收、
        // Dock 盖住页面」全是这么来的。
        boolean ok = hostShowsDockSimple(act, h);
        // 0.1.51：抗抖动锁整个删掉。
        // 它以前会把「原生底栏已经没了 / 整页盖上来」这类硬事实一起盖回去 ——
        // 日志里「底栏被整屏页面盖住 5/5」却仍然显示=1、抖音进聊天不收，
        // 就是被这把锁按住的。显隐交给原生，就不需要我们自己防抖。
        boolean visible = isVisible(h);
        if (!ok) {
            h.okStreak = 0;
            if (visible) {
                // 0.1.51：只保留一条最小防闪 —— 同一页连续 2 轮（≈400ms）都判「该收」
                // 才真收，单帧量歪（换页那一瞬底栏高度是 0）不会把玻璃打掉。
                // 以前那几条「刚摆出来不许收」「锁几秒」全删了：它们正是该收不收的根。
                // 0.2.7：帧级显隐宿主（抖音）的判据已在 preDraw 里逐帧复核，
                // 不再叠轮询确认 —— 当轮就收，进直播间不慢半拍。
                // 强信号立即收：hardHide 本就是「一定是整页压上来」的硬事实
                // （另一页 / 左侧抽屉 / 侧边菜单 / 评论弹层，见 Holder.hardHide 注释），
                // 不走两轮防闪确认 —— 以前这里写死 false，抽屉认到了还要再等一轮
                // 200ms 才收（小红书左上角菜单收起慢的一截就是它）。
                // 抗抖锁只写不读是连环闪的一环（日志说「5 秒内保持显示」
                // 下一秒又收）：帧级宿主（抖音）行判据自激时，锁期内不收。
                // 只挡「原生行不在」这一条，另一页/弹层等硬信号照常收。
                long nowTick = SystemClock.uptimeMillis();
                if (Hosts.frameVisibility(act.getPackageName())
                        && h.lastWhy != null && h.lastWhy.startsWith("原生行不在")
                        && (nowTick < h.holdUntil
                                || (nowTick < h.flapLockUntil && h.flapLockShow))) {
                    h.hideStreak = 0;
                    return;
                }
                boolean strongHide = h.hardHide;
                if (++h.hideStreak < (strongHide
                        || Hosts.frameVisibility(act.getPackageName()) ? 1 : 2)) {
                    h.hiddenSince = 0L;
                    return;
                }
                h.hideStreak = 0;
                Glass.log("Dock:Dock 收起（" + h.lastWhy + "）hideCost="
                        + (SystemClock.uptimeMillis() - tickT0) + "ms source="
                        + (h.hardHide ? "钩子信号" : "扫描"));
                com.hoverbar.app.Evidence.ok("显隐", SystemClock.uptimeMillis() - tickT0,
                        (h.hardHide ? "钩子信号" : "扫描"), act.getClass().getName());
                hide(act, h);
                h.hiddenSince = 0L;
                noteFlip(h);
            } else {
                h.hideStreak = 0;
            }
            reviveIfStuck(act, h);
            return;
        }
        h.hideStreak = 0;
        if (!visible) {
            // 用户报的「从聊天返回列表，Dock 出来慢一拍」就是这里：以前不管什么情况都要
            // 连续两轮（400ms）才摆出来。其实「刚收起来那一下」才需要等一轮防闪，
            // 正常返回时判据已经稳了，当轮就该显示。所以只有 300ms 内刚收过才等第二轮。
            boolean justHid = SystemClock.uptimeMillis() - h.lastHideAt < 300L
                    && !Hosts.frameVisibility(act.getPackageName());
            if (++h.okStreak < 2 && justHid) return;
            show(act, h);
            h.hiddenSince = 0L;
            Glass.log("Dock:Dock 恢复显示 okCost="
                    + (SystemClock.uptimeMillis() - tickT0) + "ms source="
                    + (h.hardHide ? "钩子信号" : "扫描"));
            com.hoverbar.app.Evidence.ok("显隐", SystemClock.uptimeMillis() - tickT0,
                    (h.hardHide ? "钩子信号" : "扫描"), act.getClass().getName());
            h.lastFlipAt = SystemClock.uptimeMillis();
        }
        h.okStreak = 0;

        // 性能优化：格子列表缓存 1s 重扫（底栏子数变/格子为空立刻重扫）；
        // 选中态仍在 refreshTabs 每拍读，不降同步。
        {
            long nowTabs = SystemClock.uptimeMillis();
            int childCount = h.bar == null ? -1 : h.bar.getChildCount();
            if (h.tabs.size() < 3 || childCount != h.lastBarChildCount
                    || nowTabs - h.lastTabsScanAt >= 1000L) {
                h.lastTabsScanAt = nowTabs;
                h.lastBarChildCount = childCount;
                List<View> items = tabItems(h.bar);
                if (items.size() >= 3) {
                    h.tabs.clear();
                    h.tabs.addAll(items);
                }
            }
        }

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor != null) {
            int w = decor.getWidth();
            int ht = decor.getHeight();
            if (w != h.lastW || ht != h.lastH) {
                h.lastW = w;
                h.lastH = ht;
            }
        }

        applyGeometry(act, h);
        refreshTabs(act, h);
        // 0.1.72（用户第 2 条）：番茄「启动默认落到书架」整段停用。
        // 用户原话：「不是默认打开要到书架，你把打开番茄小说、还有点击 dock 各个 tab 的动作
        // 全部恢复到官方默认」。所以打开哪一页就是宿主自己那页，我们一下都不点。
        // 有视频采样器的宿主每拍泵一次（pump 自带 80ms 节流）：抓真视频帧
        // 进 backdrop 合成，玻璃照常模糊。以前 pump 只在安装时跑一次，
        // 采样器帧根本没进过玻璃，视频页只能停采透出清晰画面。
        // 全页泵采样（pump 自带 80ms 节流+变化检测）：以前只视频页泵，
        // 非视频页位图永远是空的，painter 静默画不出/抛错时无兜底、整页没模糊。
        // 策略声明不泵的宿主（拼多多画树会闪）尊重策略，只走 painter。
        if (!perfSettling && h.tick % 2 == 0 && h.backdrop != null
                && new FanqieAdapter().policy().needsBackdropPump()) {
            try { h.backdrop.pump(); } catch (Throwable ignored) { }
        }
        pushBackdrop(h);
        if (h.backdrop != null) {
            try {
                h.backdrop.setActive(isVisible(h));
                // 0.2.7：商城页只停视频采样（抖音），普通内容捕获不停。
                h.backdrop.setVideoSamplingBlocked(
                        Hosts.videoSamplingBlocked(act.getPackageName(), act));
            } catch (Throwable ignored) {
            }
        }
        // 0.2.7：翻视频时收成紧凑态、停稳展开（抖音，照 LiquidTab 场景动画参数）。
        updateCompact(act, h);
        // 视频流收起：切走视频格 / 横屏自动展开。
        updateFeedCollapse(act, h);
        // Dock 显示期间，导航栏每一轮都跟一次：宿主按页面刷回来的底色压回透明。
        if (isVisible(h)) applyNavBar(act, h);
    }

    /**
     * 兜底：Dock 连续收着太久，就认为「页面判据卡住了」，先把玻璃放回来。
     *
     * 上一版用户报的「QQ 的 Dock 直接消失了」就是这种：某条几何判据在那一版 QQ 的
     * 视图树上永远成立（常驻的透明装饰层），于是收起之后就再也没人把它放出来。
     * 这里每 4.5 秒复查一次：只要底栏本身还在、位置还对、也没认出聊天页，就先显示，
     * 并且 12 秒内只按「底栏可见性」判断 —— 宁可偶尔多显示一帧，也绝不允许 Dock 消失。
     */
    private static void reviveIfStuck(Activity act, Holder h) {
        long now = SystemClock.uptimeMillis();
        if (isVisible(h) || h.paused) {
            h.hiddenSince = 0L;
            h.awaySince = 0L;
            return;
        }
        if (h.hiddenSince == 0L) {
            h.hiddenSince = now;
            return;
        }
        if (now - h.hiddenSince < 1600L) return;
        if (h.fastChat) return;

        // ★ 用户报的那一串「怎么都不收」全在这一条上：
        //   进别人主页 / 点左上角菜单 / 点开多多视频，判据明明认得出来，收了 1.6 秒又被
        //   这段自愈放回来 —— 看着就是「判据没用」。所以先复查：收起原因还成立就别动。
        if (awayStillTrue(act, h)) {
            // 整屏视频这条不参与「判据卡死就强行放回来」的兜底。
            //
            // 它和别的判据不一样：视频在的时候它就是一直成立，强行放回来只会变成
            // 「收回 1.6 秒 → 放回 → 再收」的循环，用户看到的就是 Dock 一下一下地闪
            // （拼多多日志里那条 12:40、13:07 两轮一模一样）。视频划走之后
            // awayStillTrue 自己就返回 false，正常显示照旧。
            if (h.hardWhy != null && h.hardWhy.startsWith("整屏视频播放")) return;
            // 「压上了新的一页」同理：人还在别人主页上，强行放回来只是在人家页面上闪一下。
            // 返回首页时 pushedPageOpen 自己就返回 false，正常显示照旧。
            if (h.hardWhy != null && h.hardWhy.startsWith("压上了新的一页")) return;
            // 底部弹层 / 独立窗口弹层同理：面板还开着，放回来就是压在面板上。
            if (h.hardWhy != null && (h.hardWhy.startsWith("底部弹层")
                    || h.hardWhy.startsWith("弹层在前台")
                    || h.hardWhy.startsWith("内容换成了整页"))) return;
            if (h.awaySince == 0L) h.awaySince = now;
            // 保险：连续 25 秒都判成「不在这一页」、底栏还在原位、系统也说最上面就是它，
            // 那就是判据自己卡死了（常驻的一层永远命中），这时才强行放回来。
            boolean selfTop = true;
            try {
                Activity top = FanqieEntry.topActivity();
                selfTop = top == null || top == act;
            } catch (Throwable ignored) {
            }
            if (now - h.awaySince < 25000L || !selfTop || !barGeometryOk(act, h)) return;
        }
        h.awaySince = 0L;
        h.hiddenSince = now;
        if (!barGeometryOk(act, h)) return;
        h.deepHide = false;
        h.hardHide = false;
        h.hardWhy = null;
        h.pageHits = 0;
        h.spotStreak = 0;
        h.overlayStreak = 0;
        h.deepDisabled = true;
        h.deepDisabledUntil = now + 12000L;
        // 底栏那五个点还全归底栏自己 = 首页真的在最前面，只是内容层换了实例
        // （切 tab、首屏骨架换成真内容都会这样）。把此刻的内容层记成新基线，
        // 免得「判据一直命中 → 收着 → 4.5 秒自愈 → 又命中」来回摆。
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor != null && !h.fastChat && (h.spotHits < 0 || h.spotHits >= 4)
                    && contentOverlayHits(decor, h) < 2) {
                captureBaseline(decor, h);
            }
        } catch (Throwable ignored) {
        }
        show(act, h);
        Glass.warn("Dock:Dock 被页面判据卡住，已按底栏可见性放回来（12 秒内只走硬件判据）");
    }

    /**
     * 收起的原因现在是不是还成立。
     *
     * 只复查「硬」的那几条（另一页 / 整屏视频 / 分享面板 / 左侧抽屉 / 宿主把底栏藏了 /
     * 内容区整页换掉），自愈逻辑靠它决定要不要把 Dock 放回来。
     *
     * 为什么必须有这条：以前的逻辑是「收着超过 1.6 秒就放回来」，意思是只要用户真进了
     * 二级页、真点开了整屏视频，Dock 就在 1.6 秒后重新压上去 —— 用户看到的是
     * 「进别人主页不收」「多多视频看着看着又冒出来」「点分享不收」。
     */
    private static boolean awayStillTrue(Activity act, Holder h) {
        if (act == null || h == null) return false;
        try {
            Activity top = FanqieEntry.topActivity();
            if (top != null && top != act && !top.isFinishing() && !top.isDestroyed()) return true;
        } catch (Throwable ignored) {
        }
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return false;
        String pkg = act.getPackageName();
        try {
            // 宿主自己把底栏藏了（换了整页 / 全屏页）：这就是「不在这一页」。
            if (!barGeometryOk(act, h)) return true;
            if (Hosts.hidesInVideo(pkg)) {
                if (videoSurfaceFullscreen(decor, h)) return true;
                if (h.videoHoldUntil > SystemClock.uptimeMillis()) return true;
            }
            if (leftSheetOpen(decor, h)) return true;
            if (fanqieExpandLayerOpen(act, h)) return true;
            if (fanqieManagePage(act, h)) return true;
            if (hasShareSheet(decor, h)) return true;
            if (Hosts.backMeansPushed(pkg) && pushedPageOpen(decor, h, pkg)) return true;
            {
                View pLayer = null;
                try {
                    if (h.layer != null) pLayer = h.layer.view();
                } catch (Throwable ignored) {
                }
                if (Hosts.pushedPageOpen(pkg, act, decor, h.bar, h.shield, pLayer)) return true;
            }
            if (Hosts.sheetsHide(pkg) && bottomSheetOpen(decor, h, pkg)) return true;
            if (Hosts.collapsesOnFullPage(pkg) && contentReplaced(decor, h)
                    && hasLowerEdit(decor, h)) return true;
            if (Hosts.swapsInContent(pkg) && SystemClock.uptimeMillis() >= h.tabSwitchUntil
                    && contentPageSwapped(decor, h, pkg)) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 记一次收起：短时间内反复「显示 → 收起」说明页面判据在自激（不是真的换了页面）。
     *
     * 这种情况下玻璃永远稳不住，用户看到的就是「Dock 出现一下立马不见了」。
     * 一旦认出自激，本次会话把侧栏/聊天/遮挡这三条深判据全部停用，
     * 只保留「原生底栏还在不在、位置对不对」——宁可偶尔多显示，也不许 Dock 消失。
     */
    private static void noteFlip(Holder h) {
        long now = SystemClock.uptimeMillis();
        if (now - h.lastFlipAt < 8000L) h.flips++;
        else h.flips = 1;
        h.lastFlipAt = now;
        // 熔断只是「先别用这套深判据」的临时措施，绝不能永久关掉：
        // 上一版一旦触发就整个会话不再判侧栏/聊天页，用户进出几趟聊天之后，
        // 头像侧栏再怎么开都收不起来了（他报的「点了头像 Dock 不收」就是这个）。
        if (h.flips >= 5) {
            h.deepDisabled = true;
            h.deepDisabledUntil = now + 15000L;
            h.deepHide = false;
            h.hardHide = false;
            h.flips = 0;
            Glass.warn("Dock:页面判据反复误判（Dock 出现就消失），15 秒内只按底栏可见性判断");
        }
        // 更轻的一道：3 秒内来回三次（拼多多领券页、小红书返回首页这种）就锁显示 5 秒。
        // 用户看到的是「一直闪」，锁一下比什么都强；5 秒后自动恢复，不会被永久按死。
        if (h.flips >= 2 && h.lastShowAt != 0L && now - h.lastShowAt < 1800L
                && h.holdUntil < now) {
            h.holdUntil = now + 5000L;
            Glass.log("Dock:显隐在抖，5 秒内保持显示");
        }
        // 再来一道更硬的：8 秒内来回三次以上 → 把「显示」这个状态直接锁 6 秒。
        // 只锁一段时间，到点自动放开，不会把某一页永久按死。
        if (h.flips >= 3 && now >= h.flapLockUntil) {
            // 同一页反复抖就一次比一次锁得久（6s → 20s → 60s）：
            // 拼多多「点我领券」这种页面，锁 6 秒放开后下一轮又抖起来，
            // 用户看到的就是「一直在闪」。锁不住就是因为每次都重新数 6 秒。
            h.flapStick = Math.min(h.flapStick + 1, 3);
            long ms = h.flapStick <= 1 ? 6000L : (h.flapStick == 2 ? 20000L : 60000L);
            h.flapLockUntil = now + ms;
            h.flapLockShow = true;
            h.flips = 0;
            Glass.log("Dock:这一页显隐反复来回，" + (ms / 1000) + " 秒内不再收放");
        }
    }

    // ------------------------------------------------------------ 页面状态

    /**
     * 0.1.51：通用宿主的显隐 —— **只由原生底栏自己决定**。
     *
     * 用户的原话是：「逻辑简单一点，就是替换 dock，然后其它的全部还是交于原生的逻辑
     * （比如显隐等等等）」。所以这里只留三条原生事实，其余一律不做：
     *
     *   ① 上面真的压了另一个 Activity（宿主自己的页面切换，系统记的栈是准的）；
     *   ② 原生底栏自己不见了 / 不在原位了（宿主藏了它、重建了它、挪走了它）；
     *   ③ 底栏那一条已经被一整页盖住了（纯几何采样，不认类名）。
     *
     * 删掉的是什么：内容区换页指纹、顶部返回键 / 订阅 / 作品的识别、视频格判据、
     * 底部弹层、分享面板、弹层记账、左侧抽屉、窗口失焦、显示保持、抗抖动锁。
     * 这些每一条都是「我们自己猜」，猜错的表现就是用户报的那几类：
     * 该收不收（Dock 盖在页面上、挡住输入框）、不该收乱收（Dock 突然消失）、
     * 收放来回抖（页面一直在闪）。
     */

    /**
     * YouTube 的「该不该保留 Dock」（照 LiquidTab `YouTubeNavigationState`）：
     *  · Shorts 页（`reel_watch_fragment_root` 在屏上）→ 保留；
     *  · Home 那一格（选中第 0 格）且 watch 页不可见 → 保留；
     *  · 其它情况交给通用判据（watch 页打开时原生底栏本来就藏了，跟着它收）。
     *
     * 返回 null 表示「这条不表态」。
     */
    private static View decorOf(Activity act) {
        try {
            return act.getWindow() == null ? null : act.getWindow().getDecorView();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 原生底栏里当前选中的那一格（原生格号，认不出来返回 -1）。
     *
     * 不能只收集 isSelected 的 View 再按中心排序取位次：正常只有一个选中格，
     * 位次恒为 0，视频流格（下标 1 / 2）永远判定不到，名字兜底也走不到
     * （淘宝 / 拼多多本地已修，平台层这份同病）。改按选中 View 中心在
     * 底栏宽度里的位置算格号（count 格等宽），读不到返回 -1 让调用方兜底。
     */
    private static int selectedIndexOf(View bar, int count) {
        if (bar == null || count < 1 || bar.getWidth() <= 0) return -1;
        try {
            final ArrayList<View> hits = new ArrayList<View>();
            collectSelectedViews(bar, hits, 0);
            if (hits.isEmpty()) return -1;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            final ArrayList<Integer> centers = new ArrayList<Integer>();
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                // 整条底栏自己也可能带 isSelected，中心恒在正中，必须排除；
                // 一格约占栏宽 1/count，宽过两格的容器同样不算格子证据。
                if (v == bar || v.getWidth() > bar.getWidth() * 2 / count) continue;
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                centers.add(loc[0] + v.getWidth() / 2);
            }
            if (centers.isEmpty()) return -1;
            java.util.Collections.sort(centers);
            int center = centers.get(centers.size() / 2);
            int idx = (center - barLoc[0]) * count / bar.getWidth();
            if (idx < 0) idx = 0;
            if (idx > count - 1) idx = count - 1;
            return idx;
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void collectSelectedViews(View v, ArrayList<View> out, int depth) {
        if (v == null || depth > 4) return;
        if (v.isSelected() && v.getWidth() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectSelectedViews(g.getChildAt(i), out, depth + 1);
            }
        }
    }


    private static final String[] MANAGE_ACTIONS = {
            "找相似书", "移动至分组", "分享至广场", "加入桌面", "删除"};
    private static final String[] FANQIE_TABS = {"书城", "短剧", "赚钱", "书架", "我的"};

    /**
     * 书架管理页（编辑状态）结构判据：400ms 节流，文案取 TextView/contentDescription。
     * 2026-12-20 用户报进入编辑原生操作栏没了：旧判据三条全中才认
     * （操作文案>=3 且五格标签<4 且全选/全部书籍/已选择），BFS 预算 1500
     * 在书架大树里还可能走不到底部操作栏，认不到就不收 Dock、不停清扫，
     * 原生栏被带内清扫每轮压掉。改：只在书架格（第 3 格）探、DFS 预算
     * 6000 走完整棵树；顶部「全选+完成」或「已选择」单独成立（编辑态
     * 专属文案，正常书架没有）；点编辑/长按的闩锁期内维持编辑态，
     * 判据确认到就清闩锁，闩锁到期没确认打近失行供日志对文案数。
     */
    /**
     * 编辑期把原生操作栏五控件逐个还原（2026-12-21 截图：只剩四个、
     * 最右「删除」没了）：按操作文案找到控件，连同祖先链一起还原
     * alpha/visibility/translation 并移出遮罩登记——带内清扫/悬浮
     * 抬高/逐帧 enforce 压过哪一层都当场放回来，不靠登记表猜。
     * 只在 manage 期 tick 调用，预算封顶。
     */
    /**
     * 编辑期把控制器让位那套一并还原（2026-12-21 19:03 截图：底部操作行
     * 图标在、文字被手势条切，还没到原生位置）。
     * setManageMode 只还原 FanqieChrome 自己扩的页根/insets/悬浮抬高；
     * takeOverBand 的内容负底边距（pullContentUnder）、列表 paddingBottom
     * 归零（bleedContent）、容器补高（growContentToBottom）、导航条 strip
     * 让位记在控制器自己的表里，Dock 收起后 takeOverBand 不再跑、没人
     * 还原，编辑页容器还比原生高一截，锚在容器底的操作行被顶到手势条
     * 下面。进编辑同帧+tick 每轮还原（表清完后是空转），退出编辑 Dock
     * 显示时 show/takeOverBand 重新让位铺底。
     */
    private static void restoreManageLayout(Holder h) {
        if (h == null) return;
        try { restoreLayoutPulls(h); } catch (Throwable ignored) { }
        try { restoreGrow(h); } catch (Throwable ignored) { }
        try {
            if (h.barNegativeMargin) {
                restoreTopMargin(h);
                h.barNegativeMargin = false;
            }
        } catch (Throwable ignored) { }
        // strip 让位的边距已随 restoreLayoutPulls 还原，标记清掉，
        // 退出编辑后 navStrip 才能重新补那一条。
        h.navStripPulled = false;
        h.stripPulled = false;
        h.navStripKey = null;
    }

    private static void restoreManageActions(Activity act, Holder h) {
        try {
            View decor = decorOf(act);
            if (decor == null) return;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.push(decor);
            int budget = 6000;
            int actionCount = 0;
            int actionBottom = 0;
            while (!q.isEmpty() && budget-- > 0) {
                View cur = q.pop();
                if (cur == null) continue;
                if (cur instanceof android.widget.TextView) {
                    CharSequence t = ((android.widget.TextView) cur).getText();
                    String text = t == null ? "" : t.toString().trim();
                    boolean action = false;
                    for (String a : MANAGE_ACTIONS) if (a.equals(text)) action = true;
                    if (action) {
                        actionCount++;
                        Rect ar = windowRectOf(cur);
                        if (ar.bottom > actionBottom) actionBottom = ar.bottom;
                        View v = cur;
                        for (int i = 0; i < 6 && v != null && v != decor; i++) {
                            FanqieSelfMask.restore(v);
                            if (v.getVisibility() != View.VISIBLE) {
                                v.setVisibility(View.VISIBLE);
                            }
                            if (v.getAlpha() < 0.99f) v.setAlpha(1f);
                            if (v.getTranslationX() != 0f) v.setTranslationX(0f);
                            if (v.getTranslationY() != 0f) v.setTranslationY(0f);
                            ViewParent pp = v.getParent();
                            v = pp instanceof View ? (View) pp : null;
                        }
                    }
                }
                if (cur instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) cur;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) {
                        q.push(g.getChildAt(i));
                    }
                }
            }
            // 操作行底边诊断：底边 vs 屏高/导航 inset，日志能判行到没到
            // 原生位置（底边应停在屏高-导航inset 附近，压进手势区就是没还原净）。
            int rootH = decor.getHeight();
            int navBottom = -1;
            try {
                if (android.os.Build.VERSION.SDK_INT >= 30
                        && decor.getRootWindowInsets() != null) {
                    navBottom = decor.getRootWindowInsets().getInsets(
                            android.view.WindowInsets.Type.navigationBars()).bottom;
                }
            } catch (Throwable ignored) { }
            long sig = (((long) actionCount * 100000L + actionBottom) * 100000L
                    + rootH) * 1000L + (navBottom + 1L);
            if (actionCount > 0 && sig != h.manageRowSig) {
                h.manageRowSig = sig;
                Glass.log("Dock:番茄编辑操作行 文案=" + actionCount + "/5"
                        + " 文字底边=" + actionBottom + " 屏高=" + rootH
                        + " 导航inset=" + navBottom
                        + " 距屏底=" + (rootH - actionBottom));
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean fanqieManagePage(Activity act, Holder h) {
        try {
            long now = SystemClock.uptimeMillis();
            boolean latch = now < h.manageLatchUntil;
            // 不再按 shownSelected==3 门槛探：番茄选中格自绘常读不到
            // （兜底 0）/滞后，门槛会让编辑页永远探不到，清扫继续压
            // 操作栏（2026-12-21 截图：底部只剩四个、最右「删除」没了）。
            // 文案判据本身专属（全选+完成/已选择/操作文案>=3），400ms
            // 节流，全格探也不会误认正常页。
            if (now - h.manageProbeAt < 400L) return h.managePage || latch;
            h.manageProbeAt = now;
            View decor = decorOf(act);
            if (decor == null) { h.managePage = false; return latch; }
            java.util.HashSet<String> texts = new java.util.HashSet<String>();
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.push(decor);
            int budget = 6000;
            int sh = decor.getHeight();
            while (!q.isEmpty() && budget-- > 0) {
                View cur = q.pop();
                if (cur == null || cur.getVisibility() != View.VISIBLE) continue;
                if (cur instanceof android.widget.TextView) {
                    CharSequence t = ((android.widget.TextView) cur).getText();
                    if (t != null && t.length() > 0 && t.length() <= 12) texts.add(t.toString().trim());
                }
                CharSequence cd = cur.getContentDescription();
                if (cd != null && cd.length() > 0 && cd.length() <= 12) texts.add(cd.toString().trim());
                if (cur instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) cur;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) q.push(g.getChildAt(i));
                }
            }
            int actions = 0;
            for (String a : MANAGE_ACTIONS) if (texts.contains(a)) actions++;
            int tabs = 0;
            for (String t : FANQIE_TABS) if (texts.contains(t)) tabs++;
            boolean top = texts.contains("全选") || texts.contains("全部书籍")
                    || hasPrefix(texts, "已选择");
            boolean raw = (actions >= 3 && tabs < 4 && top)
                    || (texts.contains("全选") && texts.contains("完成"))
                    || hasPrefix(texts, "已选择");
            if (raw) {
                h.manageLatchUntil = 0L;
                h.manageLatchLogged = false;
            } else if (latch && !h.manageLatchLogged
                    && now > h.manageLatchUntil - 900L) {
                h.manageLatchLogged = true;
                Glass.log("Dock:番茄管理页闩锁将到期未确认 操作文案=" + actions
                        + "/5 五格标签=" + tabs + "/5 全选=" + (texts.contains("全选") ? 1 : 0)
                        + " 完成=" + (texts.contains("完成") ? 1 : 0)
                        + " 已选择=" + (hasPrefix(texts, "已选择") ? 1 : 0));
            }
            boolean manage = raw || latch;
            if (manage != h.managePage) {
                Glass.log("Dock:番茄管理页判据=" + (manage ? 1 : 0)
                        + " 操作文案=" + actions + "/5 五格标签=" + tabs + "/5 屏高=" + sh);
            }
            h.managePage = manage;
            return manage;
        } catch (Throwable t) {
            return h.managePage;
        }
    }

    private static boolean hasPrefix(java.util.Set<String> texts, String prefix) {
        for (String t : texts) if (t != null && t.startsWith(prefix)) return true;
        return false;
    }


    /** 按下点是不是落在书架右上「编辑」钮的落点带（搜索行之下、筛选行之上）。 */
    private static boolean fanqieEditButtonDown(Activity act,
            android.view.MotionEvent e) {
        try {
            View decor = decorOf(act);
            if (decor == null) return false;
            int sw = decor.getWidth(), sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            int[] loc = new int[2];
            decor.getLocationOnScreen(loc);
            float x = e.getRawX() - loc[0];
            float y = e.getRawY() - loc[1];
            return x >= sw * 0.86f && y >= sh * 0.11f && y <= sh * 0.16f;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 进书架编辑状态：Dock 同帧收起、带内登记层当场还原、闩锁桥接判据。 */
    private static void enterFanqieManage(Activity act, Holder h, String how) {
        try {
            long now = SystemClock.uptimeMillis();
            h.managePage = true;
            h.manageLatchUntil = now + 2500L;
            h.manageLatchLogged = false;
            h.manageProbeAt = now;
            h.lastWhy = "书架管理页（原生操作栏）";
            h.hardHide = true;
            h.hardWhy = h.lastWhy;
            Glass.log("Dock:番茄书架" + how + "，Dock 同帧收起、原生操作栏还原");
            hide(act, h);
            h.hiddenSince = 0L;
            FanqieChrome.setManageMode(act, true);
            restoreManageLayout(h);
            restoreBandMaskedOnly(h);
            restoreManageActions(act, h);
            if (h.bar != null) {
                View root = h.bar.getRootView();
                Rect band = windowRectOf(h.bar);
                if (root != null && band.height() > 0) {
                    FanqieSelfMask.restoreBandIn(root,
                            band.top - dp(h.bar, 16), h.bar, h.shield);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 按下点是不是落在「我的」页右上角三横杠钮的落点带（最右、顶栏带）。 */
    private static boolean fanqieExpandButtonDown(Activity act,
            android.view.MotionEvent e) {
        try {
            View decor = decorOf(act);
            if (decor == null) return false;
            int sw = decor.getWidth(), sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            int[] loc = new int[2];
            decor.getLocationOnScreen(loc);
            float x = e.getRawX() - loc[0];
            float y = e.getRawY() - loc[1];
            return x >= sw * 0.88f && y >= sh * 0.04f && y <= sh * 0.11f;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 番茄「我的」页右上角展开按钮打开的展开层（2026-12-18 用户补充）：
     * 点开后 Dock 要收起来，关闭/返回后恢复。日志不覆盖该页，判据纯结构不猜类名：
     * ① 右侧抽屉型：贴右缘、宽>=45%屏、高>=50%屏、盖住底栏带（左抽屉的镜像）；
     * ② 右上菜单型：贴右缘、顶<=15%屏、宽>=40%屏、高15%~75%屏、>=3可点行，
     *    且不是基线常驻层（展开时新压上来的层）。
     * 2026-12-20 真机误判（书城/我的滑动 Dock 消失）：滚动内容块
     * 1202x1226@39,183 / @39,-532、1202x921@39,-599 左右等边距、
     * 滑进顶带就全中旧判据（新滑上来的卡不在基线、>=3 可点）。
     * 收紧三条：只在「我的」格判（选中格读得到且不是我的直接放行）、
     * 滚动容器里的层不算展开层、菜单须右锚不对称（左空 > 右空+24dp，
     * 等边距内容块排除）且顶不许为负（滑出屏顶的内容块排除）。
     * 400ms 节流，判据翻转打诊断行供真机日志核对形态。
     */
    private static boolean fanqieExpandLayerOpen(Activity act, Holder h) {
        try {
            long now = SystemClock.uptimeMillis();
            if (now - h.expandProbeAt < 400L) return h.expandLayer;
            h.expandProbeAt = now;
            View decor = decorOf(act);
            if (decor == null || h.bar == null) { h.expandLayer = false; return false; }
            // 展开层只在「我的」页（第 4 格）；选中格读得到且不是我的，
            // 书城/书架/赚钱/短剧滑动一律不判，内容块再像菜单也不收 Dock。
            // 选中格读不到（-1）也不判：以前 -1 时在书城/书架滚动内容上
            // 照样探展开层，内容块像菜单就误收 Dock（Dock 有时消失）。
            // 三横杠按下闩锁期除外，那是用户真点了展开。
            boolean onMine = h.shownSelected == 4
                    || (h.shownName != null && h.shownName.contains("我的"));
            if (!onMine && now >= h.expandLatchUntil) {
                if (h.expandLayer) Glass.log("Dock:番茄展开层判据=0（不在我的格）");
                h.expandLayer = false; h.expandLatchUntil = 0L; return false;
            }
            int sw = decor.getWidth(), sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return h.expandLayer;
            Rect br = rectIn(h.bar, decor);
            boolean found = false; String shape = "";
            // ① 右侧抽屉：探针落在底栏带右侧
            if (br.height() > 0) {
                for (float f : new float[]{0.92f, 0.78f}) {
                    View hit = topAt(decor, (int) (sw * f), br.centerY(), h);
                    if (hit == null || inside(hit, h.bar)) continue;
                    View layer = hit;
                    for (int i = 0; i < 7; i++) {
                        ViewParent pp = layer.getParent();
                        if (!(pp instanceof View) || pp == decor) break;
                        View cand = (View) pp; Rect r = rectIn(cand, decor);
                        if (r.height() >= sh * 0.5f && r.width() >= sw * 0.45f) layer = cand; else break;
                    }
                    Rect r = rectIn(layer, decor);
                    if (r.right >= sw * 0.92f && r.width() >= sw * 0.45f && r.width() <= sw * 0.98f
                            && r.height() >= sh * 0.5f && r.top <= br.top
                            && r.bottom >= br.bottom - dp(layer, 8)
                            && FanqieSelfMask.effectiveAlpha(layer) > 0.3f
                            && !insideScrolling(layer)
                            && !inBaseline(h, layer)) {
                        found = true; shape = "右抽屉 " + r.width() + "x" + r.height()
                                + " " + layer.getClass().getSimpleName(); break;
                    }
                }
            }
            // ② 右上菜单面板：预算遍历找贴右缘的新层
            if (!found) {
                java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
                q.add(decor); int budget = 1200;
                while (!q.isEmpty() && budget-- > 0 && !found) {
                    View v = q.poll();
                    if (v == null || v.getVisibility() != View.VISIBLE) continue;
                    if (v != decor && !inside(v, h.bar) && v != h.shield
                            && FanqieSelfMask.effectiveAlpha(v) > 0.3f && !inBaseline(h, v)) {
                        Rect r = rectIn(v, decor);
                        if (r.right >= sw * 0.92f && r.width() >= sw * 0.40f && r.width() <= sw * 0.98f
                                && r.top >= 0 && r.top <= sh * 0.15f && r.height() >= sh * 0.15f
                                && r.height() <= sh * 0.75f && paintsSomething(v)
                                && !insideScrolling(v)
                                && r.left > (sw - r.right) + dp(v, 24)
                                && countClickables(v, 3) >= 3) {
                            found = true; shape = "右上菜单 " + r.width() + "x" + r.height()
                                    + "@" + r.left + "," + r.top
                                    + " " + v.getClass().getSimpleName();
                        }
                    }
                    if (v instanceof ViewGroup) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                    }
                }
            }
            if (found) {
                // 判据确认到真展开层：清按下闩锁，之后关闭由判据管。
                h.expandLatchUntil = 0L;
            } else if (now < h.expandLatchUntil) {
                // 三横杠刚按下、展开层还在动画/没被判据认到：闩锁期内
                // 维持收起，不许判据先翻 0 把 Dock 放回来再收（闪一下）。
                h.expandLayer = true;
                return true;
            }
            if (found != h.expandLayer) {
                Glass.log("Dock:番茄展开层判据=" + (found ? 1 : 0) + (found ? " " + shape : ""));
            }
            h.expandLayer = found;
            return found;
        } catch (Throwable t) {
            return h.expandLayer;
        }
    }

    /** 管理页还原被带内清扫压过的层（原生操作栏），不动底栏本身的遮罩。 */
    private static void restoreBandMaskedOnly(Holder h) {
        try {
            for (int i = 0; i < h.bandMasked.size(); i++) {
                View v = h.bandMasked.get(i);
                if (v != null && v != h.bar) {
                    try { FanqieSelfMask.restore(v); } catch (Throwable ignored) { }
                }
            }
            h.bandMasked.clear();
            for (int i = 0; i < h.bgCleared.size(); i++) {
                View v = h.bgCleared.get(i);
                if (v != null && v != h.bar) {
                    try { FanqieSelfMask.restoreBackground(v); } catch (Throwable ignored) { }
                }
            }
            h.bgCleared.clear();
        } catch (Throwable ignored) {
        }
    }

    private static boolean hostShowsDockSimple(Activity act, Holder h) {
        if (h == null) return true;
        // ① 另一个 Activity 压在上面
        Activity top = FanqieEntry.topActivity();
        if (top != null && top != act && !top.isFinishing() && !top.isDestroyed()) {
            h.lastWhy = "上面压了另一页（" + top.getClass().getSimpleName() + "）";
            h.hardHide = true;
            h.hardWhy = h.lastWhy;
            return false;
        }
        // ①.5 YouTube：LiquidTab 的 retainNavigationWhenNativeRowHidden。
        //    Shorts 页它自己会把原生底栏藏起来，但我们仍然把玻璃留着（LiquidTab 就是这么做的）；
        //    Home 那一格同理，只要 watch 页没出来就保留。这两条以前我们没有，所以
        //    YouTube 在 Shorts / 下滑时 dock 会忽隐忽现。
        if (Hosts.contentSwapCollapses(act.getPackageName())) {
            // 0.1.71（用户第 2 条）：评论区 / 别人主页要压住 Dock，不能浮在它们上面。
            //
            // 以前这两条判据根本没进显隐主路径（只有自愈兜底会用），而 retain 又无条件
            // 把「Shorts 根还在」当成「还在主页」—— 于是 Shorts 上点开评论、从首页点进
            // 别人主页，Dock 都还挂在最上层。这里放在 retain 之前：只要评论区开着
            // （YouTube 的 engagement_panel / 任何 BottomSheet），或者内容区被推上来一整页
            // （频道页 / 别人主页），就按「收起」处理。
            View ytDecor = decorOf(act);
            View layerView = null;
            try {
                if (h.layer != null) layerView = h.layer.view();
            } catch (Throwable ignored) {
            }
            if (Hosts.sheetOpen(act.getPackageName(), act, ytDecor, h.bar, h.shield, layerView)) {
                h.lastWhy = "评论 / 弹层盖住";
                h.hardHide = true;
                h.hardWhy = h.lastWhy;
                return false;
            }
            if (contentPageSwapped(ytDecor, h, act.getPackageName())) {
                h.lastWhy = "压上了新的一页";
                h.hardHide = true;
                h.hardWhy = h.lastWhy;
                return false;
            }
            Boolean retain = Hosts.retainWhenNativeHidden(act.getPackageName(), ytDecor, h.bar);
            if (retain != null && retain) {
                h.geoBadStreak = 0;
                h.deepHide = false;
                h.hardHide = false;
                h.hardWhy = null;
                return true;
            }
        }
        // ①.6 小红书：左上角那颗菜单拉出来的侧边栏（「我」这一页尤其明显）。
        //
        // 用户第 3 条：「tab 界面点击左上角菜单后的侧边栏，dock 要收起来，或者不能在它上面」。
        // 侧边栏是一个贴左边、宽过半屏、高过六成、盖住底栏那一带的抽屉 ——
        // leftSheetOpen 本来就是按这几条几何认的（不认类名），以前只在自愈兜底里用，
        // 现在接进显隐主路径。只对小红书开，别的宿主一行不动。
        if (Hosts.leftSheetHides(act.getPackageName())) {
            View xhsDecor = decorOf(act);
            if (leftSheetOpen(xhsDecor, h)) {
                h.lastWhy = "左侧侧边栏打开";
                h.hardHide = true;
                h.hardWhy = h.lastWhy;
                return false;
            }
        }
        // ①.7 侧边抽屉 / 展开菜单（快手首页左上角、我右上角，用户 2026-12-16）：
        // 抽屉开着就收 Dock，不碰宿主布局。判据各家自己认（drawerOpen 能力位，
        // 平台无包名分支），放在视频流保留之前，抽屉盖过一切保留理由。
        {
            View dDecor = decorOf(act);
            View dLayer = null;
            try {
                if (h.layer != null) dLayer = h.layer.view();
            } catch (Throwable ignored) {
            }
            if (dDecor != null && Hosts.drawerOpen(act.getPackageName(), act, dDecor, h.bar, h.shield, dLayer)) {
                h.lastWhy = "侧边抽屉/菜单展开";
                h.hardHide = true;
                h.hardWhy = h.lastWhy;
                return false;
            }
        }
        // ①.8 评论 / 分享 / 更多底部面板（Instagram Reels，用户 2026-12-16）：
        // 面板开着就收 Dock。必须排在下面视频格「保留 Dock」之前——
        // 以前这条判据只在自愈复查里跑，Reels 上点评论/分享/更多
        // 主路径直接保留返回，Dock 一直压在面板上。判据各家自己认
        // （sheetOpen 能力位，平台无包名分支）；contentSwapCollapses
        // 宿主（YouTube）上面 ①.5 已判过，不重复扫。
        if (!Hosts.contentSwapCollapses(act.getPackageName())) {
            View sDecor = decorOf(act);
            View sLayer = null;
            try {
                if (h.layer != null) sLayer = h.layer.view();
            } catch (Throwable ignored) {
            }
            if (sDecor != null && Hosts.sheetOpen(act.getPackageName(), act, sDecor,
                    h.bar, h.shield, sLayer)) {
                h.lastWhy = "评论 / 分享 / 更多面板盖住";
                h.hardHide = true;
                h.hardWhy = h.lastWhy;
                return false;
            }
        }
        // ①.9 推入的二级页（Instagram 别人主页，用户 2026-12-17）：原生底栏
        // 原地不动、内容停在底栏上沿，几何判据全不成立，Dock 一直挂在别人
        // 主页上。判据各家自己认（pushedPageOpen 能力位，平台无包名分支），
        // 排在视频格「保留 Dock」之前，从 Reels 点进主页也照样收。
        {
            View pDecor = decorOf(act);
            View pLayer = null;
            try {
                if (h.layer != null) pLayer = h.layer.view();
            } catch (Throwable ignored) {
            }
            if (pDecor != null && Hosts.pushedPageOpen(act.getPackageName(), act,
                    pDecor, h.bar, h.shield, pLayer)) {
                h.lastWhy = "压上了新的一页（推入页）";
                h.hardHide = true;
                h.hardWhy = h.lastWhy;
                return false;
            }
        }
        // ② 原生底栏自身：宿主藏了 / 重建了 / 挪走了 —— 跟着它走。
        //    连续 2 轮（≈400ms）确认，单帧量歪不打断。
        // 0.2.7：帧级显隐宿主（抖音）由 preDraw 泵每帧复核原生行状态，
        // 帧级判据已滤掉单帧量歪，这里直接采信，不再叠两轮确认（进出直播间慢半拍的根）。
        if (Hosts.frameVisibility(act.getPackageName())) {
            Boolean fr = Hosts.frameRowReady(act.getPackageName(), act);
            if (fr != null) {
                // 熔断期（noteFlip 已判定据自激、日志说「15 秒内只按底栏
                // 可见性判断」）：这把锁此前只写不读，帧级分支照样采信
                // 行判据，日志里熔断后仍连环收起（0.2.38 21:31:54 起）。
                // 熔断期内底栏几何还在原位就按显示走；几何真没了照收。
                boolean breaker = h.deepDisabled
                        && SystemClock.uptimeMillis() < h.deepDisabledUntil
                        && barGeometryOk(act, h);
                if (!fr && !breaker) {
                    h.lastWhy = "原生行不在（帧级）";
                    h.hardHide = true;
                    h.hardWhy = h.lastWhy;
                    return false;
                }
                h.geoBadStreak = 0;
                // 行在：跳过几何复核，直接进 ③。
                View fdecor = act.getWindow() == null ? null : act.getWindow().getDecorView();
                if (fdecor != null && Hosts.coversBarHides(act.getPackageName())
                        && barCoveredByFullPage(fdecor, h)) {
                    h.lastWhy = "底栏被整页盖住";
                    h.hardHide = true;
                    h.hardWhy = h.lastWhy;
                    return false;
                }
                h.deepHide = false;
                h.hardHide = false;
                h.hardWhy = null;
                return true;
            }
        }
        // 番茄书架管理页（2026-12-18 用户截图：全部书籍/全选/完成，已选择0本书）：
        // 同 Activity 内原生五格底栏换成操作栏（找相似书/移动至分组/分享至广场/
        // 加入桌面/删除），底栏 View 还在原位、几何判据全过，Dock 一直盖着操作栏。
        // 结构判据：底部带出现 >=3 个操作栏文案且五格标签不再齐全 -> 管理页，
        // 收 Dock 并还原被清扫压过的带内层（操作栏），返回书架自动恢复。
        // 切 tab 窗内（点格后 1.8s）manage/expand 软判据不收：转场期
        // 新旧页文案/层叠在一起最容易误判，点 tab Dock 直接不见就是
        // 这一路。真进编辑/展开层有按下闩锁同帧收，不靠这里；窗外照常。
        boolean tabSwitching = SystemClock.uptimeMillis() < h.tabSwitchUntil;
        if (!tabSwitching && fanqieManagePage(act, h)) {
            h.lastWhy = "书架管理页（原生操作栏）";
            h.hardHide = true;
            h.hardWhy = h.lastWhy;
            restoreBandMaskedOnly(h);
            return false;
        }
        if (!tabSwitching && fanqieExpandLayerOpen(act, h)) {
            h.lastWhy = "我的页展开层打开";
            h.hardHide = true;
            h.hardWhy = h.lastWhy;
            return false;
        }
        // 视频流界面保留 Dock（收起成按钮的前提）：淘宝逛逛/拼多多视频宿主会把
        // 原生底栏藏掉，跟着它收就永远只剩消失、没有按钮。只认声明的视频格，
        // 上面压了另一页/弹层等硬判据在前面已处理，不受影响。
        if (Hosts.feedCollapseTab(act.getPackageName()) >= 0 && onFeedTabOf(act, h)) {
            h.geoBadStreak = 0;
            h.deepHide = false;
            h.hardHide = false;
            h.hardWhy = null;
            return true;
        }
        if (!barGeometryOk(act, h)) {
            // 0.1.89：撤回 0.1.86 那条「拼多多原生底栏不在原位且不在首页就收」——
            // `shownSelected` 在拼多多上是抖的，日志里就出现过「收起（…不在首页（第 1 格））」
            // 把 Dock 莫名其妙收掉。多多视频仍由名字判据（pddVideoLockStep）负责。
            if (++h.geoBadStreak < 2) return isVisible(h);
            h.geoBadStreak = 0;
            h.lastWhy = "原生底栏不在原位";
            h.hardHide = true;
            h.hardWhy = h.lastWhy;
            return false;
        }
        h.geoBadStreak = 0;
        // ③ 底栏那一条被一整页盖住（纯几何，5 点采样里命中 4 点以上）。
        //    拼多多例外：它的透明整屏容器会让这一条常态化成立，收敛在这里就一直是「闪」。
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor != null && Hosts.coversBarHides(act.getPackageName())
                && barCoveredByFullPage(decor, h)) {
            h.lastWhy = "底栏被整页盖住";
            h.hardHide = true;
            h.hardWhy = h.lastWhy;
            return false;
        }
        h.deepHide = false;
        h.hardHide = false;
        h.hardWhy = null;
        return true;
    }

    /**
     * 屏上有没有一块「占了大半屏」的视频表面。
     *
     * 只认 SurfaceView / TextureView（视频真正画在这两种上），按几何判大小，
     * 不认类名 —— 各家用不同的播放器，类名一换就认不出来了。
     */
    /**
     * 当前这一页是不是「视频那一格」。
     *
     * 两条一起判：选中的下标 == 那一格的下标，或者选中的那一格文字就是「视频 / 多多视频」。
     * 下标会随宿主改版挪位，文字是宿主自己给的，两条都认才敢收；
     * 两条都不成立（读不出来）时按「不是视频页」处理 —— 宁可这一帧不收，也不许乱收。
     */
    /**
     * 拼多多「点我领券」那一页（底栏第 4 格）。
     *
     * 名字优先（「领券 / 券」），读不到名字才看下标。这一页只用来「跳过清扫」，
     * 判错最多是多扫一轮，不会影响显隐。
     */
    
    /**
     * 拼多多「错过等一年 / 领券」那一页的文字兜底探测。
     *
     * 只认这一段专属文案（首页那些「领券」小字不能认，认了会把首页也冻住）；
     * 一秒最多扫一次，预算 600 个节点，只在拼多多、只在这一带没冻结的时候跑。
     */
    
    /**
     * 拼多多「点我领券」这一页：把我们在这页上做过的所有改动原样还回去。
     *
     * 顺序很重要 —— 先把登记表里的层还原（背景 / alpha），再清表，
     * 最后把布局侧的改动（边距 / padding / 裁剪 / 底栏高度）还回去。
     * 只还原一次（调用方用 couponFrozen 挡着），之后这一页就是宿主自己的页面。
     */
    private static void restoreCouponPage(Holder h) {
        if (h == null) return;
        try {
            for (int i = 0; i < h.bandMasked.size(); i++) {
                try {
                    FanqieSelfMask.restore(h.bandMasked.get(i));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        h.bandMasked.clear();
        try {
            for (int i = 0; i < h.bgCleared.size(); i++) {
                try {
                    FanqieSelfMask.restoreBackground(h.bgCleared.get(i));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        h.bgCleared.clear();
        try {
            FanqieSelfMask.restore(h.bar);
        } catch (Throwable ignored) {
        }
        restoreLayoutPulls(h);
        restoreZeroBar(h);
    }

    /**
     * 「底栏那一条的逐帧薄层守卫」在这一页要不要跑。
     *
     * 抖音例外：用户第 5 条只点名了「消息 tab 底色」，首页 / 朋友是视频流，
     * 底栏背后是实时画面，那一带一律不碰（0.1.52 那条「抖音只替换 dock」照旧生效）。
     */
    private static boolean stripGuardOn(Holder h, String pkg) {
        if (h == null || pkg == null) return false;
        // 视频区保留原生：逐帧摘底色守卫停（底色不去）。
        if (h.videoKeepNative) return false;
        // 0.1.86：拼多多不再走逐帧薄层守卫（LiquidTab 对这家一把都不扫）。
        if (new FanqieAdapter().policy().skipStripGuard()) return false;
        if (!Hosts.stripGuard(pkg)) return false;
        // 0.1.78 曾经在「错过等一年」这一页把逐帧守卫整条停掉，理由是「摘一次宿主重画一次」。
        // 0.1.82 实测推翻了这个理由：录屏拆 127 帧，那一页在守卫**停着**的情况下
        // 仍然 15~30Hz 整页翻（彩色 34% ↔ 0%），说明那次频闪不是这里造成的。
        // 而用户在意的正是这一页的底色「出现一下再消失」—— 停了守卫，底色只会一直在。
        // 所以这里不再跳过：这一页照常同帧摘（只摘底栏那一条、不碰布局），
        // 整页频闪另查（见 README 0.1.82 的说明）。
        return true;
    }

    /**
     * 0.1.82：拼多多「多多视频」的隐藏状态机。
     *
     * 用户说得很清楚：「点多多视频 dock 就应该消失，翻动视频就一直消失，
     * 除非点左上角的返回或系统两侧返回，dock 才出现」。
     *
     * 以前是每拍重判「选中的是不是视频格」：一翻视频宿主就把底栏藏起来 / 选中格读不到，
     * 判据当拍变 false，Dock 立刻冒出来 —— 用户看到的就是「翻一下又出现」。
     * 现在是状态机：
     *   · 认到「在多多视频」→ 上锁，并记时间；
     *   · 上锁期间：读不到底栏 / 读到视频格 → 一律维持隐藏（这就是「一直消失」）；
     *   · 上锁期间连续 2 拍读到**明确的另一个格**（左上角返回 / 侧滑返回都会回到首页那一格）
     *     → 解锁，Dock 回来；
     *   · 进锁头 800ms 内不看解锁条件（转场那几帧的选中格还是旧值）。
     *
     * @return true 表示这一拍应当收起 Dock
     */
    /**
     * 0.1.88：多多视频只认「格子文字里有『多多视频』」，不再退到下标。
     * 下标在拼多多上是抖的（日志里 0/2/3/4 乱跳），拿它判会把聊天 / 领券当成视频页，
     * Dock 就收一下放一下。文字读不到就当不是视频页（宁可不收，也不乱收）。
     */
    
    private static boolean onVideoTabOf(String pkg, Holder h) {
        if (h == null) return false;
        try {
            int idx = Hosts.videoTabIndex(pkg);
            String nm = h.shownName == null ? "" : h.shownName.trim();
            // 拼多多：文字优先。
            // 它切 tab 时会成批重建内容层，下标在转场那几帧会读成上一格，
            // 光看下标就会在「聊天 / 领券」上误判成多多视频（收起 → 放回 → 再收起 = 闪）。
            // 淘宝那条一个字没动（用户明确说淘宝的显隐没问题）。
            if (new FanqieAdapter().policy().videoTabByNameFirst() && nm.length() > 0) {
                for (String want : Hosts.videoTabNames(pkg)) {
                    if (want != null && nm.contains(want)) return true;
                }
                return false;
            }
            if (idx >= 0 && h.shownSelected == idx) return true;
            if (nm.length() == 0) return false;
            for (String want : Hosts.videoTabNames(pkg)) {
                if (want != null && want.equals(nm)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean videoSurfaceFullscreen(View decor, Holder h) {
        if (!(decor instanceof ViewGroup)) return false;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 900;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (h != null && h.shield == v) continue;
                try {
                    if (h != null && h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                if (v instanceof android.view.SurfaceView
                        || v instanceof android.view.TextureView) {
                    if (v.getVisibility() == View.VISIBLE && v.isShown()) {
                        Rect r = rectIn(v, decor);
                        // 0.1.18：以前 0.62 / 0.48 太松 —— 拼多多「点我领券」页顶上那块
                        // 自动播放的预览视频也够大，于是被判成整屏视频、收起来、再自愈放回，
                        // 用户看到的就是「一直闪」。真正的整屏视频必须几乎铺满整屏。
                        // 真的「整屏视频」是贴顶到贴底的：播放器从状态栏那一带一直铺到屏幕最下。
                        // 拼多多「点我领券」页顶上那块自动播放的预览视频达不到这个程度，
                        // 以前 0.25 的顶边余量正好把它也算了进去 —— 收起 / 放回 / 再收起，
                        // 用户看到的就是「一直闪」。现在要求贴顶 + 几乎整屏高。
                        if (r.width() < sw * 0.92f || r.height() < sh * 0.86f) continue;
                        if (r.top > sh * 0.06f || r.bottom < sh * 0.96f) continue;
                        // 光是「屏幕上一大块视频」还不够 —— 拼多多「点我领券」页顶上有一块
                        // 自动播放的预览视频，尺寸也够大，于是整页被判成「整屏视频播放」，
                        // Dock 收起来、1.6 秒后自愈放回、再收起 —— 用户看到的就是「一直闪」。
                        // 真正的整屏视频一定会盖住底栏那一条：要求视频矩形包含底栏中心点。
                        if (h != null && h.bar != null && h.bar.getWidth() > 0) {
                            Rect br = rectIn(h.bar, decor);
                            int wantY = h.barCollapsed
                                    ? br.bottom - Math.max(1, h.barOrigH / 2) : br.centerY();
                            int wantX = sw / 2;
                            if (r.contains(wantX, wantY)) return true;
                            continue;
                        }
                        return true;
                    }
                }
                // 有些版本把视频画在自己的 View 上（拼多多的多多视频就是这样），
                // 树里根本没有 SurfaceView / TextureView，只看那两种永远认不到 ——
                // 用户看到的就是「多多视频又收不起来了」。这里补一条：
                // 类名带 video / player 的叶子、整屏、可见、而且盖住底栏那一条。
                if (!(v instanceof ViewGroup)) {
                    String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                    if ((cn.contains("video") || cn.contains("player"))
                            && v.getVisibility() == View.VISIBLE && v.isShown()
                            && !FanqieSelfMask.masked(v) && FanqieSelfMask.effectiveAlpha(v) > 0.5f) {
                        Rect r = rectIn(v, decor);
                        if (r.width() >= sw * 0.92f && r.height() >= sh * 0.72f
                                && r.top <= sh * 0.18f && r.bottom >= sh * 0.94f) {
                            if (h != null && h.bar != null && h.bar.getWidth() > 0) {
                                Rect br = rectIn(h.bar, decor);
                                int wantY = h.barCollapsed
                                        ? br.bottom - Math.max(1, h.barOrigH / 2) : br.centerY();
                                if (r.contains(sw / 2, wantY)) return true;
                            } else {
                                return true;
                            }
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 内容区是不是换成了「新的一整页」（不在基线里、盖满八成全屏）。
     *
     * 和 {@link #contentReplaced} 的区别：那个是给 Instagram / YouTube 的「带输入框的评论页」
     * 用的；这条是给「内容已经铺到底栏下面」的宿主补的 —— 那种状态下底栏那一带没法判，
     * 只能从内容区看：菜单、别人主页这种整页换上来时，内容区四个高度点摸到的都是同一个
     * 新层，而且它盖满八成全屏。
     *
     * 只在抖音 / 快手开（它们的二级页本来就不带底栏，收掉是对的）。要求连续三轮，
     * 转场动画那一两帧不算。
     */
    private static boolean contentPageSwapped(View decor, Holder h, String pkg) {
        if (!(decor instanceof ViewGroup) || h == null || h.content == null) return false;
        // 拼多多：这条判据在「点我领券」那页会反复成立（内容层成批换实例 + 页里有预览视频），
        // 收起来又被自愈放回，看着就是「一直闪」。它的二级页都是新 Activity，走那条就行。
        if (Hosts.noContentSwap(pkg)) {
            h.pageSwapHits = 0;
            return false;
        }
        // 0.1.50（抖音 / 快手）：这一条在视频流宿主上**永远是误报**。
        //
        // 日志现场：首页往下滑一格、「内容区换成了新的一页（ConstraintLayout 4/4）」就成立一次，
        // 收起 → 1.6 秒自愈放回 → 再收起，最后把「显隐在抖」那把锁也点了 —— 于是用户从消息页
        // 点进聊天时，输入框都出来了 Dock 还压在下面不收。
        // 这两家的信息流每一屏都是一个新的整屏容器，指纹天然一直在变，判据没有意义。
        // 它们真正的「不是主界面」信号很明确：聊天输入框、左侧菜单、整页盖住底栏，
        // 全部由 hostShowsDock 里那几条硬判据负责。
        if (Hosts.isVideoHost(pkg)) {
            h.pageSwapHits = 0;
            return false;
        }
        // 基线还没量到（刚挂上、底栏还没布局完）：这时候整棵树对谁来说都是「新的」，
        // 判下去就必然是「换了一页」。抖音日志开头那一串「收起 → 恢复」就是它。
        if (!h.baselineReady) return false;
        // 预热期（刚挂上那 2.5 秒）不判：这段时间首页的内容层正被补进基线，
        // 判下去必然是「换了一页」——日志里抖音挂上三轮就收起、再也不回来就是这么来的。
        if (h.baselineWarmUntil != 0L
                && SystemClock.uptimeMillis() < h.baselineWarmUntil) {
            h.pageSwapHits = 0;
            return false;
        }
        // 用户刚点过玻璃上的格子：这一下必然换出一个新的页实例，那不是「压上来一整页」。
        // 不排除的话，抖音 / YouTube 每切一个 tab 都会被判成换页，Dock 收一下又出来 ——
        // 日志里那一串「内容区换成了新的一页 / 恢复显示」就是它。
        if (SystemClock.uptimeMillis() < h.tabSwitchUntil) {
            h.pageSwapHits = 0;
            return false;
        }
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            float[] ys = { 0.18f, 0.42f, 0.66f, 0.88f };
            int hits = 0;
            String name = "";
            for (int i = 0; i < ys.length; i++) {
                View hit = topAt(decor, Math.max(1, (int) (sw * 0.5f)),
                        Math.max(1, (int) (sh * ys[i])), h);
                if (hit == null) continue;
                if (h.bar != null && inside(hit, h.bar)) continue;
                View page = pageInContent(hit, h);
                if (page == null) continue;
                // 分页容器里的页面是宿主自己的 tab 页（抖音首页 / 朋友、YouTube 各个 tab）：
                // 换 tab 会换实例，但那不是「压上来一整页」，不能收 Dock。
                // 分页容器里的页面一般是宿主自己的 tab 页（换 tab 会换实例，不能当换页）。
                // 但 YouTube / Instagram 把「别人主页 / 详情」也塞进同一个分页容器里，
                // 一律跳过就永远认不出来 —— 这两家放行，靠「底栏选中态刚变过」挡误判。
                if (insidePager(page, h) && !Hosts.pagedPushCounts(pkg)) continue;
                if (inBaseline(h, page)) continue;
                // 这一页就是「Dock 正常显示时的那个页面」（首页 / 当前 tab 页）：
                // 不是压上来的新页。YouTube 从 Shorts 回首页、Instagram 从别人主页返回
                // 都靠这一条认出来 —— 以前没有它，判据一成立就再也不放回来。
                if (h.goodPageKey != null && h.goodPageKey.equals(pageKey(page))) continue;
                // 播放器 / 进度条 / 视频表面不是「新的一页」。
                // YouTube 日志里那条「Dock 收起（内容区换成了新的一页（InlineTimeBarWrapper 4/4））」
                // 就是把它当成了换页：收起 → 1.6 秒后自愈放回 → 再收起，
                // 用户看到的是「YouTube 时不时自己收一下 / 又自己出来」。
                if (isPlayerLayer(page)) continue;
                if (FanqieSelfMask.masked(page)) continue;
                if (FanqieSelfMask.effectiveAlpha(page) < 0.5f) continue;
                Rect r = rectIn(page, decor);
                if (r.width() < sw * 0.86f || r.height() < sh * 0.86f) continue;
                hits++;
                if (name.isEmpty()) name = page.getClass().getSimpleName();
            }
            if (hits >= 4) {
                if (++h.pageSwapHits >= 4) {
                    h.lastWhy = "内容区换成了新的一页（" + name + " " + hits + "/4）";
                    return true;
                }
                return false;
            }
            h.pageSwapHits = 0;
        } catch (Throwable t) {
            h.pageSwapHits = 0;
        }
        return false;
    }

    /**
     * 这一层是播放器 / 进度条 / 视频表面（不是「一整页内容」）。
     *
     * 这类层在 YouTube（InlineTimeBarWrapper）、拼多多（多多视频）里都盖满整屏，
     * 拿去当「内容区换成了新的一页」就会把 Dock 收掉 —— 但它们只是画面本身。
     */
    private static boolean isPlayerLayer(View v) {
        if (v == null) return false;
        if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) {
            return true;
        }
        try {
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            return cn.contains("timebar") || cn.contains("player") || cn.contains("videoview")
                    || cn.contains("surface") || cn.contains("inline");
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 这一层是不是挂在分页容器（ViewPager / ViewPager2）里。
     *
     * 宿主自己的 tab 页都长在分页容器里：切 tab 会换一个新的页面实例，几何上看
     * 「一整页新的、盖满屏」——和「点开别人主页」长得一模一样。区别只有这一条：
     * 别人主页是压在内容区上面的新层，tab 页在分页容器里。
     */
    private static boolean insidePager(View page, Holder h) {
        View cur = page;
        int guard = 0;
        while (cur != null && guard++ < 10) {
            if (h != null && h.content != null && cur == h.content) return false;
            String cn = cur.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn.contains("viewpager") || cn.contains("pagerlayout")) return true;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    /**
     * 顶部有没有「二级页」的标记：返回键 / 订阅 / 作品。
     *
     * 只给 YouTube / 抖音 / 快手用（{@link Hosts#backMeansPushed}）。这三家的二级页
     * （别人主页、频道页）都是「底栏原地不动、上面整页换掉」，几何判据全判「该显示」；
     * 而内容层又常常塞在分页容器里，换页判据会被「分页容器里的 tab 页」这条挡掉。
     *
     * 只认三种标记，都要求出现在屏幕上半部分，连续两轮才算：
     *   · 返回键：contentDescription 含「返回 / back / 向上」，而且落在左上角；
     *   · YouTube：文字是「订阅 / 已订阅 / Subscribe」；
     *   · 抖音 / 快手：文字是「作品 / 私密」（个人主页的标签）。
     * 首页信息流里没有这几种东西，所以不会误收。
     */
    private static boolean pushedPageOpen(View decor, Holder h, String pkg) {
        if (!(decor instanceof ViewGroup) || h == null) return false;
        long now = SystemClock.uptimeMillis();
        if (!h.baselineReady
                || (h.baselineWarmUntil != 0L && now < h.baselineWarmUntil)
                || now < h.tabSwitchUntil) {
            h.pushedHits = 0;
            h.pushedHeld = false;
            return false;
        }
        // 全树扫一遍不便宜，隔一轮扫一次，中间那轮沿用上次结果。
        if (h.tick % 2 != 0) return h.pushedHeld;
        boolean found = false;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return h.pushedHeld;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 900;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (h.bar != null && inside(v, h.bar)) continue;
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                if (FanqieSelfMask.masked(v) || FanqieSelfMask.effectiveAlpha(v) < 0.5f) continue;
                Rect r = rectIn(v, decor);
                if (r.width() <= 0 || r.height() <= 0) continue;
                // ① 左上角的返回键
                CharSequence cd = v.getContentDescription();
                if (!TextUtils.isEmpty(cd)) {
                    String c = cd.toString().toLowerCase(Locale.ROOT);
                    if ((c.contains("返回") || c.contains("back") || c.contains("向上")
                            || c.contains("up"))
                            && r.left < sw * 0.25f && r.top < sh * 0.14f
                            && v.isClickable()) {
                        found = true;
                        break;
                    }
                }
                // ② 二级页专有的文字
                // YouTube 只认①（左上角返回键）：Shorts 流里每条视频右下角都有「订阅」、
                // 首页卡片里也有，以前拿「订阅」当二级页标记，一滑到那种卡片就收起并保持
                // 25 秒 —— 用户看到的就是「Dock 偶尔会消失」。
                if (!Hosts.slowPushConfirm(pkg) && v instanceof TextView) {
                    String t = textOf(v);
                    if (t.length() > 0 && t.length() <= 8 && r.top < sh * 0.45f) {
                        // 0.2.3：这里原来还有一条「YouTube 认订阅」的分支，永远进不去
                        // （外层已经排除了 slowPushConfirm 的宿主）—— 删掉，别留着误导人。
                        boolean hit = t.equals("作品") || t.equals("私密");
                        if (hit && !scrollable(v)) {
                            found = true;
                            break;
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
            found = false;
        }
        boolean yt = Hosts.slowPushConfirm(pkg);
        if (found) {
            h.pushedMiss = 0;
            // YouTube 多要一轮（3 次扫描 ≈ 600ms）：Shorts 播放器、全屏页的左上角返回键
            // 会短暂出现一下就消失，一命中就按 25 秒收起，用户看到的就是「偶尔消失」。
            if (++h.pushedHits >= (yt ? 3 : 2)) {
                h.pushedHeld = true;
                // 留一段保持：个人主页一往下滑，「作品」就滚出屏幕了 ——
                // 那时候不能立刻把 Dock 放回来（人还在别人主页上）。
                // YouTube 只认左上角返回键（它一直挂着、滚动也不影响），所以不用留这么久。
                h.pushedKeepUntil = now + (yt ? 5000L : 25000L);
            }
        } else {
            h.pushedHits = 0;
            if (yt) h.pushedMiss++;
            // 只有「内容区已经是那个正常页（首页 / 当前 tab）」才提前放回来；
            // 否则等保持时间到再放 —— 宁可晚一点，也不许在二级页上闪出来。
            if (!h.pushedHeld || now >= h.pushedKeepUntil || goodPageNow(decor, h)
                    || (yt && h.pushedMiss >= 2)) {
                h.pushedHeld = false;
            }
        }
        return h.pushedHeld;
    }

    /** 内容区现在这一页是不是「Dock 正常显示时的那一页」（首页 / 当前 tab）。 */
    private static boolean goodPageNow(View decor, Holder h) {
        if (h == null || h.content == null || h.goodPageKey == null) return false;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            View hit = topAt(decor, Math.max(1, sw / 2), Math.max(1, (int) (sh * 0.42f)), h);
            View page = pageInContent(hit, h);
            return page != null && h.goodPageKey.equals(pageKey(page));
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 屏幕下半部分有没有「从下面升上来的一整块面板」（底部弹层 / 更多菜单 / 选项面板）。
     *
     * 用户报的是 Instagram Reels 右下角那两条杠（更多）点了 Dock 不收；同类还有 IG 的
     * 选项面板、某些宿主的「发送到」面板。这些面板有三个共同点，正好可以和别的东西区分开：
     *   1. 整屏宽（≥85%），从下半屏某处开始一直铺到屏幕底；
     *   2. 高度至少占屏幕四分之一 —— 小圆点、toast、输入法提示条都不够；
     *   3. 不在基线里（装上那一刻首页本来没有这一层），而且它自己会画东西（有底色或文字）。
     *
     * 只在「整页换掉就收起」的那两个内容型宿主（IG / YT）上开：电商宿主的二级页
     * 常常也带一个底部浮条，收掉反而像模块失效。
     */
    private static boolean bottomSheetOpen(View decor, Holder h, String pkg) {
        if (h == null) return false;
        long now = SystemClock.uptimeMillis();
        // 粘滞：面板已经认到过，接下来 2 秒里就算这一帧没扫到（滑动导致节点换掉 /
        // 扫描落在两帧之间），也照样按「开着」处理 —— 用户翻一下分享界面 Dock 就不许弹回来。
        if (h.sheetHoldUntil > now) return true;
        if (decor == null) return false;
        if (!h.baselineReady) {
            h.bottomSheetHits = 0;
            return false;
        }
        // 全树扫一遍不便宜（IG 的视图树几千个节点），而弹层不会 200ms 内出现又消失：
        // 隔一轮扫一次，中间那轮沿用上次结果。
        if (h.tick % 2 != 0) return h.bottomSheetHeld;
        boolean loose = Hosts.sheetsHide(pkg);
        boolean found = false;
        String name = "";
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return h.bottomSheetHeld;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(decor);
            int budget = 1100;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (h.bar != null && inside(v, h.bar)) continue;
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                if (FanqieSelfMask.masked(v) || FanqieSelfMask.effectiveAlpha(v) < 0.5f) continue;
                // 滚动容器本身不能当「弹层」—— 信息流列表也是滚动的。
                // 但 Instagram 的分享 / 评论面板、抖音的评论面板，面板内容就是一个
                // RecyclerView：以前把「在滚动容器里」整条跳过，滑动一下扫描就什么都
                // 摸不到，Dock 立刻弹回来。这几家放行，下面还有尺寸 / 位置几道闸。
                if (scrollable(v) && !loose) continue;
                if (insideScrolling(v) && !loose) continue;
                if (looksLikeContentWidget(v) && !scrollable(v)) continue;
                // Instagram 的分享 / 转发面板挂在一个常驻的底部容器里：容器在基线里，
                // 以前一律跳过，于是点转发 Dock 不收。带下半屏输入框的照样算弹层。
                if (inBaseline(h, v) && !hasLowerEdit(v, h)) continue;
                Rect r = rectIn(v, decor);
                if (r.width() < sw * 0.85f) continue;
                // 小红书 / IG 的「更多」面板只有四五条选项，高度不到屏幕四分之一，
                // 以前被 0.25 这道线整条过滤掉 —— 用户点的就是 Reels 上那个两条杠按钮。
                float minH = loose ? 0.10f : 0.25f;
                float maxH = loose ? 0.86f : 0.85f;
                if (r.height() < sh * minH) continue;
                if (r.height() > sh * maxH) continue;      // 整页换掉的由别的判据管
                if (r.top < sh * 0.22f) continue;          // 必须是从下半屏开始的
                if (r.bottom < sh * 0.86f) continue;       // 必须铺到接近屏幕底
                if (!paintsSomething(v)) continue;
                found = true;
                name = v.getClass().getSimpleName();
                break;
            }
        } catch (Throwable ignored) {
            found = false;
        }
        if (found) {
            h.lastSheetName = name;
            if (++h.bottomSheetHits >= 2) {
                h.bottomSheetHeld = true;
                h.sheetHoldUntil = now + 2000L;
            }
        } else {
            h.bottomSheetHits = 0;
            h.lastSheetName = "";
            h.bottomSheetHeld = false;
        }
        return h.bottomSheetHeld;
    }

    /**
     * 左侧抽屉 / 侧栏是不是开着。
     *
     * 判法完全不认类名（各家都叫不一样的名字，还经常混淆）：
     *   底栏中点现在最上层的那一层，顺着它往上找一块「像侧栏的」容器 ——
     *   贴着屏幕左边、宽超过半屏但没铺满整屏、高过屏幕六成、而且盖住了底栏那一条。
     * 普通页面内容不会同时满足这四条（要么整屏铺满，要么不盖底栏），所以不会误收。
     */
    private static boolean leftSheetOpen(View decor, Holder h) {
        // 先按原来的 22% 探针判（真机已验证的那条），判否再探 8%：
        // 抽屉滑入动画早期右缘先过 8% 处（宽 1001px 的抽屉约滑入一成），
        // 等它盖到 22% 已经滑了近三成。早探针的其余判据一条不放宽，
        // 盖在 8% 处的那层仍须宽过半屏、高过六成、盖住底栏才算抽屉。
        return leftSheetOpenAt(decor, h, 0.22f) || leftSheetOpenAt(decor, h, 0.08f);
    }

    private static boolean leftSheetOpenAt(View decor, Holder h, float probeFrac) {
        if (!(decor instanceof ViewGroup) || h == null || h.bar == null) return false;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            Rect br = rectIn(h.bar, decor);
            if (br.width() <= 0) return false;
            // 0.1.57（用户第 6 条：小红书「我」里点左上角菜单，Dock 没收）：
            // 这家的底栏被我们归零了 —— 高度 0，量出来的矩形就贴在屏幕最上面，
            // 于是「抽屉有没有盖住底栏那条」永远判不成立，抽屉开了 Dock 也不收。
            // 归零前记下的底边还在，用它把底栏原来的位置还原出来再判。
            if (br.height() <= 0 && h.barZeroBottom != Integer.MIN_VALUE && h.barOrigH > 0) {
                int[] rl = new int[2];
                try {
                    decor.getLocationInWindow(rl);
                } catch (Throwable ignored) {
                }
                int top = h.barZeroBottom - h.barOrigH - rl[1];
                br = new Rect(br.left, top, br.right, top + h.barOrigH);
            }
            if (br.height() <= 0) return false;

            View hit = topAt(decor, Math.max(1, (int) (sw * probeFrac)), br.centerY(), h);
            if (hit == null) return false;
            if (inside(hit, h.bar)) return false;
            try {
                if (h.layer != null && inside(hit, h.layer.view())) return false;
                if (h.shield != null && inside(hit, h.shield)) return false;
            } catch (Throwable ignored) {
            }

            View layer = hit;
            for (int i = 0; i < 7; i++) {
                ViewParent p = layer.getParent();
                if (!(p instanceof View) || p == decor) break;
                View cand = (View) p;
                Rect r = rectIn(cand, decor);
                if (r.height() >= sh * 0.62f && r.width() >= sw * 0.5f
                        && r.width() <= sw * 0.98f) {
                    layer = cand;
                } else {
                    break;
                }
            }
            Rect r = rectIn(layer, decor);
            boolean leftAligned = r.left <= sw * 0.08f;
            boolean big = r.width() >= sw * 0.5f && r.height() >= sh * 0.62f;
            // 多数宿主（小红书 / 闲鱼 / 贴吧）的抽屉只占左侧大半个屏。抖音的侧边菜单
            // 是「整宽抽屉 + 一层压暗」，宽度顶到 100% —— 只认 <97% 的话它永远认不出来。
            // 这里补一条：整宽也算抽屉，但要求它是挂在窗口（decor）下的一层覆盖层，
            // 而不是内容区里的一页，避免把普通页面当抽屉收掉。
            boolean windowOverlay = false;
            {
                View c = layer;
                int g = 0;
                while (c != null && g++ < 12) {
                    if (h.content != null && c == h.content) break;
                    if (c.getParent() == decor) {
                        windowOverlay = true;
                        break;
                    }
                    ViewParent pp = c.getParent();
                    c = pp instanceof View ? (View) pp : null;
                }
            }
            boolean notFullPage = r.right <= sw * 0.97f || windowOverlay;
            // 整宽的那种必须是「真的有菜单」的一层：≥3 个可点的行。
            //
            // 淘宝日志里那一串「左侧抽屉盖住底栏（Canvas 1280x2707）」就是误报：
            // 那是一个整屏的自绘 Canvas（页面底图），它整宽、盖住底栏、挂在窗口下，
            // 于是每次刷新都被当成抽屉 —— Dock 反复被收起，购物车那一页连背景都采不到。
            // 真正的整宽抽屉（抖音侧边菜单）里面一定是一排可点的菜单项。
            boolean menuLike = !windowOverlay || countClickables(layer, 6) >= 3;
            boolean coversBar = r.top <= br.top && r.bottom >= br.bottom - dp(layer, 8);
            if (leftAligned && big && notFullPage && menuLike && coversBar
                    && FanqieSelfMask.effectiveAlpha(layer) > 0.3f) {
                Glass.log("Dock:左侧抽屉盖住底栏（" + layer.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height() + "）");
                return true;
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-sheet", "左侧抽屉判定出错 " + t);
        }
        return false;
    }

    /** 这一层子树里有多少个「可点的行」（认抽屉用：真抽屉是一排菜单项）。 */
    private static int countClickables(View v, int limit) {
        if (v == null) return 0;
        int n = 0;
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(v);
            int budget = 300;
            while (!q.isEmpty() && budget-- > 0) {
                View cur = q.poll();
                if (cur == null) continue;
                if (cur != v && cur.isClickable() && cur.getWidth() > 0) {
                    if (++n >= limit) return n;
                }
                if (cur instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) cur;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return n;
    }

    /**
     * 内容区里有没有一个「在屏幕下半部分」的输入框。
     *
     * 这是给「整页换掉」那条判据配的限定条件：Instagram 的评论页、转发页都是整页新层，
     * 但 Reels 本身也是整页 —— 只看几何会把 Reels 一起收掉（用户明确要 Reels 里 Dock 在）。
     * 评论 / 转发一定带输入框，Reels 没有，用它区分最省事。
     */
    private static boolean hasLowerEdit(View decor, Holder h) {
        if (decor == null) return false;
        try {
            int sh = decor.getHeight();
            if (sh <= 0) return false;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(decor);
            int budget = 900;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (h != null && (v == h.layer.view() || v == h.shield)) continue;
                if (v instanceof EditText) {
                    Rect r = rectIn(v, decor);
                    if (r.height() > 0 && r.centerY() > sh * 0.5f) return true;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 屏幕上是不是盖着一个「转发 / 分享」面板。
     *
     * 用户报：Instagram 首页点帖子的转发、Reels 里点转发，Dock 都没收起来（还有一个
     * 不认识的按钮点了也不收）。这些面板和评论页不一样 —— 里面没有输入框，所以以前
     * 那条「有下半屏输入框才算换页」永远不成立。
     *
     * 这里换一条判据：屏幕下半部分出现「分享到 / 转发 / 发送给 / 复制链接」这类文字，
     * 而且它所在的那一层是整屏宽、够高的一页（不是列表里的一条内容）。
     * 两轮（≈400ms）确认，避免信息流里正好划过一条带这几个字的帖子就误收。
     */
    private static boolean hasShareSheet(View decor, Holder h) {
        if (decor == null) return false;
        long now = SystemClock.uptimeMillis();
        // 认到过就粘 2 秒：Instagram 的分享面板一翻动，里面那一层就换节点，
        // 扫描落空的那一轮不许把 Dock 弹回来（用户报的就是「翻动分享界面 Dock 又出现」）。
        if (h != null && h.sheetHoldUntil > now) return true;
        boolean found = false;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(decor);
            int budget = 1200;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (h != null) {
                    if (v == h.shield) continue;
                    try {
                        if (h.layer != null && v == h.layer.view()) continue;
                    } catch (Throwable ignored) {
                    }
                }
                // 注意：不再跳过「内容区里面」的层。
                // Instagram 的分享面板就是换在内容容器里的新一页，以前整块跳过，
                // 所以点分享永远认不到（用户报的「两个界面点分享都不收」）。
                // 为了不把帖子正文里的「分享」两个字认成面板，内容区里的命中额外要求
                // 那一层是从屏幕下半部开始的一整块（inBigSheet 的 requireLower）。
                final boolean inContent = h != null && h.content != null && inside(v, h.content);
                if (v instanceof TextView) {
                    CharSequence cs = ((TextView) v).getText();
                    String t = cs == null ? "" : cs.toString();
                    if (t.length() > 0 && t.length() < 24
                            && (t.contains("分享到") || t.contains("分享给")
                            || t.contains("转发到") || t.contains("发送给")
                            || t.contains("发送至") || t.contains("复制链接")
                            || t.equals("分享") || t.equals("转发"))) {
                        Rect r = rectIn(v, decor);
                        if (r.height() > 0 && r.centerY() > sh * 0.35f
                                && inBigSheet(v, h, decor, sw, sh, inContent)) {
                            found = true;
                            break;
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
            found = false;
        }
        if (h == null) return false;
        if (found) {
            if (++h.sheetHits >= 2) {
                h.sheetHoldUntil = SystemClock.uptimeMillis() + 2000L;
                return true;
            }
        } else {
            h.sheetHits = 0;
        }
        return false;
    }

    /** 这枚文字上面是不是压着「一整页」面板（整屏宽、至少占屏幕三分之一高）。 */
    private static boolean inBigSheet(View v, Holder h, View decor, int sw, int sh,
                                      boolean requireLower) {
        View cur = v;
        int guard = 0;
        while (cur != null && cur != decor && guard++ < 12) {
            Rect r = rectIn(cur, decor);
            if (r.width() >= sw * 0.85f && r.height() >= sh * 0.3f
                    && (!requireLower || r.top >= sh * 0.3f)
                    && !scrollable(cur) && !insideScrolling(cur)) return true;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    /**
     * 内容区是不是「整页换掉了」。
     *
     * Instagram 点评论、点转发，YouTube 点开 Shorts / 播放页，都是这种：
     * 底栏节点还在原位、底栏那一带也没被盖住（所以几何判据全判"该显示"），
     * 但用户看到的是一整页新内容，Dock 挂在上面就是挡路。
     *
     * 只在内容区靠下的两条横线上采样：真正的整页（评论区 / 播放器）一定盖到这里，
     * 而列表滚动、下拉刷新这些只是同一个列表层在动，不会冒出新层。
     * 首页本来就有的那几层在基线里，不算。
     */
    private static boolean contentReplaced(View decor, Holder h) {
        if (decor == null || h == null || h.content == null || !h.baselineReady) {
            if (h != null) h.pageHits = 0;
            return false;
        }
        try {
            int sw = decor.getWidth();
            if (sw <= 0) return false;
            Rect cr = rectIn(h.content, decor);
            if (cr.width() <= 0 || cr.height() <= 0) return false;
            int[] ys = {
                    cr.top + (int) (cr.height() * 0.72f),
                    cr.top + (int) (cr.height() * 0.90f) };
            int hits = 0;
            for (int i = 0; i < ys.length; i++) {
                View hit = topAt(decor, cr.centerX(), ys[i], h);
                if (hit == null || inside(hit, h.bar)) continue;
                View page = pageInContent(hit, h);
                if (page == null || FanqieSelfMask.masked(page)) continue;
                // Instagram 的评论 / 转发是「常驻的底部 sheet 容器」：装上那一刻它就在树里，
                // 于是进了基线、当年被判成"不是新出现的一页"，点开评论永远不收。
                // 现在只要这一层真的带一个下半屏输入框（评论框），即使它在基线里也算换页。
                if (inBaseline(h, page) && !hasLowerEdit(page, h)) continue;
                if (FanqieSelfMask.effectiveAlpha(page) < 0.5f) continue;
                if (!paintsSomething(page)) continue;
                Rect r = rectIn(page, decor);
                if (r.width() < sw * 0.8f || r.height() < cr.height() * 0.55f) continue;
                hits++;
            }
            if (hits < 2) {
                h.pageHits = 0;
                return false;
            }
            // 连着两轮（≈400ms）才认，转场那一下不算。
            if (++h.pageHits < 2) return false;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 底栏那一条是不是被一整页盖住了（不认类名、不看基线）。
     *
     * 和 QQ 那套的区别：这里**不排除基线层**。因为正常带底栏的页面上，底栏永远是
     * 那一条最上面的东西，一个采样点都盖不到；只有真的换成了整屏内容（Shorts、播放器、
     * 全屏图片）才会盖到，而且盖它的那一层一定是整屏。所以基线在这里反而是干扰项。
     */
    private static boolean barCoveredByFullPage(View decor, Holder h) {        if (decor == null || h == null || h.bar == null ) {
            if (h != null) h.coverStreak = 0;
            return false;
        }
        // 底栏让位 / 内容铺到底栏下面之后，这一带上摸到的「整页内容」是正常的，
        // 拿它判「底栏被盖住」会永远成立（拼多多的 SwipeLayerParent 就是这么误判的）。
        if (h.barCollapsed || h.contentPulled) { h.coverStreak = 0; return false; }
        // 基线还没量到（底栏没布局完）就不判：这一条能成立的前提是「知道首页本来长什么样」，
        // 拿一份空基线去判，首页自带的常驻层全都会被当成整屏页面压上来。
        if (!h.baselineReady) return false;
        try {
            Rect br = rectIn(h.bar, decor);
            if (br.width() <= 0 || br.height() <= 0) return false;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            int y = br.centerY();
            float[] ratios = { 0.08f, 0.30f, 0.50f, 0.70f, 0.92f };
            int hits = 0;
            String name = "";
            for (int i = 0; i < ratios.length; i++) {
                int x = br.left + (int) (br.width() * ratios[i]);
                View hit = topAt(decor, x, y, h);
                if (hit == null || inside(hit, h.bar)) continue;
                // 这一点上最上面那一层如果什么都不画（透明的整屏容器 / 手势层），
                // 它挡在底栏前面也遮不住任何东西。拼多多的 SwipeLayerParent 就是这种：
                // 整屏、alpha 1、没有背景，旧判据按「子树里能画东西」判，它子树里是整个
                // App 的界面，当然"画了东西" —— 于是 5/5 命中，Dock 反复被收起来。
                if (!drawsAtPoint(hit)) continue;
                View page = pageLayerFrom(hit, h);
                if (page == null || FanqieSelfMask.masked(page)) continue;
                // 首页本来就有的那一层（装上那一刻就压在底栏这一带的最上面）不算遮挡。
                // YouTube / Instagram 都是这种结构：一整层 FrameLayout 包着内容，底栏
                // 只是它下面的一个兄弟 —— 以前不排除基线，Dock 挂上 400ms 就被判「被
                // 整屏页面盖住」收掉，用户看到的就是「这版直接没有 Dock」。
                if (inBaseline(h, page)) continue;
                if (FanqieSelfMask.effectiveAlpha(page) < 0.5f) continue;
                // 光「是一整页」还不够：YouTube / Instagram 首页上面本来就垫着一层透明的
                // FrameLayout（整屏大、但不画东西），按位置算它「盖住了底栏」，
                // 可实际上底栏和它的图标清清楚楚在那儿 —— 这一层不算遮挡。
                // 真正的全屏内容（Shorts 播放器、全屏图片）一定有视频画面或实底。
                if (!paintsSomething(page)) continue;
                Rect r = rectIn(page, decor);
                if (r.width() < sw * 0.5f || r.height() < sh * 0.7f) continue;
                hits++;
                if (name.isEmpty()) name = page.getClass().getSimpleName();
            }
            if (hits < 4) {
                h.coverStreak = 0;
                return false;
            }
            // 连续两轮（≈400ms）才认：转场那一下子不算。
            if (++h.coverStreak < 2) return false;
            h.lastWhy = "底栏被整屏页面盖住（" + name + " " + hits + "/5）";
            h.hardHide = true;
            h.deepHide = true;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 这一层（或它的子树里）真的画了东西吗：视频画面，或者一块实底。
     *
     * 只看「这块地方最上面是谁」会被透明的容器骗 —— 它是整屏的，但什么都没画。
     * 真盖住一页的东西一定满足其一：有 SurfaceView / TextureView（视频），
     * 或者自己/子树上有一层不透明底色的 View。预算给得很小，只看前 200 个节点。
     */
    private static boolean paintsSomething(View v) {
        if (v == null) return false;
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(v);
        int budget = 200;
        while (!q.isEmpty() && budget-- > 0) {
            View cur = q.poll();
            if (cur == null) continue;
            if (cur instanceof android.view.SurfaceView
                    || cur instanceof android.view.TextureView) {
                return true;
            }
            if (opaqueBackground(cur)) return true;
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static boolean opaqueBackground(View v) {
        try {
            android.graphics.drawable.Drawable d = v.getBackground();
            if (d == null) d = v.getForeground();
            if (d == null) return false;
            if (d instanceof android.graphics.drawable.ColorDrawable) {
                int c = ((android.graphics.drawable.ColorDrawable) d).getColor();
                return android.graphics.Color.alpha(c) >= 200;
            }
            // 渐变 / 形状 / 图片这些多半是实底或半透明底，算它画了东西。
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 底栏本身还在不在、位置对不对（和页面无关的"硬件判据"）。 */
    private static boolean barGeometryOk(Activity act, Holder h) {
        ViewGroup bar = h.bar;
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        Rect r = decor == null ? windowRectOf(bar) : rectIn(bar, decor);
        if (h.barCollapsed || h.barZeroed) {
            // 让位 / 高度归零之后底栏高度是 0，「没尺寸」是正常的：按原高度往上还原这一带。
            // 0.1.51：barZeroed 也要认 —— 否则四家（闲鱼 / 小红书 / 番茄 / 阿里云盘）
            // 在显隐新判据里会被当成「原生底栏不在原位」，Dock 永远不显示。
            r.top = r.bottom - Math.max(1, h.barOrigH);
        }
        if ((r.width() <= 0 || r.height() <= 0) && h.barOrigH > 0) {
            // 宿主换页 / 让位途中会短暂把底栏高度设成 0（日志里那条
            // 「Dock 收起（底栏没有尺寸）」→ 两秒后又「恢复显示」的来回，就是它）。
            // 只要这一颗底栏以前量到过尺寸、现在还在原位，就按原高度还原这一带，
            // 不判"没尺寸"—— Dock 不该因为这个消失。
            if (r.width() <= 0) {
                int w = decor == null ? 0 : decor.getWidth();
                r.right = r.left + (w > 0 ? w : 1);
            }
            r.top = r.bottom - Math.max(1, h.barOrigH);
        }
        if (act != null && !Hosts.ignoresBarVisibility(act.getPackageName())
                && !barVisibleLenient(bar)) {
            h.lastWhy = "原生底栏被宿主隐藏";
            return false;
        }
        int sw = decor == null ? 0 : decor.getWidth();
        int sh = decor == null ? 0 : decor.getHeight();
        if (r.width() <= 0 || r.height() <= 0) { h.lastWhy = "底栏没有尺寸"; return false; }
        if (sw > 0 && r.width() < sw * 0.5f) {
            h.lastWhy = "底栏宽度异常 " + r.width() + "/" + sw;
            return false;
        }
        if (sh > 0 && r.bottom < sh * 0.55f) { h.lastWhy = "底栏不在屏幕下方 " + r; return false; }
        return true;
    }

    /**
     * 同一个 App 的、另一个页面正压在上面（不是桌面 / 最近任务）。
     *
     * 淘宝的「视频」tab、部分宿主的全屏播放页都是「另开一页把主界面 pause 掉」，
     * 肉眼上就是换页了；这时 Dock 必须跟着收。回桌面时最上面是 launcher，
     * 那属于「切到后台」，不能收（最近任务卡片截的是当前帧）。
     */
    private static boolean sameAppPageInFront(Activity act) {
        try {
            if (act == null || act.isFinishing() || act.isDestroyed()) return false;
            Activity top = FanqieEntry.topActivity();
            if (top == null || top == act) return false;
            if (top.isFinishing() || top.isDestroyed()) return false;
            String mine = act.getPackageName();
            String other = top.getPackageName();
            return mine != null && mine.equals(other);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 宿主重新回到前台（拿到焦点、还是当前页面）：用来解掉可能卡住的暂停标记。 */
    private static boolean hostBackInFront(Activity act, Holder h) {
        try {
            if (act.isFinishing() || act.isDestroyed()) return false;
            if (!act.hasWindowFocus()) return false;
            if (h.layer == null) return false;
            View v = h.layer.view();
            if (v.getWindowVisibility() != View.VISIBLE) return false;
            // 这个进程里只有当前宿主自己会 attach，所以只要窗口可见、拿到焦点就算回到前台。
            return act.hasWindowFocus() && !act.isFinishing() && !act.isDestroyed();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 通用宿主的「底栏还在不在」：只看 visibility，不看 alpha。
     *
     * 为什么不能用 visibleChain：它把「链路上任何一层 alpha ≤ 0.02」也算成宿主把底栏藏了。
     * 可这七八家宿主的底栏外面常套着一层会被宿主自己淡出淡入的容器（淘宝的 TabHost
     * 外层、闲鱼的消息页、贴吧的首页），只要那一层在动画里或换页瞬间被压成 0，
     * 这条判据就一直成立 —— 日志里「Dock 收起（原生底栏被宿主隐藏）」把 Dock 按死，
     * 用户看到的就是"淘宝 / 闲鱼 / 贴吧根本没有 dock"。
     * 而且我们自己也会把底栏和伴生层压掉，用 alpha 判等于自己把自己判死。
     * 现在只认 visibility（宿主真的 setVisibility(GONE/INVISIBLE) 才算藏了）。
     */
    private static boolean barVisibleLenient(View bar) {
        try {
            if (bar == null) return false;
            View cur = bar;
            int guard = 0;
            while (cur != null && guard++ < 40) {
                if (cur.getVisibility() != View.VISIBLE) return false;
                ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    /** 这个 View 到根，整条链上都是可见的（本模块自己压的 alpha 不算，那不代表宿主的意图）。 */
    private static boolean visibleChain(View v) {
        try {
            View cur = v;
            int guard = 0;
            while (cur != null && guard++ < 40) {
                if (cur.getVisibility() != View.VISIBLE) return false;
                // 我们自己压成 0 的节点用原值判；但如果压之前它本来就是透明的，
                // 那就不是"宿主藏起来了"，不能拿它当收起 Dock 的理由（否则永久出不来）。
                if (FanqieSelfMask.effectiveAlpha(cur) <= 0.02f
                        && !FanqieSelfMask.originallyInvisible(cur)
                        && !FanqieSelfMask.masked(cur)) {
                    // 只有「宿主自己」把它压掉的才算隐藏。我们自己压成 0 的层
                    // （底栏、伴生层、让位后的底栏）如果也当成隐藏，就是自己把自己判死：
                    // 贴吧那种「Dock 装上一秒就收起、再也不出来」就是这么来的。
                    return false;
                }
                ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    /** 量位置用的临时数组：一秒要建十几次，留一份反复用就够了。 */
    private static final ThreadLocal<int[]> LOC_A = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[2];
        }
    };
    private static final ThreadLocal<int[]> LOC_B = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[2];
        }
    };

    /**
     * 0.1.134：内容滚动位置的粗略签名 —— 取子树里第一个可滚动容器的 scrollY，
     * 再叠一层「最上沿子 View 的 top」。变了就说明这一页动了，需要重录背景。
     */
    private static int scrollSig(View v) {
        try {
            View cur = v;
            for (int depth = 0; cur != null && depth < 6; depth++) {
                if (cur instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) cur;
                    int sig = 0;
                    for (int i = 0, n = Math.min(3, g.getChildCount()); i < n; i++) {
                        View c = g.getChildAt(i);
                        if (c != null) sig = sig * 31 + c.getTop();
                    }
                    if (g.getChildCount() > 0) {
                        View first = g.getChildAt(0);
                        if (first != null) sig = sig * 31 + first.getScrollY();
                    }
                    return sig;
                }
                ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static Rect windowRectOf(View v) {
        int[] loc = LOC_A.get();
        try {
            v.getLocationInWindow(loc);
        } catch (Throwable ignored) {
        }
        return new Rect(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
    }

    /** v 的矩形，换算到 root 的坐标系里（判断"是不是同一块地方"必须同一个坐标系）。 */
    private static Rect rectIn(View v, View root) {
        int[] vl = LOC_A.get();
        int[] rl = LOC_B.get();
        try {
            v.getLocationInWindow(vl);
            root.getLocationInWindow(rl);
        } catch (Throwable ignored) {
        }
        return new Rect(vl[0] - rl[0], vl[1] - rl[1],
                vl[0] - rl[0] + v.getWidth(), vl[1] - rl[1] + v.getHeight());
    }

    /** v 是不是 ancestor 本身或者它的子孙。 */
    private static boolean inside(View v, View ancestor) {
        View cur = v;
        int guard = 0;
        while (cur != null && guard++ < 40) {
            if (cur == ancestor) return true;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    /**
     * 这个点上最顶层的 View（本模块自己的玻璃层、挡板跳过）。
     * 只做几何命中：用 SelfMask 记的原 alpha 判可见，不会把我们自己压成 0 的底栏当成不存在。
     */
    private static View topAt(View v, int x, int y, Holder h) {
        if (v == null || v.getVisibility() != View.VISIBLE) return null;
        // 被我们自己压成 0 的那几层（原生底栏 / 伴生层）在"这一层画面上是什么"这个问题里
        // 仍然算存在 —— 视觉上它被玻璃替掉了，但一个不透明的页面压上来时，它依然会被盖住。
        // 这里如果直接按当前 alpha（0）跳过，首页的底栏就永远"没被盖住"，
        // 而安装那一刻的可靠性采样也会整条判死（barCoversSamples 就是这么一直返回 false 的）。
        if (FanqieSelfMask.effectiveAlpha(v) <= 0.02f && !FanqieSelfMask.masked(v)) return null;
        if (h != null) {
            if (v == h.shield) return null;
            try {
                if (h.layer != null && v == h.layer.view()) return null;
            } catch (Throwable ignored) {
            }
        }
        if (!(v instanceof ViewGroup)) {
            return (x >= 0 && y >= 0 && x < v.getWidth() && y < v.getHeight()) ? v : null;
        }
        ViewGroup g = (ViewGroup) v;
        for (int i = g.getChildCount() - 1; i >= 0; i--) {
            View c = g.getChildAt(i);
            if (c == null) continue;
            int lx = x - (c.getLeft() - g.getScrollX() + (int) c.getTranslationX());
            int ly = y - (c.getTop() - g.getScrollY() + (int) c.getTranslationY());
            if (lx < 0 || ly < 0 || lx >= c.getWidth() || ly >= c.getHeight()) continue;
            View r = topAt(c, lx, ly, h);
            if (r != null) return r;
        }
        return g;
    }

    /**
     * 这个点上命中的那一层，实际上画了东西没有。
     *
     * topAt 只有在「这个点上没有任何子 View」时才会返回容器自己，所以一个没有背景、
     * 没有前景的 ViewGroup 被返回，意思是「这一点上它什么都不画」—— 它挡在底栏前面
     * 也遮不住任何东西。拼多多的 SwipeLayerParent（整屏侧滑手势层）、各家的透明触摸层
     * 都是这种：常驻在底栏上面、alpha 还是 1，被判成"有整页压上来"，Dock 就反复收起。
     */
    private static boolean drawsAtPoint(View hit) {
        if (hit == null) return false;
        if (!(hit instanceof ViewGroup)) return true;
        android.graphics.drawable.Drawable bg = hit.getBackground();
        android.graphics.drawable.Drawable fg = hit.getForeground();
        if (bg == null && fg == null) return false;
        if (bg != null && bg instanceof android.graphics.drawable.ColorDrawable) {
            int a = android.graphics.Color.alpha(
                    ((android.graphics.drawable.ColorDrawable) bg).getColor());
            if (a < 40 && (fg == null)) return false;
        }
        return true;
    }

    /** 这一点上最顶层的 View 是不是 target 自己（或它的子）。用来确认某层真的盖在屏幕最上面。 */
    private static boolean coversPoint(View decor, View target, Holder h, int x, int y) {
        View hit = topAt(decor, x, y, h);
        return hit != null && inside(hit, target);
    }

    /**
     * 底栏那一条上横着取五个点，数一数还有几个点最顶层的 View 落在底栏这一支里。
     *
     * 返回 -1 表示底栏还没量出尺寸、这条判据这一轮用不了。
     *
     * 它比「三点可靠性采样」强的地方：
     *   1. 被我们自己压成 0 的原生底栏照样算"这一层还在"（topAt 里按 SelfMask 原值判），
     *      所以不会因为我们自己把它藏了就把判据判死；
     *   2. 只问"这块地方现在是谁的"，不问盖上来的是哪一级、叫什么名字 ——
     *      QQ 的头像侧栏在有的版本是 SettingMe、有的版本是混淆类名、还有的是整页抽屉，
      *      按类名认全会漏，按位置认一个都跑不掉。
     */
    private static int barSpotHits(View decor, Holder h) {
        try {
            ViewGroup bar = h.bar;
            h.spotBig = 0;
            if (bar == null || decor == null) return -1;
            if (bar.getWidth() <= 0 || bar.getHeight() <= 0) return -1;
            if (bar.getWidth() < decor.getWidth() * 0.5f) return -1;
            Rect br = rectIn(bar, decor);
            if (br.width() <= 0 || br.height() <= 0) return -1;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return -1;
            int y = br.centerY();
            float[] ratios = { 0.08f, 0.30f, 0.50f, 0.70f, 0.92f };
            int hits = 0;
            int big = 0;
            String culprit = "";
            for (int i = 0; i < ratios.length; i++) {
                int x = br.left + (int) (br.width() * ratios[i]);
                View hit = topAt(decor, x, y, h);
                if (hit != null && inside(hit, bar)) {
                    hits++;
                    continue;
                }
                // 不是底栏 —— 再确认盖上来的是不是"一整页"，而不是底栏上的一条装饰。
                if (!drawsAtPoint(hit)) continue;
                View page = pageLayerFrom(hit, h);
                if (page == null) continue;
                // 装上那一刻就已经在这里的层（常驻透明装饰 / 触摸层）不算遮挡：
                // 算进去的话这条判据在那一版 QQ 上永远成立，Dock 会永久收着不出来。
                if (inBaseline(h, page)) continue;
                if (FanqieSelfMask.masked(page)) continue;
                if (FanqieSelfMask.effectiveAlpha(page) < 0.3f) continue;
                Rect r = rectIn(page, decor);
                if (r.width() < sw * 0.45f || r.height() < sh * 0.45f) continue;
                big++;
                if (culprit.isEmpty()) culprit = page.getClass().getSimpleName();
            }
            h.spotWhy = culprit;
            h.spotBig = big;
            return hits;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 从命中的 View 往上爬到「这一页」那一层（已经命中过的可以直接走这里，省一次遍历）。 */
    private static View pageLayerFrom(View hit, Holder h) {
        if (hit == null || h == null) return null;
        if (h.bar != null && inside(hit, h.bar)) return null;
        View best = null;
        View cur = hit;
        View root = hit.getRootView();
        int guard = 0;
        while (cur != null && cur != root && guard++ < 40) {
            if (h.bar != null && inside(h.bar, cur)) break;
            // 我们自己压成透明的层不算"这一页"，继续往上爬到真的那一层。
            if (!FanqieSelfMask.masked(cur)) best = cur;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return best;
    }

    /** 内容区三个采样点上有几个被「不是基线」的整页占着。-1 表示量不出来。 */
    private static int contentOverlayHits(View decor, Holder h) {
        if (!(decor instanceof ViewGroup) || h == null || h.content == null) return -1;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return -1;
            float[] ys = { 0.20f, 0.38f, 0.56f };
            int hits = 0;
            String name = "";
            for (int i = 0; i < ys.length; i++) {
                int x = Math.max(1, (int) (sw * 0.45f));
                int y = Math.max(1, (int) (sh * ys[i]));
                View hit = topAt(decor, x, y, h);
                if (hit == null) continue;
                if (h.bar != null && inside(hit, h.bar)) continue;
                View page = pageInContent(hit, h);
                if (page == null) continue;
                if (inBaseline(h, page)) continue;
                if (FanqieSelfMask.masked(page)) continue;
                if (FanqieSelfMask.effectiveAlpha(page) < 0.3f) continue;
                Rect r = rectIn(page, decor);
                if (r.width() < sw * 0.45f || r.height() < sh * 0.45f) continue;
                hits++;
                if (name.isEmpty()) name = page.getClass().getSimpleName();
            }
            if (hits >= 2 && !name.isEmpty()) {
                h.lastWhy = "内容区被整页盖住（" + name + " " + hits + "/3）";
            }
            return hits;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 命中的 View 往上爬到「内容容器下面那一层」：这一层才是"一页"。 */
    private static View pageInContent(View hit, Holder h) {
        if (hit == null || h == null || h.content == null) return null;
        if (hit != h.content && !inside(hit, h.content)) return null;
        View best = null;
        View cur = hit;
        int guard = 0;
        while (cur != null && cur != h.content && guard++ < 40) {
            if (!FanqieSelfMask.masked(cur)) best = cur;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return best;
    }

    /**
     * 记下「首页本来就该有的样子」：底栏那五个采样点最顶层各是谁。
     *
     * QQ 有些版本在底栏上面常驻一层透明装饰（触摸层、浮层、无障碍层），几何判据会把它
     * 当成「有页面盖住底栏」，Dock 收起来之后再也放不出来 —— 用户看到的就是「Dock 直接没了」。
     * 装上这一刻已经存在的层记成基线；之后新压上来的（头像侧栏、二级页、独立窗口的抽屉）
     * 不在基线里，照样一个都跑不掉。
     */
    private static void captureBaseline(View decor, Holder h) {
        try {
            h.baselineLayers.clear();
            h.baselineRects.clear();
            if (!(decor instanceof ViewGroup) || h.bar == null) return;
            Rect br = rectIn(h.bar, decor);
            if (br.width() <= 0 || br.height() <= 0) return;
            int y = br.centerY();
            float[] ratios = { 0.08f, 0.30f, 0.50f, 0.70f, 0.92f };
            for (int i = 0; i < ratios.length; i++) {
                int x = br.left + (int) (br.width() * ratios[i]);
                View hit = topAt(decor, x, y, h);
                View page = pageLayerFrom(hit, h);
                addBaseline(h, page, decor);
            }
            // 内容区那几层也记下来：首页自己的内容层不能算"被页面盖住"。
            if (h.content != null) {
                int sw = decor.getWidth();
                int sh = decor.getHeight();
                float[] ys = { 0.20f, 0.38f, 0.56f };
                for (int i = 0; i < ys.length && sw > 0 && sh > 0; i++) {
                    View hit = topAt(decor, Math.max(1, (int) (sw * 0.45f)),
                            Math.max(1, (int) (sh * ys[i])), h);
                    addBaseline(h, pageInContent(hit, h), decor);
                }
            }
            Glass.log("Dock:底栏采样基线 " + h.baselineLayers.size() + " 层");
            // 从这里开始 2.5 秒是预热期：内容区每轮补一次基线（见 extendBaseline）。
            h.baselineWarmUntil = SystemClock.uptimeMillis() + 2500L;
        } catch (Throwable t) {
            Glass.warnOnce("dock-baseline", "QQ:底栏采样基线记录失败 " + t);
        }
    }

    /**
     * 预热期里把内容区这一轮看到的层补进基线。
     *
     * 只补内容容器里的层，不碰底栏那一带（底栏自己那几层已经在基线里了）；
     * 采样点比换页判据多两档，尽量把首页那一层的每个子层都收进来 ——
     * 抖音 / 快手的首页内容层是会重建实例的，补进来的层越多，误判越少。
     */
    private static void extendBaseline(View decor, Holder h) {
        if (!(decor instanceof ViewGroup) || h == null || h.content == null) return;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return;
            int before = h.baselineLayers.size();
            float[] ys = { 0.18f, 0.34f, 0.50f, 0.66f, 0.80f, 0.88f };
            for (int i = 0; i < ys.length; i++) {
                View hit = topAt(decor, Math.max(1, (int) (sw * 0.5f)),
                        Math.max(1, (int) (sh * ys[i])), h);
                addBaseline(h, pageInContent(hit, h), decor);
            }
            int added = h.baselineLayers.size() - before;
            if (added > 0) {
                Glass.log("Dock:预热期补基线 +" + added + " → " + h.baselineLayers.size() + " 层");
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 给「内容区这一页」做个指纹：类名 + 父类名 + view id + 子节点数。
     *
     * 只比类名不够（很多宿主一二级页都是同一个 FrameLayout），加上 id 和子节点数之后，
     * 「首页」和「别人主页 / Shorts / 详情页」就能分开；而首页自己被重建（同一个 layout）
     * 指纹不变，所以回到首页时判据能认出来、Dock 会回来。
     */
    private static String pageKey(View page) {
        if (page == null) return "";
        String name = page.getClass().getName();
        ViewParent p = page.getParent();
        String pn = p instanceof View ? ((View) p).getClass().getName() : "";
        int kids = page instanceof ViewGroup ? ((ViewGroup) page).getChildCount() : -1;
        return name + "|" + pn + "|" + page.getId() + "|" + kids;
    }

    /** Dock 正常显示时，把当前这一页的指纹记下来（换页判据用它挡「回到首页」）。 */
    private static void rememberGoodPage(Activity act, Holder h) {
        try {
            if (h == null || h.content == null || act == null) return;
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            // 二级页（别人主页 / 频道页）绝不能记成「正常页」：一旦记了，用户返回首页时
            // 首页反而不在 goodPageKey 里，换页判据继续成立 —— 用户报的「偶尔收起来之后
            // 回到视频区 Dock 就再也不出现了」就是这条。首页 / 订阅页才记。
            String pkg = act.getPackageName();
            if (Hosts.backMeansPushed(pkg) && pushedPageOpen(decor, h, pkg)) return;
            // 刚从二级页回来、还在判据保持期里：这时候屏幕上这一页是谁说不准，
            // 记下来会把「首页」的指纹覆盖掉，之后就永远认不回来了。
            if (h.pushedKeepUntil > SystemClock.uptimeMillis()) return;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return;
            float[] ys = { 0.18f, 0.42f, 0.66f, 0.88f };
            String best = null;
            int bestN = 0;
            for (int i = 0; i < ys.length; i++) {
                View hit = topAt(decor, Math.max(1, (int) (sw * 0.5f)),
                        Math.max(1, (int) (sh * ys[i])), h);
                View page = pageInContent(hit, h);
                if (page == null) continue;
                String k = pageKey(page);
                if (k.isEmpty()) continue;
                int n = 0;
                for (int j = 0; j < ys.length; j++) {
                    View h2 = topAt(decor, Math.max(1, (int) (sw * 0.5f)),
                            Math.max(1, (int) (sh * ys[j])), h);
                    if (k.equals(pageKey(pageInContent(h2, h)))) n++;
                }
                if (n > bestN) { bestN = n; best = k; }
            }
            if (best != null && bestN >= 2) h.goodPageKey = best;
        } catch (Throwable ignored) {
        }
    }

    private static void addBaseline(Holder h, View v, View decor) {
        if (h == null || v == null) return;
        for (int i = 0; i < h.baselineLayers.size(); i++) {
            if (h.baselineLayers.get(i) == v) return;
        }
        h.baselineLayers.add(v);
        h.baselineRects.add(new Rect(rectIn(v, decor)));
    }

    private static boolean inBaseline(Holder h, View v) {
        if (h == null || v == null || h.baselineLayers.isEmpty()) return false;
        int idx = -1;
        for (int i = 0; i < h.baselineLayers.size(); i++) {
            if (h.baselineLayers.get(i) == v) { idx = i; break; }
        }
        if (idx < 0) return false;
        // 位置也要对得上：头像侧栏那个容器在 QQ 首页是常驻的，装上那一刻就记进了基线，
        // 只看身份的话它滑进来永远算「常驻装饰」，Dock 就一直不收（用户报的就是这个）。
        // 位置一变，说明它动了 —— 不再当基线。
        try {
            if (idx < h.baselineRects.size()) {
                Rect was = h.baselineRects.get(idx);
                Rect now = rectIn(v, v.getRootView());
                int tol = dp(v, 8);
                if (Math.abs(now.left - was.left) > tol || Math.abs(now.top - was.top) > tol
                        || Math.abs(now.width() - was.width()) > tol
                        || Math.abs(now.height() - was.height()) > tol) {
                    return false;
                }
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    /**
     * 便宜版聊天页判据：每轮 / 每次布局都跑一遍，只认最典型的两种形状。
     *
     *  1. 屏幕下半部有一个真在显示的 EditText（QQ 首页的搜索框在顶部，不会误判）；
     *  2. 屏上有一个类名带 aio 的大容器（QQ 9 的会话页根）。
     *
     * 和 {@link #hasChatInput} 的区别是预算小、不做父链类名推断，专门用来"当帧收起"。
     */
    private static boolean fastChatLayer(View decor) {
        if (!(decor instanceof ViewGroup)) return false;
        try {
            int sh = decor.getHeight();
            if (sh <= 0) return false;
            View focus = decor.findFocus();
            if (focus instanceof EditText && focus.isShown()
                    && focus.getWidth() > 0 && focus.getHeight() > 0) {
                Rect fr = rectIn(focus, decor);
                if (fr.top > sh * 0.35f) return true;
            }
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 1200;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || !v.isShown()) continue;
                if (v instanceof EditText) {
                    if (v.getWidth() > 0 && v.getHeight() > 0) {
                        Rect r = rectIn(v, decor);
                        if (r.top > sh * 0.40f && looksLikeChatInput((EditText) v)) return true;
                    }
                    continue;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    String cn = g.getClass().getName().toLowerCase(Locale.ROOT);
                    if (cn.contains("aio") && g.getHeight() >= sh * 0.5f
                            && g.getWidth() >= decor.getWidth() * 0.6f) {
                        return true;
                    }
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 这个输入框是不是"聊天输入栏"（不是首页搜索框）。
     *
     * 判据：hint 像发消息 / 父链类名带 aio、chat、input、footer，或者它自己正拿着焦点。
     * 首页的搜索框 hint 是"搜索"，父链也不带这些词，所以不会被误判成聊天页。
     */
    private static boolean looksLikeChatInput(EditText edit) {
        try {
            CharSequence hint = edit.getHint();
            String hs = hint == null ? "" : hint.toString();
            if (hs.contains("发送") || hs.contains("按住") || hs.contains("说话")
                    || hs.contains("消息") || hs.contains("回复")) {
                return true;
            }
            if (edit.isFocused()) return true;
            View p = edit;
            int guard = 0;
            while (p != null && guard++ < 7) {
                String cn = p.getClass().getName().toLowerCase(Locale.ROOT);
                if (cn.contains("aio") || cn.contains("chat") || cn.contains("input")
                        || cn.contains("footer")) {
                    return true;
                }
                ViewParent pp = p.getParent();
                p = pp instanceof View ? (View) pp : null;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 装上那一刻先量一次：三个采样点是不是都落在底栏里。
     * 落不上说明这版 QQ 常驻了一层盖住底栏的透明浮层，那"遮挡判据"就永远成立、Dock 再也出不来，
     * 这种情况直接把这条判据停用，只留其它信号。
     */
    private static boolean barCoversSamples(View decor, ViewGroup bar) {
        Rect br = rectIn(bar, decor);
        if (br.width() <= 0 || br.height() <= 0) return false;
        int y = br.centerY();
        int[] xs = { br.left + br.width() / 8, br.centerX(), br.right - br.width() / 8 };
        int hitCount = 0;
        for (int i = 0; i < xs.length; i++) {
            View hit = topAt(decor, xs[i], y, null);
            if (hit != null && inside(hit, bar)) hitCount++;
        }
        return hitCount >= 2;
    }

    /**
     * 侧栏候选层没过判据时，5 秒一条把这个候选的实情打出来（类名、位置、alpha、两个采样点命中没）。
     *
     * 下一次如果侧栏还是不收，这条日志能直接说明是哪一步没过：不是这层没认出来，
     * 就是它在这个窗口里根本没露头 —— 不用再靠猜。
     */
    private static void diagDrawer(Holder h, View v, Rect r, int sw, int sh) {
        if (h == null) return;
        long now = SystemClock.uptimeMillis();
        if (now - h.drawerLoggedAt < 5000L) return;
        h.drawerLoggedAt = now;
        boolean c1 = coversPoint(v.getRootView(), v, h, Math.max(1, (int) (sw * 0.16f)),
                Math.max(1, (int) (sh * 0.34f)));
        boolean c2 = coversPoint(v.getRootView(), v, h, Math.max(1, (int) (sw * 0.16f)),
                Math.max(1, (int) (sh * 0.62f)));
        Glass.log("Dock:侧栏候选没算打开 " + v.getClass().getSimpleName()
                + " " + r.width() + "x" + r.height() + " @" + r.left + "," + r.top
                + " alpha=" + FanqieSelfMask.effectiveAlpha(v)
                + " 采样=" + (c1 ? "1" : "0") + (c2 ? "1" : "0")
                + (inside(h.bar, v) ? " 在底栏里" : ""));
    }

    /**
     * 聊天页（私聊 / 群聊 / 频道会话）判据：
     *   1. 屏幕下半部分有输入框，而且 hint 像"发消息/按住说话"，或者父容器类名带 aio/chat/input；
     *   2. 屏上有类名带 aio 的大容器（QQ 9 的会话页容器）。
     * 首页消息列表顶部的搜索框 hint 是"搜索"，位置也不在下半屏，不会误判。
     */
    private static boolean hasChatInput(View decor, Holder h) {
        try {
            int sh = decor.getHeight();
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 2000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (h != null) {
                    if (v == h.shield) continue;
                    try {
                        if (h.layer != null && v == h.layer.view()) continue;
                    } catch (Throwable ignored) {
                    }
                }
                if (v instanceof EditText && v.isShown() && v.getWidth() > 0 && v.getHeight() > 0) {
                    Rect r = rectIn(v, decor);
                    if (r.top > sh * 0.45f) {
                        CharSequence hint = ((EditText) v).getHint();
                        String hs = hint == null ? "" : hint.toString();
                        boolean byHint = hs.contains("发送") || hs.contains("按住")
                                || hs.contains("说话") || hs.contains("消息");
                        if (byHint) {
                            // 输入框必须真的在屏幕最上层：首页树里常驻着一个已建好、
                            // 但被盖住的聊天页输入框时，上一版会一直判成「聊天页在前」。
                            Rect vr = rectIn(v, decor);
                            if (h == null
                                    || coversPoint(decor, v, h, vr.centerX(), vr.centerY())) {
                                return true;
                            }
                            continue;
                        }
                        View p = v;
                        int guard = 0;
                        while (p != null && guard++ < 10) {
                            String cn = p.getClass().getName().toLowerCase(Locale.ROOT);
                            if (cn.contains("aio") || cn.contains("chat")
                                    || cn.contains("input") || cn.contains("footer")) {
                                Rect vr = rectIn(v, decor);
                                if (h == null
                                        || coversPoint(decor, v, h, vr.centerX(), vr.centerY())) {
                                    return true;
                                }
                                break;
                            }
                            ViewParent pp = p.getParent();
                            p = pp instanceof View ? (View) pp : null;
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                    if (cn.contains("aio") && v.isShown()) {
                        Rect r = rectIn(v, decor);
                        if (r.height() >= sh * 0.5f && r.width() >= decor.getWidth() * 0.7f) {
                            // 同理：首页树里常驻的会话容器，只有真的盖在最上层才算聊天页。
                            if (h == null
                                    || coversPoint(decor, v, h, r.centerX(), r.centerY())) {
                                return true;
                            }
                        }
                    }
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-chat", "QQ:聊天页判定出错 " + t);
        }
        return false;
    }

    /**
     * 底栏这一带（band）是不是一块可信的「屏幕底部那一条」。
     *
     * 只要这一条不成立，后面所有"落在底栏这一带里"的清扫就必须停手 ——
     * 那些判据的前提是 band 真的只有底栏那一条高，前提一破就会把整屏的层当底色压掉。
     */
    private static boolean bandSane(Holder h, Rect band, int rootW, int rootH) {
        if (h == null || h.bar == null || band == null) return false;
        if (rootW <= 0 || rootH <= 0) return false;
        try {
            if (!h.bar.isAttachedToWindow()) return false;
        } catch (Throwable t) {
            return false;
        }
        if (band.width() < rootW * 0.5f) return false;
        int barH = Math.max(1, Math.max(h.barOrigH, h.bar.getHeight()));
        if (band.height() <= 0) {
            // 让位之后底栏高度是 0，位置还是准的（底边贴屏底）。
            return h.barCollapsed && band.bottom >= rootH * 0.7f && band.top >= rootH * 0.5f;
        }
        if (band.height() > Math.max(rootH * 0.33f, barH * 3f)) return false;
        if (band.height() < barH * 0.4f) return false;
        if (band.top < rootH * 0.5f) return false;
        if (band.bottom < rootH * 0.72f) return false;
        return true;
    }

    /**
     * 底栏矩形「位置对、高度没量到」时补一个能用的（只给 forceBandClear 那几个宿主）。
     *
     * 日志证据：`底栏这一带量得不对（Rect(0, 2707 - 1280, 2707) 屏 1280x2772）` ——
     * 位置在屏幕最下面、但 top==bottom（换页那一瞬 getHeight() 是 0）。以前这一轮整段
     * 跳过，那家（小红书）的底色就永远清不掉。这里按之前量到过的底栏高度补出来，
     * 其余状态（整条 (0,0) 那种彻底不可信的）照旧跳过，绝不放宽到会误压整屏。
     */
    private static Rect repairBand(Holder h, Rect band, int rootW, int rootH) {
        try {
            if (h == null || band == null || rootW <= 0 || rootH <= 0) return null;
            if (h.bar == null) return null;
            if (!Hosts.forceBandClear(pkgOfView(h.bar))) return null;
            // 高度归零之后 bar 自己贴在父容器底边，windowRect 量出来是 0 高 ——
            // 这时清扫范围必须用归零前那个矩形，否则会按「底栏底边 = 屏底」重算，
            // 番茄这种差 65px 的宿主就会多扫一条、把导航区的东西一起压掉。
            if (h.barZeroed && h.barZeroTop != Integer.MIN_VALUE
                    && h.barZeroBottom > h.barZeroTop) {
                return new Rect(band.left, h.barZeroTop, band.right, h.barZeroBottom);
            }
            int barH = h.barOrigH > 0 ? h.barOrigH : h.bar.getHeight();
            if (barH <= 0) return null;
            if (band.top < rootH * 0.5f) return null;
            int bottom = band.bottom;
            if (bottom < rootH * 0.72f) return null;
            Rect r = new Rect(band.left, bottom - barH, band.right, bottom);
            if (r.width() <= 0 || r.height() <= 0) return null;
            return r;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 底栏那一条上的"伴生层"清扫：原生模糊底在个别 tab（用户报的是频道页）会换成另一个实例
     * 或者干脆换了一层没名字的底色，光靠装的时候抓到的那个 blur 盖不住。
     *
     * 只扫"底栏父级往上三层"的子树，而且只认这几类：类名带 blur/mask/shadow/scrim/gradient/tabbar，
     * 或者是没有子 View、不可点、宽度接近整屏的裸 View（底色/遮罩）。绝不碰列表、视频、按钮，
     * 免得把内容一起清掉。
     */
    /**
     * 底栏「伴生整条」硬清扫（0.1.38）。
     *
     * 用户连报几轮同一件事：快手 / 淘宝 / 贴吧 / 阿里云盘 的底栏下面还压着一条**整宽的深色底**，
     * 拼多多那一条则是「闪一下 —— 没了 —— 又闪一下」。
     * 日志里看得清清楚楚：那一条和底栏是**同一个矩形**（快手 1280x266 / 淘宝 1280x211 /
     * 贴吧 1280x141），但它是底栏的兄弟节点，宿主每帧都把自己的背景 Drawable 重新 new 一个
     * 塞回去。我们按「摘背景」去处理，就变成 摘掉 → 宿主写回 → 摘掉，人眼看到的就是闪。
     *
     * 所以这里换一条不会被打回来的路：**同几何 = 同一块装饰，直接把 alpha 压到 0**。
     * alpha 是 View 自己的属性，宿主换背景换不到它，压一次就一直有效；
     * 宿主重建节点的话下一轮（200ms）会再认出来，同样压掉。
     *
     * 判据收得很紧，宁可不压也不误伤：
     *   · 只压「和底栏同宽(≥半屏) + 上下沿和底栏对齐(±14dp)」的那一层（twin）；
     *   · 视频 / 内容控件 / 可滚动容器 / 挡板 / 我们自己的玻璃层 一律不碰；
     *   · 宽但不同高（只是「铺底的一条」）只摘背景、不动 alpha，跟以前一样。
     */
    private static void purgeBandCompanions(Holder h) {
        try {
            if (h == null || h.bar == null) return;
            ViewGroup bar = h.bar;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            int sw = root.getWidth();
            int sh = root.getHeight();
            if (sw <= 0 || sh <= 0) return;
            Rect band = windowRectOf(bar);
            if (!bandSane(h, band, sw, sh)) {
                Rect fixed = repairBand(h, band, sw, sh);
                if (fixed == null) return;
                band = fixed;
            }
            if (band.height() <= 0) return;
            // 底栏永远在屏幕下半截。量到上半屏去了（换页那一瞬）就这轮不碰。
            if (band.top < sh * 0.45f) return;
            final int tol = dp(bar, 14);
            final int maxH = (int) Math.max(band.height() * 2.8f, dp(bar, 140f));
            final ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            int budget = 900;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == bar || v == root) continue;
                if (h.shield != null && v == h.shield) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (v instanceof android.view.SurfaceView
                        || v instanceof android.view.TextureView) continue;
                Rect r = windowRectOf(v);
                if (r.width() <= 0 || r.height() <= 0) continue;
                // 和底栏同宽同高的一层：宿主自己那层「底栏底色」（多数时候就是它）。
                boolean twin = r.width() >= sw * 0.5f
                        && Math.abs(r.top - band.top) <= tol
                        && Math.abs(r.bottom - band.bottom) <= tol;
                // 只铺在这一带、整宽、不太高的一条：只摘背景。
                boolean strip = !twin && r.width() >= sw * 0.85f && r.height() <= maxH
                        && r.top >= band.top - tol && r.top < sh;
                if (twin || strip) {
                    boolean leaf = !(v instanceof ViewGroup)
                            || ((ViewGroup) v).getChildCount() == 0;
                    if (hasVideoSurface(v, 2)) {
                        // 子树里有视频表面：摘 / 压都会把画面扒掉，不碰。
                    } else if (leaf && twin && !looksLikeContentWidget(v)) {
                        // 上面那条底色大半是个空 View（有背景、没子节点）。压 alpha 才不会闪。
                        maskOnce(v, h, "底栏同一条 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    } else {
                        // 容器 / 只铺底的一条：只摘底色，alpha 和子 View 都不动。
                        maskBgOnly(v, h, "底栏同一条 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height(), true);
                    }
                }
                if (v instanceof ViewGroup) {
                    // 整棵都在底栏上沿以上 120dp 以外的子树，跟这一带没关系，不再往下走。
                    if (r.bottom >= band.top - dp(v, 120)) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                    }
                }
            }
        } catch (Throwable t) {
            Glass.log("Dock:底栏伴生清扫出错 " + t);
        }
    }

    private static void maskBandLayers(Holder h, boolean forceDeep) {
        try {
            ViewGroup bar = h.bar;
            // 0.1.51：最贵的那几趟（一趟 900 节点起，串着十来趟就是主线程重活）
            // 不再每轮都跑，隔 3 轮（≈1.8 秒）跑一次。要清的那些层是静态的，
            // 宿主刷回来也以秒计；每 600ms 全树扫十遍只会让页面卡（番茄点 tab）。
            final boolean deep = (++h.bandSweeps % 3 == 0) || forceDeep;
            Rect band = windowRectOf(bar);
            View rootNow = bar.getRootView();
            int rootW = rootNow == null ? 0 : rootNow.getWidth();
            int rootH = rootNow == null ? 0 : rootNow.getHeight();
            if (!bandSane(h, band, rootW, rootH)) {
                Rect fixed = repairBand(h, band, rootW, rootH);
                if (fixed != null) {
                    // 位置对、只是高度没量到（换页那一瞬 getHeight() 是 0）：
                    // 以前整轮跳过，于是那几个宿主（小红书最明显）的底色怎么都清不掉。
                    // 用底栏原来量到过的高度补一个，接着照常清扫。
                    band = fixed;
                } else {
                // 底栏这一带量出来不可信就整轮不压。
                //
                // 这条校验是 0.1.8 那批日志里最大的坑：宿主换页 / 换节点的那一瞬间，
                // 底栏的 getLocationInWindow 会返回 (0,0)，band 就成了「从屏幕顶一直到屏底」，
                // 于是"完全落在底栏这一带里"这个判据对整棵树的所有全屏层都成立 ——
                // 一口气把 DecorView、MainFrameContainerView、WebView、RecyclerView 全压掉，
                // 用户看到的就是整屏闪一下 / 发黑（拼多多多多视频、得物都是这么来的）。
                if (h.tick % 25 == 1) {
                    Glass.log("Dock:底栏这一带量得不对（" + band + " 屏 " + rootW + "x" + rootH
                            + "），这轮不压底色");
                }
                    return;
                }
            }
            // 0.1.49：拼多多「点我领券」这一页，一个字节都不碰。
            //
            // 这一页是 RN（Yoga 布局）渲的，宿主自己每帧成批重建实例；我们每 200ms 摘一次
            // 它身上的底色 / 压一次 alpha，它就要重绘一次 —— 屏幕上看就是一直闪。
            // 前面试过的办法（单独列在 STATUS 里）都只治了「收放判据」，没治到这一层。
            // 现在这一页直接跳过所有清扫：Dock 照常显示、玻璃照常画，页面不动它。
            if (false /* 番茄未声明 onFrozenPage */) {
                // 0.1.50：以前只是「这一轮不扫」，可之前扫过的层还挂在 SelfMask 的登记表里，
                // onPreDraw 每帧继续压 —— 页面被我们每帧改一次，宿主就跟着重绘一次，
                // 用户看到的就是「一直闪」。
                // 现在进这一页就把我们动过的东西**全部还回去**（背景 / alpha / 边距 / 高度），
                // 登记表清空，页面回到 100% 原生；之后这一页一次都不碰。
                if (!h.couponFrozen) {
                    h.couponFrozen = true;
                    try {
                        restoreCouponPage(h);
                        Glass.log("Dock:拼多多领券页已整页退回原生（不再碰它，止闪；判据="
                                + (h.couponWhy == null ? "未记录" : h.couponWhy) + "）");
                    } catch (Throwable ignored) {
                    }
                }
                return;
            }
            h.couponFrozen = false;

            // 视频区保留原生：整条底色清扫停（结构化压制/硬扫/叶子扫全不跑），
            // 已摘的非底栏层进格时已还原。底栏 alpha 由 tick/preDraw 照常压。
            if (h.videoKeepNative) return;

            // 0.1.73（用户第 8、9 条）：先走一遍**结构化**的外壳 chrome 压制。
            //
            // 照参照实现搬：底栏 → parent → parent.parent → 再上一层，逐层清背景，
            // 同宽兄弟装饰压 alpha。不靠几何猜，所以「底色到底画在哪」不用再猜。
            // 拼多多跳过（用户点名那一页整页不许碰）。
            // 0.1.152（用户：单独加的不要了 + 上一轮比对结论）：腾讯先锋不走这条。
            // 它是 0.1.73 新增的「底栏父链三层逐层清背景」，0.1.55 没有它；
            // 这家是自绘底栏，被这么清会触发它重画回来 —— 就是那条色带。
            if (!Hosts.minimalSweep(pkgOfView(bar))
                    && !Hosts.skipStructuralChrome(pkgOfView(bar))) {
                suppressChromeStructural(h);
            }

            // 0.1.47：拼多多这类「动一下就闪」的宿主，只做「底栏自己透明」。
            // 底栏自己的背景摘掉（聊天 / 个人中心那两个 tab 的底色就是它），
            // 底栏本身压透明；底栏以外的层一个都不碰 —— 不再让页面跟着重排。
            if (Hosts.minimalSweep(pkgOfView(bar))) {
                View r0 = bar.getRootView();
                int sw0 = r0 == null ? 0 : r0.getWidth();
                int sh0 = r0 == null ? 0 : r0.getHeight();
                if (sw0 > 0 && sh0 > 0 && band.height() > 0) {
                    clearBarSelfBg(h, band, sw0, sh0);
                }
                // 0.1.52（用户点名拼多多）：底栏内部那条 1~3px 的全宽细线也摘掉。
                // 以前这一段是「底栏以外一个层都不碰」，可这条线在底栏**里面** ——
                // 玻璃只盖住胶囊那块，它就横穿整屏露出来，看着就是一条很长的细线。
                // 0.1.86：拼多多整条清扫停用（照 LiquidTab），只留着「底栏内部那条细线」
                // 和底栏自己的 mask —— 这两样都只碰底栏自身，不碰页面。
                if (sw0 > 0) clearBarHairlines(h, sw0, sh0);
                boolean pddNoSweep = new FanqieAdapter().policy().skipBandSweeps();
                // 0.1.58（用户第 3 条）：错过等一年 / 聊天 / 个人中心这三个 tab 的底色。
                // 「一个层都不碰」把这条也一起挡掉了：那层是**叶子**（没有子 View、整宽、
                // 很薄、自己带一个 ColorDrawable），摘它的背景不会让页面重排 —— 「一直闪」
                // 是改布局 / 改边距造成的，不是这一刀。领券页在上面的 couponFrozen 里整页跳过。
                View mr = bar.getRootView();
                if (mr instanceof ViewGroup) {
                    Rect bandP = band;
                    if (bandP.height() <= 0) {
                        bandP = new Rect(band);
                        bandP.bottom = bandP.top + Math.max(1, h.barOrigH);
                    }
                    if (!pddNoSweep) killBandLeaves((ViewGroup) mr, h, bandP);
                    // 0.1.79（用户：拼多多底色要回到去掉了的那一版）：
                    // 0.1.78 只是把拼多多塞进了 `bandHardClear` 名单，可这一家走的是
                    // `minimalSweep` 这条**提前 return** 的分支 —— `killBandHard` 根本轮不到，
                    // 名单改了等于没改（只有 `bandColorFix` 那条逐帧容器摘底色生效了）。
                    //
                    // 这里把两条按几何的清扫接回这个分支：
                    //   · killBandHard：和底栏同框的兄弟层（宿主那条 ColorDrawable），只摘背景；
                    //   · clearBottomBandBgs：底栏这一带整宽的薄层，只摘背景。
                    // 两条都不碰子 View、不改布局 —— 闪的根子是改布局和逐帧摘，不是它们；
                    // 领券 / 错过等一年那一页在上面 `couponFrozen` 已经整页返回，这里也碰不到它。
                    // 节流到 5 tick（≈1 秒）一次，RN 页面也不至于被扫得太勤。
                    if (!pddNoSweep && h.tick % 5 == 0 && sw0 > 0 && sh0 > 0) {
                        killBandHard(h, bandP, sw0, sh0);
                        clearBottomBandBgs((ViewGroup) mr, h, bandP, sw0, sh0);
                    }
                }
                if (!FanqieSelfMask.masked(bar)) FanqieSelfMask.mask(bar);
                return;
            }
            if (h.barCollapsed || h.contentPulled) {
                // 让位 / 内容已经铺到底栏下面：这一带压着的已经是页面内容了，
                // 再做整条清扫会把内容一起压掉 —— 那就是「玻璃背后变成一块死色」。
                if (band.height() <= 0) {
                    band.bottom = band.top;
                    band.top = band.bottom - Math.max(1, h.barOrigH);
                }
                View root0 = bar.getRootView();
                int sw0 = root0 == null ? 0 : root0.getWidth();
                int sh0 = root0 == null ? 0 : root0.getHeight();
                if (sw0 > 0 && sh0 > 0) {
                    // 内容铺到底栏下面之后，中间那颗原生浮动按钮还在原位画着 —— 它不在底栏里，
                    // 不会跟着底栏一起压掉。用户报的「中间的原生按钮没有去掉」就是这一条。
                    maskCenterAction(bar, h, band, sw0, sh0);
                    if (deep) maskStripAncestors(h, band, sw0, sh0);
                    // 让位状态下这两个以前整轮都不跑，于是「导航栏那条底色随内容一起铺下来」
                    // 和「底栏上沿那条 1px 细线」就一直留着 —— 得物 / Instagram / 拼多多报的就是它们。
                    if (deep && root0 instanceof ViewGroup) {
                        sweepNavStripUnder((ViewGroup) root0, bar, h, sw0, sh0);
                        clearThinLines((ViewGroup) root0, bar, h, band, sw0, sh0);
                        clearBandScrims((ViewGroup) root0, bar, h, band, sw0);
                        // 底栏那一带上还压着宿主自己的纯色块（快手 / 闲鱼 / 小红书报的
                        // 「那一条底色还是没去掉」就是这种）：只摘背景，不动 alpha、不动子 View。
                        clearBandBgsUnder((ViewGroup) root0, bar, h, band, sw0, sh0);
                    }
                    // ★ 小红书 / 闲鱼 / 快手 的「那一条底色」专用清扫，以前写在下面那个
                    //   「没让位」的分支里，可这三家几乎每页都是 contentPulled = true，
                    //   所以这两段从头到尾没被执行过 —— 用户从 0.1.16 报到现在的
                    //   「小红书底色还是没去掉」就是这么来的。只摘背景 / 不动 alpha，
                    //   在铺底状态下也安全。
                    if (deep && Hosts.forceBandClear(pkgOfView(bar))) {
                        clearBarSelfBg(h, band, sw0, sh0);
                        clearBottomBandBgs((ViewGroup) root0, h, band, sw0, sh0);
                        sweepBarGapStrip((ViewGroup) root0, bar, h, band, sw0, sh0);
                    }
                    // 0.1.36：铺底状态下以前整段跳过下面这几样，于是
                    // 「底栏这一带最上面还压着一层宿主自己的东西」永远没人管 ——
                    // 小红书从 0.1.16 报到现在的「底色一直去不掉」就卡在这。
                    // 这几条都只摘背景 / 压装饰层，绝不碰滚动内容和视频。
                    if (deep && root0 instanceof ViewGroup) {
                        sweepBlurEverywhere(h, (ViewGroup) root0, band, sw0);
                        punchBandTopPaint((View) root0, h, band, sw0, sh0);
                    }
                    // 0.1.47：这两条以前只写在下面「没让位」那个分支里，
                    // 而小红书 / 闲鱼 / 阿里云盘 / 番茄几乎每页都是「已经让位」——
                    // 于是「底栏带里那条叶子纯色」和「胶囊下沿那条」一次都没扫过，
                    // 用户看到的永远是「底下还有一条底色」。这里补进让位分支：
                    // 两条都只碰叶子层 / 装饰层，绝不动内容。
                    if (deep && root0 instanceof ViewGroup) {
                        killBandLeaves((ViewGroup) root0, h, band);
                        nukeBottomStrip((ViewGroup) root0, bar, h, sw0, sh0);
                        // 0.1.49：用户点名的四家（闲鱼 / 番茄 / 小红书 / 阿里云盘）在这里硬扫。
                        killBandHard(h, band, sw0, sh0);
                    }
                    if (Hosts.forceBandClear(pkgOfView(bar)) && h.tick % 50 == 0
                            && root0 instanceof ViewGroup) {
                        dumpBandLayers(h, bar, band, sw0, sh0);
                    }
                }
                return;
            }
            if (band.height() <= 0) return;
            View root0 = bar.getRootView();
            int sw = root0 == null ? 0 : root0.getWidth();
            int sh = root0 == null ? 0 : root0.getHeight();
            if (sw <= 0) sw = band.width();
            if (sh <= 0) sh = band.bottom;

            Rect expanded = new Rect(band);
            expanded.inset(-dp(bar, 8), -dp(bar, 8));
            // 一直扫到屏幕最底下：QQ 有些页面（频道页）在系统导航栏那一条上自己又铺了一层
            // 底色，光扫底栏本身那一带扫不到，看到的就是"下半截还是不透"。
            expanded.bottom = Math.max(expanded.bottom, sh);

            View cur = bar;
            for (int depth = 0; deep && depth < 3; depth++) {
                ViewParent p = cur.getParent();
                if (!(p instanceof ViewGroup)) break;
                cur = (View) p;
                sweepBand((ViewGroup) cur, bar, expanded, h, sw);
            }
            // 包住底栏的那几层容器自己带底色时，也一起压掉。
            if (deep) maskStripAncestors(h, expanded, sw, sh);
            // 按层级扫「画在底栏上面」的装饰层：频道页下拉时那层半透明、导航栏上那层
            // 底色、原生模糊底的替身，全都在这里。不认类名，所以换版本也跑得掉。
            if (deep && root0 instanceof ViewGroup) {
                sweepAboveBar((ViewGroup) root0, h, expanded, sh);
            }
            // 系统导航栏那一条上宿主自己铺的底色 / 占位 View。
            if (deep && root0 instanceof ViewGroup) {
                sweepNavStrip((ViewGroup) root0, bar, h, sw, sh);
            }
            // 屏幕最底下那一条（底栏 + 系统导航栏）上任何不透明的宽条：
            // 频道页底部那块灰、联系人/动态页导航栏底色，很多是这样一个"素"容器，
            // 既有背景又是叶子的情况上一版都没收干净。这里按几何收一遍。
            if (deep && root0 instanceof ViewGroup) {
                sweepBottomStrip((ViewGroup) root0, h, sw, sh);
                clearThinLines((ViewGroup) root0, bar, h, expanded, sw, sh);
            }
            // 中间那颗原生浮动按钮（闲鱼发布 / 贴吧 +）：它不在底栏里，得单独认、单独压。
            maskCenterAction(bar, h, band, sw, sh);
            // 这一条以前只在「让位 / 铺底」那条分支里跑，于是没让位成功的宿主
            // （小红书 / 闲鱼 / 快手的某些版本）那条色带永远没人摘 —— 用户就是
            // 「底色怎么又全部出现了」。这里也跑一遍，只摘背景，不动子 View。
            if (deep && root0 instanceof ViewGroup) {
                // forceBandClear 的宿主（小红书这类）底下那条色带常常一路铺到系统导航栏，
                // 只扫底栏本身那一条会漏掉下面半截 —— 用扩到屏底的矩形再扫一遍。
                Rect bgs = Hosts.forceBandClear(pkgOfView(bar)) ? expanded : band;
                clearBandBgsUnder((ViewGroup) root0, bar, h, bgs, sw, sh);
            }

            // 底栏这一条上「还在画东西」的宿主自己的层：整条压掉。
            //
            // 用户报的现象很具体：图标和文字跟着底栏的 alpha 一起没了，可那一条的
            // 底色还在 —— 说明底色不是底栏自己画的，是它底下 / 旁边另一层在画。
            // 与其逐层猜（各家写法都不一样），干脆把「完全落在底栏这一条里、又不是
            // 视频层、不是滚动内容」的层全部压掉：这一条只留我们的玻璃。
            if (deep && DockPrefs.bottomTransparent(h.bar.getContext())
                    && !h.barCollapsed && !h.contentPulled) {
                // 没让位：这一带还是宿主自己画的，整条压掉。
                wipeBand(root0, h, expanded);
            }
            // 让位之后（这一带已经是页面内容）仍然会剩「一条专门画底色的叶子层」——
            // 小红书 1280x211、闲鱼 1280x65、贴吧 1280x141 都是这种：没有子 View、
            // 整宽、自己带底色，压在内容上面。以前只有 wipeBand 认它，而 wipeBand
            // 在让位时是整段跳过的，于是这条底色永远留着。
            // 这里每轮单独扫一遍「叶子层」，只碰没有子节点的，内容一律不动。
            if (deep && root0 instanceof ViewGroup) {
                killBandLeaves((ViewGroup) root0, h, expanded);
            }
            // 0.1.46：玻璃胶囊下沿 → 屏幕最底之间那一条。
            // 用户四张截图（小红书 / 闲鱼 / 番茄 / 阿里云盘）红框圈的都是这个位置：
            // 底栏本身清干净了，可胶囊底边往下还露一条宿主自己的纯色条（导航栏占位 /
            // 原生渐变遮罩）。这里按几何把「整宽、很薄、自己是叶子、带底色」的条压掉。
            if (deep && root0 instanceof ViewGroup) {
                nukeBottomStrip((ViewGroup) root0, bar, h, sw, sh);
                // 没让位 / 没铺底的页面（抖音消息页、快手首页这些）也走同一条硬扫。
                killBandHard(h, band, sw, sh);
            }
            // 0.1.40：和底栏「同一个矩形」的那一层。
            //
            // 用户的四条报错（小红书 / 阿里云盘 / 贴吧 …）在日志里是同一个形状：
            //   Dock:底栏带层 View 1280x211@2561,2772 bg=ColorDrawable 原始alpha=1.0
            //   Dock:底栏带层 View 1280x163@2524,2687 bg=ColorDrawable 原始alpha=1.0
            // 尺寸、位置跟底栏一模一样，但它不是底栏、也不是底栏的父子 —— 它是兄弟节点，
            // 专门用来画那条底色的。逐层猜「谁画的」永远会漏，直接按「和底栏重合」认。
            if (deep && root0 instanceof ViewGroup) {
                maskBarTwins((ViewGroup) root0, bar, h, sw);
            }
            // 让位（内容铺到底栏下面）之后 wipeBand 整段是跳过的 —— 那一带已经是页面内容，
            // 不能整条压。但底栏自己那层还画着不透明底色，压在上面就是「还有一层底色」。
            // 这里只压底栏自身，内容在它下面一层，动不到。
            if (h.contentPulled && h.bar != null && isVisible(h) && !FanqieSelfMask.masked(h.bar)
                    && band.height() > 0 && band.height() <= Math.max(sh * 0.32f, dp(h.bar, 180f))
                    && !scrollable(h.bar) && !hasVideoSurface(h.bar, 2)) {
                FanqieSelfMask.mask(h.bar);
            }
            // forceBandClear 的宿主（小红书 / 闲鱼 / 快手）：底栏自己那一层 /
            // 包着它的容器本身带底色时，上面的清扫都会跳过（那是「底栏」，不是装饰层），
            // 于是玻璃背后永远铺着一条原生色带 —— 用户报的「底色怎么又全部出现了」。
            if (Hosts.forceBandClear(pkgOfView(bar))) {
                clearBarSelfBg(h, band, sw, sh);
                if (root0 instanceof ViewGroup) {
                    clearBottomBandBgs((ViewGroup) root0, h, band, sw, sh);
                    sweepBarGapStrip((ViewGroup) root0, bar, h, band, sw, sh);
                }
            }
            // forceBandClear 的宿主（小红书 / 闲鱼）每 10 秒打一份这一带的层清单：
            // 底色到底是哪一层画的，看这个就知道。
            if (Hosts.forceBandClear(pkgOfView(bar)) && h.tick % 50 == 0
                    && root0 instanceof ViewGroup) {
                dumpBandLayers(h, bar, band, sw, sh);
            }
            // 每 2 秒在整棵树上找一遍模糊 / 遮罩类层：频道页换页会换实例，
            // 装上时抓到的那个已经不是画面上那一个了，只扫底栏往上三层够不着。
            if (deep && root0 instanceof ViewGroup) {
                sweepBlurEverywhere(h, (ViewGroup) root0, expanded, sw);
            }
            // 贴吧：中间那颗原生「＋」不管藏在哪一层，每一轮都确认一遍它是的的确确压没了。
            if (Hosts.centerPlusAlways(pkgOfView(bar))) maskMiddleCell(h, bar, band, sw);
            // 0.1.45：BandFill（拿上方画面拉一条补进底栏带）整段删掉。
            // 用户说得对：那样接出来的"画面"是假的 —— 颜色对不上、滚动不跟手、
            // 一滑动就穿帮。现在只做真事：内容铺到底栏下面 + 把挡在前面的层清掉，
            // 玻璃背后就是页面自己的像素；铺不到就如实空着，不拿假画面凑。
        } catch (Throwable t) {
            Glass.warnOnce("dock-band", "QQ:底栏伴生层清扫出错 " + t);
        }
    }

    /**
     * 贴吧中间那颗「＋」：底栏自己那一格里画着它，外面还套着两三层容器。
     *
     * 用户连着几版都在说「原生的一块＋还在」，说明靠几何找一次不够 ——
     * 换页 / 重绘 / 换实例之后它又回来了。这里改成：只要宿主是「中间那颗是发布键」的
     * 类型，**每一轮**把底栏里中心那一格连同它里面的东西再压一遍，认不到就什么都不做。
     */
    private static void maskMiddleCell(Holder h, ViewGroup bar, Rect band, int sw) {
        try {
            int cx = sw / 2;
            int tol = Math.max(2, (int) (sw * 0.10f));
            for (int i = 0; i < bar.getChildCount(); i++) {
                View c = bar.getChildAt(i);
                if (c == null || c.getVisibility() != View.VISIBLE) continue;
                Rect r = windowRectOf(c);
                if (r.width() <= 0 || r.height() <= 0) continue;
                if (r.centerX() < cx - tol || r.centerX() > cx + tol) continue;
                if (r.height() > band.height() * 2.2f) continue;
                if (c instanceof ViewGroup && hasRealText((ViewGroup) c, 0)
                        && !Hosts.centerPlusAlways(pkgOfView(bar))) continue;
                if (!FanqieSelfMask.masked(c) && FanqieSelfMask.effectiveAlpha(c) > 0.02f) {
                    FanqieSelfMask.mask(c);
                }
                maskInnerPieces(c, 0);
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-tieba-plus", "贴吧中间格压不掉 " + t);
        }
    }

    /** 那一格里还有自己单独画底色的零件，一并压掉。 */
    private static void maskInnerPieces(View v, int depth) {
        if (!(v instanceof ViewGroup) || depth > 3) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null) continue;
            if (c.getVisibility() == View.VISIBLE) {
                if (!FanqieSelfMask.masked(c) && FanqieSelfMask.effectiveAlpha(c) > 0.02f
                        && (c.getBackground() != null || c instanceof android.widget.ImageView)) {
                    FanqieSelfMask.mask(c);
                }
                maskInnerPieces(c, depth + 1);
            }
        }
    }

    /** 这棵子树里有没有真的在写字（有字就不是「发布键」，别动）。 */
    private static boolean hasRealText(ViewGroup g, int depth) {
        if (depth > 3) return false;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null) continue;
            if (c instanceof android.widget.TextView
                    && !TextUtils.isEmpty(((android.widget.TextView) c).getText())) return true;
            if (c instanceof ViewGroup && hasRealText((ViewGroup) c, depth + 1)) return true;
        }
        return false;
    }

    /**
     * 内容铺到底栏下面之后，底栏这一带上还留着的「宿主自己的纯色块」。
     *
     * 快手 / 闲鱼 / 小红书 报的「那一条底色还是没有去除」：让位之后底栏本体是透明的，
     * 但那一带还压着宿主自己的容器（整屏宽、一条高、带纯色背景）。它既不是底栏的祖先
     * （maskStripAncestors 摸不到），也不在系统导航栏那一条里（sweepNavStripUnder 摸不到）。
     *
     * 这一条只摘背景 drawable：绝不改 alpha、绝不动子 View。就算认错一层，最多是那一层
     * 后面露出页面内容 —— 不会像 0.1.8 那样一口气把内容整块压没。
     */
    /**
     * forceBandClear 宿主（小红书 / 闲鱼 / 快手）最后一道：全树扫「贴着屏幕最底、
     * 整宽、高度不超过底栏 2.6 倍」的层，只要它自己带背景（background / foreground）
     * 就摘掉。
     *
     * 这几家的底色来源很野：有的画在底栏自己身上、有的画在包着它的容器上、
     * 有的挂在分页容器里、还有的是「底栏 + 系统导航栏」合起来的一整块。
     * 逐层猜写法永远漏，只认几何 —— 贴底 + 整宽 + 不高，这三条同时成立的不可能是内容区。
     * 只摘背景 drawable，不动 alpha、不动子 View，认错最多是少一条底色，不会把内容压没。
     */
    private static void clearBottomBandBgs(ViewGroup root, Holder h, Rect band, int sw, int sh) {
        if (root == null || h == null || band == null) return;
        if (sw <= 0 || sh <= 0 || band.height() <= 0) return;
        // 0.1.41：上限放宽 + 名额从 12 提到 40。小红书那种 1280x211 的纯色条
        // 排在一堆祖先层后面，以前名额被前面几层吃光，它压根轮不上。
        int maxH = (int) Math.max(band.height() * 3.2f, dp(root, 140f));
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 4000, cleared = 0;
        while (!q.isEmpty() && budget-- > 0 && cleared < 40) {
            View v = q.poll();
            if (v == null || v == h.shield) continue;
            try {
                if (h.layer != null && v == h.layer.view()) continue;
            } catch (Throwable ignored) {
            }
            if (v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView) continue;
            try {
                if (v.getVisibility() != View.VISIBLE) continue;
                Rect r = windowRectOf(v);
                boolean wide = r.width() >= sw * 0.85f;
                // 0.1.37：以前要求「底边 >= 屏高 90%」。阿里云盘的底栏没贴到屏底
                // （日志里底栏 Rect(0,2524-1280,2687)，屏 2772），它底栏外面那层
                // 1280x163 的纯色 View 就永远差 85px 不达标 —— 那一块底色怎么都去不掉。
                // 现在改成「贴着底栏自己的底边」，有没有贴到物理屏底都算。
                boolean low = r.top >= sh * 0.55f
                        && r.bottom >= Math.min(sh * 0.9f, band.bottom - dp(root, 6));
                boolean flat = r.height() > 0 && r.height() <= maxH;
                if (wide && low && flat
                        && (v.getBackground() != null || v.getForeground() != null)
                        && !FanqieSelfMask.backgroundCleared(v)
                        && FanqieSelfMask.effectiveAlpha(v) > 0.02f) {
                    String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                    boolean content = cn.contains("recycler") || cn.contains("pager")
                            || cn.contains("web") || cn.contains("video")
                            || cn.contains("player") || cn.contains("list");
                    // 没有子 View、整宽、就这么一条的层，不管类名里带什么字，
                    // 都不可能是内容区（内容区必有子节点）—— 小红书那条 211 高的底色就是这样。
                    boolean bareStrip = !(v instanceof ViewGroup)
                            || ((ViewGroup) v).getChildCount() == 0;
                    // 0.1.84：RN 节点跳过（同上，摘了就是整页重绘）。
                    if (FanqieSelfMask.rnLike(v)) {
                        // 不动它
                    } else if (!content || bareStrip) {
                        maskBgOnly(v, h, "底部整宽底色 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                        cleared++;
                    }
                }
            } catch (Throwable ignored) {
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 底栏里那一条「很长的细线」（0.1.52，用户点名拼多多）。
     *
     * 拼多多这类自绘底栏，除了底栏自己的背景，还会在底栏内部画一条 1~3px 高、
     * 整屏宽的分隔线（有的做成一个带 ColorDrawable 的全宽细 View，有的画在 onDraw 里）。
     * 我们的玻璃只盖住中间那颗胶囊，这条线横穿整屏（1280 宽），露在胶囊外面 ——
     * 用户看到的就是「dock 有一条很长的细线」。
     *
     * 只扫底栏自身 + 它的直接子层（不碰页面树、不改布局，所以不会让拼多多那种
     * RN 页面重排），只摘背景 drawable。高度上限 8dp，宽下限 60% 屏宽，
     * 认错最多是摘掉底栏里一条本来就该透明的装饰线。
     */
    private static void clearBarHairlines(Holder h, int sw, int sh) {
        if (h == null || h.bar == null || sw <= 0) return;
        try {
            int maxH = dp(h.bar, 8f);
            int minW = (int) (sw * 0.6f);
            ArrayDeque<View> q = new ArrayDeque<View>();
            // 从底栏的「外层」开始扫：拼多多那条细线有时候不在底栏自己里面，
            // 而是和底栏同框、紧贴在它上下沿的一个兄弟 View。只往上走一层，
            // 且父容器不能比底栏高太多（避免变成全页扫描）。
            View start = h.bar;
            try {
                android.view.ViewParent pp = h.bar.getParent();
                if (pp instanceof ViewGroup) {
                    ViewGroup par = (ViewGroup) pp;
                    View rootv = h.bar.getRootView();
                    if (par != rootv && par.getHeight() > 0
                            && sh > 0 && par.getHeight() <= sh * 0.4f) {
                        start = par;
                    }
                }
            } catch (Throwable ignored) {
            }
            q.add(start);
            int budget = 200;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v == h.shield) continue;
                Rect r = windowRectOf(v);
                boolean hair = r.width() >= minW && r.height() > 0 && r.height() <= maxH;
                boolean painted = v.getBackground() != null || v.getForeground() != null;
                if (hair && painted && !FanqieSelfMask.backgroundCleared(v)) {
                    maskBgOnly(v, h, "底栏里那条细线 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 底栏底边到屏幕底之间那一条（系统导航栏 / 手势区）上，宿主自己铺的底色。
     *
     * 阿里云盘的底栏没贴到屏底：日志里底栏 Rect(0,2524-1280,2687)、屏 2772，
     * 底下那 85px 是宿主自己铺的一层色 —— 玻璃只在底栏那一带，露出来的就是这条色带，
     * 用户看到的就是「阿里云盘底色没有去除」。
     *
     * 只认「整宽、就落在这一段里、不高、有底色、不是内容」的层，只摘背景 drawable。
     */
    static void sweepBarGapStrip(ViewGroup root, ViewGroup bar, Holder h,
                                         Rect band, int sw, int sh) {
        if (root == null || bar == null || band == null || sw <= 0 || sh <= 0) return;
        // 0.1.42：以前「底栏本来就贴屏底」时整条跳过 —— 阿里云盘 / 番茄小说那条
        // 恰好压在底栏的下半截（这两家的底栏把系统导航栏一起吃进来了），
        // 于是永远扫不到，用户看到的永远是「框住的地方好大一块底色没去除」。
        // 现在不管底栏贴不贴屏底都跑：扫描窗口从底栏的上半截开始，一直到屏幕最底。
        int scanTop = band.top + Math.max(1, band.height() / 2);
        int maxH = Math.max(dp(bar, 160), sh - scanTop);
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 900;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == root || v == bar) continue;
            if (h != null && (v == h.shield || (h.layer != null && v == h.layer.view()))) continue;
            if (inside(v, bar)) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) continue;
            if (looksLikeContentWidget(v) || scrollable(v)) continue;
            if (FanqieSelfMask.backgroundCleared(v) || FanqieSelfMask.masked(v)) continue;
            if (FanqieSelfMask.effectiveAlpha(v) <= 0.02f) continue;
            Rect r = windowRectOf(v);
            boolean hit = r.width() >= sw * 0.9f && r.height() > 0 && r.height() <= maxH
                    && r.top >= scanTop - dp(v, 6) && r.top < sh;
            if (hit && (v.getBackground() != null || v.getForeground() != null)) {
                maskBgOnly(v, h, "底栏下沿那条底色 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height());
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && vr.bottom <= scanTop) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 底栏自己那一层、以及包着它的容器上带的底色，一起摘掉（只摘背景，不动 alpha、不动子 View）。
     *
     * 小红书 / 闲鱼 / 快手的底栏底色经常不是「旁边某一层」画的，而是底栏自己
     * setBackground 出来的，或者是它外面那层容器画的。普通清扫会跳过底栏本身，
     * 于是怎么扫都扫不掉。这里只认「贴底、整宽、高不过底栏的 2.6 倍」的几何，
     * 认错最多是摘掉一条不该有的背景，绝不会碰到列表 / 视频。
     */
    private static void clearBarSelfBg(Holder h, Rect band, int sw, int sh) {
        if (h == null || h.bar == null || band == null) return;
        if (sw <= 0 || band.height() <= 0) return;
        int maxH = (int) Math.max(band.height() * 2.6f, dp(h.bar, 110f));
        View cur = h.bar;
        // 0.1.42：8 层爬到小红书的 IndexView 有时差一层（中间夹了分页容器 + 内容壳），
        // 放宽到 12 层，保证整屏根容器一定在扫描范围里。
        for (int depth = 0; depth < 12 && cur != null; depth++) {
            try {
                Rect r = windowRectOf(cur);
                boolean wide = r.width() >= sw * 0.6f;
                boolean low = r.bottom >= sh * 0.75f;
                boolean flat = r.height() > 0 && r.height() <= maxH;
                boolean hasPaint = cur.getBackground() != null || cur.getForeground() != null;
                if (wide && low && flat && hasPaint && !FanqieSelfMask.backgroundCleared(cur)) {
                    maskBgOnly(cur, h, "底栏自身底色 " + cur.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                } else if (wide && low && hasPaint && !flat
                        && Hosts.forceBandClear(pkgOfView(h.bar))
                        && cur != h.bar.getRootView()
                        && !FanqieSelfMask.backgroundCleared(cur)) {
                    // 0.1.47：**这里绝对不能再摘。**
                    //
                    // 0.1.46 在这条分支里把「比底栏高很多的整宽祖先」也压透明了，
                    // 结果小红书那层 1280x2772 的 IndexView 被摘掉背景 —— 那是整页的底，
                    // 摘掉之后整页后面只剩窗口底色，用户看到的就是「顶栏和底栏一片黑」。
                    //
                    // 用户报的「底色没去除」从来不是这一层画的：底栏那一条是由
                    // 「和底栏同框的叶子层 / 底栏自己的背景」画的，那些由
                    // killBandLeaves / clearBottomBandBgs / clearBarSelfBg 的第一支处理。
                    // 整屏根容器只记一笔日志，永远不碰。
                    if (h.tick % 50 == 0) {
                        Glass.log("Dock:整屏祖先带底色，不摘（摘了整页会发黑） "
                                + cur.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                } else if (wide && low && hasPaint && !flat && h.tick % 50 == 0) {
                    // 这一层也画着底色，只是这一家不在强行清扫名单里，不动它。
                    Glass.log("Dock:底栏祖先带底色（这家不做强行清扫，跳过） "
                            + cur.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
            } catch (Throwable ignored) {
            }
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
    }

    /**
     * 底栏这一带上「最上面那一层」如果自己就是一块纯色底 / 遮罩，把它的底色摘掉。
     *
     * 为什么要有这一条：clearBottomBandBgs / clearBarSelfBg 都是按几何从上往下捞，
     * 认的是「宽、贴底、不高」。可小红书这类宿主会把底栏底色画在一块更高的容器上
     * （日志里那句「底栏祖先带底色但太高没摘 IndexView 1280x2772 上限 548」），
     * 按几何永远捞不到；而它确实是那一带最上面画着的东西。
     *
     * 这里换成点位法：在底栏这一带取 15 个点，看每个点最上面是谁 ——
     * 如果它不是内容（滚动列表 / 视频 / 图片 / 按钮），而是个带背景的容器，
     * 那它就是「盖在内容上面的一层底色」，摘掉它只摘背景、不动 alpha、不动子 View。
     * 点位法天然不会误伤内容：内容在上面时，最上面摸到的就是内容本身。
     */
    private static void punchBandTopPaint(View decor, Holder h, Rect band, int sw, int sh) {
        if (decor == null || h == null || band == null) return;
        if (band.height() <= 0 || sw <= 0 || sh <= 0) return;
        float[] xs = { 0.10f, 0.28f, 0.50f, 0.72f, 0.90f };
        float[] ys = { 0.22f, 0.52f, 0.82f };
        int cleared = 0;
        for (int i = 0; i < xs.length && cleared < 5; i++) {
            for (int j = 0; j < ys.length && cleared < 5; j++) {
                try {
                    int x = Math.max(1, (int) (sw * xs[i]));
                    int y = band.top + Math.max(1, (int) (band.height() * ys[j]));
                    if (y >= sh) continue;
                    View hit = topAt(decor, x, y, h);
                    if (hit == null) continue;
                    if (h.bar != null && inside(hit, h.bar)) continue;
                    View paint = paintLayerOf(hit, decor, h, band, sw);
                    if (paint == null) continue;
                    if (FanqieSelfMask.backgroundCleared(paint)) continue;
                    maskBgOnly(paint, h, "底栏压着的纯色层 " + paint.getClass().getSimpleName()
                            + " " + paint.getWidth() + "x" + paint.getHeight());
                    cleared++;
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** paintLayerOf：从命中的那一层往上找「真正在画这块底色的那一层」。 */
    private static View paintLayerOf(View hit, View decor, Holder h, Rect band, int sw) {
        if (hit == null || decor == null) return null;
        View cur = hit;
        int guard = 0;
        while (cur != null && cur != decor && guard++ < 8) {
            // 内容 / 视频 / 图片 / 文字一律不碰：那本来就是画面的一部分。
            if (cur instanceof android.view.SurfaceView
                    || cur instanceof android.view.TextureView
                    || cur instanceof android.widget.ImageView
                    || cur instanceof android.widget.TextView
                    || cur instanceof android.widget.EditText
                    || cur instanceof android.widget.Button
                    || cur instanceof android.widget.ListView
                    || cur instanceof android.widget.ScrollView) {
                return null;
            }
            String cn0 = cur.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn0.contains("recycler") || cn0.contains("listview")
                    || cn0.contains("viewpager") || cn0.contains("webview")) {
                return null;
            }
            if (scrollable(cur) || insideScrolling(cur)) return null;
            if (looksLikeContentWidget(cur)) return null;
            if (cur.getBackground() != null || cur.getForeground() != null) {
                Rect r = rectIn(cur, decor);
                // 太高的一层不在这儿摘（可能是页面根 / 窗口底），交给 clearBarSelfBg 的兜底。
                // 必须「贴着这一带的最底」——底栏底色永远是贴底的；
                // 信息流里的卡片只是正好划过这一段，不会被当成底色。
                boolean anchoredBottom = r.bottom >= band.bottom - dp(cur, 6);
                if (anchoredBottom && r.width() >= sw * 0.85f && r.height() > 0
                        && r.height() <= Math.max(band.height() * 6, dp(cur, 300))) {
                    return cur;
                }
                return null;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return null;
    }

    /**
     * 把「底栏这一带」上还活着的层打一份清单（每 10 秒一次）。
     *
     * 用户催了几轮「小红书底色就是去不掉」，而日志里连一条「底栏底色摘掉」都没有 ——
     * 说明清扫根本没认出那一层。没有现场就只能继续猜，所以这里把这一带每一层的
     * 类名 / 尺寸 / 透明度 / 有没有背景 / 有没有被我们处理过，全打出来。
     */
    private static void dumpBandLayers(Holder h, ViewGroup bar, Rect band, int sw, int sh) {
        if (h == null || bar == null || band == null || band.height() <= 0) return;
        View root = bar.getRootView();
        if (!(root instanceof ViewGroup)) return;
        try {
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add((ViewGroup) root);
            int budget = 900;
            int shown = 0;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v != root && v.getVisibility() != View.VISIBLE) continue;
                Rect r = windowRectOf(v);
                boolean hit = r.width() > 0 && r.height() > 0
                        && r.width() >= sw * 0.6f
                        && r.bottom > band.top - dp(v, 8)
                        && r.top < sh;
                if (hit && shown < 12) {
                    String bg = v.getBackground() == null ? "-"
                            : v.getBackground().getClass().getSimpleName();
                    String fg = v.getForeground() == null ? "-"
                            : v.getForeground().getClass().getSimpleName();
                    Glass.log("Dock:底栏带层 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height() + "@" + r.top + "," + r.bottom
                            + " bg=" + bg + " fg=" + fg
                            + " 原始alpha=" + FanqieSelfMask.effectiveAlpha(v)
                            + (FanqieSelfMask.masked(v) ? " [已压]" : "")
                            + (FanqieSelfMask.backgroundCleared(v) ? " [已摘底色]" : "")
                            + " 子=" + (v instanceof ViewGroup ? ((ViewGroup) v).getChildCount() : 0));
                    shown++;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-band-dump", "Dock:底栏带层清单失败 " + t);
        }
    }

    static void clearBandBgsUnder(ViewGroup root, ViewGroup bar, Holder h,
                                          Rect band, int sw, int sh) {
        if (root == null || bar == null || band == null) return;
        if (band.height() <= 0 || band.width() < sw * 0.5f) return;
        // 快手 / 小红书 / 闲鱼 底下那条色带常常是「底栏 + 导航栏」一起的一个容器，
        // 高度是底栏的 1.8 倍左右，卡 1.35 倍永远漏掉 —— 用户眼里就是「那条底色怎么还在」。
        int maxH = (int) Math.max(band.height() * 2.4f, dp(bar, 96f));
        String hostPkg = pkgOfView(bar);
        boolean force = Hosts.forceBandClear(hostPkg);
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 700;
        int cleared = 0;
        while (!q.isEmpty() && budget-- > 0 && cleared < 24) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (v == h.shield) continue;
            try {
                if (h.layer != null && v == h.layer.view()) continue;
            } catch (Throwable ignored) {
            }
            if (inside(v, bar)) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView) continue;
            if (scrollable(v) || insideScrolling(v)) {
                // 小红书 / 闲鱼 / 快手的底栏底色容器就挂在列表 / 分页里，整段跳过等于
                // 「底色永远去不掉」。这三家只按几何（整宽 + 贴着底栏 + 不太高）放行，
                // 而且只摘背景 drawable。
                if (!force) continue;
                Rect fr = windowRectOf(v);
                if (fr.height() <= 0 || fr.height() > maxH) continue;
            }
            if (looksLikeContentWidget(v)) {
                if (!force) continue;
                Rect cr0 = windowRectOf(v);
                if (cr0.height() <= 0 || cr0.height() > maxH) continue;
            }
            if (FanqieSelfMask.backgroundCleared(v)) continue;
            if (FanqieSelfMask.effectiveAlpha(v) <= 0.01f) continue;
            Rect r = windowRectOf(v);
            if (v.getBackground() == null && v.getForeground() == null) {
                // 没有 background / foreground，却是自己 onDraw 里填了一条纯色（小红书「我」
                // 页底部那条、导航栏那条最常见）：以前这里直接 continue，所以怎么扫都扫不掉。
                // 只在 force 宿主、且这一层是「叶子 + 整宽 + 贴着屏幕最底 + 不高」时才压 alpha，
                // 认错最多是那一条透明，绝不会把列表 / 视频 / 内容压掉。
                boolean leafContainer = !(v instanceof ViewGroup)
                        || ((ViewGroup) v).getChildCount() == 0;
                if (force && leafContainer
                        && !(v instanceof android.view.SurfaceView)
                        && !(v instanceof android.view.TextureView)
                        && r.width() >= sw * 0.85f && r.height() > 0 && r.height() <= maxH
                        && r.top >= band.top - (int) (band.height() * 1.2f)
                        && r.bottom >= band.top + band.height() / 2
                        && r.bottom <= sh + dp(v, 4)) {
                    String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                    boolean content = cn.contains("recycler") || cn.contains("list")
                            || cn.contains("pager") || cn.contains("web")
                            || cn.contains("video") || cn.contains("player")
                            || cn.contains("image") || cn.contains("photo")
                            || cn.contains("surface");
                    if (!content) {
                        maskOnce(v, h, "底部自绘色条 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                        cleared++;
                    }
                }
                continue;
            }
            // 0.1.17：以前还要求 r.bottom <= band.bottom + 10dp。
            // 可快手 / 闲鱼 / 小红书那条色带常常一直铺到系统导航栏，bottom 比底栏低一截，
            // 这条一律不成立 —— 用户看到的就是「底色又全部回来了」。现在只要求
            // 「从底栏上沿往下、整宽、不太高」，铺到屏幕最底的那条也一起摘。
            boolean hit = r.width() >= sw * 0.85f && r.height() > 0 && r.height() <= maxH
                    && r.top >= band.top - (int) (band.height() * 1.2f)
                    && r.bottom >= band.bottom - dp(v, 16)
                    && r.bottom <= sh + dp(v, 4);
            if (hit) {
                maskBgOnly(v, h, "铺底底栏带 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height(), force);
                cleared++;
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && vr.bottom < band.top - dp(v, 12)) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 底栏中间那颗原生浮动按钮（闲鱼的黄色「发布」、贴吧的「+」）。
     *
     * 它常常不在底栏那条里，而是浮在底栏上方单独一层：我们把整条底栏压透明也压不到它，
     * 用户看到的就是「中间的原生按钮没有去掉」。这里按几何认一颗：
     * 屏幕水平居中、竖直方向落在底栏这一带（或紧贴底栏上沿）、可点、宽度不到屏宽一半。
     * 认出来就压掉，并把点击转给它（我们自己那格画「＋」）。
     */
    private static void maskCenterAction(ViewGroup bar, Holder h, Rect band, int sw, int sh) {
        try {
            // 只有「中间那格是发布 / +」的宿主才去找那颗浮动按钮。
            // 别的宿主（信息流里贴底的卡片也是可点的、也在屏幕中间）一律不碰，
            // 免得把内容里的按钮当底栏按钮压掉。
            // 0.1.42：贴吧的＋不在 tab 列表里，选中格也常读不出来，
            // 以前 centerPlusSlot 判 false 就整段不跑，于是「原生那一块＋」一直在。
            // 贴吧点名了就无条件按几何去找（只在这一家里开，别的宿主不变）。
            // 0.1.68：闲鱼那颗黄色的「卖闲置」也纳进来。它靠 centerPlusSlot 判定，
            // 而那个值要读到中间格是「发布」才成立 —— 冷启动 / 切页时经常读不出来，
            // 于是整段直接 return，按钮就露出来了（用户：「压的不够彻底，老是会跑出来，
            // 重开应用有时候没有」）。闲鱼点名无条件按几何去找，和贴吧同一个待遇。
            String pkgBar = pkgOfView(bar);
            if (!h.centerPlusSlot && !Hosts.centerPlusAlways(pkgBar)) {
                if (h.centerAction != null) {
                    h.centerAction = null;
                    h.centerMasked = false;
                }
                return;
            }
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup) || band == null) return;
            View action = h.centerAction;
            if (action != null && (action.getWidth() > sw * 0.40f
                    || action.getHeight() > Math.max(band.height() * 2.2f, dp(bar, 96f)))) {
                // 认错的宽横条（快手日志 574x62）不是＋：丢掉重认，
                // 不然点＋转发给它永远没反应、还把它压没了。
                if (FanqieSelfMask.masked(action)) FanqieSelfMask.restore(action);
                action = null;
                h.centerAction = null;
                h.centerMasked = false;
            }
            if (action != null && !action.isAttachedToWindow()) {
                action = null;
                h.centerAction = null;
                h.centerMasked = false;
            }
            if (action == null) {
                action = findCenterAction((ViewGroup) root, bar, h, band, sw, sh);
                if (action != null) {
                    h.centerAction = action;
                    h.centerMasked = false;
                }
            }
            if (action == null) return;
            // 0.1.41：以前这里只要「那颗图已经压住了」就直接 return，于是下面两段清扫
            // （外层链 + 中间的底板）只跑得到第一次 —— 第一次布局还没稳、量出来的矩形不对，
            // 之后就再没机会了。贴吧那个「＋」正是这么漏的：日志里刷了几十行
            // 「中间那颗原生按钮已去掉 TbImage 42x42」，外面那块板一次都没被碰过。
            // 现在改成：图压住了也继续往下跑清扫，只是不再重复压它。
            if (FanqieSelfMask.effectiveAlpha(action) > 0.02f && !FanqieSelfMask.masked(action)) {
                FanqieSelfMask.mask(action);
                h.centerMasked = true;
                Glass.log("Dock:中间那颗原生按钮已去掉 " + action.getClass().getSimpleName()
                        + " " + action.getWidth() + "x" + action.getHeight());
            }
            // 「＋」常常是「可点容器 + 里面一张图 + 外面还套着阴影 / 外发光层」：
            // 只压里面那张图，容器自己那块底色和阴影还留着，用户看到的就是
            // 「原生的中间按钮还是没有去掉」（贴吧 / 小红书 报了整整两轮）。
            //
            // 0.1.37：从这颗按钮往上连压四层，每一层都要「还在这一格中间、没比上一层大太多」。
            // 宽高都卡在上一层的 2.4 倍以内（且不超过半屏宽 / 一格半高），所以最坏也只是把
            // 这一格里的东西压掉，压不到旁边的 tab。
            try {
                View cur = action;
                int guard = 0;
                while (guard++ < 4) {
                    ViewParent pp = cur.getParent();
                    if (!(pp instanceof View)) break;
                    View parent = (View) pp;
                    if (parent == h.bar || inside(h.bar, parent)) break;
                    if (parent == h.shield) break;
                    try {
                        if (h.layer != null && parent == h.layer.view()) break;
                    } catch (Throwable ignored) {
                    }
                    Rect ar = windowRectOf(action);
                    Rect pr = windowRectOf(parent);
                    if (pr.width() <= 0 || pr.height() <= 0) break;
                    int maxW = Math.min((int) (sw * 0.5f),
                            (int) (Math.max(ar.width(), dp(parent, 56f)) * 2.8f));
                    int maxH = Math.min((int) (band.height() * 2.2f),
                            (int) (Math.max(ar.height(), dp(parent, 56f)) * 2.8f));
                    boolean tight = pr.width() <= maxW && pr.height() <= maxH
                            && Math.abs(pr.centerX() - ar.centerX()) <= dp(parent, 14);
                    if (!tight) break;
                    if (looksLikeContentWidget(parent) || hasVideoSurface(parent, 2)) break;
                    if (FanqieSelfMask.effectiveAlpha(parent) > 0.02f && !FanqieSelfMask.masked(parent)) {
                        FanqieSelfMask.mask(parent);
                        Glass.log("Dock:中间那颗原生按钮的外层已去掉 "
                                + parent.getClass().getSimpleName()
                                + " " + pr.width() + "x" + pr.height());
                    }
                    cur = parent;
                }
            } catch (Throwable ignored) {
            }
            // 0.1.40：贴吧报了两轮「原生那一块＋还在」。它的＋不是一个节点，而是
            // 「自绘块 + 外面套着的底板 + 阴影」一串，认到的那颗 TbImage 只是里面那张图，
            // 外面那块底板既没被 tight 判据收进来（比图大得多），也不是底栏的格子。
            // 这里按几何再扫一遍：屏幕中线附近、落在底栏这一带（允许凸出一格）、
            // 四四方方、带底色或自绘的块 —— 一律压掉。只对「中间那格是＋」的宿主跑。
            maskCenterBlock(bar, h, band, sw, sh);
            // 0.1.46：贴吧 / 闲鱼这种「中间那颗原生＋」，要是下一版还没压干净，
            // 这份清单能直接指出屏幕中线那一带还有哪一层在画（每个宿主每次启动只打一份）。
            if (Hosts.centerPlusAlways(pkgOfView(bar))) dumpCenterArea(bar, h, band, sw, sh);
        } catch (Throwable t) {
            Glass.warnOnce("dock-center", "Dock:中间按钮处理出错 " + t);
        }
    }

    /**
     * 底栏中间那块「底板」的几何清扫（贴吧 / 小红书的原生＋外壳）。
     */
    private static void maskCenterBlock(ViewGroup bar, Holder h, Rect band, int sw, int sh) {
        if (bar == null || h == null || band == null || sw <= 0) return;
        if (!h.centerPlusSlot && !Hosts.centerPlusAlways(pkgOfView(bar))) return;
        View root = bar.getRootView();
        if (!(root instanceof ViewGroup)) return;
        int cx = sw / 2;
        // 0.1.46：贴吧那颗蓝底板 26dp 的中线容差太紧（它常常偏一两像素就溜掉），放到 40dp。
        int tolX = (int) dp(bar, 40f);
        int top = band.top - (int) (band.height() * 1.4f);
        int bottom = Math.min(sh, band.bottom + dp(bar, 10f));
        int minSide = (int) dp(bar, 28f);
        // 0.1.41：贴吧那块蓝底板比里面那张 42x42 的图大得多，170dp 的上限收不进来。
        int maxSide = (int) dp(bar, 300f);
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 3000, hits = 0;
        while (!q.isEmpty() && budget-- > 0 && hits < 10) {
            View v = q.poll();
            if (v == null || v == root || v == bar) continue;
            if (v == h.shield) continue;
            try {
                if (h.layer != null && v == h.layer.view()) continue;
            } catch (Throwable ignored) {
            }
            if (v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (FanqieSelfMask.masked(v) || FanqieSelfMask.effectiveAlpha(v) <= 0.02f) continue;
            if (scrollable(v) || looksLikeContentWidget(v)) continue;
            if (v instanceof android.widget.TextView || v instanceof android.widget.EditText) continue;
            if (hasVideoSurface(v, 1)) continue;
            Rect r = windowRectOf(v);
            boolean squarish = r.width() >= minSide && r.height() >= minSide
                    && r.width() <= maxSide && r.height() <= maxSide
                    && Math.abs(r.width() - r.height()) <= Math.max(r.width(), r.height()) * 0.55f;
            boolean centered = Math.abs(r.centerX() - cx) <= tolX
                    && r.top >= top && r.bottom <= bottom;
            if (squarish && centered) {
                FanqieSelfMask.mask(v);
                hits++;
                Glass.log("Dock:中间那块底板已去掉 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height());
                // 这颗底板外面常常还套着一层「阴影 / 外发光」容器，尺寸比它大一圈，
                // 单看它自己不满足「四四方方」，但一起压掉才不会留一圈淡边。
                View cur = v;
                for (int up = 0; up < 2; up++) {
                    ViewParent pp = cur.getParent();
                    if (!(pp instanceof View)) break;
                    View pv = (View) pp;
                    if (pv == bar || pv == root || pv == h.shield) break;
                    try {
                        if (h.layer != null && pv == h.layer.view()) break;
                    } catch (Throwable ignored) {
                    }
                    Rect pr2 = windowRectOf(pv);
                    Rect cr = windowRectOf(cur);
                    if (pr2.width() <= 0 || pr2.height() <= 0) break;
                    if (pr2.width() > cr.width() * 1.9f || pr2.height() > cr.height() * 1.9f) break;
                    if (Math.abs(pr2.centerX() - cx) > tolX) break;
                    if (pr2.top < top || pr2.bottom > bottom) break;
                    if (looksLikeContentWidget(pv) || hasVideoSurface(pv, 2)) break;
                    if (!FanqieSelfMask.masked(pv) && FanqieSelfMask.effectiveAlpha(pv) > 0.02f) {
                        FanqieSelfMask.mask(pv);
                        hits++;
                        Glass.log("Dock:中间那块底板的外壳也去掉 "
                                + pv.getClass().getSimpleName()
                                + " " + pr2.width() + "x" + pr2.height());
                    }
                    cur = pv;
                }
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && vr.bottom < top) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 屏幕中线这一带「还有哪一层在画」—— 只给「中间那格是＋」的宿主打，每个宿主一次。
     *
     * 目的不是修，是让下一份日志能直接指到那一层：类名、位置、尺寸、有没有底色、
     * 是不是被我们压过了。用户那边装上、进这一页就能拿到。
     */
    private static final java.util.HashSet<String> DUMP_CENTER = new java.util.HashSet<String>();

    private static void dumpCenterArea(ViewGroup bar, Holder h, Rect band, int sw, int sh) {
        if (bar == null || band == null || sw <= 0) return;
        String pkg = pkgOfView(bar);
        if (pkg == null) return;
        synchronized (DUMP_CENTER) {
            if (!DUMP_CENTER.add(pkg)) return;
        }
        try {
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            int cx = sw / 2;
            int tolX = (int) dp(bar, 60f);
            int top = band.top - (int) (band.height() * 2.0f);
            int bottom = Math.min(sh, band.bottom + dp(bar, 12f));
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 3000, n = 0;
            while (!q.isEmpty() && budget-- > 0 && n < 14) {
                View v = q.poll();
                if (v == null || v == root) continue;
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                Rect r = windowRectOf(v);
                boolean near = r.width() > 0 && r.height() > 0
                        && Math.abs(r.centerX() - cx) <= tolX
                        && r.top >= top && r.bottom <= bottom;
                if (near) {
                    n++;
                    String bg = v.getBackground() == null ? "none"
                            : v.getBackground().getClass().getSimpleName();
                    Glass.log("Dock:中线那带 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height()
                            + "@" + r.left + "," + r.top
                            + " bg=" + bg
                            + " alpha=" + FanqieSelfMask.effectiveAlpha(v)
                            + (FanqieSelfMask.masked(v) ? " 已压" : "")
                            + (v.isClickable() ? " 可点" : ""));
                }
                if (v instanceof ViewGroup && r.height() > 0 && r.bottom >= top) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dump-center-err", "中线清单出错 " + t);
        }
    }

    private static View findCenterAction(ViewGroup root, ViewGroup bar, Holder h,
                                         Rect band, int sw, int sh) {
        try {
            int cx = sw / 2;
            int tolX = Math.max(1, (int) (sw * 0.22f));
            int lowLimit = band.top - (int) (band.height() * 1.6f);  // 底栏上沿再往上一格半
            int highLimit = Math.min(sh, band.bottom + Math.max(dp(root, 12), band.height()));
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 9000;
            View best = null;
            int bestArea = Integer.MAX_VALUE;
            View looseBest = null;
            int looseArea = Integer.MAX_VALUE;
            String pkg = pkgOfView(root);
            boolean inlinePlusHost = Hosts.inlinePlus(pkg);
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                boolean skipSubtree = true;
                if (v != root) {
                    if (v == h.shield) continue;
                    try {
                        if (h.layer != null && v == h.layer.view()) continue;
                    } catch (Throwable ignored) {
                    }
                    skipSubtree = inside(v, h.bar);
                    // 点击可能挂在外层容器上（贴吧的「＋」就是一个可点容器包着一张图，
                    // 自己 isClickable() 是 false），所以往上一路看：哪一层可点都算。
                    // 0.1.18：从四层放到六层 —— 贴吧那颗实心＋外面套了三层容器，
                    // 只看四层还是会漏，这就是「原生＋一直还在」的原因。
                    boolean pressable = v.isClickable();
                    ViewParent pp = v.getParent();
                    for (int up = 0; !pressable && up < 6 && pp instanceof View; up++) {
                        if (((View) pp).isClickable()) pressable = true;
                        pp = ((View) pp).getParent();
                    }
                    if (!skipSubtree && v.getVisibility() == View.VISIBLE
                            && (pressable || inlinePlusHost)) {
                        Rect r = windowRectOf(v);
                        // 贴吧/闲鱼那颗「＋」常常是个凸出来的圆：允许高出底栏一整个按钮，
                        // 也允许比底栏里那些格子宽一点。
                        if (r.width() > 0 && r.height() > 0
                                && r.width() <= sw * 0.40f && r.height() <= Math.max(band.height() * 2.2f, dp(root, 96f))
                                && r.centerX() >= cx - tolX && r.centerX() <= cx + tolX
                                && r.top >= lowLimit && r.bottom <= highLimit
                                && !scrollable(v)
                                && !(v instanceof android.widget.EditText)
                                && !(v instanceof android.widget.TextView)) {
                            int area = r.width() * r.height();
                            int score = area + (r.centerX() - cx) * (r.centerX() - cx) * 4;
                            if (pressable && score < bestArea) { bestArea = score; best = v; }
                            // 不可点、但「是颗方方正正的方块、就在底栏中间那一带」：
                            // 贴吧那颗＋的自绘块就是这种（点击在外层，块本身既不可点也不带字）。
                            // 只给 inlinePlus 的宿主放行，别的宿主不碰，免得压掉信息流里的卡片。
                            boolean squarish = Math.abs(r.width() - r.height())
                                    <= Math.max(r.width(), r.height()) * 0.4f;
                            if (!pressable && inlinePlusHost && squarish
                                    && r.width() >= dp(v, 28f)
                                    && area < looseArea) {
                                looseArea = area;
                                looseBest = v;
                            }
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    Rect vr = windowRectOf(v);
                    if (vr.height() > 0 && vr.bottom < lowLimit) continue;
                    if (v != root && v.getVisibility() != View.VISIBLE) continue;
                    if (v != root && vr.width() > 0 && (vr.right <= 0 || vr.left >= sw)) continue;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            if (best != null) return best;
            if (looseBest != null) {
                Glass.log("Dock:中间那颗原生按钮（几何兜底）" + looseBest.getClass().getSimpleName()
                        + " " + looseBest.getWidth() + "x" + looseBest.getHeight());
            }
            return looseBest;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 这个 View 属于哪个宿主包。 */
    private static String pkgOfView(View v) {
        try {
            Activity a = activityOf(v.getContext());
            return a == null ? null : a.getPackageName();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 只扫「画在底栏上面」的那些层（z 序在底栏之后），压在底栏这一带上的装饰就压掉。
     *
     * 为什么按 z 序而不是按类名 / 按扫描带：
     *  - 频道页下拉时那层半透明是 QQ 临时加的，类名不固定、还会换实例，按名字认总会漏；
     *  - 它常常挂在列表 / 分页里，按「不在滚动容器里」过滤又会被整条跳过；
     *  - 内容（视频、列表）永远画在底栏下面，按 z 序分就能只动装饰、不碰内容。
     */
    private static void sweepAboveBar(ViewGroup decor, Holder h, Rect band, int sh) {
        if (h == null || h.bar == null || decor == null || band == null) return;
        try {
            List<View> chain = new ArrayList<>();
            View cur = h.bar;
            int guard = 0;
            while (cur != null && cur != decor && guard++ < 40) {
                chain.add(0, cur);
                ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            if (cur != decor || chain.isEmpty()) return;
            sweepAboveNode(decor, chain, 0, h, band, sh);
        } catch (Throwable t) {
            Glass.warnOnce("dock-above", "QQ:底栏上方清扫出错 " + t);
        }
    }

    private static void sweepAboveNode(ViewGroup g, List<View> chain, int depth,
                                       Holder h, Rect band, int sh) {
        if (g == null || depth >= chain.size()) return;
        View pathChild = chain.get(depth);
        int idx = g.indexOfChild(pathChild);
        if (idx < 0) return;
        if (pathChild instanceof ViewGroup) {
            sweepAboveNode((ViewGroup) pathChild, chain, depth + 1, h, band, sh);
        }
        // 路径之后的兄弟：在 z 序上画在底栏上面。
        for (int i = idx + 1; i < g.getChildCount(); i++) {
            sweepAboveSubtree(g.getChildAt(i), h, band, sh, 0);
        }
    }

    private static void sweepAboveSubtree(View v, Holder h, Rect band, int sh, int depth) {
        if (v == null || depth > 14) return;
        if (v == h.shield) return;
        try {
            if (h.layer != null && v == h.layer.view()) return;
        } catch (Throwable ignored) {
        }
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) return;
        if (FanqieSelfMask.effectiveAlpha(v) <= 0.02f) return;
        Rect r = windowRectOf(v);
        if (r.width() <= 0 || r.height() <= 0) return;
        if (!Rect.intersects(r, band)) return;

        // 只处理严格贴在底部这一带的层：往上盖一大片的是页面本身，绝不碰。
        boolean nearBand = r.top >= band.top - dp(v, 12)
                && r.bottom <= sh + dp(v, 4)
                && r.height() <= Math.max(band.height() * 3, dp(v, 160));
        boolean interactive = v.isClickable() || v instanceof TextView
                || v instanceof ImageView || v instanceof EditText
                || v instanceof android.widget.Button;
        boolean wide = r.width() >= band.width() * 0.5f;
        if (nearBand && wide && !interactive
                && !FanqieSelfMask.masked(v) && !FanqieSelfMask.backgroundCleared(v)) {
            boolean hasBg = v.getBackground() != null || v.getForeground() != null;
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            boolean hint = cn.contains("blur") || cn.contains("scrim") || cn.contains("mask")
                    || cn.contains("shadow") || cn.contains("gradient") || cn.contains("tabbar")
                    || cn.contains("bottom") || cn.contains("nav") || cn.contains("systembar")
                    || cn.contains("placeholder") || cn.contains("divider");
            // 自绘的装饰层（没有 background，onDraw 里自己画渐变 / 半透明）：
            // 是系统基础 View 的子类、够宽、不可点、就在底栏这一带 —— 也压掉。
            boolean plainView = !hasChildren(v) && !v.isClickable()
                    && v.getClass().getName().startsWith("android.view.");
            if (hasBg || hint || plainView) {
                if (hasChildren(v)) {
                    if (hasBg) {
                        // 容器只摘底色，里面的东西照常画。
                        maskBgOnly(v, h, "底栏上方容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                } else {
                    clearBandLayer(v, h, "底栏上方装饰 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
            } else if (!hasChildren(v) && v.getClass() == View.class
                    && r.bottom >= sh - dp(v, 4) && r.width() >= band.width() * 0.9f) {
                // 最底那一条上的"素 View"（没有背景、自己也不画内容）：基本都是宿主铺的
                // 占位层。联系人 / 动态页导航栏那条底色就常是它。
                maskOnce(v, h, "底栏占位层 " + r.width() + "x" + r.height());
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                sweepAboveSubtree(g.getChildAt(i), h, band, sh, depth + 1);
            }
        }
    }

    /**
     * 屏幕最底下那一条上的不透明宽条，一律清掉底色。
     *
     * 用户报的两条都在这条带上：
     *   · 频道 tab 底部那块不是透明的灰 —— QQ 在底栏这一带铺了一层**不透明**容器，
     *     上一版的判据里只认「半透明」或类名带 blur 的，所以一直漏；
     *   · 联系人 / 动态 tab 系统导航栏那条底色 —— 窗口颜色已经设成透明了，
     *     剩下的是宿主自己在导航栏高度上铺的一层 View。
     *
     * 只认几何：整屏宽、贴着屏幕最底、高度不超过「导航栏 + 一小截」。
     * 这个位置不可能是页面内容（内容永远在底栏上面），压掉不会伤到内容：
     * 容器只摘背景（子 View 照常画），叶子才压 alpha。
     */
    private static void sweepBottomStrip(ViewGroup root, Holder h, int sw, int sh) {
        if (root == null || h == null || sw <= 0 || sh <= 0) return;
        int navH = dp(root, 32);
        try {
            android.view.WindowInsets insets = root.getRootWindowInsets();
            if (insets != null && Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.navigationBars());
                if (bars != null) navH = Math.max(navH, bars.bottom);
            }
        } catch (Throwable ignored) {
            navH = Math.max(navH, dp(root, 48));
        }
        int maxH = Math.max(navH * 3, dp(root, 72));
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 1200;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == root || v == h.shield || v == h.bar) continue;
            try {
                if (h.layer != null && v == h.layer.view()) continue;
            } catch (Throwable ignored) {
            }
            if (inside(v, h.bar)) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView) continue;
            Rect r = windowRectOf(v);
            if (r.width() <= 0 || r.height() <= 0) continue;
            boolean strip = r.width() >= sw * 0.92f
                    && r.height() <= maxH
                    && r.bottom >= sh - dp(v, 4)
                    && r.top >= sh - maxH - dp(v, 8);
            if (strip && FanqieSelfMask.effectiveAlpha(v) > 0.01f && !scrollable(v)) {
                if (hasChildren(v)) {
                    if (v.getBackground() != null) {
                        maskBgOnly(v, h, "底部条容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                } else if (!v.isClickable() && !(v instanceof TextView)
                        && !(v instanceof ImageView) && !(v instanceof EditText)) {
                    clearBandLayer(v, h, "底部条 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                Rect vr = windowRectOf(v);
                // 整棵子树都在这条带上面 → 不用往下看了（QQ 首页上千个节点，全扫会掉帧）。
                if (vr.height() > 0 && vr.bottom < sh - maxH - dp(v, 8)) continue;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 系统导航栏那一条（屏幕最底）上宿主自己铺的东西。
     *
     * 用户报「联系人 / 动态页的导航栏还是有背景」：这两页 QQ 除了给窗口设不透明导航栏色，
     * 有的版本还在导航栏高度上自己铺一层占位 View（深色模式更明显）。把样式改成透明之后，
     * 留下来的就是这一层 —— 它不在底栏那一带里，前面的伴生层清扫摸不到。
     *
     * 只认：宽度接近整屏、贴着屏幕最底、高度不超过导航栏的两倍多、不在滚动容器里、而且
     * 自己有背景（没有背景的裸 View 压不压都一样，不碰）。
     */
    private static void sweepNavStrip(ViewGroup root, ViewGroup bar, Holder h, int sw, int sh) {
        if (root == null || sw <= 0 || sh <= 0) return;
        int navH;
        try {
            Context ctx = bar.getContext();
            Activity act = null;
            while (ctx instanceof ContextWrapper) {
                if (ctx instanceof Activity) { act = (Activity) ctx; break; }
                ctx = ((ContextWrapper) ctx).getBaseContext();
            }
            navH = act == null ? 0 : navigationBarInsetBottom(act);
        } catch (Throwable t) {
            navH = 0;
        }
        if (navH <= 0) navH = dp(root, 48);
        Rect strip = new Rect(0, sh - navH * 4, sw, sh);
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 900;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (v == h.shield) continue;
            try {
                if (h.layer != null && v == h.layer.view()) continue;
            } catch (Throwable ignored) {
            }
            boolean inBarBranch = inside(v, bar);
            if (!inBarBranch && !FanqieSelfMask.masked(v) && !FanqieSelfMask.backgroundCleared(v)
                    && v.getVisibility() == View.VISIBLE
                    && !looksLikeContentWidget(v)
                    && FanqieSelfMask.effectiveAlpha(v) > 0.01f) {
                Rect r = windowRectOf(v);
                boolean band = r.width() >= sw * 0.9f && r.height() > 0
                        && r.height() <= navH * 3.2f
                        && r.bottom >= sh - dp(v, 3);
                if (band && v.getBackground() != null) {
                    // 诊断：这一层是什么、为什么没压（每页只打一次，别刷屏）。
                    diagNav(h, v, r, sw, sh);
                    if (hasChildren(v)) {
                        // 容器只摘底色：**不管它在不在滚动容器里都安全** ——
                        // 只摘背景 drawable，子 View 一个都不动。
                        // 上一版这里要求"不在滚动容器里"，而导航栏那一条上的占位层
                        // 恰恰常常挂在列表 / 分页里，于是整条判据一直被跳过。
                        maskBgOnly(v, h, "导航栏容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    } else if (!v.isClickable() && !(v instanceof TextView)
                            && !(v instanceof ImageView) && !(v instanceof android.widget.Button)) {
                        clearBandLayer(v, h, "导航栏底色 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                }
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && !Rect.intersects(vr, strip)) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 「内容已经铺到底栏下面」时的导航栏那一条。
     *
     * 平时 sweepNavStrip 只在没让位的时候跑，可这些宿主一旦让位（内容铺到底），
     * 导航栏那一条上宿主自己铺的底色 / 遮罩还在 —— 用户报的「得物 / Instagram
     * 系统导航栏背景没有透明」就是这一条。
     *
     * 让位状态下只认「不是内容」的层：整屏宽、贴着屏幕底、高度不超过导航栏三倍，
     * 而且不在列表 / 分页里（列表本体是内容，摘它的底色会让内容透掉）。
     */
    private static void sweepNavStripUnder(ViewGroup root, ViewGroup bar, Holder h, int sw, int sh) {
        if (root == null || bar == null || sw <= 0 || sh <= 0) return;
        int navH = dp(bar, 48);
        try {
            android.view.WindowInsets insets = bar.getRootWindowInsets();
            if (insets != null && Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.navigationBars());
                if (bars != null) navH = Math.max(navH, bars.bottom);
            }
        } catch (Throwable ignored) {
        }
        // 放宽到 4 倍导航栏高：快手 / 小红书这些把「导航栏那一条」和底栏一起包在
        // 同一个容器里，那条容器比三倍导航栏高一点，卡死 3 倍就一直摘不到它的底色。
        final int maxH = Math.max(navH * 4, dp(bar, 120));
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 900;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (h != null) {
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
            }
            if (inside(v, bar)) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            // 导航栏那一条上的遮罩 / 占位层经常挂在列表 / 分页里。以前整条跳过，
            // 于是 Instagram 系统导航栏那条底色永远去不掉。这里只摘背景 drawable
            // （maskBgOnly），子 View 一个都不动，所以放行是安全的。
            if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) continue;
            // 内容控件不碰（列表的加载页脚、下拉刷新、播放器这些：日志里淘宝那个
            // TBDefaultLoadMoreFooter 就是从这里被摘掉底色的）。
            if (looksLikeContentWidget(v)) continue;
            if (FanqieSelfMask.masked(v) || FanqieSelfMask.backgroundCleared(v)) continue;
            if (FanqieSelfMask.effectiveAlpha(v) <= 0.01f) continue;
            Rect r = windowRectOf(v);
            boolean hit = r.width() >= sw * 0.9f && r.height() > 0 && r.height() <= maxH
                    && r.bottom >= sh - dp(v, 4) && r.top >= sh - maxH - dp(v, 16);
            if (hit) {
                if (hasChildren(v)) {
                    if (v.getBackground() != null) {
                        maskBgOnly(v, h, "铺底导航栏容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                } else if (!v.isClickable() && !(v instanceof TextView)
                        && !(v instanceof ImageView) && !(v instanceof EditText)
                        && !(v instanceof android.widget.Button)) {
                    clearBandLayer(v, h, "铺底导航栏底色 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && vr.bottom < sh - maxH - dp(v, 16)) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 底部那一条上的「细线」。
     *
     * 用户报的「拼多多 / Instagram 底色去掉了，但会有一条长长的细线」：那是宿主在底栏
     * 上沿铺的分隔线 / 阴影，高度只有 1~3px、贴在底栏这一带的顶上，不在底栏里，
     * 前面的清扫要么把它当"太薄的内容"跳过，要么因为让位之后整轮清扫不跑而漏掉。
     * 这里按几何单独收：屏幕宽度的 60% 以上、高度不超过 6dp、落在底栏这一带（含上沿
     * 一点）的细条，一律摘底色；没有底色、自己也不画字 / 图的，才压 alpha。
     */
    private static void clearThinLines(ViewGroup root, ViewGroup bar, Holder h, Rect band, int sw, int sh) {
        if (root == null || band == null || sw <= 0 || sh <= 0) return;
        int maxThin = dp(bar, 6);
        int top = Math.max(0, band.top - dp(bar, 20));
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 900;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (h != null) {
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
            }
            if (inside(v, bar)) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) continue;
            if (scrollable(v) || insideScrolling(v)) continue;
            if (FanqieSelfMask.masked(v) || FanqieSelfMask.backgroundCleared(v)) continue;
            if (FanqieSelfMask.effectiveAlpha(v) <= 0.01f) continue;
            Rect r = windowRectOf(v);
            boolean thin = r.height() > 0 && r.height() <= maxThin
                    && r.width() >= sw * 0.6f
                    && r.bottom >= top && r.top <= sh;
            if (!thin) {
                if (v instanceof ViewGroup) {
                    Rect vr = windowRectOf(v);
                    if (vr.height() > 0 && vr.bottom < top) continue;
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
                continue;
            }
            if (v.getBackground() != null || v.getForeground() != null) {
                maskBgOnly(v, h, "底栏上沿细线 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height());
            } else if (!v.isClickable() && !hasChildren(v)
                    && !(v instanceof TextView) && !(v instanceof ImageView)) {
                maskOnce(v, h, "底栏上沿细线 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height());
            }
        }
    }

    /**
     * 底栏这一带上的「渐变遮罩」。
     *
     * 抖音 / 快手 / 小红书这类视频流 App 会在底栏上方铺一层黑色渐变（让白字看得清），
     * 它是整屏宽、几十到一百多 dp 高、没有子 View、自己 draw 渐变。内容铺到底栏下面
     * 之后整条清扫不跑，这层就一直留着 —— 玻璃背后不是视频，而是一块压暗的灰。
     *
     * 只认：叶子节点、不可点、不是文字/图标/编辑框、不在列表里、整屏宽、高度不超过
     * 底栏的 2.5 倍、而且就压在底栏这一带上。视频层（SurfaceView / TextureView）不碰。
     */
    private static void clearBandScrims(ViewGroup root, ViewGroup bar, Holder h, Rect band, int sw) {
        if (root == null || band == null || band.height() <= 0 || sw <= 0) return;
        int maxH = Math.max(band.height() * 5 / 2, dp(bar, 120));
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 900;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (h != null) {
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
            }
            if (inside(v, bar)) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) continue;
            if (scrollable(v) || insideScrolling(v)) continue;
            if (FanqieSelfMask.masked(v) || FanqieSelfMask.backgroundCleared(v)) continue;
            if (FanqieSelfMask.effectiveAlpha(v) <= 0.01f) continue;
            Rect r = windowRectOf(v);
            boolean bandTop = r.top >= band.top - dp(v, 8) && r.top <= band.top + band.height() / 2;
            boolean hit = r.width() >= sw * 0.85f && r.height() > 0 && r.height() <= maxH
                    && bandTop && r.bottom >= band.top;
            if (hit && !hasChildren(v) && !v.isClickable()
                    && !(v instanceof TextView) && !(v instanceof ImageView)
                    && !(v instanceof EditText) && !(v instanceof android.widget.Button)) {
                if (v.getBackground() != null || v.getForeground() != null) {
                    maskBgOnly(v, h, "底栏上沿遮罩 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                } else if (!v.getClass().getName().startsWith("android.widget.")) {
                    maskOnce(v, h, "底栏上沿遮罩 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && vr.bottom < band.top - maxH) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /**
     * 整棵树找一遍模糊 / 磨砂类层，凡是压住底栏那一带的都压掉。
     *
     * 只在底栏那一带、够宽、不在滚动容器里、不是卡片那种高度的层才算 ——
     * 频道页下拉时露出来的那层半透明就是这类，它会随页面换一个新实例。
     */
    private static void sweepBlurEverywhere(Holder h, ViewGroup root, Rect band, int sw) {
        if (root == null || band == null) return;
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 1500;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            if (h != null) {
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
            }
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            boolean hint = cn.contains("blur") || cn.contains("scrim") || cn.contains("frost");
            if (hint && v.getVisibility() == View.VISIBLE && h != null
                    && !inside(v, h.bar) && !FanqieSelfMask.masked(v)
                    && FanqieSelfMask.effectiveAlpha(v) > 0.01f) {
                Rect r = windowRectOf(v);
                boolean hit = r.width() >= sw * 0.6f && r.height() > 0
                        && r.height() <= Math.max(band.height() * 4, dp(v, 220))
                        && r.top <= band.bottom && r.bottom >= band.top
                        && !insideScrolling(v);
                if (hit) {
                    maskOnce(v, h, "模糊层 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    private static boolean hasChildren(View v) {
        return v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 0;
    }

    /**
     * 导航栏那一条上的候选层，每页打一条诊断。
     *
     * 用户报的「联系人 / 动态页导航栏还有背景」如果下一次还在，这条日志会直接告诉我们
     * 那块底色到底画在哪一层上（类名 + 尺寸 + 在不在滚动容器里），不用再猜。
     */
    private static void diagNav(Holder h, View v, Rect r, int sw, int sh) {
        if (h == null) return;
        long now = SystemClock.uptimeMillis();
        if (h.navLogged && now - h.navLoggedAt < 20000L) return;
        h.navLogged = true;
        h.navLoggedAt = now;
        Glass.log("Dock:导航栏那条上的层 " + v.getClass().getSimpleName()
                + " " + r.width() + "x" + r.height() + " bottom=" + r.bottom
                + "/" + sh + (insideScrolling(v) ? " 在滚动容器里" : ""));
    }

    /**
     * 把「完全落在底栏这一条里」的宿主层压掉（alpha → 0，登记在 SelfMask，可还原）。
     *
     * 为什么按几何而不是按类名：淘宝 / 闲鱼 / 拼多多 / 得物 / 贴吧 的底栏底图，
     * 有的是底栏容器自己的背景、有的是它 sibling 的一个纯色 View、有的是自绘层。
     * 按类名认永远会漏，按几何认一条：整块都在底栏这一带 → 它就是底栏的一部分。
     * 视频层（SurfaceView / TextureView）和滚动内容不碰。
     */
    /**
     * 原生底栏「让位」：把它自己的高度压成 0，把它占的那一块让给页面内容。
     *
     * 为什么要动高度而不是继续压 alpha / 摘背景：
     * 这几个宿主（淘宝 / 拼多多 / 闲鱼 / 小红书 / 得物 / 贴吧 / Instagram）的页面内容
     * 到原生底栏上沿就结束了。把底栏画透明，露出来的是窗口底色 —— 一条死色带，
     * 玻璃背后没有像素，折射和透明度怎么调都是「还有一层底色」。
     * 底栏让位以后内容会真正铺到屏幕最底，玻璃背后就是画面本身。
     *
     * 只对「纯底栏」做：子树里不能藏着页面主体（有些 TabHost 自己就是内容容器，
     * 高度压成 0 会把整页内容一起压没），所以先过一遍结构检查。
     */
    /**
     * 0.1.70 / 0.1.71 的让位流程（原样接回来）。
     *
     * 0.1.73 把整条「让位」路线撤掉了，原因是它在拼多多 / 抖音 / 结算栏那几处会反复改布局。
     * 但用户 0.1.76 点名：贴吧 / 淘宝 / 闲鱼 / 小红书在各自那一版（贴吧/闲鱼/小红书 0.1.70、
     * 淘宝 0.1.71）是正常的 —— 那几版它们就是走这条让位流程的。
     *
     * 所以这里把那一版的原流程整段接回来，**只给这四家用**；其它宿主仍然走下面
     * 「只还原、不动页面」的新路线，多动一下都不会发生。
     */
    private static void takeOverBandLegacy(Activity act, Holder h) {
        if (h == null || h.bar == null) return;
        if (!DockPrefs.bottomTransparent(act)) return;
        // 用户点名：YouTube 不动（只有折射那条要跟着回 0.1.6）。
        // 0.2.3：原来这里有一句「YouTube 不动」—— YT 的 legacyLayout 是 false，
        // 根本走不到这两个 legacy 流程，那句话是死代码，删掉免得再被当成有效判据。
        // 0.1.42：视频那一格不让位（拼多多「多多视频」/ 淘宝「视频」）。
        // 用户点名：全屏视频画面不需要下沉。这一页 Dock 本来就收着，
        // 让位只会给内容加一个负底边距 —— 画面被拽长、回来时底部多一条，
        // 所以这一格把之前铺过的还回去，老老实实保持原样。
        try {
            if (Hosts.hidesInVideo(act.getPackageName()) && onVideoTabOf(act.getPackageName(), h)) {
                restoreContentPull(h);
                return;
            }
        } catch (Throwable ignored) {
        }
        // 0.1.57（用户第 2 条：番茄小说「短剧界面不要下沉，只是短剧界面」）：
        //
        // 短剧页是一整屏竖版视频，「铺到屏底 / 把容器拉长 / 套负边距」这几手在那一页上
        // 全都会让画面重新排一次 —— 用户看到的就是整页往下沉一截。
        // 那一页本来就没有「底栏上面那条死色」的问题（视频铺满），所以这一页
        // 只保留「底栏归零」（不然原生底栏会冒回来），内容布局一个像素都不碰，
        // 之前铺过的全部还回去。离开短剧页照旧走下面的正常流程。
        try {
            if (Hosts.hasDramaPage(act.getPackageName()) && onDramaTab(h)) {
                if (!h.dramaRestored) {
                    h.dramaRestored = true;
                    restoreContentPull(h);
                    restoreLayoutPulls(h);
                    if (h.barNegativeMargin) restoreTopMargin(h);
                    Glass.log("Dock:番茄短剧页 —— 不铺底、不让位，只保持底栏归零");
                }
                if (Hosts.zeroBarHeight(act.getPackageName())) applyZeroBar(act, h);
                return;
            }
            h.dramaRestored = false;
        } catch (Throwable ignored) {
        }
        // 0.1.45：不给内容让位的宿主（拼多多）—— 布局一动它就闪。
        // 0.1.46：以前这里只把内容还回去，可下面「底栏收起」那条分支还会给底栏套负
        // topMargin、再走通用让位 —— 宿主重排一次、页面抖一下，"点我领券"那张卡
        // 就一直闪。用户说的是「布局一动就闪」，那这一家就彻底不动布局：
        // 只做透明（透明在别的地方做），让位这一段整段不跑。
        if (Hosts.noContentPull(act.getPackageName())) {
            // 0.1.47：完全不动布局 —— 连 bleedContent（按底栏高度归零列表的 paddingBottom、
            // 放开 clipToPadding）也不再跑。
            //
            // 抖音：用户点名「视频区画面不要下沉」，这条就是拽画面的那只手。
            // 拼多多：布局一动就闪，这条同样是「动一下」。
            //
            // 0.1.50（用户点名抖音消息 / 商城 / 团购 / 精选 / 经验那几页的底色）：
            // 那几页背后根本没有画面 —— 列表内容到原底栏上沿就结束了，剩下的是页面底色，
            // 玻璃透出它，看着就是「一条底色怎么都去不掉」。
            //
            // 这里有个坑：商城 / 团购 / 精选 / 经验是抖音**顶部的子页**，底栏选中的还是
            // 「首页」那一格，按 videoPage 判会一直当成视频页跳过 —— 于是这几页永远不铺。
            // 所以抖音 / 快手不再看 videoPage：统一只做最轻的那一步 ——
            // 把滚动容器**自己**的 paddingBottom 归零、clipToPadding 关掉。
            // 不改外框高度、不碰视频表面、不套负边距（那才是「拽画面」的手），2 秒最多一次。
            // 0.1.52（用户点名抖音）：「只替换 dock，其它所有逻辑全部交给官方控制」。
            //
            // 以前抖音在这条分支里还会跑 bleedContent（把列表的 paddingBottom 归零、
            // 放开 clipToPadding），等于让内容自己长到底栏下面 —— 那是“动页面”。
            // 现在抖音连这一步都不做：内容一个像素不动，只把底栏自己弄透明、
            // 把玻璃画上去，显隐跟原生底栏走。底下缺的像素是抖音自己的事。
            restoreLayoutPulls(h);
            if (h.barNegativeMargin) restoreTopMargin(h);
            // 0.1.56（用户第 3 条）：拼多多「底色又回来了」。
            //
            // 0.1.52 为了「不闪」把它整条让位关掉了，代价就是底栏那一带彻底没有像素，
            // 露出来的就是它自己的页面底色。用户这次说得很清楚：底色要去，
            // 但**别去动那个会闪的东西**。闪的根子是「反复改布局」（每轮改一次边距、
            // 宿主就重排一次），所以这里只铺一次：铺成了记下来，之后宿主写回也不再碰。
            // 拼多多那一家的让位在它自己的 PddDock 里（按页记账、领券页退回原生）：
            // 领券页只补导航栏那一条，其余页走它自己的 takeOverBand。
            boolean frozenPage = false /* 番茄未声明 onFrozenPage */;
            if (!frozenPage && false /* 番茄未声明 takeOverBand，走自家 legacy 让位 */) {
                return;
            }
            if (frozenPage) {
                navStripPerPage(act, h);
                return;
            }
            // 0.1.57（用户第 4 条：抖音「底色和系统导航栏背景都没有透明」）：
            //
            // 抖音的底栏底边停在 2707，屏底是 2772 —— 中间那 65px 就是系统导航栏，
            // 窗口没把内容画到那一条下面，露的是窗口底色（玻璃再好也透不过去）。
            // 这里只做一件事：把「底栏底边 → 屏底」这一小条用内容铺上，
            // 不碰容器高度、不碰视频表面、不套整条负边距 —— 视频区一个像素不动。
            navStripPerPage(act, h);
            return;
        }
        try {
            ViewGroup bar = h.bar;
            if (bar.getWidth() <= 0) return;
            // 0.1.50（用户点名四家底色）：不再跟「哪一层画了那条色」较劲，
            // 直接把原生底栏从布局里拿掉 —— 内容区由宿主自己铺到屏底，那一带才有真像素。
            // 只对 zeroBarHeight 名单生效，其它宿主一行不变。
            if (Hosts.zeroBarHeight(act.getPackageName())) {
                applyZeroBar(act, h);
                // 0.1.52：底栏不占位之后，内容容器自己还停在「屏高 - 底栏高」——
                // 这一条才是底色一直去不掉的最后一道门（见 growContentToBottom）。
                growContentToBottom(h);
                // 0.1.56（用户第 4 条：阿里云盘「还是有一小块底色没去除」）：
                // 这家的底栏压根没贴到物理屏底（日志里 2687，屏 2772，差 85px）。
                // 那一截里没有任何页面像素，露出的是窗口自己的颜色 —— 内容铺到屏底也没用。
                // 这里只给「底栏底边 → 屏底」这一条补一次负底边距，幅度小、不动页面结构。
                if (!h.stripPulled) {
                    try {
                        View r0 = bar.getRootView();
                        int rootH0 = r0 == null ? 0 : r0.getHeight();
                        if (rootH0 > 0 && pullStripUnder(bar, h, rootH0)) {
                            h.stripPulled = true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                // 0.1.57（用户第 5 条：阿里云盘「系统导航栏那块区域还有一小块底色」）：
                // 上面那条只在「整条让位没成」时才会补，而这家一直卡在两个前提上：
                //   ① 候选容器必须是**底栏的兄弟** —— 可阿里云盘装内容的 ConstraintLayout
                //      本身就是底栏的祖先，被 `inside(bar, v)` 整条跳过，所以一次都没铺过；
                //   ② 补过一次就不再试，换页之后新容器又露出来。
                // 现在这条单独走「按页补」：底栏底边到屏底那一条（<=140dp 才算，
                // 超过就说明不是导航栏那一条，不碰）找一层整宽容器把底边拉下去，
                // 换页（容器实例变了）才会再来一次。
                navStripPerPage(act, h);
            }
            if (h.barCollapsed) {
                if (h.barNegativeMargin) {
                    if (!hasNegativeTopMargin(bar)) {
                        // 宿主换页时会把布局改回去：每轮确认一次。
                        applyNegativeMargin(bar, h);
                    } else if (!barStillAtBottom(bar)) {
                        // 让位之后底栏没贴在屏幕底（这一家的内容不是靠 weight 撑满的），
                        // 再让就飘到屏幕中间了：撤掉这个负边距，底栏仍然保持透明。
                        //
                        // 0.1.17：以前一帧量歪就撤，宿主换页那一下布局还没落定时
                        // 「量歪 → 撤 → 再让 → 再量歪」来回摆，用户看到的是原生底栏
                        // 和玻璃在抢位置。现在必须连续三轮都不在底部才撤。
                        if (++h.offBottomHits >= 3) {
                            restoreTopMargin(h);
                            // 0.1.45：负 topMargin 这家撑不动（底栏会整体被拽上去），
                            // 但「给内容一个负的 bottomMargin」这条通用路通常还能走 ——
                            // 阿里云盘 / 番茄就是这种：底栏是 BottomNavigationView，
                            // 父容器虽然是竖排，可它自己不带 weight，让出来的空间没人接。
                            // 以前这里直接认输（"只保持透明"），于是底栏那一条永远是
                            // 宿主自己的底色。现在先试通用让位，试成了就有真画面。
                            if (!h.contentPulled && pullContentUnder(h.bar, h)) {
                                Glass.log("Dock:这家改用内容让位（底栏不动），有真画面了");
                            } else {
                                h.bleedSkip = true;
                                // 0.1.47：整条让位不成，至少把导航栏那一条补上。
                                try {
                                    View r0 = bar.getRootView();
                                    int rootH0 = r0 == null ? 0 : r0.getHeight();
                                    if (rootH0 > 0) pullStripUnder(bar, h, rootH0);
                                } catch (Throwable ignored) {
                                }
                                Glass.log("Dock:这家让位会把底栏挪走，只保持透明");
                            }
                        }
                    } else {
                        h.offBottomHits = 0;
                    }
                }
                if (h.contentPulled) reapplyContentPull(h);
                bleedContent(h);
                return;
            }
            if (h.bleedSkip) return;
            if (Hosts.noContentPull(act.getPackageName())) return;
            int now = bar.getHeight();
            if (now <= 0) return;
            if (!looksLikePureBar(bar)) {
                Glass.warnOnce("dock-takeover", "Dock:底栏子树里有页面主体，只做透明、不让位");
                return;
            }
            h.barOrigH = now;
            boolean ok = false;
            // 首选：垂直 LinearLayout 里的底栏，给它一个负的 topMargin。
            // 这样父容器会把这一个底栏高度重新分给上面那块内容（带 weight 的），
            // 内容就正好铺到屏幕最底，而底栏自己还在原位、格子照常测量 ——
            // 图标 / 文字不会因为高度变 0 而量丢。
            if (parentIsVerticalLinear(bar)) {
                ok = applyNegativeMargin(bar, h);
            }
            if (!ok) {
                // 父容器不是「竖排、且能把空间让给内容」的那几种。以前这里直接放弃、
                // 只把底栏画透明 —— 结果就是这八家宿主里大半都是"底栏那一带还是块死色"。
                // 现在换一招通用的：底栏原地不动（格子照常测量、点击照常转发），
                // 给它的内容兄弟一个负的 bottomMargin，让页面内容铺到屏幕最底，
                // 玻璃背后就是画面本身。淘宝 / 拼多多 / 闲鱼 / 小红书 / 得物 / 贴吧 / IG 走这条。
                ok = pullContentUnder(bar, h);
                if (!ok) {
                    // 0.1.47：整条让位铺不成时，至少把「底栏底边 → 屏幕最底」那一条补上。
                    // 阿里云盘 / 闲鱼 / 番茄露的就是那一条（窗口自己的底色，摘不得），
                    // 以前这里直接认输，于是那一条永远是纯色。
                    try {
                        View r0 = bar.getRootView();
                        int rootH0 = r0 == null ? 0 : r0.getHeight();
                        if (rootH0 > 0 && pullStripUnder(bar, h, rootH0)) {
                            Glass.log("Dock:整条让位没成，导航栏那一条已补铺");
                        }
                    } catch (Throwable ignored) {
                    }
                    Glass.warnOnce("dock-takeover-skip",
                            "Dock:这家底栏外层不是竖排容器，跳过让位，只做透明");
                }
            }
            bleedContent(h);
        } catch (Throwable t) {
            Glass.warnOnce("dock-takeover", "Dock:底栏让位出错 " + t);
        }
    }

    /**
     * 拼多多这一条的入口（0.1.86 起）。
     *
     * 历史：0.1.56~0.1.85 一直靠「铺底」（给内容容器套负 bottomMargin）去底色，
     * 每次铺都是一次 relayout，而拼多多这几页是 RN 渲染、整块提交 —— 于是
     * 「铺一次 → 宿主重排 → 整页重绘」，反复铺就反复闪，不铺底色又回来。
     *
     * 0.1.86 照参照实现（LiquidTab 的 PddNavigationState）：不做任何页面背景清扫、不再铺底，
     * 只改一次主内容容器的高度 / 底边距，让内容铺到底栏下面。
     *
     * 0.1.88：**不再看选中格**。参照实现能按页签开合，是因为它有宿主给的 committed selection；
     * 我们的 `shownSelected` 在拼多多上是抖的（日志里 0/2/3/4 乱跳），拿它当开关就等于
     * 每 1~2 秒改一次布局 —— 每次都是一次整页重绘（闪），让位也存不住（底色回）。
     * 现在改成「找到就铺上，之后只做幂等检查」，整个会话只写一次布局。
     */
    
    /**
     * 拼多多主内容让位（0.1.86，照 LiquidTab `PddNavigationState.suppressNativeChrome`）。
     *
     * 参照实现的做法：在 frame（MainFrameContainerView）里找「整宽 + 占七成高的 FrameLayout」，
     * 只有「大促狂降价(2) / 聊天(3)」这两格把它改成 height=MATCH_PARENT、bottomMargin=0，
     * 让内容铺到底栏下面；切到别的格立刻还原。一次切换只改一次布局，不逐帧改。
     */
    /**
     * 0.1.82 探针：底栏那一带的纯白到底是谁画的（0.1.86 重构时被弄丢，0.1.89 补回）。
     */
    
    /**
     * 0.1.101：让位到底成没成 —— 直接量坐标，不再靠猜。
     * 主内容的下沿有没有越过底栏上沿，是「底栏后面有没有内容」的唯一判据。
     */
    
    /** 背景的可读描述：没有 / 纯色值 / 类名。 */
    
    /** 0.1.149：腾讯先锋照 0.1.55 原样搬过来的让位流程（只给这一家用）。 */
    /** 0.1.153：底栏中心点的命中链（谁在画那块色）。只打日志。 */
    private static void dumpBandHitChain(Holder h) {
        try {
            if (h == null || h.bar == null) return;
            View root = h.bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            ViewGroup g = (ViewGroup) root;
            int sw = g.getWidth(), sh = g.getHeight();
            if (sw <= 0 || sh <= 0) return;
            int px = sw / 2;
            int py = Math.max(1, h.barOrigH > 0 ? sh - h.barOrigH / 2 : sh - 100);
            java.util.ArrayList<String> hits = new java.util.ArrayList<String>();
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(g);
            int budget = 4000;
            while (!q.isEmpty() && budget-- > 0 && hits.size() < 14) {
                View v = q.poll();
                if (v == null) continue;
                try {
                    if (v.getVisibility() != View.VISIBLE) continue;
                    if (h.layer != null && v == h.layer.view()) continue;
                    Rect r = windowRectOf(v);
                    boolean covers = px >= r.left && px < r.right && py >= r.top && py < r.bottom;
                    if (covers && v.getWidth() > sw * 0.5f) {
                        hits.add(v.getClass().getSimpleName() + " " + r.width() + "x" + r.height()
                                + "@" + r.top + " bg=" + (v.getBackground() == null ? "-"
                                : v.getBackground().getClass().getSimpleName())
                                + " a=" + String.format(java.util.Locale.ROOT, "%.2f", v.getAlpha()));
                    }
                    if (v instanceof ViewGroup) {
                        ViewGroup vg = (ViewGroup) v;
                        for (int ci = 0, n = vg.getChildCount(); ci < n; ci++) q.add(vg.getChildAt(ci));
                    }
                } catch (Throwable ignored) {
                }
            }
            Glass.log("Dock:底栏命中链 (" + px + "," + py + ")：" + hits);
        } catch (Throwable ignored) {
        }
    }

public static void takeOverBand55(Activity act, Holder h) {
        if (h == null || h.bar == null) return;
        if (!DockPrefs.bottomTransparent(act)) return;
        // 用户点名：YouTube 不动（只有折射那条要跟着回 0.1.6）。
        // 0.2.3：原来这里有一句「YouTube 不动」—— YT 的 legacyLayout 是 false，
        // 根本走不到这两个 legacy 流程，那句话是死代码，删掉免得再被当成有效判据。
        // 0.1.42：视频那一格不让位（拼多多「多多视频」/ 淘宝「视频」）。
        // 用户点名：全屏视频画面不需要下沉。这一页 Dock 本来就收着，
        // 让位只会给内容加一个负底边距 —— 画面被拽长、回来时底部多一条，
        // 所以这一格把之前铺过的还回去，老老实实保持原样。
        try {
            if (Hosts.hidesInVideo(act.getPackageName()) && onVideoTabOf(act.getPackageName(), h)) {
                restoreContentPull(h);
                return;
            }
        } catch (Throwable ignored) {
        }
        // 0.1.45：不给内容让位的宿主（拼多多）—— 布局一动它就闪。
        // 0.1.46：以前这里只把内容还回去，可下面「底栏收起」那条分支还会给底栏套负
        // topMargin、再走通用让位 —— 宿主重排一次、页面抖一下，"点我领券"那张卡
        // 就一直闪。用户说的是「布局一动就闪」，那这一家就彻底不动布局：
        // 只做透明（透明在别的地方做），让位这一段整段不跑。
        if (Hosts.noContentPull(act.getPackageName())) {
            // 0.1.47：完全不动布局 —— 连 bleedContent（按底栏高度归零列表的 paddingBottom、
            // 放开 clipToPadding）也不再跑。
            //
            // 抖音：用户点名「视频区画面不要下沉」，这条就是拽画面的那只手。
            // 拼多多：布局一动就闪，这条同样是「动一下」。
            //
            // 0.1.50（用户点名抖音消息 / 商城 / 团购 / 精选 / 经验那几页的底色）：
            // 那几页背后根本没有画面 —— 列表内容到原底栏上沿就结束了，剩下的是页面底色，
            // 玻璃透出它，看着就是「一条底色怎么都去不掉」。
            //
            // 这里有个坑：商城 / 团购 / 精选 / 经验是抖音**顶部的子页**，底栏选中的还是
            // 「首页」那一格，按 videoPage 判会一直当成视频页跳过 —— 于是这几页永远不铺。
            // 所以抖音 / 快手不再看 videoPage：统一只做最轻的那一步 ——
            // 把滚动容器**自己**的 paddingBottom 归零、clipToPadding 关掉。
            // 不改外框高度、不碰视频表面、不套负边距（那才是「拽画面」的手），2 秒最多一次。
            // 0.1.52（用户点名抖音）：「只替换 dock，其它所有逻辑全部交给官方控制」。
            //
            // 以前抖音在这条分支里还会跑 bleedContent（把列表的 paddingBottom 归零、
            // 放开 clipToPadding），等于让内容自己长到底栏下面 —— 那是“动页面”。
            // 现在抖音连这一步都不做：内容一个像素不动，只把底栏自己弄透明、
            // 把玻璃画上去，显隐跟原生底栏走。底下缺的像素是抖音自己的事。
            restoreLayoutPulls(h);
            if (h.barNegativeMargin) restoreTopMargin(h);
            return;
        }
        try {
            ViewGroup bar = h.bar;
            if (bar.getWidth() <= 0) return;
            // 0.1.50（用户点名四家底色）：不再跟「哪一层画了那条色」较劲，
            // 直接把原生底栏从布局里拿掉 —— 内容区由宿主自己铺到屏底，那一带才有真像素。
            // 只对 zeroBarHeight 名单生效，其它宿主一行不变。
            if (Hosts.zeroBarHeight(act.getPackageName())) {
                applyZeroBar(act, h);
                // 0.1.52：底栏不占位之后，内容容器自己还停在「屏高 - 底栏高」——
                // 这一条才是底色一直去不掉的最后一道门（见 growContentToBottom）。
                growContentToBottom(h);
            }
            if (h.barCollapsed) {
                if (h.barNegativeMargin) {
                    if (!hasNegativeTopMargin(bar)) {
                        // 宿主换页时会把布局改回去：每轮确认一次。
                        applyNegativeMargin(bar, h);
                    } else if (!barStillAtBottom(bar)) {
                        // 让位之后底栏没贴在屏幕底（这一家的内容不是靠 weight 撑满的），
                        // 再让就飘到屏幕中间了：撤掉这个负边距，底栏仍然保持透明。
                        //
                        // 0.1.17：以前一帧量歪就撤，宿主换页那一下布局还没落定时
                        // 「量歪 → 撤 → 再让 → 再量歪」来回摆，用户看到的是原生底栏
                        // 和玻璃在抢位置。现在必须连续三轮都不在底部才撤。
                        if (++h.offBottomHits >= 3) {
                            restoreTopMargin(h);
                            // 0.1.45：负 topMargin 这家撑不动（底栏会整体被拽上去），
                            // 但「给内容一个负的 bottomMargin」这条通用路通常还能走 ——
                            // 阿里云盘 / 番茄就是这种：底栏是 BottomNavigationView，
                            // 父容器虽然是竖排，可它自己不带 weight，让出来的空间没人接。
                            // 以前这里直接认输（"只保持透明"），于是底栏那一条永远是
                            // 宿主自己的底色。现在先试通用让位，试成了就有真画面。
                            if (!h.contentPulled && pullContentUnder(h.bar, h)) {
                                Glass.log("Dock:这家改用内容让位（底栏不动），有真画面了");
                            } else {
                                h.bleedSkip = true;
                                // 0.1.47：整条让位不成，至少把导航栏那一条补上。
                                try {
                                    View r0 = bar.getRootView();
                                    int rootH0 = r0 == null ? 0 : r0.getHeight();
                                    if (rootH0 > 0) pullStripUnder(bar, h, rootH0);
                                } catch (Throwable ignored) {
                                }
                                Glass.log("Dock:这家让位会把底栏挪走，只保持透明");
                            }
                        }
                    } else {
                        h.offBottomHits = 0;
                    }
                }
                if (h.contentPulled) reapplyContentPull(h);
                bleedContent(h);
                return;
            }
            if (h.bleedSkip) return;
            if (Hosts.noContentPull(act.getPackageName())) return;
            int now = bar.getHeight();
            if (now <= 0) return;
            if (!looksLikePureBar(bar)) {
                Glass.warnOnce("dock-takeover", "Dock:底栏子树里有页面主体，只做透明、不让位");
                return;
            }
            h.barOrigH = now;
            boolean ok = false;
            // 首选：垂直 LinearLayout 里的底栏，给它一个负的 topMargin。
            // 这样父容器会把这一个底栏高度重新分给上面那块内容（带 weight 的），
            // 内容就正好铺到屏幕最底，而底栏自己还在原位、格子照常测量 ——
            // 图标 / 文字不会因为高度变 0 而量丢。
            if (parentIsVerticalLinear(bar)) {
                ok = applyNegativeMargin(bar, h);
            }
            if (!ok) {
                // 父容器不是「竖排、且能把空间让给内容」的那几种。以前这里直接放弃、
                // 只把底栏画透明 —— 结果就是这八家宿主里大半都是"底栏那一带还是块死色"。
                // 现在换一招通用的：底栏原地不动（格子照常测量、点击照常转发），
                // 给它的内容兄弟一个负的 bottomMargin，让页面内容铺到屏幕最底，
                // 玻璃背后就是画面本身。淘宝 / 拼多多 / 闲鱼 / 小红书 / 得物 / 贴吧 / IG 走这条。
                ok = pullContentUnder(bar, h);
                if (!ok) {
                    // 0.1.47：整条让位铺不成时，至少把「底栏底边 → 屏幕最底」那一条补上。
                    // 阿里云盘 / 闲鱼 / 番茄露的就是那一条（窗口自己的底色，摘不得），
                    // 以前这里直接认输，于是那一条永远是纯色。
                    try {
                        View r0 = bar.getRootView();
                        int rootH0 = r0 == null ? 0 : r0.getHeight();
                        if (rootH0 > 0 && pullStripUnder(bar, h, rootH0)) {
                            Glass.log("Dock:整条让位没成，导航栏那一条已补铺");
                        }
                    } catch (Throwable ignored) {
                    }
                    Glass.warnOnce("dock-takeover-skip",
                            "Dock:这家底栏外层不是竖排容器，跳过让位，只做透明");
                }
            }
            bleedContent(h);
        } catch (Throwable t) {
            Glass.warnOnce("dock-takeover", "Dock:底栏让位出错 " + t);
        }
    }

    private static void takeOverBand(Activity act, Holder h) {
        if (h == null || h.bar == null) return;
        // 番茄简化（2026-12-21 用户问是不是弄太复杂了）：铺底只留
        // FanqieChrome 一条路（页根扩高+insets 归零+悬浮抬高）。
        // 控制器这套通用让位（内容负底边距/补高/bleed/导航 strip）
        // 与 Chrome 重复铺同一带、互相打架，是书城划不动/断开/底色
        // 间歇的竞态源，整段停掉：只把以前铺过的还原干净就返回。
        // 去底色靠 SelfMask 压栏 + maskBandLayers 带内清扫，不靠让位。
        restoreManageLayout(h);
    }

    /** 子树里有没有滚动容器（拼多多铺底要认准「真正装内容的那一块」）。 */
    private static boolean hasScrollableIn(View v, int depth) {
        if (v == null || depth <= 0) return false;
        try {
            if (scrollable(v)) return true;
            if (!(v instanceof ViewGroup)) return false;
            ViewGroup g = (ViewGroup) v;
            for (int i = 0, n = g.getChildCount(); i < n && i < 12; i++) {
                if (hasScrollableIn(g.getChildAt(i), depth - 1)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 这个 View 所在的宿主是不是视频流 App（抖音 / 快手）。 */
    private static boolean videoHost(View v) {
        try {
            Context ctx = v.getContext();
            Activity act = activityOf(ctx);
            return act != null && Hosts.isVideoHost(act.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    /** 这棵子树里有没有视频表面（SurfaceView / TextureView）。 */
    private static boolean hasVideoSurface(View v, int depth) {
        if (v == null || depth < 0) return false;
        try {
            if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) {
                return true;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    if (hasVideoSurface(g.getChildAt(i), depth - 1)) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 让位之后底栏还贴不贴在窗口底边（偏了就是布局没让出空间，得撤）。 */    /**
     * 通用「让位」：底栏原地不动，把页面内容用负 bottomMargin 铺到它下面。
     *
     * 为什么不能只靠负 topMargin：那招只在「竖排 LinearLayout + 上面那块带 weight」时成立。
     * 这八家宿主的底栏外层大多是 FrameLayout / RelativeLayout / 自家容器，日志里就是
     * 一句「这家底栏外层不是竖排容器，跳过让位，只做透明」——然后底栏那一条永远是一块
     * 宿主自己的底色，怎么调透明度都"去不掉"。
     *
     * 这里做的是：找底栏的兄弟里那块"页面内容"（够大、不是底栏自己那一支），
     * 给它一个 -底栏高度 的 bottomMargin。父容器重新布局时，内容就会多出这一段，
     * 正好铺到屏幕最底、盖住底栏原来占的那一条；底栏本身还是原尺寸、原位置，
     * 格子照常测量、点击照常转发（我们只是把它画透明了）。
     *
     * 最多往上找三层：有些宿主把底栏包在第二层容器里，真正的兄弟在那上面一层。
     */

    public static boolean pullContentUnder(ViewGroup bar, Holder h) {
        return pullContentUnder(bar, h, false);
    }

    /**
     * @param force true = 这一家平时禁止动布局（拼多多），但这一次是用户点名要「只铺一次」。
     *              跳过 noContentPull 与「反复重建就暂停」这两道闸，其它判据完全一样。
     */
    public static boolean pullContentUnder(ViewGroup bar, Holder h, boolean force) {
        try {
            // 0.1.46：拼多多这类「布局一动就闪」的宿主，任何路子都不许再动内容层的边距。
            // 以前只在 takeOverBand 里拦了一道，别的分支（收起后改用通用让位）还会绕回来，
            // 于是「铺底 → 还回去 → 再铺底」来回一次，用户看到的是一整页在闪。
            // 这里才是真正改布局的入口，堵在这儿最保险。
            if (!force && Hosts.noContentPull(pkgOfView(bar))) {
                if (h != null && h.contentPulled) restoreContentPull(h);
                return false;
            }
            // 同一页反复「铺底 → 内容层被换掉 → 再铺底」，每次都会改一次布局参数，
            // 页面就跟着抖一下 —— 用户看到的是「这一页一直在闪」（拼多多「点我领券」）。
            // 4 秒内已经铺过 3 次就说明这家的内容层是每轮重建的，这一页不再铺，
            // 只保持底栏透明：少一层垫底，也绝不能让页面一直抖。
            long now0 = android.os.SystemClock.uptimeMillis();
            if (!force && !h.contentPulled && now0 < h.pullSkipUntil) return false;
            if (!force && !h.contentPulled && h.pullCount >= 3 && now0 - h.pullFirstAt < 4000L) {
                // 冷却 8 秒再试一次：这一页要是真的每轮都重建内容层，就一直是「不铺」，
                // 页面也就不再抖；等它稳定下来（宿主换页 / 动画结束）还能自己恢复。
                h.pullSkipUntil = now0 + 8000L;
                h.pullCount = 0;
                Glass.log("Dock:这一页反复重建内容层，暂停铺底 8 秒（避免页面闪）");
                return false;
            }
            // 已经铺过一次：之后每轮只把边距补回去（宿主会重设），不再重复遍历、不再刷日志。
            if (h.contentPulled) {
                reapplyContentPull(h);
                return true;
            }
            View root = bar.getRootView();
            if (root == null) return false;
            int sh = root.getHeight();
            int sw = root.getWidth();
            if (sh <= 0 || sw <= 0) return false;
            int bh = Math.max(1, h.barOrigH > 0 ? h.barOrigH : bar.getHeight());
            boolean videoHost = videoHost(bar);
            View cur = bar;
            for (int level = 0; level < 3; level++) {
                ViewParent pp = cur.getParent();
                if (!(pp instanceof ViewGroup)) break;
                ViewGroup parent = (ViewGroup) pp;
                boolean any = false;
                // 0.1.83（日志：页=IsoOverlay，铺底铺在覆盖层上）：
                // 拼多多根下最大那块常常是个覆盖层（IsoOverlay），铺它等于没铺 ——
                // 内容一个像素没动，底栏那一带还是页面白底。
                // 这里先看这一层有没有「带滚动容器的兄弟」，有就只认它；
                // 类名带 overlay 的一律跳过。
                boolean scrollSibling = false;
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View c = parent.getChildAt(i);
                    if (c == null || c == cur || inside(c, bar) || inside(bar, c)) continue;
                    if (c.getVisibility() != View.VISIBLE) continue;
                    if (c.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("overlay")) continue;
                    Rect r0 = windowRectOf(c);
                    if (r0.width() < sw * 0.6f || r0.height() < sh * 0.3f) continue;
                    if (hasScrollableIn(c, 8)) {
                        scrollSibling = true;
                        break;
                    }
                }
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View c = parent.getChildAt(i);
                    if (c == null || c == cur || inside(c, bar) || inside(bar, c)) continue;
                    if (c.getVisibility() != View.VISIBLE) continue;
                    // 滚动容器里面的层和顶部搜索/频道/榜单卡连成一体
                    // （书城 21:20「原生也是连着的」），负边距钉它就拆开。
                    if (FanqieChrome.insideVerticalScroll(c)) continue;
                    if (c.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("overlay")) continue;
                    Rect r = windowRectOf(c);
                    if (r.width() < sw * 0.6f || r.height() < sh * 0.3f) continue;
                    if (scrollSibling && !hasScrollableIn(c, 8)) continue;
                    // 快手「精选」整页发黑就是这条：那一块的兄弟正好是播放器容器，
                    // 给它负底边距等于把 SurfaceView 拽长，表面直接黑掉、不再出画面。
                    // 所以视频宿主：只在第一层找、而且兄弟子树里绝不能有视频表面；
                    // 找不到就保持「只透明、不让位」，宁可底下露一点底色也不要黑屏。
                    if (videoHost) {
                        if (level > 0) break;
                        if (hasVideoSurface(c, 5)) continue;
                    }
                    ViewGroup.LayoutParams lp = c.getLayoutParams();
                    if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (!h.marginSaved.containsKey(c)) {
                        if (h.marginSaved.size() >= 8) continue;
                        h.marginSaved.put(c, new int[]{mlp.bottomMargin, mlp.topMargin});
                    }
                    int want = h.marginSaved.get(c)[0] - bh;
                    // 布局守卫登记：宿主写回 bottomMargin 时在分发点改回，
                    // 不再等 tick reapply（目标值与这里写的一致，几何不变）。
                    FanqieLayoutGuard.ownBottomMargin(c, h.marginSaved.get(c)[0], want);
                    if (mlp.bottomMargin != want) {
                        mlp.bottomMargin = want;
                        try { c.setLayoutParams(mlp); } catch (Throwable ignored) {
                        }
                    }
                    // 内容自己的下内边距也要清掉：很多宿主的根容器 paddingBottom
                    // 正好等于导航栏 / 底栏高度，只把外边距拉下去、里边的 padding 还在，
                    // 内容就停在导航栏上沿 —— 露出那条就是用户说的「底下还有一小条底色」。
                    try {
                        int pb = c.getPaddingBottom();
                        if (pb > 0 && pb <= bh * 2) {
                            if (!h.padSaved.containsKey(c)) {
                                h.padSaved.put(c, new int[]{pb,
                                        c instanceof ViewGroup && ((ViewGroup) c)
                                                .getClipToPadding() ? 1 : 0});
                            }
                            FanqieLayoutGuard.ownPaddingBottom(c, h.padSaved.get(c)[0], 0);
                            c.setPadding(c.getPaddingLeft(), c.getPaddingTop(),
                                    c.getPaddingRight(), 0);
                            if (c instanceof ViewGroup) FanqieChrome.relaxClipToPaddingBottom((ViewGroup) c);
                        }
                    } catch (Throwable ignored) {
                    }
                    // 0.1.45：外层拉下去了，里面那层列表自己的 paddingBottom / clipToPadding
                    // 还卡着 —— 内容就会停在原来底栏的上沿，露出来那一条依旧是底色。
                    // 这里顺着内容子树把「贴着底边、带下内边距」的滚动容器一起放开。
                    relaxScrollInsets(c, h, bh);
                    // 0.1.48：内容层自己是拉长了，可它的父容器还按原尺寸裁剪 ——
                    // 多出来的那一截画不出来，屏幕上仍是窗口底色。这一条才是
                    // 「底下永远露一条」的真根。
                    unclipUpward(c, h);
                    any = true;
                }
                if (any) {
                    h.contentPulled = true;
                    long nowPull = android.os.SystemClock.uptimeMillis();
                    if (h.pullCount == 0 || nowPull - h.pullFirstAt > 4000L) {
                        h.pullFirstAt = nowPull;
                        h.pullCount = 1;
                    } else {
                        h.pullCount++;
                    }
                    Glass.log("Dock:内容铺到底栏下面（负底边距 " + bh + "px，第 " + (level + 1) + " 层）");
                    com.hoverbar.app.Evidence.ok("铺底", 0L, "hook:pull", "level" + (level + 1));
                    return true;
                }
                cur = parent;
            }
            // 0.1.46：底栏外面既不是竖排容器、兄弟里也挑不出「够大的内容层」
            // （闲鱼 / 番茄就是这样：页面主体和底栏根本不在同一层）—— 往上到窗口根，
            // 把「不装着底栏的那块最大区域」当成页面主体，给它一个负的 bottomMargin。
            // 这条铺成了，玻璃背后就是真画面；铺不成还是老老实实只做透明。
            if (pullContentUnderFromRoot(bar, h, sw, sh, bh, force)) return true;
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 通用让位的兜底：从窗口根往下找「不装着底栏的最大一块」，给它负的 bottomMargin。
     *
     * 为什么还要这一条：闲鱼 / 番茄的底栏和页面主体不在同一个父容器里，
     * 底栏往上三层都碰不到主体，日志里就是「跳过让位，只做透明」，
     * 于是底栏那一条永远是一块宿主自己的底色（用户报的「还有一小块底色没去掉」）。
     *
     * 判据只按几何 + 结构：够宽（>0.7 屏宽）、够高（>0.4 屏高）、不是底栏自己那一支、
     * 不是视频层、不是可滚动容器本身。认错最多是多给一个负边距（下一轮自己会撤），
     * 不会压掉任何一层。
     */
    private static boolean pullContentUnderFromRoot(ViewGroup bar, Holder h, int sw, int sh, int bh) {
        return pullContentUnderFromRoot(bar, h, sw, sh, bh, false);
    }

    private static boolean pullContentUnderFromRoot(ViewGroup bar, Holder h, int sw, int sh, int bh,
                                                     boolean force) {
        if (bar == null || h == null || sw <= 0 || sh <= 0 || bh <= 0) return false;
        if (!force && Hosts.noContentPull(pkgOfView(bar))) return false;
        if (videoHost(bar)) return false;
        try {
            View top = bar.getRootView();
            if (!(top instanceof ViewGroup)) return false;
            View best = null;
            int bestArea = 0;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(top);
            int budget = 800;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == top) continue;
                if (v == h.shield || v == bar || inside(bar, v) || inside(v, bar)) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (FanqieChrome.insideVerticalScroll(v)) continue;
                if (hasVideoSurface(v, 2)) continue;
                Rect r = windowRectOf(v);
                if (r.width() < sw * 0.7f || r.height() > sh * 1.1f) continue;
                int area = r.width() * r.height();
                if (area < sw * sh * 0.4f) continue;
                if (area > bestArea) {
                    bestArea = area;
                    best = v;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            if (best == null) return false;
            ViewGroup.LayoutParams lp = best.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) return false;
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (!h.marginSaved.containsKey(best)) {
                if (h.marginSaved.size() >= 8) return false;
                h.marginSaved.put(best, new int[]{mlp.bottomMargin, mlp.topMargin});
            }
            int want = h.marginSaved.get(best)[0] - bh;
            FanqieLayoutGuard.ownBottomMargin(best, h.marginSaved.get(best)[0], want);
            if (mlp.bottomMargin != want) {
                mlp.bottomMargin = want;
                try {
                    best.setLayoutParams(mlp);
                } catch (Throwable ignored) {
                }
            }
            try {
                int pb = best.getPaddingBottom();
                if (pb > 0 && pb <= bh * 2) {
                    if (!h.padSaved.containsKey(best)) {
                        h.padSaved.put(best, new int[]{pb,
                                best instanceof ViewGroup && ((ViewGroup) best).getClipToPadding() ? 1 : 0});
                    }
                    FanqieLayoutGuard.ownPaddingBottom(best, h.padSaved.get(best)[0], 0);
                    best.setPadding(best.getPaddingLeft(), best.getPaddingTop(),
                            best.getPaddingRight(), 0);
                    if (best instanceof ViewGroup) FanqieChrome.relaxClipToPaddingBottom((ViewGroup) best);
                }
            } catch (Throwable ignored) {
            }
            relaxScrollInsets(best, h, bh);
            unclipUpward(best, h);
            h.contentPulled = true;
            h.pullCount = 1;
            h.pullFirstAt = android.os.SystemClock.uptimeMillis();
            Glass.log("Dock:内容铺到底栏下面（根层让位 " + bh + "px，"
                    + best.getClass().getSimpleName() + "）");
            com.hoverbar.app.Evidence.ok("铺底", 0L, "hook:pull", best.getClass().getName());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 只把「底栏底边 → 屏幕最底」那一条（系统导航栏 / 手势区）铺上内容。
     *
     * 0.1.47 新增。为什么单独来这一招：
     *   - 阿里云盘 / 闲鱼 / 番茄的底栏没贴到物理屏底（日志里 2687 / 2707 / 2772），
     *     底下那 60~85px 是窗口自己的底色 —— 那一层是 DecorView，摘掉整页就发黑，
     *     摘不得；内容又不会画到那一条下面，所以永远露着一条纯色。
     *   - 完整的「让位」（整条底栏高度）对这三家不一定成立（外层容器结构不支持），
     *     但「只铺到屏幕最底」这 60~85px 绝大多数情况下是同一块内容容器的负底边距，
     *     幅度小、不会改变页面结构，铺失敗也只是维持原样。
     *
     * 只动一个 View 的 bottomMargin，原值记进 marginSaved，收起 / 拆掉时原样还回去。
     */
    /**
     * 「底栏底边 → 屏幕最底」那一条（系统导航栏 / 手势区）按页处理（0.1.57）。
     *
     * 用户这一轮报的三条其实是同一件事：抖音 65px、阿里云盘 85px、拼多多多多视频
     * 那一页 —— 都是「底栏没贴到物理屏底，中间那一条没有任何页面像素」。
     * 这里只在这一小条里做事，页面结构一个像素不动：
     *   ① 把「整宽、完全落在这一条里」的宿主小层摘掉背景（可还原，拆 Dock 时还回去）；
     *   ② 打印一次这一条的层级（类名 / 尺寸 / 背景类型），下次还在的话直接按类名点掉；
     *   ③ 限频：600ms 一轮，换页才重新打印。
     */
    public static void navStripPerPage(Activity act, Holder h) {
        if (h == null || h.bar == null) return;
        // 0.1.95（用户：底色一直没去掉、而且一直闪）：这一段是拼多多身上最后一件
        // 「每 3 拍就动页面」的事 —— 在系统导航栏那一条里逐层摘背景、再补一次让位。
        // 参照实现（LiquidTab）对拼多多一步都不做。摘一次宿主就重绘一次，
        // 整页跟着亮一下 —— 用户看到的就是「底色」和「闪」。这一家整段停掉。
        if (new FanqieAdapter().policy().skipNavStrip()) return;
        if (h.tick % 3 != 0) return;
        try {
            View rootV = h.bar.getRootView();
            if (!(rootV instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) rootV;
            int rootH = root.getHeight();
            if (rootH <= 0) return;
            Rect br = windowRectOf(h.bar);
            if (br.height() <= 0 && h.barZeroBottom != Integer.MIN_VALUE && h.barOrigH > 0) {
                br = new Rect(br.left, h.barZeroBottom - h.barOrigH, br.right, h.barZeroBottom);
            }
            if (br.bottom <= 0) return;
            int strip = rootH - br.bottom;
            int minStrip = Math.max(2, (int) dp(h.bar, 4f));
            int maxStrip = (int) dp(h.bar, 140f);
            if (strip <= minStrip || strip > maxStrip) return;

            String pageKey = (h.shownName == null ? "" : h.shownName) + "#" + h.shownSelected
                    + "#" + rootH + "#" + br.bottom;
            boolean firstForPage = !pageKey.equals(h.navStripKey);
            if (firstForPage) {
                h.navStripKey = pageKey;
                h.navStripPulled = false;
            }
            // ① 这一条里的整宽小层：摘背景
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 700;
            int bandTop = rootH - strip - Math.max(1, (int) dp(h.bar, 8f));
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == root) continue;
                if (v == h.shield || v == h.bar) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                if (inside(v, h.bar)) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                Rect r = windowRectOf(v);
                boolean inStrip = r.width() >= root.getWidth() * 0.9f
                        && r.height() > 0
                        && r.top >= bandTop && r.bottom <= rootH + dp(v, 2f);
                if (inStrip) {
                    if (firstForPage) {
                        Glass.log("Dock:导航栏那一条里有一层 "
                                + v.getClass().getSimpleName() + " " + r.width() + "x"
                                + r.height() + "@" + r.top + "," + r.bottom
                                + " bg=" + bgDesc(v));
                    }
                    // onlyOwnBar 宿主（抖音/Instagram）页面节点不碰：导航栏
                    // 那一条里滚过的帖子下方小层（简介行）也会整宽落进来，
                    // 直达摘背景绕过 maskBgOnly 的闸，登记后宿主刷回又被
                    // reclear 改压 alpha 整块删掉。
                    if (!hasVideoSurface(v, 2) && !ownBarOnly(h) && !isContentCard(v, h)) {
                        FanqieSelfMask.clearBackground(v);
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            // ② 整条让位没成的情况下：把这一条用内容补上（换页才重来一次）
            if (!h.navStripPulled) {
                if (pullStripUnder(h.bar, h, rootH)) {
                    h.navStripPulled = true;
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-nav-strip", "Dock:导航栏那一条处理出错 " + t);
        }
    }

    /** 日志用：这一层画的是什么底色（类名 + 有没有前景），下次出问题能直接照着点杀。 */
    private static String bgDesc(View v) {
        try {
            android.graphics.drawable.Drawable bg = v.getBackground();
            String s = bg == null ? "-" : bg.getClass().getSimpleName();
            try {
                if (v.getForeground() != null) s = s + "/fg:" + v.getForeground().getClass().getSimpleName();
            } catch (Throwable ignored) {
            }
            return s;
        } catch (Throwable t) {
            return "?";
        }
    }

    /** 拼多多「这一页」的标识：内容根下面那个最大的、不是底栏那条链的子节点。 */
    
    /** 番茄这一页是不是「短剧」（用户点名：短剧界面不要下沉，别的页照旧）。 */
    private static boolean onDramaTab(Holder h) {
        if (h == null) return false;
        String nm = h.shownName == null ? "" : h.shownName.trim();
        if (nm.length() > 0) return nm.contains("短剧");
        // 名字读不出来（自绘底栏常态）就看视频表面：整屏视频 = 短剧页。
        try {
            View root = h.bar == null ? null : h.bar.getRootView();
            return root != null && videoSurfaceFullscreen(root, h);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean pullStripUnder(ViewGroup bar, Holder h, int sh) {
        if (bar == null || h == null || sh <= 0) return false;
        // 0.1.57：抖音 / 拼多多也要能补这一条（它们只是「不许动页面结构」，
        // 这一条本来就只动一小截边距，所以放行；整条让位那几手它们仍然一律不跑）。
        try {
            Rect br = windowRectOf(bar);
            if (br.height() <= 0 && h.barZeroBottom != Integer.MIN_VALUE && h.barOrigH > 0) {
                // 0.1.56：这一家的底栏已经被我们归零了（阿里云盘 / 闲鱼 / 番茄），
                // 实时量出来是 0 高 —— 用归零前记下的底边还原出它原来的矩形。
                int top = h.barZeroBottom - h.barOrigH;
                br = new Rect(br.left, top, br.right, h.barZeroBottom);
            }
            if (br.height() <= 0 || br.bottom <= 0) return false;
            int strip = sh - br.bottom;
            int minStrip = Math.max(2, (int) dp(bar, 4f));
            if (strip <= minStrip || strip > dp(bar, 140f)) return false;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return false;
            int sw = root.getWidth();
            if (sw <= 0) return false;
            View best = null;
            int bestArea = 0;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 700;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == root) continue;
                if (v == h.shield || v == bar) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (inside(v, bar) || inside(bar, v)) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (hasVideoSurface(v, 2)) continue;
                if (!(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) continue;
                Rect r = windowRectOf(v);
                if (r.width() < sw * 0.6f) continue;
                if (r.height() < sh * 0.25f) continue;
                if (r.bottom < br.top) continue;      // 已经停在底栏上面的不算
                int area = r.width() * r.height();
                if (area > bestArea) {
                    bestArea = area;
                    best = v;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            if (best == null) return false;
            ViewGroup.MarginLayoutParams mlp =
                    (ViewGroup.MarginLayoutParams) best.getLayoutParams();
            if (!h.marginSaved.containsKey(best)) {
                if (h.marginSaved.size() >= 10) return false;
                h.marginSaved.put(best, new int[]{mlp.bottomMargin, mlp.topMargin});
            }
            int want = h.marginSaved.get(best)[0] - strip;
            FanqieLayoutGuard.ownBottomMargin(best, h.marginSaved.get(best)[0], want);
            if (mlp.bottomMargin == want) return true;
            mlp.bottomMargin = want;
            try {
                best.setLayoutParams(mlp);
            } catch (Throwable ignored) {
            }
            unclipUpward(best, h);
            Glass.log("Dock:导航栏那一条补铺（负底边距 " + strip + "px，"
                    + best.getClass().getSimpleName() + "）");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 把「内容层 → 窗口根」这条父链的裁剪放开（0.1.48 新增）。
     *
     * 这是「底下永远露一条宿主底色」真正的根因：
     * 铺底的做法是给内容层一个负的 bottomMargin，它自己的高度因此多出「底栏那块」，
     * 可它的父容器高度没变，而 ViewGroup 默认 clipChildren = true ——
     * 多出来的那一截根本不会画出来。于是布局上确实铺到底了、屏幕上那条还是窗口底色，
     * 怎么调玻璃透明度都去不掉。
     *
     * 只放开「装着内容层的容器」这一条链，**内容层自己那一层不碰**：
     * 上一版就是顺手把列表自己（滚动容器）的 clipChildren 也放开，
     * 结果列表项滚出自己边界，卡片直接盖到页面顶部那排控件上（小红书 / 拼多多）。
     *
     * 记进 clipSaved，拆 Dock / 还原布局时逐层放回去。
     */
    private static void unclipUpward(View c, Holder h) {
        if (c == null || h == null) return;
        try {
            View cur = c;
            for (int depth = 0; depth < 12; depth++) {
                ViewParent p = cur.getParent();
                if (!(p instanceof ViewGroup)) return;
                ViewGroup g = (ViewGroup) p;
                // 可滚动的容器不放开：它一旦不裁剪，滚动内容会翻到外面去。
                if (!scrollable(g) && g.getClipChildren()) {
                    if (!h.clipSaved.containsKey(g)) {
                        if (h.clipSaved.size() >= 24) return;
                        h.clipSaved.put(g, new int[]{g.getClipChildren() ? 1 : 0,
                                g.getClipToPadding() ? 1 : 0});
                    }
                    g.setClipChildren(false);
                }
                if (g.getParent() == null) return;
                cur = g;
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 放开内容子树里滚动容器的下内边距（0.1.45）。
     *
     * 这几家的列表都是「paddingBottom = 底栏高度 + clipToPadding = true」：
     * 外层容器已经被我们拉到屏幕底了，可列表自己在里面又把底部让出来一条，
     * 于是那一带仍然是空的、露出的是页面底色。这一层不放开，前面怎么让位都白搭。
     */
    private static void relaxScrollInsets(View c, Holder h, int bh) {
        if (!(c instanceof ViewGroup)) return;
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(c);
            int budget = 600;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (!(v instanceof ViewGroup)) continue;
                // 滚动容器里面的层和顶部连成一体（书城/我的），改它的
                // padding 就拆开钉住；只动视口本体和视口外面的层。
                if (FanqieChrome.insideVerticalScroll(v)) continue;
                ViewGroup g = (ViewGroup) v;
                try {
                    int pb = g.getPaddingBottom();
                    if (pb > 0 && pb <= bh * 3) {
                        if (!h.padSaved.containsKey(g)) {
                            h.padSaved.put(g, new int[]{pb, g.getClipToPadding() ? 1 : 0});
                        }
                        FanqieLayoutGuard.ownPaddingBottom(g, h.padSaved.get(g)[0], 0);
                        g.setPadding(g.getPaddingLeft(), g.getPaddingTop(),
                                g.getPaddingRight(), 0);
                        FanqieChrome.relaxClipToPaddingBottom(g);
                    }
                    // 0.1.64：paddingBottom 本来就是 0、但「按 padding 裁剪」还开着的时候，
                    // 滚到底最后一项仍会被裁在底栏上沿 —— 玻璃那边就只剩底色。
                    // 对滚动容器一律放开，值先记进 padSaved 以便还原。
                    if (g.getClipToPadding() && scrollable(g)) {
                        if (!h.padSaved.containsKey(g)) {
                            h.padSaved.put(g, new int[]{pb, 1});
                        }
                        FanqieChrome.relaxClipToPaddingBottom(g);
                    }
                    // 0.1.55：这里不再 setClipChildren(false)。
                    // 放开它等于允许列表把子项画到自己的边界外面 —— 滚起来卡片会画到
                    // 页面顶部那排控件上面（用户这次报的「小红书首页的发现那一排小控件
                    // 全跑到最上面」就是这条，以前 0.1.45 修过一次祖先层，这一处漏了）。
                    // 铺到底栏下面只需要 paddingBottom = 0 + clipToPadding = false，够用。
                } catch (Throwable ignored) {
                }
                // 不钻进滚动容器里面找：里面全是连成一体的滚动内容。
                if (!FanqieChrome.isVerticalScroll(g)) {
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 只把「铺底 / 放开列表内边距」这些布局改动还回去（不动底栏的透明遮罩）。
     *
     * 0.1.47 新增：抖音 / 拼多多这两家现在一律不给内容让位（{@link Hosts#noContentPull}），
     * 但旧版本可能在同一个 Holder 上已经铺过 —— 每轮确认一遍「还回去了没」，
     * 免得装上新版之后视频画面还保持被拽长 / 列表还留着被归零的内边距。
     */
    private static void restoreLayoutPulls(Holder h) {
        if (h == null) return;
        try {
            if (h.contentPulled) restoreContentPull(h);
        } catch (Throwable ignored) {
        }
        try {
            for (java.util.Map.Entry<View, int[]> e : h.padSaved.entrySet()) {
                View c = e.getKey();
                if (c == null) continue;
                int[] val = e.getValue();
                if (val == null || val.length == 0) continue;
                FanqieLayoutGuard.release(c, FanqieLayoutGuard.PADDING_BOTTOM);
                c.setPadding(c.getPaddingLeft(), c.getPaddingTop(), c.getPaddingRight(), val[0]);
                if (c instanceof ViewGroup) { ((ViewGroup) c).setClipToPadding(val[1] == 1); FanqieChrome.clearTopClipBounds(c); }
            }
        } catch (Throwable ignored) {
        }
        h.padSaved.clear();
        try {
            for (java.util.Map.Entry<View, int[]> e : h.marginSaved.entrySet()) {
                View c = e.getKey();
                if (c == null) continue;
                int[] val = e.getValue();
                if (val == null || val.length < 2) continue;
                FanqieLayoutGuard.release(c, FanqieLayoutGuard.BOTTOM_MARGIN);
                ViewGroup.LayoutParams lp = c.getLayoutParams();
                if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
                ((ViewGroup.MarginLayoutParams) lp).bottomMargin = val[0];
                ((ViewGroup.MarginLayoutParams) lp).topMargin = val[1];
                try { c.setLayoutParams(lp); } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        h.marginSaved.clear();
        try {
            for (java.util.Map.Entry<ViewGroup, int[]> e : h.clipSaved.entrySet()) {
                ViewGroup g = e.getKey();
                if (g == null) continue;
                int[] val = e.getValue();
                if (val == null || val.length < 2) continue;
                g.setClipChildren(val[0] == 1);
                g.setClipToPadding(val[1] == 1);
            }
        } catch (Throwable ignored) {
        }
        h.clipSaved.clear();
        h.contentPulled = false;
    }

    /**
     * 把「让位」铺出去的边距原样还回去（进视频那一格时用）。
     *
     * 只碰记下来的那几个 View，而且写回的是铺底之前存下的原值 ——
     * 不重新布局、不遍历整棵树，切 tab 不会顿一下。
     */
    /**
     * 铺底盯着的那几层还在树上吗（0.2.2）。
     *
     * 宿主换页会把内容层整个换掉 —— 旧的那块 View 已经离树，边距留在它身上一点用都没有，
     * 新页面那一带就又是底色。以前每轮都「还原 + 重新找」，所以换页自然能跟上；
     * 现在为了让位不被自己打断、改成跨轮保留，就得在这里补一句「目标还在不在」。
     */
    private static boolean pullTargetsAlive(Holder h) {
        if (h == null) return false;
        try {
            // 0.2.7：逐项剔除离树条目、保留存活条目。以前是全有全无 —— 任何一个
            // 记着的 View 离树就整表还原，宿主换一页就把另一页的铺底连带清掉，
            // 还顺带触发 pullContentUnder 的 8 秒冷却，底色周期性赖着不走。
            boolean any = false;
            java.util.Iterator<java.util.Map.Entry<View, int[]>> it =
                    h.marginSaved.entrySet().iterator();
            while (it.hasNext()) {
                View v = it.next().getKey();
                if (v == null || !v.isAttachedToWindow()) {
                    // 离树条目守卫同步注销：宿主复用该 view 时不许旧目标跟着。
                    if (v != null) FanqieLayoutGuard.release(v, FanqieLayoutGuard.BOTTOM_MARGIN);
                    it.remove();
                } else any = true;
            }
            it = h.padSaved.entrySet().iterator();
            while (it.hasNext()) {
                View v = it.next().getKey();
                if (v == null || !v.isAttachedToWindow()) {
                    if (v != null) FanqieLayoutGuard.release(v, FanqieLayoutGuard.PADDING_BOTTOM);
                    it.remove();
                } else any = true;
            }
            it = h.growSaved.entrySet().iterator();
            while (it.hasNext()) {
                View v = it.next().getKey();
                if (v == null || !v.isAttachedToWindow()) {
                    if (v != null) FanqieLayoutGuard.release(v, FanqieLayoutGuard.HEIGHT);
                    it.remove();
                } else any = true;
            }
            return any;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void restoreContentPull(Holder h) {
        if (h == null) return;
        try {
            if (h.contentPulled) {
                for (java.util.Map.Entry<View, int[]> e : h.marginSaved.entrySet()) {
                    View c = e.getKey();
                    if (c == null) continue;
                    int[] val = e.getValue();
                    ViewGroup.LayoutParams lp = c.getLayoutParams();
                    if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    FanqieLayoutGuard.release(c, FanqieLayoutGuard.BOTTOM_MARGIN);
                    if (mlp.bottomMargin != val[0]) {
                        mlp.bottomMargin = val[0];
                        try { c.setLayoutParams(mlp); } catch (Throwable ignored) {
                        }
                    }
                }
                for (java.util.Map.Entry<View, int[]> e : h.padSaved.entrySet()) {
                    View c = e.getKey();
                    if (c == null) continue;
                    int[] val = e.getValue();
                    if (val == null || val.length == 0) continue;
                    try {
                        FanqieLayoutGuard.release(c, FanqieLayoutGuard.PADDING_BOTTOM);
                        if (c.getPaddingBottom() != val[0]) {
                            c.setPadding(c.getPaddingLeft(), c.getPaddingTop(),
                                    c.getPaddingRight(), val[0]);
                            if (c instanceof ViewGroup && c.getParent() instanceof View) {
                                // clipToPadding 原来是开着的话也一起还原，避免留副作用。
                                ((ViewGroup) c).setClipToPadding(val.length > 1 && val[1] == 1);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // 无论上面有没有真还原（contentPulled 为假时旧逻辑只清表），
        // 守卫登记必须跟着清掉，否则目标值会被一直强制下去且无原值记录。
        for (View c : h.marginSaved.keySet()) {
            FanqieLayoutGuard.release(c, FanqieLayoutGuard.BOTTOM_MARGIN);
        }
        for (View c : h.padSaved.keySet()) {
            FanqieLayoutGuard.release(c, FanqieLayoutGuard.PADDING_BOTTOM);
        }
        h.marginSaved.clear();
        h.padSaved.clear();
        h.contentPulled = false;
    }

    /** 宿主换页会重设 layoutParams：每轮把内容那个负底边距补回去（很便宜，只碰记下来的那几个）。 */
    private static void reapplyContentPull(Holder h) {
        try {
            if (h == null || (h.marginSaved.isEmpty() && h.padSaved.isEmpty()
                    && h.growSaved.isEmpty())) {
                if (h != null) h.contentPulled = false;
                return;
            }
            // 宿主把内容层整个换掉了（换了页面 / 换了 Activity 的根）：记着的那几个都不在窗口上了，
            // 这时候不能继续认为自己"已经铺过"，要重新找一次新的内容层。
            boolean anyAttached = false;
            for (java.util.Map.Entry<View, int[]> e : h.marginSaved.entrySet()) {
                if (e.getKey() != null && e.getKey().isAttachedToWindow()) {
                    anyAttached = true;
                    break;
                }
            }
            if (!anyAttached) {
                for (View c : h.marginSaved.keySet()) {
                    FanqieLayoutGuard.release(c, FanqieLayoutGuard.BOTTOM_MARGIN);
                }
                h.marginSaved.clear();
                h.contentPulled = false;
                return;
            }
            java.util.ArrayList<View> marginUnstick = new java.util.ArrayList<View>();
            for (java.util.Map.Entry<View, int[]> e : h.marginSaved.entrySet()) {
                View c = e.getKey();
                int[] val = e.getValue();
                // 滚动内层以前误记的负边距：还原原边距注销，不再每拍钉。
                if (c != null && FanqieChrome.insideVerticalScroll(c)) {
                    try {
                        FanqieLayoutGuard.release(c,
                                FanqieLayoutGuard.BOTTOM_MARGIN);
                        ViewGroup.LayoutParams lp0 = c.getLayoutParams();
                        if (lp0 instanceof ViewGroup.MarginLayoutParams
                                && ((ViewGroup.MarginLayoutParams) lp0).bottomMargin
                                        != val[0]) {
                            ((ViewGroup.MarginLayoutParams) lp0).bottomMargin = val[0];
                            c.setLayoutParams(lp0);
                        }
                    } catch (Throwable ignored) {
                    }
                    marginUnstick.add(c);
                    continue;
                }
                ViewGroup.LayoutParams lp = c.getLayoutParams();
                if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                // reapply 保留作兜底（守卫钩子万一没挂上），同时把守卫
                // 目标刷新到本轮口径，之后宿主写回在分发点就被改回。
                FanqieLayoutGuard.ownBottomMargin(c, val[0], val[0] - Math.max(1, h.barOrigH));
                if (mlp.bottomMargin != val[0] - Math.max(1, h.barOrigH)) {
                    mlp.bottomMargin = val[0] - Math.max(1, h.barOrigH);
                    try { c.setLayoutParams(mlp); } catch (Throwable ignored) {
                    }
                }
            }
            for (View c : marginUnstick) h.marginSaved.remove(c);
            // 0.2.7：margin 有 reapply、padding 与补过的高度没有 —— 宿主一重设
            // padding/height，底色就回来，要等 2 秒一轮的 bleedContent 或下一轮 grow。
            // 这里把三样一起补：只写「值已漂移」的条目，不新增遍历、节拍不变。
            java.util.ArrayList<View> padUnstick = new java.util.ArrayList<View>();
            for (java.util.Map.Entry<View, int[]> e : h.padSaved.entrySet()) {
                View c = e.getKey();
                if (c == null || !c.isAttachedToWindow()) continue;
                // 滚动内层以前误记的：还原 padding/clip 并注销，不再每拍钉。
                if (FanqieChrome.insideVerticalScroll(c)) {
                    try {
                        FanqieLayoutGuard.release(c,
                                FanqieLayoutGuard.PADDING_BOTTOM);
                        c.setPadding(c.getPaddingLeft(), c.getPaddingTop(),
                                c.getPaddingRight(), e.getValue()[0]);
                        if (c instanceof ViewGroup) {
                            ((ViewGroup) c).setClipToPadding(e.getValue()[1] == 1);
                            FanqieChrome.clearTopClipBounds(c);
                        }
                    } catch (Throwable ignored) {
                    }
                    padUnstick.add(c);
                    continue;
                }
                try {
                    FanqieLayoutGuard.ownPaddingBottom(c, e.getValue()[0], 0);
                    if (c.getPaddingBottom() != 0) {
                        c.setPadding(c.getPaddingLeft(), c.getPaddingTop(),
                                c.getPaddingRight(), 0);
                    }
                    if (c instanceof ViewGroup) {
                        FanqieChrome.relaxClipToPaddingBottom((ViewGroup) c);
                    }
                } catch (Throwable ignored) {
                }
            }
            for (View c : padUnstick) h.padSaved.remove(c);
            View root = h.bar == null ? null : h.bar.getRootView();
            int rootH = root == null ? 0 : root.getHeight();
            if (rootH > 0) {
                java.util.ArrayList<View> unstick = new java.util.ArrayList<View>();
                for (java.util.Map.Entry<View, int[]> e : h.growSaved.entrySet()) {
                    View c = e.getKey();
                    if (c == null || !c.isAttachedToWindow()) continue;
                    try {
                        ViewGroup.LayoutParams lp = c.getLayoutParams();
                        if (lp == null) continue;
                        // 滚动内容/Wrap 层以前误补过高的：还原原高注销守卫，
                        // 不再每拍把连成一体的内容钉回屏底锚点滑不动。
                        if (FanqieChrome.insideVerticalScroll(c)
                                || e.getValue()[0]
                                        == ViewGroup.LayoutParams.WRAP_CONTENT) {
                            FanqieLayoutGuard.release(c,
                                    FanqieLayoutGuard.HEIGHT);
                            if (lp.height != e.getValue()[0]) {
                                lp.height = e.getValue()[0];
                                c.setLayoutParams(lp);
                            }
                            unstick.add(c);
                            continue;
                        }
                        // ViewPager2 页面层只许 MATCH_PARENT，精确高切页重挂闪退。
                        int target = FanqieLayoutGuard.isViewPager2Page(c)
                                || FanqieLayoutGuard.isViewPager2Inner(c)
                                ? ViewGroup.LayoutParams.MATCH_PARENT
                                : rootH - Math.max(0, windowRectOf(c).top);
                        // 目标比现高小是截断不是铺底（内容已滚出/长高），
                        // 不写不钉，免把内容底边锚死。
                        if (target != ViewGroup.LayoutParams.MATCH_PARENT
                                && target < c.getHeight()) continue;
                        // 锚点校验刚还原过的容器不立刻顶回去（topBad 三振保护仍在）；
                        // 豁免宿主 topBad 恒假，照常补。topBad 时不登记守卫，
                        // 否则守卫会绕过三振保护把高度顶回去。
                        if (target != 0 && !topBad(h, c)) {
                            FanqieLayoutGuard.ownHeight(c, e.getValue()[0], target);
                        }
                        if (lp.height != target && target != 0 && !topBad(h, c)) {
                            lp.height = target;
                            if (target == ViewGroup.LayoutParams.MATCH_PARENT) {
                                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                            }
                            c.setLayoutParams(lp);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                for (View c : unstick) h.growSaved.remove(c);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean barStillAtBottom(ViewGroup bar) {
        try {
            View root = bar.getRootView();
            if (root == null) return true;
            int[] loc = new int[2];
            bar.getLocationInWindow(loc);
            int bottom = loc[1] + bar.getHeight();
            int sh = root.getHeight();
            if (sh <= 0) return true;
            return bottom >= sh - dp(bar, 12);
        } catch (Throwable t) {
            return true;
        }
    }

    private static void restoreTopMargin(Holder h) {
        try {
            if (h == null || h.bar == null) return;
            FanqieLayoutGuard.release(h.bar, FanqieLayoutGuard.TOP_MARGIN);
            ViewGroup.LayoutParams lp = h.bar.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams
                    && h.barOrigTopMargin != Integer.MIN_VALUE) {
                ((ViewGroup.MarginLayoutParams) lp).topMargin = h.barOrigTopMargin;
                h.bar.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
        h.barCollapsed = false;
        h.barNegativeMargin = false;
    }

    public static boolean parentIsVerticalLinear(View bar) {
        try {
            ViewParent p = bar.getParent();
            if (!(p instanceof android.widget.LinearLayout)) return false;
            return ((android.widget.LinearLayout) p).getOrientation()
                    == android.widget.LinearLayout.VERTICAL;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean hasNegativeTopMargin(View bar) {
        try {
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            return lp instanceof ViewGroup.MarginLayoutParams
                    && ((ViewGroup.MarginLayoutParams) lp).topMargin < 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean applyNegativeMargin(ViewGroup bar, Holder h) {
        try {
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) return false;
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (h.barOrigTopMargin == Integer.MIN_VALUE) h.barOrigTopMargin = mlp.topMargin;
            FanqieLayoutGuard.ownTopMargin(bar, h.barOrigTopMargin, -Math.max(1, h.barOrigH));
            mlp.topMargin = -Math.max(1, h.barOrigH);
            bar.setLayoutParams(mlp);
            h.barCollapsed = true;
            h.barNegativeMargin = true;
            Glass.log("Dock:原生底栏让位（内容垫到它下面，" + h.barOrigH + "px）");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 把原生底栏**从布局里拿掉**：LayoutParams.height 直接改成 0。
     *
     * 和上面那个「负 topMargin」的区别：负边距只是把底栏往上拽一段，父容器仍然按原高度
     * 分配空间，页面内容也就还是停在原处；这个是真的不占位，宿主会按「这一页没有底栏」
     * 重新布局，内容区自己长到屏幕最底。
     *
     * 为什么必须这么做：小红书 / 闲鱼 / 番茄 / 阿里云盘那一带**根本没有像素**，是页面
     * 内容结束之后剩下的窗口底色。摘背景、压 alpha、扫同框兄弟层都只是在「没有像素」
     * 这件事上做表面文章 —— 用户看到的就是「怎么改都是同一条色」。
     *
     * 频率控制：宿主换页时会把自己的 LayoutParams 写回去，这里只在「高度不是 0」时
     * 重设一次，且至少隔 1.2 秒，避免每帧 setLayoutParams 把页面抖起来。
     */
    private static void applyZeroBar(Activity act, Holder h) {
        try {
            ViewGroup bar = h == null ? null : h.bar;
            if (bar == null) return;
            int[] loc = new int[2];
            bar.getLocationInWindow(loc);
            int bh = bar.getHeight();
            boolean first = !h.barZeroed;
            if (first) {
                View root0 = bar.getRootView();
                int sh0 = root0 == null ? 0 : root0.getHeight();
                if (bh <= 0 || (sh0 > 0 && bh > sh0 * 0.32f)) return;
                h.barOrigH = bh;
                h.barZeroTop = loc[1];
                h.barZeroBottom = loc[1] + bh;
            }
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            if (lp == null) return;
            if (lp.height == 0) {
                h.barZeroed = true;
                h.barCollapsed = true;
                // 已归零也登记守卫：之后宿主写回高度在分发点就被改回 0，
                // 不再靠 800ms 节流的轮询重压、中间不露底色。
                FanqieLayoutGuard.ownHeight(bar,
                        h.barOrigLpHeight == Integer.MIN_VALUE ? 0 : h.barOrigLpHeight, 0);
                FanqieLayoutGuard.resume(bar);
                zeroBarParent(h);
                muteBarWrappers(h);
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            // 0.1.52：用户手上这一下还没走完，别把高度又压回去。
            if (now < h.barTapUntil) return;
            // 0.1.52：宿主写回高度的间隔改短。以前 2 秒一次，宿主写回去之后
            // 那一块底色会实打实地回来两秒 —— 用户看到的就是「底色一会儿有一会儿没」。
            if (!first && now - h.lastZeroAt < 800L) return;
            if (h.barOrigLpHeight == Integer.MIN_VALUE) h.barOrigLpHeight = lp.height;
            lp.height = 0;
            bar.setLayoutParams(lp);
            FanqieLayoutGuard.ownHeight(bar, h.barOrigLpHeight, 0);
            FanqieLayoutGuard.resume(bar);
            zeroBarParent(h);
            muteBarWrappers(h);
            h.barZeroed = true;
            h.barCollapsed = true;
            h.lastZeroAt = now;
            if (first) {
                Glass.log("Dock:原生底栏已从布局里拿掉（高度归零 " + h.barOrigH
                        + "px，内容交给宿主自己铺到屏底）");
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-zero-bar", "Dock:底栏高度归零失败 " + t);
        }
    }

    /**
     * 把「比屏幕少一截」的内容容器真的拉到屏底（0.1.52）。
     *
     * 之前几版对小红书 / 闲鱼 / 番茄 / 阿里云盘只做了两件事：把底栏高度归零、
     * 把列表的 paddingBottom 归零。可这两家的内容容器高度是宿主**自己算死的**
     * 「屏幕高 - 底栏高」—— 底栏没了它也不会变长，于是底栏那一块仍然是空的，
     * 露出来的是窗口底色（日志里那句 `底栏祖先带底色 DecorView 1280x2772`）。
     * 用户看到的永远是「同一条色，怎么改都去不掉」。
     *
     * 这里只做一件事：找到「整宽、高度比屏底少了一段、里面装着内容」的容器，
     * 把它的固定高度补到屏底。只改 LayoutParams.height，不动父子顺序、不动内边距，
     * 拆掉 Dock / 换节点时按原值还回去。
     *
     * 限频 600ms：宿主换页会把自己的高度写回来，这里只在「确实短了」时才改一次。
     */
    /**
     * 系统栏占的高度：nav=true 取导航栏，false 取状态栏。
     *
     * 用 rootWindowInsets 而不是资源里的「导航栏高度」——手势条 / 三键导航 / 折叠屏
     * 各不相同，只有 insets 是这一台机器此刻的真实值。
     */
    private static int sysBarsInset(View v, boolean nav) {
        try {
            if (v == null || Build.VERSION.SDK_INT < 23) return 0;
            android.view.WindowInsets wi = v.getRootWindowInsets();
            if (wi == null) return 0;
            int val = nav ? wi.getSystemWindowInsetBottom() : wi.getSystemWindowInsetTop();
            return Math.max(0, val);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static void growContentToBottom(Holder h) {
        if (h == null || h.bar == null) return;
        long now = SystemClock.uptimeMillis();
        if (now - h.lastGrowAt < 600L) return;
        h.lastGrowAt = now;
        try {
            View root = h.bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            int sw = root.getWidth();
            int sh = root.getHeight();
            if (sw <= 0 || sh <= 0) return;
            int bh = Math.max(1, h.barOrigH);
            int wantH = sh - bh;
            int tol = dp(h.bar, 14f);
            // 0.1.55：这家底栏下面还有系统导航栏（阿里云盘那种 85px）时，
            // 「短了正好一个底栏高」永远差一点点，于是上一版一次都没铺过 ——
            // 用户看到的就是「阿里云盘底色还是没去掉」。这里把导航栏也算进去。
            int navInset = sysBarsInset(root, true);
            // 0.1.68：番茄的容器普遍是「屏高 - 底栏 - 顶部标签行」这种三段式，
            // 和「短了正好一个底栏」的判据永远差一截，于是刻意对不上、一次都没铺过
            // —— 用户看到的就是「书架 / 我的 底色一直没去掉」。番茄单独放宽：
            // 只要高度过半屏、底边还没到屏底，就补。
            final boolean fanqie = Hosts.looseGrow(pkgOfView(h.bar));
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            int budget = 700;
            // 嵌套内容层保护（同 FanqieChrome 书城加载）：本趟已补高的
            // 外层里面的整宽高层多半是内容层，逐层补高+守卫钉死会挡住
            // 宿主加载新内容时长高（书城候选46已扩17、跳过滚动内=0，
            // 翻列表加载不出新书；书架/我的有滚动容器保护所以正常）。
            // 只补最外层和 pager/Compose/滚动视口本体，嵌套内容层不补
            // 不钉、以前补过的当场还原。只对番茄 looseGrow 路生效，
            // 其它家判据不变（本文件是番茄分类副本，fanqie 恒真时才走）。
            java.util.ArrayList<View> grownRoots = new java.util.ArrayList<View>();
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v == h.bar || inside(v, h.bar)) continue;
                if (v == h.shield) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (v.getLayoutParams() == null) continue;
                // 滚动容器里面的层是和卡片连成一体的滚动内容，不补高钉死
                // （用户 2026-12-20 21:15 我的页往上滑不动）；视口本体可扩。
                if (FanqieChrome.insideVerticalScroll(v)) continue;
                Rect r = windowRectOf(v);
                if (r.width() < sw * 0.8f || r.height() <= 0) {
                    if (v instanceof ViewGroup) {
                        Rect vr = windowRectOf(v);
                        if (!(vr.height() > 0 && vr.bottom <= r.top)) {
                            ViewGroup g = (ViewGroup) v;
                            for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                        }
                    }
                    continue;
                }
                // 「短了一截」：要么正好等于 屏高-底栏高，要么明显短于屏底但还占了大半屏。
                //
                // 0.1.54（用户第 6 条：小红书 / 闲鱼 / 番茄 / 阿里云盘底色还是没去掉）：
                // 判据放宽两处 ——
                //   · 以前要求「差的正好是一个底栏高度」。可这四家的内容容器常常被宿主写成
                //     「屏高 - 底栏 - 系统导航栏」，差的是底栏 + 那一条；差一点点就整条不成立，
                //     于是这一版一次都没铺过（看起来就是「说修了但没变」）。
                //     现在只要「底边落在屏幕下方四分之一里、还没到屏底」就算；
                //   · height 写成 MATCH_PARENT(-1) 的容器以前整条跳过（lph > 0 不成立），
                //     现在照样按「屏高 - 自身 top」补一个显式高度。
                boolean shortByBar = Math.abs(r.height() - wantH) <= tol
                        || (r.height() >= sh * 0.55f && r.bottom > sh / 2
                            && sh - r.bottom >= 0 && sh - r.bottom <= bh + navInset + tol * 2);
                int lph = v.getLayoutParams().height;
                // 0.1.59：WRAP_CONTENT 的容器以前整条跳过。闲鱼的「消息」「我的」两页
                // 就是这种形态 —— 高度由内容决定，宿主不写死，于是「短了一截」成立、
                // 却因为 lph 既不是正数也不是 MATCH_PARENT 而一次都没补过。
                // 0.2.7：ConstraintLayout 的 0dp（match-constraints）以前直接判不可补 ——
                // 阿里云盘那类「列表子项 0dp + bottom 约束钉在底栏上沿」的结构，
                // 容器补高了列表也不动，底栏那一带只剩容器底色。0dp 纳入可补：
                // 写显式高度（sh - top）后约束的 top 锚点不变，底边落到屏底。
                // 番茄不补 WRAP_CONTENT：那是内容自适应高，钉精确高截断
                // 连成一体的卡片/列表；番茄页根是 MATCH/宿主写死高。
                boolean growable = lph > 0 ? lph < sh
                        : (lph == ViewGroup.LayoutParams.MATCH_PARENT
                           || (!fanqie
                               && lph == ViewGroup.LayoutParams.WRAP_CONTENT)
                           || lph == 0);
                // 0.1.56：删掉 0.1.55 那条「小红书整屏容器不补高度」的排他判据。
                //
                // 它没生效（getSystemWindowInsetTop 在 edge-to-edge 的宿主上常常返回 0，
                // 而那个容器的 top 是状态栏高度，条件永远不成立），副作用却是把「铺底」
                // 从一处该铺的地方漏掉了 —— 用户看到的就是「顶部小控件没变好，底色倒是回来了」。
                //
                // 现在换成「改完校验」：先照常补高度（底色这块保持 0.1.54 的状态），
                // 补完下一帧比一次顶部锚点的位置，真被挤走了就还原高度、并记一次失败
                // （连续 3 次才算数，15 秒后自动重试，见 topBad）。底部该铺的照铺，
                // 顶部该在原位的不会被挤走。
                boolean shortEnough = fanqie
                        ? (r.height() >= sh * 0.5f && sh - r.bottom > tol)
                        : shortByBar;
                boolean nestedContent = false;
                if (fanqie && shortEnough && growable) {
                    String vcn = v.getClass().getName();
                    boolean viewport = vcn.contains("ComposeView")
                            || vcn.contains("ComposeHost")
                            || vcn.contains("ViewPager")
                            || FanqieChrome.isVerticalScroll(v);
                    if (!viewport) {
                        for (View gr : grownRoots) {
                            if (gr != v && inside(v, gr)) {
                                nestedContent = true;
                                break;
                            }
                        }
                    }
                    if (nestedContent && h.growSaved.containsKey(v)) {
                        // 以前逐层补高钉过的内层：还原原高、注销守卫，
                        // 让宿主加载时能自己长高。
                        FanqieLayoutGuard.release(v, FanqieLayoutGuard.HEIGHT);
                        ViewGroup.LayoutParams rlp = v.getLayoutParams();
                        int orig = h.growSaved.remove(v)[0];
                        if (rlp != null && rlp.height != orig) {
                            rlp.height = orig;
                            v.setLayoutParams(rlp);
                        }
                    }
                }
                if (!nestedContent && shortEnough && growable && (fanqie || !topBad(h, v)) && sh - r.bottom > 0) {
                    if (fanqie) grownRoots.add(v);
                    if (!h.growSaved.containsKey(v)) {
                        h.growSaved.put(v, new int[]{lph});
                    }
                    // ViewPager2 页面层只许 MATCH_PARENT（精确高闪退，见守卫注释）：
                    // 目标改 MATCH_PARENT，pager 本体扩高后页面自己填满。
                    boolean pagerPage = FanqieLayoutGuard.isViewPager2Page(v)
                            || FanqieLayoutGuard.isViewPager2Inner(v);
                    int target = pagerPage ? ViewGroup.LayoutParams.MATCH_PARENT
                            : Math.max(Math.max(lph, r.height()), sh - Math.max(0, r.top));
                    if (pagerPage ? lph != target : target > lph) {
                        final View fv = v;
                        final int origLp = lph;
                        final java.util.ArrayList<View> anchors = collectTopAnchors(v, sh);
                        final int[] top0 = anchorTops(anchors);
                        try {
                            FanqieLayoutGuard.ownHeight(v, h.growSaved.get(v)[0], target);
                            ViewGroup.LayoutParams lp = v.getLayoutParams();
                            lp.height = target;
                            if (pagerPage) lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                            v.setLayoutParams(lp);
                            // 0.1.61（用户：「我就是要内容透到最底部」）：只把外层容器拉高还不够 ——
                            // 里面的滚动容器自己还留着「paddingBottom = 底栏高度」，内容滚到
                            // 那一行就停住，底栏后面仍然是空的。这里同步把内边距放开、
                            // clipToPadding 关掉，列表才能真的画到底栏下面。
                            relaxScrollInsets(v, h, bh);
                            if (h.tick % 50 == 0 || h.growSaved.size() <= 2) {
                                Glass.log("Dock:内容区已铺到屏底 " + v.getClass().getSimpleName()
                                        + " " + r.width() + "x" + lph + " → " + target);
                            }
                        } catch (Throwable ignored) {
                        }
                        if (top0 != null && top0.length > 0) {
                            MAIN.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    verifyTopAnchors(h, fv, origLp, anchors, top0);
                                }
                            }, 140L);
                        }
                    }
                }
                // 滚动视口里面全是滚动内容，不再往里找补高目标。
                if (v instanceof ViewGroup && !FanqieChrome.isVerticalScroll(v)) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-grow-content", "Dock:内容铺到屏底出错 " + t);
        }
    }

    /**
     * 抓「页面顶部那排控件」当锚点（0.1.56）。
     *
     * 只往里走到滚动容器为止：滚动容器里的东西本来就会随滚动变化，拿它当锚点等于每滚
     * 一下就判一次「位移了」，那会把所有铺底全撤掉。最多 14 个、深度 5 层，够用又不贵。
     */
    private static java.util.ArrayList<View> collectTopAnchors(View v, int sh) {
        java.util.ArrayList<View> out = new java.util.ArrayList<View>();
        try {
            if (!(v instanceof ViewGroup)) return out;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            java.util.ArrayDeque<Integer> qd = new java.util.ArrayDeque<Integer>();
            q.add(v);
            qd.add(0);
            int budget = 220;
            while (!q.isEmpty() && budget-- > 0) {
                View c = q.poll();
                Integer d = qd.poll();
                if (c == null || d == null) continue;
                if (c != v) {
                    Rect r = windowRectOf(c);
                    if (r.height() > 0 && r.top >= 0 && r.top < sh * 0.30f) {
                        out.add(c);
                        if (out.size() >= 14) return out;
                    }
                }
                if (d >= 4) continue;
                if (c != v && scrollable(c)) continue;
                if (!(c instanceof ViewGroup)) continue;
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) {
                    q.add(g.getChildAt(i));
                    qd.add(d + 1);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static int[] anchorTops(java.util.ArrayList<View> anchors) {
        if (anchors == null || anchors.isEmpty()) return null;
        int[] out = new int[anchors.size()];
        for (int i = 0; i < anchors.size(); i++) {
            try {
                out[i] = windowRectOf(anchors.get(i)).top;
            } catch (Throwable t) {
                out[i] = Integer.MIN_VALUE;
            }
        }
        return out;
    }

    /**
     * 补完高度之后校验一次：顶部锚点被挤走了就把高度还原，并把这个容器拉进黑名单。
     *
     * 为什么必须校验而不是提前判断：哪一层改了高度会挤到顶部，纯看布局参数是看不出来的
     * （要看它内部的约束），只有真改一次、下一帧量一次才知道。代价是一次多余的重排，
     * 换来的是「底部该铺的照铺、顶部该在原位的绝不被挤走」。
     */
    private static void verifyTopAnchors(Holder h, View v, int origLp,
                                         java.util.ArrayList<View> anchors, int[] top0) {
        try {
            if (h == null || v == null || anchors == null || top0 == null) return;
            if (!h.live || !v.isAttachedToWindow()) return;
            int tol = dp(v, 10f);
            // 必须「至少两个锚点同时位移」才算被挤走：单个锚点动一下可能只是它自己在做
            // 入场动画 / 换了内容，为此把一个该铺的容器永久拉黑，代价是那条底色又回来。
            int movedCount = 0;
            for (int i = 0; i < anchors.size(); i++) {
                View a = anchors.get(i);
                if (a == null || !a.isAttachedToWindow()) continue;
                if (top0[i] == Integer.MIN_VALUE) continue;
                if (Math.abs(windowRectOf(a).top - top0[i]) > tol) movedCount++;
            }
            boolean moved = anchors.size() > 1 ? movedCount >= 2 : movedCount >= 1;
            if (!moved) return;
            // 0.1.66：番茄小说放行。它的书架页是 Compose 的瀑布流列表，铺底之后顶部锚点
            // 会跟着页面入场动画位移 —— 这和「被挤走」长得一模一样。日志里书架那一条
            // NestedBookshelfRecyclerview 连续被判了两次挤走、高度还原两次，结果就是
            // 书架永远铺不到底栏后面，玻璃一直透出页面底色。宁可顶部控件偶尔露出一点，
            // 也要让书架铺上去。
            // 0.2.7：联通 / 电信首页顶部轮播与公告一直在动，锚点位移是常态 ——
            // 校验每轮还原刚补好的高度、三振黑名单 15 秒，就是「底色偶尔去掉又恢复」。
            // 这两家走 growAnchorExempt 放行（补高只动内容容器，顶部不在被挤之列）。
            if (Hosts.looseGrow(pkgOfView(h.bar)) || Hosts.growAnchorExempt(pkgOfView(h.bar))) {
                Glass.log("Dock:顶部有位移但这家放行，不还原高度 "
                        + v.getClass().getSimpleName());
                return;
            }
            // 锚点校验判定还原：守卫先注销，否则 setLayoutParams 分发点
            // 会把高度改回补高目标，校验还原永远落不了地。
            FanqieLayoutGuard.release(v, FanqieLayoutGuard.HEIGHT);
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null) {
                lp.height = origLp;
                v.setLayoutParams(lp);
            }
            h.growSaved.remove(v);
            int[] rec = h.growTopBad.get(v);
            int n = rec == null ? 1 : rec[0] + 1;
            h.growTopBad.put(v, new int[]{n, (int) android.os.SystemClock.uptimeMillis()});
            Glass.log("Dock:铺底会把顶部控件挤走，已还原高度（第 " + n + " 次）"
                    + v.getClass().getSimpleName());
        } catch (Throwable ignored) {
        }
    }

    /**
     * 这个容器现在还算不算「铺底会把顶部挤走」（0.1.59）。
     *
     * 以前是一次判定永久拉黑。这一条在闲鱼上代价极大：切到「消息」「我的」时页面有
     * 入场动画，140ms 后那一帧顶部控件正在动 → 判成「被挤走」→ 这两个容器的底色
     * 再也补不上，而首页/同城因为先跑完没被动过。现在改成软黑名单：连续 3 次判定
     * 才算数，并记时刻，15 秒后自动重试一次（页面内容可能已经变了）。
     */
    private static boolean topBad(Holder h, View v) {
        if (h == null || v == null) return true;
        int[] rec = h.growTopBad.get(v);
        if (rec == null || rec[0] < 3) return false;
        if (android.os.SystemClock.uptimeMillis() - rec[1] > 15000L) {
            h.growTopBad.remove(v);
            return false;
        }
        return true;
    }

    /** 还原 growContentToBottom 改过的高度。 */
    private static void restoreGrow(Holder h) {
        if (h == null) return;
        try {
            for (java.util.Map.Entry<View, int[]> e : h.growSaved.entrySet()) {
                View v = e.getKey();
                if (v == null) continue;
                FanqieLayoutGuard.release(v, FanqieLayoutGuard.HEIGHT);
                if (v.getLayoutParams() == null) continue;
                v.getLayoutParams().height = FanqieLayoutGuard.isViewPager2Page(v)
                        || FanqieLayoutGuard.isViewPager2Inner(v)
                        ? ViewGroup.LayoutParams.MATCH_PARENT : e.getValue()[0];
                if (v.getLayoutParams().height == ViewGroup.LayoutParams.MATCH_PARENT
                        && (FanqieLayoutGuard.isViewPager2Page(v)
                            || FanqieLayoutGuard.isViewPager2Inner(v))) {
                    v.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
                }
                try {
                    v.requestLayout();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        h.growSaved.clear();
    }

    /**
     * 点格子之前把归零的底栏临时还原：格子要有真实尺寸，触摸才派发得进去。
     *
     * @return true = 这一下做了还原（调用方等布局落定后重试）
     */
    private static boolean unzeroForTap(Holder h) {
        try {
            ViewGroup bar = h == null ? null : h.bar;
            if (bar == null) return false;
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            if (lp == null) return false;
            if (lp.height != 0) {
                // 高度已是还原态：守卫挂起，免得 preDraw 兜底网在触摸
                // 派发前又把高度压回 0（rezero/applyZeroBar 时 resume）。
                FanqieLayoutGuard.suspend(bar);
                h.barZeroed = false;
                return true;
            }
            int want = h.barOrigLpHeight != Integer.MIN_VALUE ? h.barOrigLpHeight : h.barOrigH;
            // 0.1.57（用户第 1 条：闲鱼 / 番茄「切 tab 还是没反应」）：
            // 这里以前直接 `if (want <= 0) return false;` —— 而宿主给底栏写的
            // LayoutParams.height 常常是 MATCH_PARENT(-1) / WRAP_CONTENT(-2)。
            // 归零那一刻把 -1 记进 barOrigLpHeight，这里算出来 want = -1，
            // 于是**原地放弃**：高度不还原、格子量出来还是 0、触摸落在视图外面，
            // 用户点了就是没反应，日志里连一行都不打。这两家正好都是这种写法。
            // 现在依次退回「归零前量到的真实高度」「现在量到的高度」，
            // 实在都没有才认输（认输也不再吞掉这一下，见 tapTabRobust）。
            if (want <= 0) want = h.barOrigH;
            if (want <= 0) want = bar.getHeight();
            if (want <= 0) return false;
            // 临时还原期间守卫单条挂起：setLayoutParams/requestLayout/
            // preDraw 都不许把高度改回 0，格子尺寸要活到触摸派发完。
            FanqieLayoutGuard.suspend(bar);
            lp.height = want;
            bar.setLayoutParams(lp);
            unzeroBarParent(h, false);
            // 0.1.54（用户继续报「闲鱼 / 番茄切 tab 还是没反应」）：不再等宿主下一帧。
            //
            // 这一条底栏（和它的父容器）被我们归零已经好几秒了，`setLayoutParams` 只是把
            // 新高度写进去、标脏一次；宿主什么时候重排是它自己的事（有的页面根本不重排，
            // 有的要等动画结束）。等不到就是格子宽高仍然是 0 —— 我们按格子中心点派发触摸，
            // 点在视图外面，一下都进不去。0.1.52 的「等 4×70ms 再 performClick 兜底」在
            // 这几家上照样点不动，就是因为它量的时候还是 0。
            //
            // 现在直接同步量一次、同步 layout 一次：格子在**这一瞬间**就有真实坐标了，
            // 派发立刻能命中。宿主的下一帧重排会把我们这次的尺寸覆盖成一样的值，
            // 不会打架（我们是按它自己的原始高度还原的）。
            forceLayoutBar(h, want);
            try {
                bar.requestLayout();
                ViewParent bp = bar.getParent();
                if (bp instanceof View) ((View) bp).requestLayout();
            } catch (Throwable ignored) {
            }
            h.barZeroed = false;
            // 这一秒半之内不许重压（rezeroAfterTap 到点会自己压回去）。
            h.barTapUntil = android.os.SystemClock.uptimeMillis() + 1600L;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 同步把底栏量一遍、摆一遍（0.1.54）。
     *
     * `measure` + `layout` 是同步的：调用返回之后每个格子就已经有真实宽高了，
     * 不依赖宿主下一帧、也不依赖父容器愿不愿意重排。这就是「点了没反应」的正解 ——
     * 触摸派发要的是坐标，坐标来自 layout，而 layout 我们可以自己触发。
     */
    private static void forceLayoutBar(Holder h, int wantH) {
        try {
            ViewGroup bar = h == null ? null : h.bar;
            if (bar == null || wantH <= 0) return;
            int w = bar.getWidth();
            if (w <= 0) {
                // 归零之后自身宽也常常是 0：用窗口宽（底栏本来就是整宽）。
                View root = bar.getRootView();
                w = root == null ? 0 : root.getWidth();
            }
            if (w <= 0) return;
            int exactW = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY);
            int exactH = View.MeasureSpec.makeMeasureSpec(wantH, View.MeasureSpec.EXACTLY);
            bar.measure(exactW, exactH);
            int left = bar.getLeft();
            int top = bar.getTop();
            if (top <= 0 && bar.getHeight() == 0) {
                // 被归零之后 top 常常也是 0：按归零前记下的底边（没有就按屏底）贴回去。
                int bottom = h.barZeroBottom > 0 ? h.barZeroBottom : 0;
                if (bottom <= 0) {
                    View root = bar.getRootView();
                    bottom = root == null ? 0 : root.getHeight();
                }
                top = Math.max(0, bottom - wantH);
            }
            bar.layout(left, top, left + w, top + wantH);
            if (h.tick % 20 == 0) {
                Glass.log("Dock:点前已同步摆好底栏 " + w + "x" + wantH + "@" + top);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 点完再归零（保持「内容铺到屏底」这个状态）。 */
    private static void rezeroAfterTap(Holder h) {
        try {
            ViewGroup bar = h == null ? null : h.bar;
            if (bar == null || !h.live) return;
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            if (lp == null) return;
            if (h.barOrigLpHeight == Integer.MIN_VALUE) h.barOrigLpHeight = lp.height;
            if (lp.height != 0) {
                lp.height = 0;
                bar.setLayoutParams(lp);
            }
            FanqieLayoutGuard.ownHeight(bar, h.barOrigLpHeight, 0);
            FanqieLayoutGuard.resume(bar);
            zeroBarParent(h);
            h.barZeroed = true;
            h.barCollapsed = true;
            h.lastZeroAt = android.os.SystemClock.uptimeMillis();
        } catch (Throwable ignored) {
        }
    }

    /** 只包着这一条底栏的父容器（高度和底栏差不多、孩子很少）。 */
    private static ViewGroup barParentOf(Holder h) {
        try {
            if (h == null || h.bar == null) return null;
            android.view.ViewParent p = h.bar.getParent();
            if (!(p instanceof ViewGroup)) return null;
            ViewGroup par = (ViewGroup) p;
            View root = h.bar.getRootView();
            if (par == root) return null;
            int parH = par.getHeight();
            if (parH <= 0) return null;
            int limit = Math.max(h.barOrigH, 1) + dp(h.bar, 48);
            if (parH > limit) return null;
            if (par.getChildCount() > 4) return null;
            return par;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void zeroBarParent(Holder h) {
        try {
            ViewGroup par = barParentOf(h);
            if (par == null) return;
            ViewGroup.LayoutParams lp = par.getLayoutParams();
            if (lp == null) return;
            if (h.barParentRef == null || h.barParentRef.get() != par) {
                h.barParentRef = new java.lang.ref.WeakReference<ViewGroup>(par);
                h.barParentOrigLpHeight = Integer.MIN_VALUE;
                h.barParentZeroed = false;
            }
            if (lp.height == 0) {
                FanqieLayoutGuard.ownHeight(par,
                        h.barParentOrigLpHeight == Integer.MIN_VALUE
                                ? 0 : h.barParentOrigLpHeight, 0);
                FanqieLayoutGuard.resume(par);
                h.barParentZeroed = true;
                return;
            }
            if (h.barParentOrigLpHeight == Integer.MIN_VALUE) h.barParentOrigLpHeight = lp.height;
            lp.height = 0;
            par.setLayoutParams(lp);
            FanqieLayoutGuard.ownHeight(par, h.barParentOrigLpHeight, 0);
            FanqieLayoutGuard.resume(par);
            h.barParentZeroed = true;
        } catch (Throwable ignored) {
        }
    }

    /**
     * 把底栏外面那几层「纯包装容器」压成透明（0.1.55）。
     *
     * 阿里云盘 / 闲鱼这类的层级是：内容容器 → 一层整宽、只有底栏高的 FrameLayout →
     * 底栏（TabLayout / 自绘那一条）。那条底色就是这层包装容器画的。
     * 以前只摘它的背景：宿主每帧又把 ColorDrawable 写回来 → 看着一会儿有一会儿没（闪）。
     * 压 alpha 是宿主管不到的地方，一次就干净，而且不改布局、不影响里面底栏的绘制位置
     * （我们自己那层玻璃画在它上面，图标是我们自己画的，所以压了也不缺东西）。
     *
     * 只认「整宽 + 高度和底栏差不多 + 除了底栏没有别的可见孩子」的层，绝不碰内容容器。
     */
    private static void muteBarWrappers(Holder h) {
        try {
            ViewGroup bar = h == null ? null : h.bar;
            if (bar == null) return;
            View root = bar.getRootView();
            int sw = root == null ? 0 : root.getWidth();
            if (sw <= 0) return;
            int bh = Math.max(1, h.barOrigH);
            int tol = dp(bar, 18f);
            View cur = bar;
            for (int depth = 0; depth < 4; depth++) {
                ViewParent p = cur.getParent();
                if (!(p instanceof ViewGroup)) return;
                ViewGroup par = (ViewGroup) p;
                if (par == root) return;                 // 窗口根永远不碰
                Rect r = windowRectOf(par);
                boolean wrap = r.width() >= sw * 0.9f && r.height() > 0
                        && Math.abs(r.height() - bh) <= tol;
                int others = 0;
                for (int i = 0; i < par.getChildCount(); i++) {
                    View c = par.getChildAt(i);
                    if (c == null || c == cur) continue;
                    if (c.getVisibility() == View.VISIBLE) others++;
                }
                if (wrap && others == 0) {
                    if (!h.alphaSaved.containsKey(par)) {
                        h.alphaSaved.put(par, par.getAlpha());
                    }
                    if (par.getAlpha() > 0f) par.setAlpha(0f);
                    if (par.getBackground() != null) par.setBackground(null);
                } else if (wrap) {
                    // 0.1.59：高度和底栏一样，但里面还有别的可见孩子（分割线、红点浮层、
                    // 或闲鱼「消息」页那条未读提示条）。以前这里直接 return，连更上面那层
                    // 纯包装也不再看 —— 那一条底色就一直留着。现在只清这一层的背景，
                    // 不压 alpha（压了会把那个可见孩子一起弄没），然后继续往上走一层。
                    if (!h.alphaSaved.containsKey(par)) {
                        h.alphaSaved.put(par, par.getAlpha());
                    }
                    if (par.getBackground() != null) par.setBackground(null);
                } else {
                    // 一旦遇到「不是纯包装」的层就停：再往上是内容区，绝不动。
                    return;
                }
                cur = par;
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-mute-wrap", "Dock:底栏包装层处理失败 " + t);
        }
    }

    /**
     * 还原底栏父容器高度。releaseGuard=true 是拆除/还原（注销守卫）；
     * false 是点格临时还原（只挂起，rezero 时 zeroBarParent resume）。
     */
    private static void unzeroBarParent(Holder h, boolean releaseGuard) {
        try {
            if (h == null) return;
            ViewGroup par = h.barParentRef == null ? null : h.barParentRef.get();
            if (par == null) return;
            if (releaseGuard) FanqieLayoutGuard.release(par, FanqieLayoutGuard.HEIGHT);
            else FanqieLayoutGuard.suspend(par);
            ViewGroup.LayoutParams lp = par.getLayoutParams();
            if (lp != null && lp.height == 0 && h.barParentOrigLpHeight != Integer.MIN_VALUE) {
                lp.height = h.barParentOrigLpHeight;
                par.setLayoutParams(lp);
            }
            h.barParentZeroed = false;
        } catch (Throwable ignored) {
        }
    }

    /** 还原被归零的底栏高度（拆层 / 关闭 Dock 时）。 */
    private static void restoreZeroBar(Holder h) {
        try {
            if (h == null) return;
            restoreGrow(h);
            unzeroBarParent(h, true);
            if (h.bar != null) FanqieLayoutGuard.release(h.bar, FanqieLayoutGuard.HEIGHT);
            if (h.bar != null && h.barZeroed) {
                ViewGroup.LayoutParams lp = h.bar.getLayoutParams();
                if (lp != null && lp.height == 0 && h.barOrigLpHeight != Integer.MIN_VALUE) {
                    lp.height = h.barOrigLpHeight;
                    h.bar.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
        if (h != null) {
            h.barZeroed = false;
            h.barCollapsed = false;
            h.barZeroTop = Integer.MIN_VALUE;
            h.barZeroBottom = Integer.MIN_VALUE;
        }
    }

    /** 这一块是不是"纯底栏"（只装那排格子，没有页面主体）。 */
    public static boolean looksLikePureBar(ViewGroup bar) {
        try {
            View root = bar.getRootView();
            int sh = root == null ? 0 : root.getHeight();
            int bh = bar.getHeight();
            if (bh <= 0) return false;
            if (sh > 0 && bh > sh * 0.32f) return false;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View c = bar.getChildAt(i);
                if (c == null) continue;
                if (!childFitsBar(c, bh, sh)) return false;
                if (c instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) c;
                    for (int j = 0; j < g.getChildCount(); j++) {
                        if (!childFitsBar(g.getChildAt(j), bh, sh)) return false;
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean childFitsBar(View c, int bh, int sh) {
        if (c == null) return true;
        if (c instanceof android.view.SurfaceView || c instanceof android.view.TextureView) return false;
        if (scrollable(c)) return false;
        int hh = c.getHeight();
        if (hh > bh * 1.5f) return false;
        if (sh > 0 && hh > sh * 0.3f) return false;
        return true;
    }

    /**
     * 内容铺到屏幕最底：把贴着底部的滚动容器的下内边距 / 裁剪放开。
     *
     * 这几家的列表普遍带「paddingBottom = 底栏高度 + clipToPadding = true」，
     * 只把底栏让位、不改这个，最后一条内容还是停在原位，底下照样是空的。
     */
    private static void bleedContent(Holder h) {
        if (h == null || h.bar == null) return;
        // 全树遍历 + 改列表 padding 会让宿主重新测量一次。每 200ms 一轮、
        // 每轮都跑，页面就一直重排 —— 拼多多「点我领券」闪就是这么来的。
        // 现在按时间节流：两秒最多动一次，同一棵树动够了就不再动。
        long now = SystemClock.uptimeMillis();
        if (now - h.lastBleedAt < 2000) return;
        h.lastBleedAt = now;
        try {
            View root = h.bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            int[] loc = new int[2];
            h.bar.getLocationInWindow(loc);
            int bandTop = loc[1] - Math.max(1, h.barOrigH);
            int sw = root.getWidth();
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 1500;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v == h.shield) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (scrollable(v) && !FanqieChrome.insideVerticalScroll(v)) {
                    Rect r = windowRectOf(v);
                    boolean reachesBottom = r.height() > 0 && r.bottom >= bandTop - dp(v, 24);
                    boolean wide = r.width() >= sw * 0.7f;
                    if (reachesBottom && wide) {
                        boolean clipPad = v instanceof ViewGroup
                                && ((ViewGroup) v).getClipToPadding();
                        if (!h.padSaved.containsKey(v)) {
                            h.padSaved.put(v, new int[]{v.getPaddingBottom(),
                                    clipPad ? 1 : 0});
                        }
                        FanqieLayoutGuard.ownPaddingBottom(v, h.padSaved.get(v)[0], 0);
                        if (v.getPaddingBottom() != 0) {
                            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                                    v.getPaddingRight(), 0);
                        }
                        if (clipPad) FanqieChrome.relaxClipToPaddingBottom((ViewGroup) v);
                        // 只动这个列表自己，绝不动它的祖先容器。
                        //
                        // 上一版在这一段顺手把上面四层容器的 clipChildren / clipToPadding
                        // 放开了 —— 结果列表滚出自己边界时不裁剪，卡片直接画到页面顶部
                        // 那排控件上面（用户报的「小红书首页、拼多多商品卡翻着翻着盖住
                        // 最顶部的控件」就是这条）。列表要铺到底栏下面，只需要它自己
                        // clipToPadding = false + paddingBottom 归零，祖先那几层完全不用碰。
                    }
                }
                // 不钻进滚动容器：嵌套内层列表和顶部连成一体，不动它。
                if (v instanceof ViewGroup
                        && !FanqieChrome.isVerticalScroll(v)) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-bleed", "Dock:内容铺底出错 " + t);
        }
    }

    /** 拆 Dock / 关掉开关时把底栏高度和内容内边距还原。 */
    private static void restoreBand(Holder h) {
        if (h == null) return;
        try {
            if (h.bar != null) {
                FanqieLayoutGuard.release(h.bar, FanqieLayoutGuard.TOP_MARGIN | FanqieLayoutGuard.HEIGHT);
            }
            if (h.barCollapsed && h.bar != null) {
                ViewGroup.LayoutParams lp = h.bar.getLayoutParams();
                if (h.barNegativeMargin && lp instanceof ViewGroup.MarginLayoutParams
                        && h.barOrigTopMargin != Integer.MIN_VALUE) {
                    ((ViewGroup.MarginLayoutParams) lp).topMargin = h.barOrigTopMargin;
                    h.bar.setLayoutParams(lp);
                } else if (h.barOrigLpHeight != Integer.MIN_VALUE && lp != null && lp.height == 0) {
                    lp.height = h.barOrigLpHeight;
                    h.bar.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
        h.barCollapsed = false;
        h.barNegativeMargin = false;
        h.barOrigTopMargin = Integer.MIN_VALUE;
        try {
            for (java.util.Map.Entry<View, int[]> e : h.padSaved.entrySet()) {
                View v = e.getKey();
                int[] val = e.getValue();
                FanqieLayoutGuard.release(v, FanqieLayoutGuard.PADDING_BOTTOM);
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), val[0]);
                if (v instanceof ViewGroup) { ((ViewGroup) v).setClipToPadding(val[1] == 1); FanqieChrome.clearTopClipBounds(v); }
            }
        } catch (Throwable ignored) {
        }
        h.padSaved.clear();
        try {
            for (java.util.Map.Entry<View, int[]> e : h.marginSaved.entrySet()) {
                View v = e.getKey();
                int[] val = e.getValue();
                FanqieLayoutGuard.release(v, FanqieLayoutGuard.BOTTOM_MARGIN);
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = val[0];
                    ((ViewGroup.MarginLayoutParams) lp).topMargin = val[1];
                    v.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
        h.marginSaved.clear();
        h.contentPulled = false;
        try {
            for (java.util.Map.Entry<ViewGroup, int[]> e : h.clipSaved.entrySet()) {
                ViewGroup g = e.getKey();
                int[] val = e.getValue();
                g.setClipChildren(val[0] == 1);
                g.setClipToPadding(val[1] == 1);
            }
        } catch (Throwable ignored) {
        }
        h.clipSaved.clear();
        try {
            for (java.util.Map.Entry<View, Float> e : h.alphaSaved.entrySet()) {
                View v = e.getKey();
                Float a = e.getValue();
                if (v != null && a != null && v.isAttachedToWindow()) v.setAlpha(a);
            }
        } catch (Throwable ignored) {
        }
        h.alphaSaved.clear();
    }

    private static void wipeBand(View root, Holder h, Rect band) {
        if (root == null || h == null || band == null || band.height() <= 0) return;
        // 一条保险：这一带要是比屏幕的三分之一还高，那就不是"底栏这一条"，一律不动。
        int rootH = root.getHeight();
        if (rootH > 0 && band.height() > rootH * 0.33f) return;
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 1200;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == h.shield) continue;
                if (h.layer != null && v == h.layer.view()) continue;  // 整棵子树都是我们的
                if (v == h.bar) {
                    // 底栏本身继续走原来的 alpha 遮罩，子节点不用再单独压。
                    FanqieSelfMask.mask(v);
                    continue;
                }
                if (v instanceof android.view.SurfaceView
                        || v instanceof android.view.TextureView) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                Rect r = windowRectOf(v);
                boolean inside = r.width() > 0 && r.height() > 0
                        && r.top >= band.top - dp(v, 3)
                        && r.bottom <= band.bottom + dp(v, 6);
                boolean wide = r.width() >= band.width() * 0.6f;
                if (inside && wide && !scrollable(v) && !looksLikeContentWidget(v)
                        && FanqieSelfMask.effectiveAlpha(v) > 0.02f) {
                    if (v.getBackground() != null || v.getForeground() != null) {
                        // 有底色的：只摘底色，露出页面真实内容。
                        // 以前这一律 alpha → 0，压掉的是「装着内容的那一层」，
                        // 底色反而留在更下面，就成了「图标文字没了、底色还在」。
                        maskBgOnly(v, h, "底栏整条 " + v.getClass().getSimpleName()
                                + " " + v.getWidth() + "x" + v.getHeight());
                    } else if (v.getClass() != View.class && !v.isClickable()
                            && !(v instanceof TextView) && !(v instanceof ImageView)) {
                        // 没有底色、自己会画的装饰层（自绘遮罩 / 渐变）：这层才压 alpha。
                        maskOnce(v, h, "底栏整条 " + v.getClass().getSimpleName()
                                + " " + v.getWidth() + "x" + v.getHeight());
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-wipe", "底栏整条压暗出错 " + t);
        }
    }

    /**
     * 玻璃胶囊下沿 → 屏幕最底那一条上的宿主纯色条 —— 0.1.46 新增。
     *
     * 用户四张截图（小红书 / 闲鱼 / 番茄 / 阿里云盘）红框圈的都是同一个位置：
     * 底栏本身早清干净了，可胶囊底边往下还露一条宿主自己的颜色。日志里那一条常常是
     * 「底部整宽底色 View 1280x3」「FrameLayout 1280x16」这种极薄的占位层，
     * 也有的是原生导航栏渐变遮罩 —— 它们全都比底栏矮、比底栏靠下，
     * 以前的清扫（按底栏这一条算）要么漏掉、要么把它当成「页面内容」放过去了。
     *
     * 只认三样：整宽（≥0.6 屏宽）、很薄（≤0.18 屏高）、自己是叶子且带底色。
     * 叶子层里不可能装着内容，压掉最多少一层装饰；带点击的、能滚的、视频的一概不碰。
     */
    public static void nukeBottomStrip(ViewGroup root, ViewGroup bar, Holder h, int sw, int sh) {
        if (root == null || h == null || sw <= 0 || sh <= 0) return;
        int top = (int) (sh * 0.84f);
        try {
            if (bar != null) {
                Rect br = windowRectOf(bar);
                if (br.height() > 0) top = Math.min(top, br.top + br.height() / 2);
            }
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 900;
            int hits = 0;
            while (!q.isEmpty() && budget-- > 0 && hits < 6) {
                View v = q.poll();
                if (v == null || v == root || v == bar || v == h.shield) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (inside(bar, v)) continue;                 // 底栏自己的子树不动
                if (v.getVisibility() != View.VISIBLE) continue;
                if (v instanceof android.view.SurfaceView
                        || v instanceof android.view.TextureView) continue;
                if (v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 0) {
                    Rect vr = windowRectOf(v);
                    if (vr.height() > 0 && vr.bottom < top) continue;
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                    continue;
                }
                if (v.getBackground() == null && v.getForeground() == null) continue;
                if (FanqieSelfMask.backgroundCleared(v) || FanqieSelfMask.masked(v)) continue;
                if (FanqieSelfMask.effectiveAlpha(v) <= 0.02f) continue;
                if (v.isClickable() || scrollable(v) || hasVideoSurface(v, 1)) continue;
                if (v instanceof android.widget.TextView || v instanceof android.widget.ImageView) continue;
                Rect r = windowRectOf(v);
                if (r.width() <= 0 || r.height() <= 0) continue;
                if (r.width() < sw * 0.6f) continue;
                if (r.height() > sh * 0.18f) continue;
                if (r.top < top || r.bottom > sh + dp(v, 8)) continue;
                maskBgOnly(v, h, "胶囊下沿那条底色 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height());
                hits++;
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-bottom-strip", "胶囊下沿清扫出错 " + t);
        }
    }

    /**
     * 和底栏「同一个矩形」的兄弟层 —— 那条去不掉的底色绝大多数就在这一层上。
     *
     * 判据只有几何：跟底栏的左右几乎同宽、上下沿差不了几个 dp、不是底栏本身、
     * 不是底栏的父子、不是滚动内容、不是视频。认错最多是少一条底色，伤不到内容。
     *
     * 摘掉背景之后宿主如果每帧刷回来，SelfMask 会把它改压 alpha（不闪），所以
     * 小红书 / 拼多多那两种"一边刷一边闪"的循环也一起收掉了。
     */
    /**
     * 底栏这一带里「专门画底色的一条」—— 0.1.45 新增。
     *
     * 日志现场（三家都是同一个形状，改了十几版一直没碰到它）：
     *   小红书  View 1280x211@2561,2772  bg=ColorDrawable  子=0
     *   闲鱼    View 1280x163@2609,2772  bg=ColorDrawable  子=0
     *   贴吧    View 1280x141@2631,2772  bg=ColorDrawable  子=0
     * 它们和底栏同框、却没有子 View、也不是底栏的父子 —— 就是宿主单独拉的一条纯色条，
     * 盖在已经铺到底栏下面的内容上面。以前只有 wipeBand 认这种层，可 wipeBand 在
     * 「内容已经铺到底栏下面」时是整段跳过的，所以这条永远留着。
     *
     * 这里只认「叶子层」（childCount == 0）：不可能装着内容，压掉不会误伤。
     */
    /**
     * 底栏那一条的**硬扫**（0.1.49）。
     *
     * 用户连着好多版在报同一件事：闲鱼 / 番茄小说 / 小红书 / 阿里云盘 底下那条底色
     * 一直去不掉。日志里这几家是同一个形状 —— 和底栏同框的一层兄弟节点：
     *   Dock:底栏带层 View 1280x211@2561,2772 bg=ColorDrawable 原始alpha=1.0 子=0
     * 它没有子 View、自己带一个 ColorDrawable、宽度整屏、上下沿和底栏对齐。
     * 以前的清扫会因为它挂在列表 / 分页里、或者类名像内容控件而整段跳过。
     *
     * 这一条只按几何认，三种处理：
     *   · 和底栏同框的纯色叶子（不带内容）→ 摘背景，宿主刷回来就改压 alpha（不闪）；
     *   · 底栏这一带里的普通叶子 → 只摘背景，不动 alpha；
     *   · 容器 → 只摘背景，子 View 一个不碰（内容还在）。
     * 视频 / 滚动容器 / 图片文字一律不压 alpha，最多摘背景。
     */
    /**
     * 列表的「到底了 / 加载更多」页脚。
     *
     * 0.1.60：闲鱼消息页的 PowerDefaultLoadMoreFooter 是个 1280x325 的页脚，
     * 宽度和位置都落在底栏那一条里，于是被 killBandHard 当成「底栏容器」摘了底色。
     * 摘完露出的是列表白底，看起来一模一样 —— 白摘一趟，还顺手把「到底了」提示弄没了。
     * 这里按类名把它整棵子树排除掉。
     */
    private static boolean isFooterLike(View v) {
        if (v == null) return false;
        String n = v.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
        return n.contains("loadmore") || n.contains("footer") || n.contains("nomore");
    }

    private static void killBandHard(Holder h, Rect band, int sw, int sh) {
        if (h == null || h.bar == null || band == null) return;
        if (band.height() <= 0 || sw <= 0 || sh <= 0) return;
        ViewGroup bar = h.bar;
        String pkg = pkgOfView(bar);
        // 0.1.86：拼多多整条清扫停用（照 LiquidTab：它一点清扫都不做，所以不闪、也不掉色）。
        if (new FanqieAdapter().policy().skipBandSweeps()) return;
        if (!Hosts.bandHardClear(pkg)) return;
        View root = bar.getRootView();
        if (!(root instanceof ViewGroup)) return;
        // 拼多多那一页每轮都在重建实例：扫太勤 = 一直闪，三 tick（约 600ms）一次就够。
        if (h.tick % Hosts.bandSweepTickMod(pkg) != 0) return;
        final int tol = dp(bar, 16);
        final int maxH = Math.max((int) (band.height() * 2.6f), dp(bar, 140f));
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add((ViewGroup) root);
        int budget = 3000;
        try {
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                if (v != bar && inside(v, bar)) continue;   // 底栏子树单独处理
                if (v != bar && isFooterLike(v)) continue;  // 列表页脚不是底栏容器
                // 0.1.84：RN 节点一律不碰。日志里这一刀每 600ms 摘一次 YogaLayoutV8，
                // 宿主下一帧把样式套回来 → 整块重绘 → 用户看到的就是一直在闪。
                if (FanqieSelfMask.rnLike(v)) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (v instanceof android.view.SurfaceView
                        || v instanceof android.view.TextureView) continue;
                Rect r = windowRectOf(v);
                if (r.width() <= 0 || r.height() <= 0) continue;
                boolean onBand = r.width() >= sw * 0.55f
                        && r.bottom >= band.bottom - tol
                        && r.top <= band.bottom
                        && r.height() <= maxH;
                if (v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 0) {
                    if (onBand && v != bar) {
                        if (v.getBackground() != null || v.getForeground() != null) {
                            if (!FanqieSelfMask.backgroundCleared(v)) {
                                maskBgOnly(v, h, "底栏硬扫·容器 " + v.getClass().getSimpleName()
                                        + " " + r.width() + "x" + r.height(), true);
                            }
                        }
                    }
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                    continue;
                }
                if (!onBand) continue;
                if (scrollable(v) || hasVideoSurface(v, 2)) continue;
                boolean hasPaint = v.getBackground() != null || v.getForeground() != null;
                if (!hasPaint) continue;
                // 已经处理过、宿主又刷回来了：这一层在逐帧刷底色，改压 alpha 才不闪。
                if (FanqieSelfMask.backgroundCleared(v) || FanqieSelfMask.masked(v)) {
                    if (FanqieSelfMask.masked(v)) continue;
                    boolean deco = decorativeBandLeaf(v);
                    if (deco) {
                        FanqieSelfMask.clearBackground(v);
                        FanqieSelfMask.mask(v);
                        Glass.warnOnce("dock-hard-" + v.getClass().getName(),
                                "Dock:底栏硬扫·刷回底色改压透明 " + v.getClass().getSimpleName()
                                        + " " + r.width() + "x" + r.height());
                    } else {
                        // 有内容的一层：只再摘一次背景，绝不压 alpha。
                        maskBgOnly(v, h, "底栏硬扫·再摘 " + v.getClass().getSimpleName(), true);
                    }
                    continue;
                }
                maskBgOnly(v, h, "底栏硬扫 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height(), true);
                // 和底栏同框的纯装饰层：光摘背景不够（有些宿主每帧 new 一个 Drawable 塞回来），
                // 直接把 alpha 压掉，一劳永逸。
                if (decorativeBandLeaf(v)) {
                    Rect br = windowRectOf(bar);
                    boolean twin = Math.abs(r.top - br.top) <= tol
                            && Math.abs(r.bottom - br.bottom) <= tol;
                    if (twin) {
                        FanqieSelfMask.mask(v);
                        Glass.warnOnce("dock-hard-twin-" + v.getClass().getName(),
                                "Dock:底栏硬扫·同框层压透明 " + v.getClass().getSimpleName()
                                        + " " + r.width() + "x" + r.height());
                    }
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-hard", "Dock:底栏硬扫出错 " + t);
        }
    }

    /**
     * 这一层是「专门画底色的叶子」：没有子 View、不是图片 / 文字 / 按钮、自己是纯色底。
     * 只有这种层才允许直接压 alpha（压掉最多少一条色带，不会带走内容）。
     */
    private static boolean decorativeBandLeaf(View v) {
        if (v == null) return false;
        if (v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 0) return false;
        if (v instanceof android.widget.ImageView) return false;
        if (v instanceof android.widget.TextView) return false;
        if (v instanceof android.widget.Button || v instanceof android.widget.EditText) return false;
        if (v.isClickable() || v.isLongClickable()) return false;
        if (scrollable(v) || hasVideoSurface(v, 1)) return false;
        android.graphics.drawable.Drawable d = v.getBackground();
        return d instanceof android.graphics.drawable.ColorDrawable;
    }

    private static void killBandLeaves(ViewGroup root, Holder h, Rect band) {
        if (root == null || h == null || band == null || band.height() <= 0) return;
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 900;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == h.bar || v == h.shield) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    if (g.getChildCount() == 0) {
                        // 空容器也算画底的（ClipDrawable 那种），照下面同一套判据走。
                    } else {
                        Rect vr = windowRectOf(v);
                        if (vr.height() > 0 && vr.bottom <= band.top - dp(v, 10)) continue;
                        for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                        continue;
                    }
                }
                if (v instanceof android.view.SurfaceView
                        || v instanceof android.view.TextureView) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (v.getBackground() == null && v.getForeground() == null) continue;
                if (FanqieSelfMask.backgroundCleared(v) || FanqieSelfMask.masked(v)) continue;
                Rect r = windowRectOf(v);
                if (r.width() <= 0 || r.height() <= 0) continue;
                if (r.top < band.top - dp(v, 6)) continue;
                if (r.bottom > band.bottom + dp(v, 10)) continue;
                if (r.width() < band.width() * 0.55f) continue;
                if (scrollable(v) || hasVideoSurface(v, 2)) continue;
                maskBgOnly(v, h, "底栏带里那条纯色 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height());
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-band-leaves", "底栏带纯色清扫出错 " + t);
        }
    }

    private static void maskBarTwins(ViewGroup root, ViewGroup bar, Holder h, int sw) {
        if (root == null || bar == null || h == null) return;
        Rect br = windowRectOf(bar);
        if (br.width() <= 0 || br.height() <= 0) return;
        int tolW = (int) (sw * 0.06f);
        int tolH = (int) dp(bar, 14f);
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 1200;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == root || v == bar) continue;
            if (v == h.shield) continue;
            try {
                if (h.layer != null && v == h.layer.view()) continue;
            } catch (Throwable ignored) {
            }
            if (v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v.getBackground() == null && v.getForeground() == null) continue;
            if (FanqieSelfMask.backgroundCleared(v)) continue;
            if (FanqieSelfMask.masked(v)) continue;
            if (scrollable(v) || hasVideoSurface(v, 2)) continue;
            boolean rel = inside(v, bar) || inside(bar, v);
            Rect r = windowRectOf(v);
            boolean same = !rel
                    && r.width() > 0 && r.height() > 0
                    && Math.abs(r.width() - br.width()) <= tolW
                    && Math.abs(r.top - br.top) <= tolH
                    && Math.abs(r.bottom - br.bottom) <= tolH;
            if (same) {
                maskBgOnly(v, h, "底栏同框底层 " + v.getClass().getSimpleName()
                        + " " + r.width() + "x" + r.height());
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && vr.bottom <= br.top - tolH) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    /** 包住底栏、而且高度就是底部那一条的容器（一般是底栏外层），它自己带底色就压掉它。 */
    public static void maskStripAncestors(Holder h, Rect band, int sw, int sh) {
        View cur = h.bar;
        // 往上找 6 层：国内这几个 App 的底栏外面常套两层容器（一层管阴影、一层管背景），
        // 只找 4 层的话最外面那层底色会留下来，看着就是「原生底栏还在」。
        for (int depth = 0; depth < 10; depth++) {
            ViewParent p = cur.getParent();
            if (!(p instanceof ViewGroup)) return;
            cur = (View) p;
            if (cur == h.layer.view() || cur == h.shield) return;
            if (cur.getParent() == null) return;
            Rect r = windowRectOf(cur);
            if (r.width() <= 0 || r.height() <= 0) continue;
            // 这几家的底栏外层常带一点上下留白（高度比原生底栏高一截），
            // 以前卡死「高度 <= 底栏高度」，那层就被漏掉了 —— 底栏看着就是不透明。
            boolean strip = r.width() >= sw * 0.85f
                    && r.height() <= band.height() * 2.2f
                    && r.bottom >= band.bottom - dp(cur, 16)
                    && r.top >= band.top - band.height();
            if (!strip || cur.getBackground() == null) continue;
            if (looksLikeContentWidget(cur)) continue;
            if (FanqieSelfMask.effectiveAlpha(cur) <= 0.01f) continue;
            maskBgOnly(cur, h, "底栏容器 " + cur.getClass().getSimpleName());
        }
    }

    /**
     * 照参照实现的做法，把底栏外侧那几层「外壳 chrome」的底色压掉（0.1.73）。
     *
     * 参照实现（LiquidTab 的 DouyinAdapter.suppressNativeBottomChrome）就十来行，但够用，
     * 而且不靠几何猜：
     *
     * <pre>
     *   navigation.background = null
     *   rowShell = navigation.parent     → background = null，同宽兄弟 alpha = 0
     *   chrome   = rowShell.parent       → background = null，盖住底栏的兄弟 alpha = 0
     *   chrome.parent                    → background = null
     * </pre>
     *
     * 用户那句「评论区的评论框并不是抬高，而是压掉了背景」走的就是这条路：
     * 评论输入框待的那条 bar 属于外壳这一层，把底色压掉，玻璃就能透出来，
     * 位置一个像素都不用动。
     *
     * 我们以前按几何扫（整宽 + 贴底 + 带底色），参数调一次修好一家坏一家，
     * 还经常漏掉最外面那层。这条结构化路径固定往上走，每层都清。
     *
     * 安全闸必须留着（参照实现只服务抖音，我们要覆盖十几家）：
     * 整页高度的容器、content、decorView、我们自己的层，一律不碰 ——
     * 真把整页底色扒掉就是露黑，比留一条色带糟得多。
     */
    private static void suppressChromeStructural(Holder h) {
        if (h == null ) return;
        final ViewGroup navigation = h.bar;
        if (navigation == null) return;
        final View decor = navigation.getRootView();
        final int sh = decor == null ? 0 : decor.getHeight();
        final int nw = navigation.getWidth();
        if (sh <= 0 || nw <= 0) return;
        final View content = h.content;
        final View ourLayer = h.layer == null ? null : h.layer.view();

        View cur = navigation;
        for (int depth = 0; depth < 4; depth++) {
            ViewParent p = cur.getParent();
            if (!(p instanceof ViewGroup)) return;
            ViewGroup shell = (ViewGroup) p;
            if (shell == decor || shell == content || shell == ourLayer || shell == h.shield) return;
            try {
                if (shell.getId() == android.R.id.content) return;
            } catch (Throwable ignored) {
            }
            Rect r = windowRectOf(shell);
            if (r.height() <= 0 || r.height() > sh * 0.45f) return;
            String name = shell.getClass().getSimpleName();
            if (shell.getBackground() != null && !looksLikeContentWidget(shell)) {
                maskBgOnly(shell, h, "底栏外壳第" + (depth + 1) + "层 " + name);
            }
            // 同一层里和底栏同宽的兄弟：底栏的装饰条 / 底色板，压 alpha。
            for (int i = 0; i < shell.getChildCount(); i++) {
                View child;
                try {
                    child = shell.getChildAt(i);
                } catch (Throwable ignored) {
                    continue;
                }
                if (child == null || child == cur || child == navigation) continue;
                if (child.getWidth() <= 0 || child.getHeight() <= 0) continue;
                if (child.getWidth() < nw * 0.8f) continue;
                if (child.getHeight() > sh * 0.45f) continue;
                maskOnce(child, h, "底栏外壳同宽装饰 " + child.getClass().getSimpleName());
            }
            cur = shell;
        }
    }

    /** 这个 View 是不是在列表 / 分页这类会滚动的容器里（那种属于页面内容，不能压）。 */
    private static boolean insideScrolling(View v) {
        View cur = v;
        int guard = 0;
        while (cur != null && guard++ < 16) {
            String cn = cur.getClass().getName().toLowerCase(Locale.ROOT);
            if (cn.contains("recyclerview") || cn.contains("scrollview")
                    || cn.contains("viewpager") || cn.contains("listview")
                    || cn.contains("gridview") || cn.contains("nestedscroll")) {
                return true;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    /**
     * 内容卡片：高过 Dock（72dp）、子树带文字/图标/可点项，且不是
     * 底栏本身/底栏祖先/底栏子树。底栏外壳装着 tab 子项但高度只有
     * 底栏量级、且是底栏祖先，不在此列，照常清底色。
     * （2026-12-18 补遗漏：得物/快手同口径推广到本家，几何清扫
     * 摘卡片背景同病预防。）
     */
    private static boolean isContentCard(View v, Holder h) {
        try {
            if (!(v instanceof ViewGroup) || v.getHeight() <= dp(v, 72f)) {
                return false;
            }
            if (h != null && (v == h.bar || v == h.blur)) return false;
            if (h != null && h.bar != null) {
                if (inside(v, h.bar)) return false;
                android.view.ViewParent p = h.bar.getParent();
                while (p instanceof View) {
                    if (p == v) return false;
                    p = ((View) p).getParent();
                }
            }
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(v);
            int budget = 160;
            while (!q.isEmpty() && budget-- > 0) {
                View c = q.poll();
                if (c != v && (c instanceof TextView
                        || c instanceof ImageView || c.isClickable())) {
                    return true;
                }
                if (c instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) c;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        q.add(g.getChildAt(i));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 容器只摘底色，不动 alpha、不动子 View（底栏外层、导航栏那条占位层用这个）。 */
    private static void maskBgOnly(View v, Holder h, String why) {
        maskBgOnly(v, h, why, false);
    }

    /**
     * @param allowContentWidget 允许对「类名像内容控件」的层动手。
     *        只有底栏那一条的几何清扫会开它（小红书 / 闲鱼 / 快手的底色容器常常就叫
     *        xxxListContainer / xxxRefreshLayout，按名字过滤就永远摘不到）。
     */
    private static void maskBgOnly(View v, Holder h, String why, boolean allowContentWidget) {
        if (v == null) return;
        // 0.2.1：这一家只许动底栏自己那一支（抖音）—— 页面树的节点一个都不碰。
        // 放在最前面，是因为调用点有十来处，逐处加必漏。
        if (ownBarOnly(h) && !inOwnBar(v, h)) return;
        // 最后一道闸：不管从哪条清扫路径进来的，内容控件（进度条 / 播放器 / 列表 /
        // 加载页脚 / 下拉刷新 …）都不许摘底色。放在这里是因为调用点有好几处，
        // 逐处加容易漏 —— 日志里快手进度条、淘宝页脚被误伤就是这么漏出去的。
        if (!allowContentWidget && looksLikeContentWidget(v)) return;
        // 内容卡片不摘背景（得物/快手同口径，2026-12-18 补）。
        if (isContentCard(v, h)) return;
        // 子树里有视频表面的一律不碰：摘它的底色 / 前景等于把视频层扒掉，
        // 快手「精选」整页发黑就是这么来的（日志里那条「底栏底色摘掉 ImageSwitchView」）。
        if (hasVideoSurface(v, 2)) return;
        // 0.1.52（用户报「百度贴吧偶尔会隐藏状态栏」）：顶部那一条谁都不许碰。
        //
        // 贴吧的状态栏是宿主自己画在页面里的（沉浸式），我们清扫底栏时如果顺着
        // 祖先链 / 同框层摸到「整宽 + 有底色」的顶部容器，一压就是「状态栏没了」。
        // 这一道闸放在最底层：不管从哪条清扫路径进来，只要这一层顶在屏幕最上面
        // （bottom 落在屏高 12% 以内），一律不摘背景、不压 alpha。
        try {
            View rf = v.getRootView();
            int shTip = rf == null ? 0 : rf.getHeight();
            if (shTip > 0) {
                Rect rt = windowRectOf(v);
                if (rt.height() > 0 && rt.bottom <= shTip * 0.12f) return;
            }
        } catch (Throwable ignored) {
        }
        boolean fresh = !FanqieSelfMask.backgroundCleared(v);
        if (fresh) Glass.log("Dock:底栏底色摘掉 " + why);
        com.hoverbar.app.Evidence.ok("去底色", 0L, "hook:bgClear", why);
        FanqieSelfMask.clearBackground(v);
        if (fresh && h != null && v != h.bar && v != h.blur
                && !h.bgCleared.contains(v) && h.bgCleared.size() < 80) {
            h.bgCleared.add(v);
        }
    }

    /** 这一层自己就是可滚动的容器（列表 / 分页 / 滚动视图）：绝对不能压。 */
    private static boolean scrollable(View v) {
        if (v == null) return false;
        String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
        return cn.contains("recyclerview") || cn.contains("scrollview")
                || cn.contains("viewpager") || cn.contains("listview")
                || cn.contains("gridview") || cn.contains("nestedscroll");
    }

    /** 这一层自己画出来是"半透明"的（纯色但 alpha 不满，或者渐变 / 形状 / 模糊这类）。 */
    private static boolean translucent(View v) {
        try {
            android.graphics.drawable.Drawable d = v.getBackground();
            if (d == null) d = v.getForeground();
            if (d == null) return false;
            if (d instanceof android.graphics.drawable.ColorDrawable) {
                int c = ((android.graphics.drawable.ColorDrawable) d).getColor();
                int a = android.graphics.Color.alpha(c);
                return a > 0 && a < 250;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 底栏 / 导航栏那一条上的层：有底色就只摘底色，没有底色才压 alpha。
     *
     * 用户那句很直接：「你既然能加一层毛玻璃，为什么不能直接移除底色」。
     * 摘掉背景 / 前景 drawable 之后露出的是页面真实内容；压 alpha 也能露出来，
     * 但会把这层自己的东西（文字、图标、自绘）一起抹掉 —— 之前「文字图标没了、
     * 底色还在」就是压错了层，真正画那条底色的层一个都没摘。
     */
    private static void clearBandLayer(View v, Holder h, String why) {
        if (v == null) return;
        // 内容控件（视频进度条 / 播放器 / 列表 / 加载页脚 / 下拉刷新 …）一个都不许压。
        //
        // 日志里这两行就是踩的这条：
        //   · 「底栏伴生层压掉 铺底导航栏底色 NasaFeaturedSeekBar 1280x328」
        //     —— 快手精选的视频进度条被当成装饰层压成 alpha 0，视频页整片发黑；
        //   · 「底栏底色摘掉 铺底导航栏容器 TBDefaultLoadMoreFooter 1280x325」
        //     —— 淘宝列表的「加载更多」页脚被当底栏容器摘了底色，购物车底部就空了。
        // 这些层按几何看确实"整屏宽 + 贴着屏幕底"，但它们属于页面内容。
        if (looksLikeContentWidget(v)) return;
        boolean hasPaint = v.getBackground() != null || v.getForeground() != null;
        if (hasPaint) maskBgOnly(v, h, why);
        else maskOnce(v, h, why);
    }

    /**
     * 按类名认「这是页面内容 / 播放器的一部分」。
     *
     * 不认宿主专有类名（那些版本一换就变），只认安卓体系和通用语义里那些：
     * 进度条、播放器、视频表面、列表、滚动、输入、加载页脚、下拉刷新、占位。
     */
    private static boolean looksLikeContentWidget(View v) {
        if (v == null) return true;
        String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
        // 0.1.47：「indicator」以前一律当成内容控件跳过，可贴吧底栏那一格叫
        // MainTabBottomOptIndicator —— 于是中间那颗原生＋（以及它的底板）每一轮都被
        // 这一条挡在门外，日志里永远看不到「中间那块底板已去掉」。
        // 现在只有「视频 / 播放器 / 进度」这一类 indicator 才算内容，tab 指示器不算。
        boolean indicator = cn.contains("indicator")
                && (cn.contains("video") || cn.contains("player")
                || cn.contains("progress") || cn.contains("seek")
                || cn.contains("loading") || cn.contains("scroll"));
        return cn.contains("seekbar") || cn.contains("progress") || cn.contains("slider")
                || cn.contains("video") || cn.contains("player") || cn.contains("surface")
                || cn.contains("textureview") || cn.contains("webview")
                || cn.contains("recycler") || cn.contains("listview")
                || cn.contains("gridview") || cn.contains("viewpager")
                || cn.contains("loadmore") || cn.contains("empty")
                || cn.contains("refresh") || cn.contains("skeleton")
                || cn.contains("placeholder") || indicator;
    }

    /**
     * 这一家的页面树是不是「一个节点都不许碰」（0.2.1）。
     *
     * 抖音：用户从 0.1.52 起的要求就是「只替换 dock，其余全交官方」。
     * 它的播放器 / 列表 / 浮层和底栏那一带共用节点，我们任何一次清扫都有概率把画面扒掉。
     */
    private static boolean ownBarOnly(Holder h) {
        if (h == null || h.bar == null) return false;
        try {
            return Hosts.onlyOwnBar(pkgOfView(h.bar));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 目标是不是底栏自己那一支（底栏本身，或者底栏里面的格子）。 */
    private static boolean inOwnBar(View v, Holder h) {
        if (v == null) return false;
        if (h == null || h.bar == null) return false;
        if (v == h.bar) return true;
        try {
            ViewParent p = v.getParent();
            int guard = 0;
            while (p instanceof View && guard++ < 12) {
                if (p == h.bar) return true;
                p = ((View) p).getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void maskOnce(View v, Holder h, String why) {
        if (v == null) return;
        // 0.2.1：这一家只许动底栏自己那一支（抖音）。
        if (ownBarOnly(h) && !inOwnBar(v, h)) return;
        if (looksLikeContentWidget(v)) return;
        if (isContentCard(v, h)) return;
        if (hasVideoSurface(v, 2)) return;
        boolean fresh = !FanqieSelfMask.masked(v);
        if (fresh) Glass.log("Dock:底栏伴生层压掉 " + why);
        FanqieSelfMask.mask(v);
        if (fresh && h != null && v != h.bar && v != h.blur
                && !h.bandMasked.contains(v) && h.bandMasked.size() < 80) {
            h.bandMasked.add(v);
        }
    }

    public static void sweepBand(ViewGroup root, ViewGroup bar, Rect band, Holder h, int sw) {
        if (root == null) return;
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 800;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (h != null) {
                if (v == h.shield) continue;
                try {
                    if (h.layer != null && v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
            }
            // 底栏自己那一支只管往下走，不压。
            // （上一版这里是 `continue`，于是传进来的祖先根一进来就被跳过、孩子从没入过队，
            //   整段清扫其实一直是空转 —— 频道页那块灰就是这么留下来的。）
            boolean inBarBranch = inside(v, bar);
            if (!inBarBranch) {
                boolean leaf = !(v instanceof ViewGroup) || ((ViewGroup) v).getChildCount() == 0;
                String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                boolean hint = cn.contains("blur") || cn.contains("mask") || cn.contains("shadow")
                        || cn.contains("scrim") || cn.contains("gradient") || cn.contains("tabbar")
                        || cn.contains("bottomview") || cn.contains("bottombar")
                        || cn.contains("systembar") || cn.contains("navbar");
                // 裸底色层：没有子 View、不可点、不是文字/图标/按钮，
                // 而且不在列表 / 分页里（那属于页面内容，压掉就是一块内容凭空消失）。
                boolean plain = leaf && !v.isClickable()
                        && !(v instanceof EditText) && !(v instanceof TextView)
                        && !(v instanceof ImageView) && !(v instanceof android.widget.Button)
                        && !insideScrolling(v);

                if (v.getVisibility() == View.VISIBLE && FanqieSelfMask.effectiveAlpha(v) > 0.01f) {
                    Rect r = windowRectOf(v);
                    // 普通底色层：老老实实待在底栏这一带。
                    boolean sameBand = r.height() > 0
                            && r.width() >= sw * 0.6f
                            && r.height() <= band.height() * 2
                            && r.top >= band.top - dp(v, 4)
                            && r.bottom <= band.bottom + dp(v, 4);
                    // 模糊 / 遮罩 / 渐变这类（频道页下拉时出现的半透明那层就是它）：
                    // 往往比底栏高，往上多盖一段，按"压住底栏这一带"来认，别按尺寸死卡。
                    boolean loose = hint && r.height() > 0
                            && r.width() >= sw * 0.6f
                            && r.bottom >= band.top + band.height() * 0.5f
                            && r.top <= band.bottom
                            && r.height() <= Math.max(band.height() * 3, band.bottom / 2);
                    // 整屏宽的一条半透明覆盖层：频道页在顶部使劲下拉时铺出来的就是它。
                    // 它常常挂在列表/分页里（所以上面那些判据因为 insideScrolling 全被跳过），
                    // 但它是叶子、不是列表本身、也不可点 —— 按"整宽 + 够薄 + 半透明"来认。
                    boolean overlay = leaf && !v.isClickable()
                            && !(v instanceof TextView) && !(v instanceof ImageView)
                            && !scrollable(v)
                            && r.width() >= sw * 0.92f
                            && r.height() > 0
                            && r.height() <= Math.max(band.height() * 2, dp(v, 140))
                            && r.bottom >= band.top + band.height() * 0.5f
                            && r.top <= band.bottom
                            && translucent(v);
                    if ((sameBand && (hint || plain)) || (loose && !insideScrolling(v)) || overlay) {
                        clearBandLayer(v, h, v.getClass().getSimpleName()
                                + " " + v.getWidth() + "x" + v.getHeight());
                    }
                }
            }

            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                // 不在这一带里的子树整棵跳过：QQ 首页上千个节点，全扫会掉帧。
                Rect vr = windowRectOf(v);
                if (vr.height() > 0 && !Rect.intersects(vr, band)) continue;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    private static int dp(View v, float value) {
        try {
            return (int) (value * v.getResources().getDisplayMetrics().density);
        } catch (Throwable t) {
            return (int) value;
        }
    }

    // ------------------------------------------------------------ 系统导航栏

    /**
     * 系统导航栏透明。
     *
     * 用户报的是「联系人、动态两个 tab 底下没透」—— 这两个页面 QQ 自己给窗口设了不透明的
     * 导航栏色，另外两个页面是它自己设的透明，所以只有那两个露色带。底栏都换成玻璃了，
     * 这条色带当然要跟着清掉：设透明 + 关掉系统的"对比度保护"（不关的话系统会在透明导航栏
     * 上垫一层半透明灰），再补上 LAYOUT_HIDE_NAVIGATION 让内容真的画到那一条下面。
     * 原值全部记下来，Dock 收起 / 页面销毁时原样还回去。
     */
    private static void applyNavBar(Activity act, Holder h) {
        try {
            Window w = act.getWindow();
            if (w == null) return;
            // 0.1.56（用户第 3、5 条）：抖音 / 拼多多改成「只透明系统导航栏」。
            //
            // 0.1.54 为了「不动窗口」把这两家整段 return 了，代价就是导航栏那一条
            // （抖音 65px、拼多多 91px）一直是窗口自己的颜色 —— 玻璃下面永远垫一块。
            // 用户这次说得很明确：不要下沉页面，**只透明底色和系统导航栏**。
            // 所以这里只做三件不改布局的事：导航栏色透明、清分隔线、关对比度保护；
            // systemUiVisibility 一个位都不碰（页面重排、状态栏时有时无都出在它身上）。
            if (Hosts.navBarLightOnly(act.getPackageName())) {
                applyNavBarLight(w, h);
                return;
            }
            if (!h.navSaved) {
                h.navColor = w.getNavigationBarColor();
                h.navFlags = w.getDecorView().getSystemUiVisibility();
                if (Build.VERSION.SDK_INT >= 29) h.navContrast = w.isNavigationBarContrastEnforced();
                h.navSaved = true;
            }
            // QQ 切页面（联系人 / 动态这两页尤其明显）时会自己把导航栏底色刷回来，
            // 只在显示那一刻设一次是压不住的：200ms 之后就是它那条色带。
            // 这里每一轮都复查：宿主刚写进去的颜色先记成"最新的原值"，再压成透明。
            int curColor = w.getNavigationBarColor();
            if (curColor != android.graphics.Color.TRANSPARENT) {
                h.navColor = curColor;
                w.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= 28) {
                if (w.getNavigationBarDividerColor() != android.graphics.Color.TRANSPARENT) {
                    w.setNavigationBarDividerColor(android.graphics.Color.TRANSPARENT);
                }
            }
            // 不关掉系统的"对比度保护"，透明导航栏上会被垫一层半透明灰，看着就是没透。
            if (Build.VERSION.SDK_INT >= 29 && w.isNavigationBarContrastEnforced()) {
                h.navContrast = false;
                w.setNavigationBarContrastEnforced(false);
            }
            View decor = w.getDecorView();
            int f = decor.getSystemUiVisibility();
            // 0.1.52 曾经为了「贴吧偶尔隐藏状态栏」这一家整段跳过 flag —— 结果导航栏
            // 颜色虽然是透明，但窗口没有「把系统栏画在内容下面」（LAYOUT_HIDE_NAVIGATION），
            // 系统仍然按窗口底色填那一条，看着就是**导航栏没透**（用户这次报的第 3 条）。
            // 现在恢复：只 OR 上这两个位，其它位一个都不清 —— 状态栏相关的 flag 原样保留，
            // 所以不会再出现「状态栏时有时无」。
            int want = f | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (want != f) {
                // 同样记下宿主这一轮写进来的 flag，收起时还的是它的最新值。
                h.navFlags = f;
                h.navFlagsSaved = true;
                decor.setSystemUiVisibility(want);
            }
            // 光设颜色还不够：有些页面 QQ 把窗口配置回「不透明系统栏」，
            // 这时 setNavigationBarColor 会被系统忽略，导航栏那一条永远是宿主给的颜色。
            // 这里把「在系统栏底下绘制」补回去、把 translucent 标记清掉。
            try {
                android.view.WindowManager.LayoutParams lp = w.getAttributes();
                if (!h.navWinSaved) {
                    h.navWinFlags = lp.flags;
                    h.navWinSaved = true;
                }
                boolean dirty = false;
                if ((lp.flags & android.view.WindowManager.LayoutParams
                        .FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS) == 0) {
                    lp.flags |= android.view.WindowManager.LayoutParams
                            .FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS;
                    dirty = true;
                }
                if ((lp.flags & android.view.WindowManager.LayoutParams
                        .FLAG_TRANSLUCENT_NAVIGATION) != 0) {
                    lp.flags &= ~android.view.WindowManager.LayoutParams
                            .FLAG_TRANSLUCENT_NAVIGATION;
                    dirty = true;
                }
                if (dirty) w.setAttributes(lp);
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-nav", "QQ:导航栏透明处理失败 " + t);
        }
    }

    /**
     * 只把系统导航栏弄透明（0.1.56，用户第 3、5 条：抖音 / 拼多多）。
     *
     * 只做不改布局的三件事：导航栏色透明、分隔线透明、关掉系统对比度保护
     * （不关的话透明导航栏上会被垫一层半透明灰）。
     * **不碰 systemUiVisibility**：那一位一改，宿主就整套重算窗口，页面跟着抖，
     * 用户看到的就是「一会儿透明一会儿又不透明」。
     * 原值都记在 h 上，收起 / 拆 Dock 时照旧还原（navLight 告诉我们不用还 flag）。
     */
    private static void applyNavBarLight(Window w, Holder h) {
        try {
            h.navLight = true;
            if (!h.navSaved) {
                h.navColor = w.getNavigationBarColor();
                if (Build.VERSION.SDK_INT >= 29) h.navContrast = w.isNavigationBarContrastEnforced();
                if (!h.navWinSaved) {
                    h.navWinFlags = w.getAttributes().flags;
                    h.navWinSaved = true;
                }
                h.navSaved = true;
            }
            int cur = w.getNavigationBarColor();
            if (cur != android.graphics.Color.TRANSPARENT) {
                h.navColor = cur;
                w.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= 28
                    && w.getNavigationBarDividerColor() != android.graphics.Color.TRANSPARENT) {
                w.setNavigationBarDividerColor(android.graphics.Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= 29 && w.isNavigationBarContrastEnforced()) {
                w.setNavigationBarContrastEnforced(false);
            }
            // 只补「让 setNavigationBarColor 生效」这一个位，外加清掉 translucent 导航栏标记。
            // 这两个都只影响系统栏怎么画，不影响任何页面布局。
            android.view.WindowManager.LayoutParams lp = w.getAttributes();
            boolean dirty = false;
            if ((lp.flags & android.view.WindowManager.LayoutParams
                    .FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS) == 0) {
                lp.flags |= android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS;
                dirty = true;
            }
            if ((lp.flags & android.view.WindowManager.LayoutParams
                    .FLAG_TRANSLUCENT_NAVIGATION) != 0) {
                lp.flags &= ~android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION;
                dirty = true;
            }
            if (dirty) w.setAttributes(lp);
            // 0.1.57（用户第 3、4 条：多多视频 / 抖音「系统导航栏背景没有透明」）：
            //
            // 光把导航栏颜色设成透明是不够的 —— 窗口没有「允许内容画到系统栏下面」这个位，
            // 系统仍然按窗口底色把那一条填掉，看着就是一条纯色。这里把最小集合的两位补上
            // （LAYOUT_STABLE + LAYOUT_HIDE_NAVIGATION），只做一次：
            // 每次 setSystemUiVisibility 都会让宿主整套重算窗口，反复设就是「页面一抖一抖」。
            // 原值记在 h 里，Dock 收起时原样还回去。
            View decor = w.getDecorView();
            int f = decor.getSystemUiVisibility();
            int wantF = f | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (wantF != f) {
                if (!h.navFlagsSaved) {
                    h.navFlags = f;
                    h.navFlagsSaved = true;
                }
                decor.setSystemUiVisibility(wantF);
                Glass.log("Dock:补上「画到导航栏下面」的窗口位（导航栏那一条才透得过去）");
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-nav-light", "Dock:导航栏透明（轻量）失败 " + t);
        }
    }

    private static void restoreNavBar(Activity act, Holder h) {
        if (h == null || !h.navSaved) return;
        h.navSaved = false;
        boolean light = h.navLight;
        h.navLight = false;
        try {
            Window w = act == null ? null : act.getWindow();
            if (w == null) return;
            w.setNavigationBarColor(h.navColor);
            if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(h.navContrast);
            if (h.navWinSaved) {
                h.navWinSaved = false;
                android.view.WindowManager.LayoutParams lp = w.getAttributes();
                if (lp.flags != h.navWinFlags) {
                    lp.flags = h.navWinFlags;
                    w.setAttributes(lp);
                }
            }
            View decor = w.getDecorView();
            // 0.1.57：轻量那条（抖音 / 拼多多）现在也会补窗口位，所以必须还原 ——
            // 以前 light 分支一个位都不改，这里就跳过了；现在改成「改过就还」。
            if ((!light || h.navFlagsSaved) && decor.getSystemUiVisibility() != h.navFlags) {
                decor.setSystemUiVisibility(h.navFlags);
            }
            h.navFlagsSaved = false;
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 找底栏 / 格子

    /** 精确底栏锚点（0.2.84 探针实测，类名#资源id）。本家还没锚点，留空 = 不走直取。 */
    private static final String[] BAR_ANCHOR = {
            "com.dragon.read.widget.bottomtabbarlayout#bc",
    };

    private static boolean matchesAnchor(String lowerClass, String idLower) {
        if (lowerClass == null) return false;
        for (String e : BAR_ANCHOR) {
            if (e.equals(lowerClass)) return true;
            if (idLower != null && e.equals(lowerClass + "#" + idLower)) return true;
        }
        return false;
    }

    private static String anchorId(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return "";
            return String.valueOf(v.getResources().getResourceEntryName(id))
                    .toLowerCase(java.util.Locale.ROOT);
        } catch (Throwable t) {
            return "";
        }
    }

    /** 先按探针实测定下的锚点直取底栏（贴底校验仍然生效，不认错页面）。 */
    private static ViewGroup findExactAnchor(View root, String pkg) {
        if (BAR_ANCHOR.length == 0) return null;
        if (!(root instanceof ViewGroup)) return null;
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 3000;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                if (g.getVisibility() == View.VISIBLE && !scrollable(g)
                        && matchesAnchor(g.getClass().getName().toLowerCase(java.util.Locale.ROOT),
                        anchorId(g))
                        && !Hosts.rejectBarCandidate(pkg, g)
                        && looksLikeBottomBar(g)) {
                    return g;
                }
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return null;
    }

    /**
     * 认宿主底栏：先看类名特征，再纯按几何找。
     *
     * 七个 App 的底栏各写各的（PivotBar / BottomNavigationView / 自绘 LinearLayout），
     * 认类名只能覆盖一部分，所以主判据是几何：
     *   屏幕下方、整屏宽、够矮（<=22% 屏高）、里面有一排（>=3）等宽的可点格子。
     */
    private static ViewGroup findTabLayout(View root, String pkg) {
        ViewGroup anchor = findExactAnchor(root, pkg);
        if (anchor != null) {
            com.hoverbar.app.BarProbe.onBar(anchor);
            return anchor;
        }
        ViewGroup hinted = findByHints(root, pkg);
        if (hinted != null) {
            com.hoverbar.app.BarProbe.onBar(hinted);
            return hinted;
        }
        ViewGroup shaped = findTabLayoutByShape(root, pkg);
        if (shaped != null) {
            com.hoverbar.app.BarProbe.onBar(shaped);
            return shaped;
        }
        // 最后一档：不管容器自己多高，只看「里面那一排」。
        // 国内这几个 App（小红书 / 淘宝 / 拼多多 / 得物 / 贴吧…）的底栏外面常套着一个
        // 整屏高的 FrameLayout，按「容器要矮」去量永远不合格 —— 这一档直接量子 View
        // 铺出来的那一排：3~6 个、同一行、等宽、贴着屏幕最下面，就强制接管。
        ViewGroup byChildren = findBarByChildren(root, pkg);
        if (byChildren != null) {
            com.hoverbar.app.BarProbe.onBar(byChildren);
        } else {
            com.hoverbar.app.BarProbe.onMiss(pkg, root,
                    "锚点=" + (BAR_ANCHOR.length == 0 ? "未配置" : "未命中")
                            + " 类名=未命中 形状=未命中 子排=未命中");
        }
        return byChildren;
    }

    /**
     * 强制认底栏：不看外层容器多高，只看「子 View 排出来的那一排」。
     *
     * 微信 / QQ 是结构已知的专用识别；其余宿主以前是「容器必须贴底、整宽、够矮」，
     * 套着一层整屏容器的底栏就永远认不到，用户看到的就是「这个 App 没生效」。
     * 这里按子项自身的位置算：同一行、3~6 个、总宽够、底边贴屏幕下沿。
     */
    private static ViewGroup findBarByChildren(View root, String pkg) {
        if (!(root instanceof ViewGroup)) return null;
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 6000;
        ViewGroup best = null;
        int bestBottom = -1;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (!(v instanceof ViewGroup)) continue;
            ViewGroup g = (ViewGroup) v;
            if (g.getVisibility() != View.VISIBLE) continue;
            if (scrollable(g)) continue;
            int n = g.getChildCount();
            if (n >= 3 && n <= 6 && !Hosts.rejectBarCandidate(pkg, g)) {
                int[] loc = new int[2];
                g.getLocationInWindow(loc);
                int sw = root.getWidth();
                int sh = root.getHeight();
                int top = Integer.MAX_VALUE;
                int bottom = Integer.MIN_VALUE;
                int left = Integer.MAX_VALUE;
                int right = Integer.MIN_VALUE;
                int valid = 0;
                int minW = Integer.MAX_VALUE;
                int maxW = 0;
                int withInk = 0;
                for (int i = 0; i < n; i++) {
                    View c = g.getChildAt(i);
                    if (c == null || c.getVisibility() != View.VISIBLE) continue;
                    if (c.getWidth() <= 0 || c.getHeight() <= 0) continue;
                    if (c.getWidth() < minW) minW = c.getWidth();
                    if (c.getWidth() > maxW) maxW = c.getWidth();
                    // 每一格得有点内容（图标或文字）。底部的「取消 / 确定」这种按钮条
                    // 也有三四个等宽块，但它通常只有文字、没有图标位；真正的底栏每格都有图标。
                    if (hasIconOrText(c)) withInk++;
                    int ct = loc[1] + c.getTop();
                    int cb = ct + c.getHeight();
                    if (ct < top) top = ct;
                    if (cb > bottom) bottom = cb;
                    int cl = loc[0] + c.getLeft();
                    if (cl < left) left = cl;
                    if (cl + c.getWidth() > right) right = cl + c.getWidth();
                    valid++;
                }
                // 等宽（允许中间那个「＋」宽出一截）+ 每格都有图标或文字，才像底栏。
                boolean equalish = minW > 0 && maxW <= minW * 2.4f;
                boolean ok = valid >= 3 && withInk >= valid - 1 && equalish && sw > 0 && sh > 0
                        && right - left >= sw * 0.4f
                        && bottom - top >= dp(g, 28)
                        && bottom - top <= dp(g, 110)
                        // 0.2.14 收紧：真底栏底边贴屏幕最下沿（含导航栏区），
                        // 0.82 的旧门槛会把详情页中下部的按钮排误认成底栏
                        // （用户反馈「错误识别别的东西变成 Dock」）。
                        && bottom >= sh - dp(g, 72)
                        && top >= sh * 0.78f
                        && left >= -sw * 0.05f && right <= sw * 1.05f;
                if (ok && bottom > bestBottom) {
                    bestBottom = bottom;
                    best = g;
                    com.hoverbar.app.BarProbe.onBar(g);
                }
            }
            for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
        }
        if (best != null) {
            Glass.log("Dock:强制接管底栏（按子项排布认出 " + best.getClass().getSimpleName()
                    + " " + best.getWidth() + "x" + best.getHeight() + "）");
        }
        return best;
    }

    /**
     * 先按类名特征找。
     *
     * 这一类 App 的底栏名字五花八门（PivotBar / BottomNavigationView / TabBar /
     * BottomTabLayout / 自绘 …），而且有些版本把真格子套了一层，外面那层也叫 bottom。
     * 所以这里不是「撞到第一个就返回」，而是：
     *   1. 撞到像底栏、里面又确实是一排格子 → 直接用它；
     *   2. 只像底栏、里面不是一排 → 先记下，继续找更像的；
     *   3. 都没找到一排格子，再退回那层「像底栏」的壳（tabItems 会再往里钻一层）。
     */
    private static ViewGroup findByHints(View root, String pkg) {
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 3000;
        ViewGroup loose = null;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            boolean hint = false;
            if (v instanceof ViewGroup) {
                String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                for (int i = 0; i < BAR_HINTS.length; i++) {
                    if (cn.contains(BAR_HINTS[i])) { hint = true; break; }
                }
                if (hint) {
                    ViewGroup g = (ViewGroup) v;
                    if (Hosts.rejectBarCandidate(pkg, g)) {
                        Glass.warnOnce("dock-reject-bar-" + pkg,
                                "Dock:假底栏跳过（" + g.getClass().getName() + "）");
                    } else if (looksLikeBottomBar(g)) {
                        if (looksLikeTabStrip(g)) return g;
                        if (loose == null) loose = g;
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return loose;
    }

    /** 这一层在屏幕上像不像「贴底的一条」。 */
    private static boolean looksLikeBottomBar(ViewGroup g) {
        try {
            int h = g.getHeight();
            if (h <= 0) h = g.getMeasuredHeight();
            if (h <= 0) return false;
            View rootView = g.getRootView();
            int screenH = rootView == null ? 0 : rootView.getHeight();
            int screenW = rootView == null ? 0 : rootView.getWidth();
            if (screenH <= 0 || screenW <= 0) return false;
            int[] loc = new int[2];
            g.getLocationInWindow(loc);
            return g.getWidth() >= screenW * 0.45f
                    && h >= dp(g, 28)
                    && h <= screenH * 0.30f
                    && (loc[1] + h) >= screenH * 0.55f;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 纯几何找底栏：找「贴底 + 够宽 + 够矮 + 里面一排（>=3）可点格子」的那一层。
     *
     * 和上一版的区别：
     *   · 宽度门槛 60% → 45%（Play 商店那种带左右留白的胶囊底栏也能进来）；
     *   · 格子容差放宽，允许中间一颗加号宽出一截；
     *   · 取「最靠下、最像一排」的那层，而不是 BFS 最后撞到的那层；
     *   · 套了一层壳的（只包着一条格子）会往里钻一层，不再把壳当成底栏。
     */
    private static ViewGroup findTabLayoutByShape(View root, String pkg) {
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 5000;
        ViewGroup best = null;
        int bestScore = -1;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (!(v instanceof ViewGroup)) continue;
            ViewGroup g = (ViewGroup) v;
            if (g.getVisibility() != View.VISIBLE) continue;
            if (!scrollable(g) && !Hosts.rejectBarCandidate(pkg, g) && looksLikeTabStrip(g)) {
                int score = 0;
                try {
                    int[] loc = new int[2];
                    g.getLocationInWindow(loc);
                    score += Math.min(20, (loc[1] + g.getHeight()) / 20);
                    if (g.getWidth() >= g.getRootView().getWidth() * 0.9f) score += 4;
                    if (visibleChildCount(g) >= 3) score += 4;
                    String cn = g.getClass().getName().toLowerCase(Locale.ROOT);
                    for (int i = 0; i < BAR_HINTS.length; i++) {
                        if (cn.contains(BAR_HINTS[i])) { score += 8; break; }
                    }
                } catch (Throwable ignored) {
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = g;
                    com.hoverbar.app.BarProbe.onBar(g);
                }
            }
            for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
        }
        return best;
    }

    /** 这一格里有图标或文字（底栏的每一格都有；普通按钮条不一定）。 */
    private static boolean hasIconOrText(View v) {
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(v);
        int budget = 60;
        while (!q.isEmpty() && budget-- > 0) {
            View cur = q.poll();
            if (cur == null) continue;
            if (cur instanceof android.widget.ImageView) {
                if (((android.widget.ImageView) cur).getDrawable() != null) return true;
            }
            if (cur instanceof android.widget.TextView) {
                CharSequence t = ((android.widget.TextView) cur).getText();
                if (t != null && t.length() > 0) return true;
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return false;
    }

    /** 这一层是不是「一排等宽（近似）格子」，或者只套了一层那样的格子。 */
    private static boolean looksLikeTabStrip(ViewGroup g) {
        try {
            View root = g.getRootView();
            int sw = root == null ? 0 : root.getWidth();
            int sh = root == null ? 0 : root.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            if (g.getWidth() < sw * 0.45f) return false;
            // 列表 / 分页自己也会「横向排开一堆等宽子项」（RecyclerView 里的卡片一屏三张），
            // 按尺寸能被当成底栏 —— 上一版 Instagram 就是这么把信息流认成底栏，
            // 玻璃跟过去又跟着被拆掉，用户看到的就是「点搜索 / 探索变成原生底栏」。
            if (scrollable(g)) return false;
            int h = g.getHeight() > 0 ? g.getHeight() : g.getMeasuredHeight();
            // 底栏不会有一百多 dp 高：超过就是内容容器，不是底栏。
            if (h <= 0 || h > dp(g, 120) || h < dp(g, 28)) return false;
            int[] loc = new int[2];
            g.getLocationInWindow(loc);
            // 底栏一定贴着屏幕最下面那一条（系统导航栏之上）。0.55 太松，内容区中段也能进来。
            if (loc[1] + h < sh * 0.82f) return false;

            // 只套着一层：钻进去看里面那条。
            int visible = visibleChildCount(g);
            if (visible == 1 && g.getChildCount() == 1
                    && g.getChildAt(0) instanceof ViewGroup) {
                ViewGroup inner = (ViewGroup) g.getChildAt(0);
                int innerH = inner.getHeight();
                if (innerH > 0 && Math.abs(innerH - h) <= dp(g, 16)) {
                    if (looksLikeTabStripDirect(inner)) return true;
                }
            }
            return looksLikeTabStripDirect(g);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean looksLikeTabStripDirect(ViewGroup g) {
        try {
            int n = g.getChildCount();
            if (n < 3 || n > 12) return false;
            int visible = 0;
            int clickable = 0;
            int lastLeft = Integer.MIN_VALUE;
            int firstWidth = -1;
            int widthSum = 0;
            int wideDeviations = 0;
            for (int i = 0; i < n; i++) {
                View c = g.getChildAt(i);
                if (c == null || c.getVisibility() != View.VISIBLE) continue;
                visible++;
                int cw = c.getWidth();
                if (cw <= 0) continue;
                if (c.isClickable() || hasClickableChild(c)) clickable++;
                if (firstWidth < 0) firstWidth = cw;
                widthSum += cw;
                if (firstWidth > 0 && Math.abs(cw - firstWidth) > firstWidth * 0.60f) {
                    wideDeviations++;
                }
                if (c.getLeft() <= lastLeft && lastLeft != Integer.MIN_VALUE) return false;
                lastLeft = c.getLeft();
            }
            if (visible < 3) return false;
            // 允许中间一颗（加号 / 发布）宽出一截，但不能个个都不一样宽。
            if (wideDeviations > 1) return false;
            if (widthSum < g.getWidth() * 0.55f) return false;
            return clickable >= 3 || visible >= 3;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int visibleChildCount(ViewGroup g) {
        int n = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c != null && c.getVisibility() == View.VISIBLE) n++;
        }
        return n;
    }

    private static boolean hasClickableChild(View v) {
        if (!(v instanceof ViewGroup)) return false;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null) continue;
            if (c.isClickable() || hasClickableChild(c)) return true;
        }
        return false;
    }

    /** 底栏下面那层原生模糊底（少数版本有）。这几个宿主基本都是纯色，先不处理。 */
    private static View findBlur(ViewGroup bar) {
        return null;
    }

    /** 「取格子数 / 取第 N 格」这两条反射每 200ms 要问一次，问过一次记住就够。 */
    private static final java.util.HashMap<Class<?>, Method[]> TAB_METHODS = new java.util.HashMap<>();
    /** Tab 对象里那个私有 view 字段，同样按类缓存。 */
    private static final java.util.HashMap<Class<?>, Field> TAB_VIEW = new java.util.HashMap<>();

    private static Method[] tabMethods(Class<?> cls) {
        synchronized (TAB_METHODS) {
            Method[] hit = TAB_METHODS.get(cls);
            if (hit != null) return hit[0] == null ? null : hit;
        }
        Method[] m = new Method[2];
        try {
            m[0] = cls.getMethod("getTabCount");
            m[1] = cls.getMethod("getTabAt", int.class);
        } catch (Throwable ignored) {
        }
        synchronized (TAB_METHODS) {
            TAB_METHODS.put(cls, m);
        }
        return m[0] == null ? null : m;
    }

    private static List<View> tabItems(ViewGroup bar) {
        List<View> out = new ArrayList<>();
        Method[] cached = tabMethods(bar.getClass());
        if (cached != null) {
            try {
                int n = (Integer) cached[0].invoke(bar);
                if (n > 0) {
                    for (int i = 0; i < n; i++) {
                        Object tab = cached[1].invoke(bar, i);
                        if (tab == null) continue;
                        View v = tabView(tab);
                        if (v != null && v.getVisibility() == View.VISIBLE) out.add(v);
                    }
                    if (out.size() >= 3) return out;
                }
            } catch (Throwable ignored) {
            }
        }
        out.clear();
        // 兜底：TabLayout 里能点的、高度一致的那一排（壳里套壳的往里钻）。
        ViewGroup row = deepestRow(bar);
        if (row != null) {
            int n = row.getChildCount();
            for (int i = 0; i < n; i++) {
                View c = row.getChildAt(i);
                if (c != null && c.getVisibility() == View.VISIBLE) out.add(c);
            }
        }
        if (out.size() < 3) {
            // 还有的版本每一个格子外面又包了一层：直接收「可点 + 横向排开」的后代。
            List<View> clicks = clickableRow(bar);
            if (clicks.size() >= 3) {
                out.clear();
                out.addAll(clicks);
            }
        }
        return out;
    }

    private static View tabView(Object tab) {
        Class<?> c = tab.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = tabViewField(c);
                if (f != null) {
                    Object v = f.get(tab);
                    if (v instanceof View) return (View) v;
                }
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /** 某个类里那个 "view" 字段，找不到就记一个 null，下次不用再找。 */
    private static Field tabViewField(Class<?> c) {
        synchronized (TAB_VIEW) {
            if (TAB_VIEW.containsKey(c)) return TAB_VIEW.get(c);
        }
        Field f = null;
        try {
            f = c.getDeclaredField("view");
            f.setAccessible(true);
        } catch (Throwable ignored) {
        }
        synchronized (TAB_VIEW) {
            TAB_VIEW.put(c, f);
        }
        return f;
    }

    /**
     * 底栏里那一排格子所在的最深一层。
     *
     * 很多宿主的底栏是「外层壳 → 里面一条 LinearLayout → 每个 tab 再包一层」，
     * 只下钻一层不够；这里沿「宽度差不多、高度差不多、里面至少三格」的孩子一直往里走。
     */
    private static ViewGroup deepestRow(ViewGroup bar) {
        ViewGroup cur = bar;
        for (int depth = 0; depth < 4; depth++) {
            ViewGroup next = null;
            for (int i = 0; i < cur.getChildCount(); i++) {
                View c = cur.getChildAt(i);
                if (!(c instanceof ViewGroup) || c.getVisibility() != View.VISIBLE) continue;
                ViewGroup g = (ViewGroup) c;
                if (visibleChildCount(g) < 3) continue;
                if (g.getWidth() < cur.getWidth() * 0.5f) continue;
                if (g.getHeight() > 0 && cur.getHeight() > 0
                        && g.getHeight() > cur.getHeight() * 1.15f) continue;
                next = g;
                break;
            }
            if (next == null) break;
            cur = next;
        }
        return cur.getChildCount() >= 3 ? cur : null;
    }

    /** 底栏里「可点、横向排开」的那一排后代（每格外面包了一层时用）。 */
    private static List<View> clickableRow(ViewGroup bar) {
        List<View> out = new ArrayList<>();
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(bar);
        int budget = 400;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) {
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
                continue;
            }
            if (v.getVisibility() != View.VISIBLE || v.getWidth() <= 0) continue;
            if (v.isClickable()) {
                // 只认「宽高都接近底栏格子」的，别把里面的图标 / 文字也当成一格。
                if (v.getHeight() >= bar.getHeight() * 0.45f
                        && v.getWidth() >= bar.getWidth() * 0.08f) {
                    out.add(v);
                }
                continue;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        java.util.Collections.sort(out, new java.util.Comparator<View>() {
            @Override
            public int compare(View a, View b) {
                return Integer.compare(a.getLeft(), b.getLeft());
            }
        });
        return out;
    }

    private static boolean isAttached(View v) {
        try {
            return v != null && v.isAttachedToWindow();
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------ 位置 / 外观

    private static void applyGeometry(Activity act, Holder h) {
        DockLayer iso = h.layer;
        if (iso == null) return;
        try {
            // 深浅色按宿主自己的底色算（YouTube 这类 App 内可单独切主题，系统 uiMode 不作数）。
            boolean dark = hostDark(act, h);
            // 0.1.127（用户：换方法）：拼多多不再「画内容进玻璃」，改成玻璃自身半透明 ——
            // 页面本来就在玻璃后面，靠合成透上来即可，完全不需要采样，也就不会有重绘。
            // 90% 会让它看起来是块实心板，这里压到 55%，直接透出下面的页面。
            // 0.1.128：撤掉 55% 上限 —— 那会把图标和文字一起变透明（看不见了）。
            iso.setAppearance(false, dark ? 2 : 1);
            // 高亮色：宿主自己的原生选中色。以前只有微信传了 accent，
            // 其它宿主一颗都不会变色 —— 就是「除了微信，别的都没有长按拖动高亮色」。

            int[] overlayLoc = new int[2];
            iso.view().getLocationInWindow(overlayLoc);

            Rect band = new Rect();
            int[] loc = new int[2];
            h.bar.getLocationInWindow(loc);
            int barH = h.barCollapsed ? h.barOrigH : h.bar.getHeight();
            if (barH <= 0) {
                // 还没布局：按 56dp 兜一个，后面轮询会换成真实值。
                barH = (int) (56f * act.getResources().getDisplayMetrics().density);
            }
            int bandW = h.bar.getWidth() > 0 ? h.bar.getWidth() : 1080;
            if (h.barZeroed && h.barZeroTop != Integer.MIN_VALUE
                    && h.barZeroBottom > h.barZeroTop) {
                // 高度归零之后底栏自己贴在父容器底边，位置会变（番茄差 65px）。
                // 玻璃仍按归零前量到的矩形画，位置不会被带跑。
                band.set(0, h.barZeroTop, bandW, h.barZeroBottom);
            } else if (h.barCollapsed) {
                // 接管之后底栏高度被压成 0，它自己就贴在窗口底边：
                // 这一带按「原高度」往上还原，玻璃才不会一路掉到屏幕外。
                band.set(0, loc[1] - barH, bandW, loc[1]);
            } else {
                band.set(0, loc[1], bandW, loc[1] + barH);
            }

            float density = act.getResources().getDisplayMetrics().density;
            int nativeCount = tabCountOf(h);
            // 玻璃上画几格：抖音 / 快手把中间的＋拆到右边之后，一排里只剩四格。
            int count = h.shownCount > 0 ? h.shownCount : nativeCount;
            boolean splitPlus = h.splitPlusUi;
            // 五格底栏默认 24dp、四格 40dp：按这一条实际画了几格来选。
            int edge = (int) (DockPrefs.sideMarginDp(count) * density);
            int pill = (int) (DockPrefs.HEIGHT_DP * density);
            int gapPx = (int) (DockPrefs.BOTTOM_GAP_DP * density);

            // 0.1.73（用户第 3、4、6 条）：**删掉「胶囊高度跟着原生底栏走」。**
            //
            // 以前这里是：原生底栏多高，玻璃就多高（上限 96dp，拼多多还按整条算）。
            // 后果很直接：
            //   · 拼多多原生底栏很高 → dock 跟着变高（第 4 条「dock 高度怎么高了」）
            //   · 抖音 / 淘宝原生底栏 90dp 往上 → 玻璃顶边压住购物车结算栏、
            //     压住评论输入框（第 3、6 条「控件怎么还没抬高到 dock 上方」）
            // 而且它并没有解决底色 —— 拼多多按整条盖满了，底色照样在。
            //
            // 现在玻璃高度只认用户设的那个值，原生底栏的几何一概不参与：
            // 它只负责接点击（alpha 归零），玻璃在它上面按自己的尺寸画。

            int bandTop = band.top - overlayLoc[1];

            int baseWidth = iso.view().getWidth() > 0 ? iso.view().getWidth() : band.width();
            if (baseWidth <= 0) return;
            int available = baseWidth - edge * 2;
            if (available <= 0) return;
            // 独立那颗＋的尺寸：正方形，边长 = 胶囊高度（和左边那一排完全等高）。
            // 0.1.50（用户点名抖音）：「右边相机图标太大了，高度也和左边的不一致」——
            // 以前这里取的是 40~56dp 之间的一个值，和胶囊高度（64dp 起）不是一回事，
            // 右边那颗就成了一个又大又高、比胶囊冒出头的小方块。现在直接等高，
            // 图标本身再按按钮内边距收一圈（渲染层负责）。
            // 0.1.51（用户两次点名「右边那颗相机太大」）：
            // 按钮原来和胶囊等高（直径 = 胶囊高度），视觉上比左边那一条更抓眼。
            // 这里收成 0.86 倍胶囊高、并在下面垂直居中，跟左边胶囊齐平但小一圈。
            // 0.1.52（用户第三次点名，说得很直白）：「dock 右边的高度要和左边一致啊，
            // 背景颜色也和左边一样透明」。前两版都还留了 0.86 的比例，那就是「不一致」。
            // 现在直接等于胶囊高度，垂直位置上也不再居中收一圈 —— 上下沿和左边完全齐平。
            int plusSize = splitPlus ? pill : 0;
            int plusW = plusSize;
            // ＋球与胶囊连体：负间距让球压进胶囊右端一截，两块玻璃
            // 连成一整条，不再是右边孤零零一颗（用户 2026-12-16）。
            int plusGap = splitPlus ? (int) (-6f * density) : 0;
            int tabsWidth;
            int left;
            {
                // 和微信同一套算法：胶囊占满「屏宽 - 左右留白」，格子在里面均分。
                // 抖音 / 快手例外：右边要给独立那颗＋留位置，一排只占剩下那一段，
                // 「四格 + 间距 + ＋」作为一整组居中。
                //
                // 0.1.17：以前 room 有个下限 120dp，小屏 / 大留白时会超过 available，
                // 整组就溢出到屏幕右边，＋ 被裁掉一半（用户看到的就是"+ 没紧挨着放右边"）。
                // 现在 room 严格 = available - 加号宽 - 间距，整组一定装得下。
                int room = splitPlus
                        ? Math.max(1, available - plusW - plusGap)
                        : available;
                tabsWidth = Math.max(1, room);
                int groupW = tabsWidth + (splitPlus ? plusW + plusGap : 0);
                left = edge + Math.max(0, (available - groupW) / 2);
            }
            int top = bandTop + barH - gapPx - pill;

            // 以窗口可见区域底边为准，离底固定 8dp。
            //
            // 0.1.37：可见区底边再和「屏幕底 - 系统导航栏」取小。
            // 贴吧 / 腾讯先锋这类宿主把内容画到了物理屏底（insets = 0），可见区底边就是屏底，
            // 只在可见区上算会把 Dock 压到手势条里。取小之后和别的宿主完全同一个高度。
            int navBottom0 = navigationBarInsetBottom(act);
            // 0.1.71（用户第 4 条：阿里云盘「底色还是没有去除，再找找别的方法」）：
            // 以前所有宿主都按「屏幕底 − 系统导航栏」收尾，玻璃底边停在导航栏上沿，
            // 下面那 85px 就是窗口/系统栏那一块纯色 —— 试过的十条路都在让页面内容去盖它，
            // 但那一条里宿主根本不画像素。
            // 这一家换一个思路：**让玻璃自己盖到物理屏底**。Dock 是我们自己的浮层，
            // 把底边放到底之后那一条就不再是纯色，而是玻璃（背后是模糊的窗口底色）。
            // 只对阿里云盘开，别的宿主位置一个像素不动。
            // 0.1.72（用户第 3 条）：「阿里云盘不是把 dock 移下去啊，是去除底色」。
            // 0.1.71 让玻璃盖到物理屏底，用户看到的是 dock 变长/下移，颜色还在。
            // 这条整段撤掉，回到和别家一致的位置；底色走 LiquidTabHosts.aliyun()
            // 的「底栏那一带内容铺到屏底 + 摘掉底栏自身/父容器背景」。
            boolean extendToBottom = false;
            {
                try {
                    Rect visible = new Rect();
                    View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
                    if (decor != null) {
                        decor.getWindowVisibleDisplayFrame(visible);
                        int visibleBottom = visible.bottom - overlayLoc[1];
                        int overlayH = iso.view().getHeight();
                        int hardBottom = overlayH > 0 && !extendToBottom && navBottom0 > 0
                                ? overlayH - navBottom0 : 0;
                        if (hardBottom > 0 && (visibleBottom <= 0 || visibleBottom > hardBottom)) {
                            visibleBottom = hardBottom;
                        }
                        if (extendToBottom && overlayH > 0) visibleBottom = overlayH;
                        if (visibleBottom > 0) top = visibleBottom - gapPx - pill;
                    }
                } catch (Throwable ignored) {
                }
            }

            int navBottom = navigationBarInsetBottom(act);
            int overlayHeight = iso.view().getHeight();
            if (overlayHeight > 0 && navBottom > 0 && !extendToBottom) {
                int limit = overlayHeight - navBottom - pill;
                if (top > limit) top = limit;
            }

            // 位置兜一层：宿主换页 / 让位中途会让「可见区」或 band 短暂量歪，
            // 日志里就有一条 Rect(130,1475-1150,1683) —— 玻璃一下跳到屏幕上半。
            // 和「贴着原生底栏」算出来的位置差太多就以底栏为准。
            int fromBand = bandTop + barH - gapPx - pill;
            if (Math.abs(top - fromBand) > Math.max(pill, barH) * 2) {
                top = fromBand;
            }

            Rect tabsRect = new Rect(left, top, left + tabsWidth, top + pill);
            // 0.1.73：记下玻璃条顶边的屏幕坐标（淘宝购物车用它算结算栏要留多高）。
            h.glassTopOnScreen = tabsRect.top + overlayLoc[1];
            h.glassLeftPx = tabsRect.left;
            // 0.2.1：胶囊本身的高度也记下来 —— 抖音移植层要的就是这个数
            // （上游 `glassHostHeightPx` = config.barHeight * density，也就是玻璃宿主的高度）。
            h.glassPillPx = pill;
            Rect plusRect = new Rect();
            // 抖音 / 快手：＋ 紧挨着一排右边，自己是一颗独立的悬浮按钮。
            // 尺寸取「一格宽 × 一格宽」，在胶囊高度里垂直居中 —— 直接用胶囊高度会变成
            // 一根竖着的长条，和原生那颗圆角方块不像。
            if (splitPlus && plusSize > 0) {
                int plusTop = top + (pill - plusSize) / 2;
                int pl = left + tabsWidth + plusGap;
                // 右边界绝不越过「屏宽 - 留白」：以前这里会把整组推出屏幕，
                // ＋ 被裁掉一半，看着就像没贴着胶囊。
                int maxLeft = Math.max(left + tabsWidth, baseWidth - edge - plusSize);
                if (pl > maxLeft) pl = maxLeft;
                plusRect.set(pl, plusTop, pl + plusSize, plusTop + plusSize);
            }
            int pad = (int) (40f * density);

            // ------------------------------------------------ 扇形（只抖音）
            //
            // 平时只有一颗玻璃球贴在右边，点开五个控件沿弧线散开。
            // 一条横胶囊再透明也占满屏幕最下面一整条；一颗球只占一个点，
            // 视频 / 信息流最底下那一块就不会被压着，某些页面没来得及收起也不碍事。
            //
            // 这里只算两样东西：那颗球放在哪、采样区多大（要把整个展开区都罩住，
            // 否则展开出来的球采不到自己背后的画面）。
            // 兜底渲染器（Compose 起不来时的纯 Canvas 版）不认识扇形，那种情况退回一排，
            // 至少还是一个能用的底栏，而不是一颗不知道点哪儿的格子。
            h.fanUi = false;
            iso.setFan(false, null, false);
            if (h.backdrop != null) h.backdrop.setShiftEnabled(true);
            // 采样区往上多带一整块「胶囊高度」。
            //
            // 采样区就是胶囊自己那一块（0.1.6 的取法）。以前把采样区抬到「底栏上方一条」、
            // 再把那一条的画面挪进胶囊里，那不算折射，是把画面搬到别的位置 ——
            // 所以用户说「折射不是 0.1.6 那个味道」。
            // 现在底栏让位、内容铺到屏幕最底，胶囊背后本来就是页面画面，原位采就行。
            int overlayWidth = iso.view().getWidth();
            if (overlayWidth <= 0) overlayWidth = baseWidth;
            // 取景回到 0.1.6：就采胶囊自己那一块（不是从上面挪一段下来）。
            // 底栏让位之后，胶囊背后压着的就是页面真实画面，折射才有真东西可折。
            int regLeft = Math.max(0, left - pad);
            int regRight = Math.min(overlayWidth,
                    (plusRect.width() > 0 ? plusRect.right : left + tabsWidth) + pad);
            Rect region = new Rect(regLeft, Math.max(0, top - pad),
                    regRight, Math.min(overlayHeight > 0 ? overlayHeight : top + pill + pad,
                            top + pill + pad));

            // 右侧竖玻璃条（iPhone Duo 式，抖音操作栏）：认控件/采样/推送
            // 全在 updateSideRail，几何 tick 与逐帧快跟共用同一条路。
            updateSideRail(act, h, overlayLoc, top, density, overlayWidth, pad);
            ensureRailFastFollow(act, h);
            Rect regionInWindow = new Rect(region);
            regionInWindow.offset(overlayLoc[0], overlayLoc[1]);

            if (h.backdrop != null) h.backdrop.setRegion(regionInWindow);
            iso.setGeometry(region, tabsRect, plusRect);

            // 挡板跟着原生底栏走：位置变了就挪，别让它盖到内容区。
            // 底栏还没量出高度时（loc/高度都是 0）宁可不拦，也不能在屏幕顶上铺一块吃触摸的透明层。
            if (h.shield != null && barH > 0 && h.bar.getWidth() > 0) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) h.shield.getLayoutParams();
                int shTop = band.top - overlayLoc[1];
                int shHeight = barH;
                int shWidth = baseWidth;
                int shLeft = 0;
                if (h.feedCollapsed) {
                    // 收起态挡板只盖左下角那颗圆：其余区域触摸穿透回页面，
                    // 操作栏/文案/进度条等控件全部可点（控件本就在 Dock 上方）。
                    int circle = (int) (50f * density);
                    shLeft = Math.max(0, tabsRect.left);
                    shWidth = circle;
                    shTop = tabsRect.top + pill - circle;
                    shHeight = circle;
                } else if (h.videoKeepNative) {
                    // 番茄短剧保留原生：宿主在视频页把原生底栏藏掉，底栏带
                    // 那一条现在是页面自己的控件（评论入口/操作栏下沿），
                    // 整宽挡板照旧铺满就会把落在带内、胶囊外的点击全吃掉
                    // （拼多多多多视频评论点不开同病，2026-12-18 补齐）。
                    // 展开态挡板只盖胶囊本身，胶囊外触摸穿透回页面控件；
                    // 收起态仍只盖左下圆，非视频页整宽挡板不变。
                    shLeft = Math.max(0, tabsRect.left);
                    shWidth = Math.max(0, tabsRect.width());
                    shTop = tabsRect.top;
                    shHeight = pill;
                }
                if (lp.width != shWidth || lp.height != shHeight || lp.topMargin != shTop
                        || lp.leftMargin != shLeft) {
                    lp.width = shWidth;
                    lp.height = shHeight;
                    lp.topMargin = shTop;
                    lp.leftMargin = shLeft;
                    h.shield.setLayoutParams(lp);
                }
            }

            String sig = tabsRect.toString();
            if (!sig.equals(h.lastSig)) {
                h.lastSig = sig;
                Glass.log("Dock:玻璃位置 " + sig + "（原生底栏 " + band + "）");
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-geometry", "QQ:玻璃定位失败 " + t);
        }
    }

    private static int navigationBarInsetBottom(Activity act) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsets insets = act.getWindow()
                        .getDecorView().getRootWindowInsets();
                if (insets != null) {
                    android.graphics.Insets bars = insets.getInsets(
                            android.view.WindowInsets.Type.navigationBars());
                    if (bars != null && bars.bottom > 0) return bars.bottom;
                }
            }
            // 0.1.37（用户点名「百度贴吧 dock 位置怎么这么低」）：
            // 贴吧 / 腾讯先锋这类边界到边的宿主，窗口自己画到屏幕最底，导航栏 insets
            // 读完是 0 —— 于是「离底部 8dp」就变成离**物理屏底** 8dp，Dock 直接压在手势条上，
            // 比别的宿主低一截（日志里：贴吧 Dock 底边 2746 / 屏底 2772，
            // 小红书同一时刻是 2681 / 2772）。
            // 0 在这几种宿主上并不代表"没有系统手势区"，这里补一个手势条高度的兜底，
            // 上限 20dp：既不比系统手势区更高，也不会把 Dock 抬到不贴着底栏。
            float density = act.getResources().getDisplayMetrics().density;
            int id = act.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
            int res = 0;
            if (id > 0) res = act.getResources().getDimensionPixelSize(id);
            int gesture = (int) (20f * density);
            if (res > 0) return Math.min(res, gesture);
            return gesture;
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static void refreshTabs(Activity act, Holder h) {
        DockLayer iso = h.layer;
        if (iso == null) return;
        boolean perfSettlingR = SystemClock.uptimeMillis() < h.perfSettleUntil;
        try {
            boolean real = h.tabs.size() >= 3;
            String pkg = act.getPackageName();
            int count = tabCountOf(h);
            // 0.1.76（用户第 5 条）：京东这类结构固定的底栏，读少的格数按声明补齐。
            int declared = Hosts.forcedTabs(pkg);
            if (declared > count) {
                if (!h.forcedTabsLogged) {
                    h.forcedTabsLogged = true;
                    Glass.log("Dock:" + Hosts.label(pkg) + " 只读出 " + count
                            + " 格，按固定的 " + declared + " 格等分接管");
                }
                count = declared;
            }
            // 原生只有图标的宿主不画文字，跟原生一致。
            boolean nativeLabels = Hosts.nativeLabels(pkg);
            // 先按「原生格数」把每一格读一遍：名字、选中态、身份签名。
            String[] names = new String[count];
            int sig = real ? 0 : 1;
            int selected = -1;
            // 纯＋格（腾讯先锋/小红书中间发布键）不是可选中 tab：它的容器
            // 子树里可能挂着真选中格的 selected 标记，递归 isSelected 会在
            // 中间格先命中，选中图标/文字就跑到＋位置上。扫描时跳过这一格，
            // 让真选中格自己报。闲鱼「卖闲置」是真 tab（keepsPlusName），不跳。
            // 合成中间＋的宿主（快手）：原生下标 2 是真 tab（消息），
            // ＋只存在于显示五格的中间位，扫描不许跳过原生第 2 格。
            boolean syntheticPlus = Hosts.syntheticCenterPlus(pkg)
                    && count >= 5 && (count & 1) == 1 && h.tabs.size() == count - 1;
            int plusMid = (Hosts.inlinePlus(pkg) && !Hosts.keepsPlusName(pkg)
                    && !syntheticPlus
                    && count >= 5 && (count & 1) == 1) ? count / 2 : -1;
            for (int i = 0; i < count && real; i++) {
                if (i >= h.tabs.size()) break;
                View tab = h.tabs.get(i);
                names[i] = labelOf(tab, i, pkg);
                sig = sig * 31 + System.identityHashCode(tab)
                        + (names[i] == null ? 0 : names[i].hashCode());
                if (selected < 0 && i != plusMid && isSelected(tab)) selected = i;
            }
            if (selected == plusMid) selected = -1;
            // 宿主自认选中格探针优先于 isSelected 扫描：快手无标记、
            // currentTab 兜底恒 0 会把精选画成首页；京东只读出 3 格，
            // isSelected 递归会先误命中消息格子树（内容首页、选中在消息）。
            // 探针返回显示格序号（声明格数坐标），表态即为准。
            boolean probeUsed = false;
            try {
                int probe = Hosts.selectedTabProbe(pkg, act, h.bar, h.tabs);
                if (probe >= 0 && probe < count) {
                    selected = probe;
                    probeUsed = true;
                }
            } catch (Throwable ignored) {
            }
            if (selected < 0) selected = currentTab(h.bar);
            // currentTab 读数落在纯＋格同样不可能是真选中（腾讯先锋原生
            // 四格序号里中间位对应的是＋右边的社群）：顺延一格，别把选中
            // 画到＋上。只对 inlinePlus+centerPlusAlways 的固定结构生效。
            if (plusMid >= 0 && selected == plusMid
                    && Hosts.centerPlusAlways(pkg)) {
                selected = Math.min(count - 1, plusMid + 1);
            }
            // 京东只读出 3 格、按声明补齐 5 格：读出格子的序号不是五格序号，
            // 直接套用会把首页的选中画到消息格。补齐时按选中格中心在底栏
            // 宽度中的位置换算到声明格数（同 selectedIndexOf 的中心判据）。
            // 合成＋宿主 selected 是原生下标、tabMap 负责映射到显示格，
            // 不做中心换算（换算出显示坐标再套 tabMap 会错一格）。
            if (!probeUsed && !syntheticPlus && selected >= 0 && declared > h.tabs.size()
                    && selected < h.tabs.size() && h.bar.getWidth() > 0) {
                try {
                    View sv = h.tabs.get(selected);
                    int[] sl = new int[2]; int[] bl = new int[2];
                    sv.getLocationInWindow(sl); h.bar.getLocationInWindow(bl);
                    int cx = sl[0] + sv.getWidth() / 2 - bl[0];
                    int slot = cx * declared / Math.max(1, h.bar.getWidth());
                    selected = Math.max(0, Math.min(declared - 1, slot));
                } catch (Throwable ignored) {}
            }

            // 中间那颗「+」：贴吧 / 闲鱼 / 抖音这类底栏，中间一格是颗发布按钮，
            // 它常常只有一个图形、没有文字（也没有无障碍描述）。
            // 判据很保守：格数是奇数、中间那格一个字都没有、而左右两边都有名字。
            int mid = -1;
            if (real && count >= 5 && (count & 1) == 1 && !Hosts.noCenterPlusSlot(pkg)) {
                mid = count / 2;
                if (mid < h.tabs.size()) {
                    View mv = h.tabs.get(mid);
                    CharSequence md = mv == null ? null : mv.getContentDescription();
                    boolean blank = TextUtils.isEmpty(textOf(mv))
                            && (md == null || md.length() == 0);
                    int named = 0;
                    for (int i = 0; i < count; i++) {
                        if (i == mid) continue;
                        if (names[i] != null && names[i].length() > 0
                                && !names[i].equals(fallbackLabel(i))) named++;
                    }
                    // 只有「真的空格」或者「字面就是发布 / 拍摄 / 卖闲置」才算＋。
                    // 以前只看「空格 + 两边有名字」，快手把「消息」放在中间那一格时，
                    // 消息两个字是有的、可它没有 contentDescription，就被判成空格 ——
                    // 于是消息这一格被当成＋ 拆掉，点消息反而点了＋（用户报的那条）。
                    boolean plusWord = names[mid] != null
                            && FanqieDockIcons.kindOf(names[mid]) == FanqieDockIcons.PLUS;
                    if ((blank || plusWord) && named >= count - 2) {
                        names[mid] = "＋";
                        sig = sig * 31 + 0x5A17;
                    } else {
                        mid = -1;
                    }
                } else {
                    mid = -1;
                }
            }
            // 抖音 / 快手是「四格 + 中间发布键」的固定结构，按固定结构认。
            //
            // 但中间那格必须先确认它「真的是发布键」：空格 / 拍摄 / 发布 / 发视频，
            // 或者它的名字本来就落在 PLUS 那一类。以前这里无条件把中间那格当＋，
            // 快手把「消息」排到中间那一格时，消息就被当成＋ 拆掉 —— 点消息直接跳拍摄页。
            if (real && Hosts.splitPlus(pkg) && count >= 5 && (count & 1) == 1) {
                int want = count / 2;
                String nm = want < names.length ? names[want] : null;
                boolean plusWord = nm != null && FanqieDockIcons.kindOf(nm) == FanqieDockIcons.PLUS;
                boolean blankCell = want < h.tabs.size() && isBlankCell(h.tabs.get(want));
                // 0.1.49：抖音 / 快手这两家的底栏结构是死的 —— 五格、正中间那颗就是发布键。
                // 以前只认「空格 / 字面写着拍摄」，某几版那颗＋的文字是「发视频」或者干脆
                // 读出来是空串以外的占位字，于是判不中 → 不拆 → 五格都画出来，
                // 兜底表按四格填 → 第 4 格（消息）拿到了「我」（用户这版报的正是这个）。
                // 现在只要中间那格不是明确的 tab 词（首页 / 消息 / 我 …），就按发布键拆。
                boolean knownTab = nm != null && isKnownTabWord(nm);
                if (plusWord || blankCell || !knownTab) {
                    mid = want;
                    names[mid] = "＋";
                    sig = sig * 31 + 0x5A17;
                } else {
                    mid = -1;
                }
            }
            // 贴吧的＋是排在中间那一格里的实心块：同样按固定结构认，
            // 不管它的无障碍描述写的是什么。
            //
            // 0.1.54（用户点名小红书）：不再要求 real。小红书底栏偶尔读不出格子名
            // （分页容器换了实例那一瞬），real=false 时这一整段被跳过 —— 中间那格就没画成
            // 圆角方块，变成了空白 / 抓到什么画什么。这一家的底栏结构是死的（五格、正中间
            // 就是发布键），不靠读也认得出来。
            if (Hosts.inlinePlus(pkg) && count >= 5 && (count & 1) == 1 && mid < 0) {
                mid = count / 2;
                // 0.1.52：闲鱼中间那格是「卖闲置」，它有自己的图标和文字 ——
                // 不能像小红书那样把名字改成「＋」，否则用户看到的是「卖变成了加号」。
                // 这里只把它记成「要画实色块的那一格」，名字保持原样。
                if (!Hosts.keepsPlusName(pkg)) names[mid] = "＋";
                sig = sig * 31 + 0x5A17;
            }
            // 给 maskCenterAction 用：中间那格是发布 / + 才去找那颗原生浮动按钮。
            boolean plusSlot = false;
            if (real && count >= 3) {
                int mid2 = count / 2;
                if (mid2 < names.length && names[mid2] != null
                        && FanqieDockIcons.kindOf(names[mid2]) == FanqieDockIcons.PLUS) {
                    plusSlot = true;
                }
            }
            h.centerPlusSlot = plusSlot || (real && Hosts.splitPlus(pkg) && mid < 0
                    && count == 4);
            // 合成＋不在原生格子里：记 -1，点击靠 nativeIndex<0 认，
            // 不许拿原生中间格（消息）当发布键点。
            h.plusNativeIndex = syntheticPlus ? -1 : mid;

            // 抖音 / 快手：把中间那颗＋从一排里拆出去，玻璃只画左边四格。
            // 用户要的形状是「四格一条 + 右边紧挨一颗独立的＋」，跟原生「五格中间＋」不一样。
            //
            // 两种宿主结构都要认：
            //   · 抖音：底栏 5 格，中间那格就是发布键 —— 拆掉它，一排剩 4 格；
            //   · 快手：底栏只报 4 格（发布键是浮在底栏外面的独立按钮，不在 tab 列表里）——
            //     一排本来就是 4 格，右边再补一颗我们自己的＋，点击转发给那颗原生按钮。
            boolean hostSplits = Hosts.splitPlus(pkg);
            // 抖音 / 快手读不到真实格（Compose 底栏、还没布局完）时 real 是 false，
            // 以前 hostSplits 跟着 false —— 于是五格里那个＋原地不动，永远拆不出去，
            // 用户看到的还是「dock 中间一个＋」。这一家的底栏结构是固定的，不依赖 real。
            //
            // 但只有「读不到真实文字」时才按固定结构猜中间那格，
            // 读得到的时候仍走上面那套 plusWord / blankCell 判定（免得把「消息」当＋ 拆了）。
            if (hostSplits && mid < 0 && !real && count >= 5 && (count & 1) == 1) {
                mid = count / 2;
                names[mid] = "＋";
                sig = sig * 31 + 0x5A17;
            }
            // 扇形模式（只抖音）例外：五个控件都要画成球散开，所以＋不单独拆出去，
            // 它就占一排里的那一格（图标 / 文字都按「＋」画，点击转发给原生发布键）。
            // 0.2.0：扇形 Dock 这条实验早就下线了（没有宿主再用），直接把状态收成 false。
            boolean fanHost = false;
            h.fanUi = false;
            boolean split = hostSplits && (mid >= 0 ? count >= 5
                    // 抖音 / 快手：底栏只报 4 格（发布键浮在底栏外），一排 4 格再补一颗。
                    // 贴吧不行 —— 它报 4 格说明宿主自己已经把发布键搬走了（搬到右上角），
                    // 这时候再补一颗就是凭空多出来一个＋。
                    : (count == 4 && !Hosts.fourTabsWithoutPlus(pkg)));
            if (hostSplits || (fanHost && Hosts.splitPlus(pkg))) {
                // 发布键不在 tab 列表里的那种，也得让 maskCenterAction 去找原生那颗按钮。
                h.centerPlusSlot = true;
            }
            h.splitPlusUi = split;
            int shown;
            if (syntheticPlus && mid >= 0) {
                // 显示五格、原生四格：中间合成格 tabMap=-1，
                // 消息/我映射回原生 2/3，选中与点击都不错位。
                shown = count;
                h.tabMap = new int[shown];
                for (int i = 0; i < shown; i++) {
                    h.tabMap[i] = i < mid ? i : (i == mid ? -1 : i - 1);
                }
            } else if (split && mid >= 0) {
                shown = count - 1;
                h.tabMap = new int[shown];
                int k = 0;
                for (int i = 0; i < count; i++) {
                    if (i != mid) h.tabMap[k++] = i;
                }
            } else {
                shown = count;
                h.tabMap = new int[shown];
                for (int i = 0; i < shown; i++) h.tabMap[i] = i;
            }
            h.shownCount = shown;
            int shownSelected = -1;
            if (selected >= 0) {
                for (int i = 0; i < shown; i++) {
                    if (h.tabMap[i] == selected) {
                        shownSelected = i;
                        break;
                    }
                }
            }
            // 兜底：纯＋格永不作选中格（见 plusMid 说明），误读时保留上一格。
            if (plusMid >= 0 && shownSelected == plusMid) {
                shownSelected = (h.lastShownSelected >= 0
                        && h.lastShownSelected != plusMid
                        && h.lastShownSelected < shown)
                        ? h.lastShownSelected
                        : Math.min(shown - 1, plusMid + 1);
            }
            if (h.shownSelected != shownSelected) h.flapStick = 0;
            h.shownSelected = shownSelected;
            // 底栏选中态变了 = 刚切过 tab（不管这一下是用户点原生底栏、还是点我们玻璃转发）。
            //
            // 以前只有「点我们玻璃格子」才置冷却，用户用手指直接点原生底栏切 tab 时没有，
            // 于是新 tab 页被当成「压上来一整页」，收起一下又出来 —— 快手日志里那一串
            // 「内容区换成了新的一页」就是它。现在按选中态自己判，哪条路点进来都算。
            // 选中态变了：原生会换上另一套图标（实心 → 线框 / 线框 → 实心），
            // 这一段窗口内每轮重新取一次，把两套图标各自对应的那一套拿到手。
            if (shownSelected >= 0 && shownSelected != h.iconSelIndex) {
                h.iconSelIndex = shownSelected;
                h.iconRefreshUntil = SystemClock.uptimeMillis() + 2500L;
                h.iconSettleUntil = SystemClock.uptimeMillis() + 700L;
                // 切 tab 后头像可能刚加载完/换了：稳定后主动重抓一次，不等缓存过期。
                if (Hosts.lastTabAvatar(pkg)) {
                    long at = SystemClock.uptimeMillis() + 800L;
                    if (h.avatarRetryAt == 0 || h.avatarRetryAt > at) h.avatarRetryAt = at;
                }
            }
            if (shownSelected >= 0 && h.lastShownSelected >= 0
                    && shownSelected != h.lastShownSelected) {
                h.tabSwitchUntil = SystemClock.uptimeMillis() + 1800L;
                h.pageSwapHits = 0;
                h.fanOpen = false;
                h.fanOpenAt = 0L;
            }
            if (shownSelected >= 0) h.lastShownSelected = shownSelected;

            String[] labels = new String[shown];
            String[] shownNames = new String[shown];
            int[] badges = new int[shown];
            String[] badgeTexts = new String[shown];
            android.graphics.Bitmap[] badgeImages = new android.graphics.Bitmap[shown];
            String[] fixed = Hosts.splitLabels(pkg);
            for (int i = 0; i < shown; i++) {
                int nativeIdx = h.tabMap[i];
                shownNames[i] = nativeIdx >= 0 && nativeIdx < names.length
                        && names[nativeIdx] != null ? names[nativeIdx] : "";
                // 抖音 / 快手：读出来的名字是角标数字（「3」）或者干脆空的时候，
                // 按这一家固定的四格顺序兜住（首页 / 朋友 / 消息 / 我）。
                // 以前兜不住，消息那一格就成了「一个人头图标 + 没有文字」。
                // fixed 是「拆掉＋之后的四格」顺序（首页 / 朋友 / 消息 / 我）。
                // 扇形模式没有拆＋，五格都在，所以第 mid 格之后要往后错一位，
                // 否则「消息」会拿到「我」的名字、最后一格又对不上。
                int fixedIdx = i;
                if (fanHost && mid >= 0 && i > mid) fixedIdx = i - 1;
                if (fixed != null && fixedIdx >= 0 && fixedIdx < fixed.length) {
                    String nm = shownNames[i] == null ? "" : shownNames[i].trim();
                    if (nm.isEmpty() || nm.matches("[0-9+]+")) shownNames[i] = fixed[fixedIdx];
                }
                // 0.1.49：这三家的顺序是固定的，直接按表画（不再「只补空的那几格」）。
                // 抖音那个「消息变成我」就是补格补错位造成的：五格没拆＋，兜底表只有四格，
                // 于是第 4 格拿了兜底表的第 4 项「我」。写死之后不会再错。
                String[] forced = Hosts.fixedLabels(pkg);
                // 格数必须完全对上才覆盖：贴吧哪一版把发布键搬走后只报 4 格时，
                // 五格表不能硬套前四项（那样「消息」会顶掉「小卖部」）。
                // 合成＋（快手）坐标要分清：显示格 mid 是合成＋（nativeIdx=-1），
                // 原生第 mid 格是真 tab「消息」（显示在 mid+1）。旧判据拿
                // nativeIdx==mid 认＋格，把消息格名字改成「＋」、标签清掉，
                // 就是用户报的「消息只有图标没有文字」；＋格认显示坐标。
                boolean plusShownCell = syntheticPlus ? i == mid : nativeIdx == mid;
                if (forced != null && forced.length == shown && i < forced.length
                        && !plusShownCell) {
                    shownNames[i] = forced[i];
                }
                if (plusShownCell && Hosts.keepsPlusName(pkg)) {
                    // 闲鱼中间格是「卖闲置」，有自己的图标和文字：名字保持原样、
                    // 标签照常显示，不能按纯＋格清掉（清掉就只剩一颗没字的圆环）。
                    if (shownNames[i] == null || shownNames[i].trim().isEmpty()
                            || shownNames[i].equals("＋")) {
                        String[] spec = Hosts.tabLabels(pkg);
                        if (spec != null && nativeIdx < spec.length) {
                            shownNames[i] = spec[nativeIdx];
                        }
                    }
                } else if (plusShownCell) {
                    shownNames[i] = "＋";
                }
                labels[i] = nativeLabels ? shownNames[i] : "";
                boolean plusCell = plusShownCell;
                if (plusCell && !Hosts.keepsPlusName(pkg)) {
                    labels[i] = "";   // ＋ 那一格只画块，不写字
                }
                if (plusCell && Hosts.plusNoLabel(pkg)) {
                    labels[i] = "";   // 闲鱼卖闲置：只要图标不要文字（名字内部识别保留）
                }
                if (perfSettlingR && h.perfBadgeCache != null
                    && h.perfBadgeCache.length == shown) {
                badges[i] = h.perfBadgeCache[i];
                badgeTexts[i] = h.perfBadgeTextCache == null ? null : h.perfBadgeTextCache[i];
                badgeImages[i] = h.perfBadgeImageCache == null ? null : h.perfBadgeImageCache[i];
            } else {
                badges[i] = real && nativeIdx >= 0 && nativeIdx < h.tabs.size()
                        ? badgeOf(h.tabs.get(nativeIdx), shownNames[i], badgeTexts, badgeImages, i) : 0;
            }
            }

            if (!perfSettlingR) {
                h.perfBadgeCache = badges.clone();
                h.perfBadgeTextCache = badgeTexts.clone();
                h.perfBadgeImageCache = badgeImages.clone();
            }
            try {
                h.shownName = (shownSelected >= 0 && shownSelected < shownNames.length)
                        ? shownNames[shownSelected] : null;
            } catch (Throwable ignored) {
                h.shownName = null;
            }

            // 视频页判定只作兜底用：真视频帧抓进 backdrop 就照常模糊；
            // 抓不到帧时 pushBackdrop 透明兜底，不拿黑块合成灰板。
            // 视频流格（feedCollapseTab）即视频页；抖音首页频道/番茄等
            // 格序读不准的走 onFeedCollapsePage 探针（与收起同一证据）。
            h.videoPage = onFeedTabOf(act, h);

            if (!real) {
                    for (int i = 0; i < shown; i++) labels[i] = nativeLabels ? fallbackLabel(i) : "";
            }
            // 图标：一格两套（线性 / 实心）。
            //
            // 用户要的观感是一条：**高亮那一格是原生实心（着色），其余格是原生线性**。
            // 以前的逻辑只认「未选中时抓到的那一份」，选中格永远顶着线框 → 看起来就是
            // 「选中了还是线稿」。现在两套分开存，渲染层按当前高亮挑，互不覆盖。
            boolean missingLine = false;
            if (h.icons != null) {
                for (int i = 0; i < h.icons.length; i++) {
                    if (h.icons[i] == null) {
                        missingLine = true;
                        break;
                    }
                }
            }
            // 高亮那一格还没有实心版：立刻补一次（切 tab 后它已经是实心态了）。
            boolean missingFill = false;
            if (shownSelected >= 0) {
                if (h.iconFills == null || h.iconFills.length != shown
                        || h.iconFills[shownSelected] == null) {
                    missingFill = true;
                }
            }
            // 图标全部自绘：不再有「周期重取原生图」这回事，位图本身带缓存，
            // 只在格数 / 标签 / 宿主变了时才重建一次。
            boolean avatarHost = Hosts.lastTabAvatar(pkg);
            boolean avatarRetry = avatarHost && h.avatarRetryAt > 0
                    && SystemClock.uptimeMillis() >= h.avatarRetryAt;
            boolean needIcons = h.icons == null || sig != h.tabsSig
                    || h.icons.length != shown
                    || missingLine || missingFill || avatarRetry;
            // 性能优化：沉降期已有图标就延后重建（头像/实心版沉降后补），不抢切格当帧。
            if (needIcons && perfSettlingR && h.icons != null
                    && h.icons.length == shown && !missingLine) needIcons = false;
            if (needIcons) {
                {
                    Bitmap[] lines = new Bitmap[shown];
                    Bitmap[] fills = new Bitmap[shown];
                    boolean[] keeps = new boolean[shown];
                    boolean[] avatars = new boolean[shown];
                    boolean[] keepLines = new boolean[shown];
                    float[] sizes = new float[shown];
                    int haveLine = 0, haveFill = 0;
                    // 0.1.27：图标全部自绘，不再从宿主底栏截图取图。
                    // 形状按各家原生那一颗画（HostIcons 里每个宿主一张顺序表），
                    // 未点击 = 线性，点击 / 拖动高亮 = 实心，颜色一律交给渲染层。
                    float density = h.bar.getResources().getDisplayMetrics().density;
                    for (int i = 0; i < shown; i++) {
                        String nm = (shownNames != null && i < shownNames.length)
                                ? shownNames[i] : null;
                        if (nm == null || nm.length() == 0) {
                            nm = (i < labels.length) ? labels[i] : null;
                        }
                        // 形状：宿主自己那份图标（内建原生矢量优先，其次它当前的 drawable）。
                        int nativeIdx2 = (h.tabMap != null && i < h.tabMap.length)
                                ? h.tabMap[i] : i;
                        View cell = (h.tabs != null && nativeIdx2 >= 0
                                && nativeIdx2 < h.tabs.size()) ? h.tabs.get(nativeIdx2) : null;
                        // 注意：shownSelected 是「可见格」序号，不是原生格序号，
                        // 这里必须拿 i 比，不能拿 nativeIdx2 比 —— 比错了会把选中格的
                        // 实心图标存进线性那一格，切 tab 后整排图标看着就错位了。
                        // 图标恒 24dp（用户定统一大小，不再探测原生尺寸）；
                        // sizes 只记中间格例外（闲鱼 60dp / 抖音宽形＋）。
                        // 合成＋只认显示格 mid：原生第 mid 格是消息，
                        // 拿 nativeIdx2==mid 会把消息图标一起放大。
                        if ((syntheticPlus ? i == mid : nativeIdx2 == mid)
                                && Hosts.plusIconSizeDp(pkg) > 0f) {
                            sizes[i] = Hosts.plusIconSizeDp(pkg);
                        }
                        FanqieIconPick.put(pkg, nm, i, shown, density, cell,
                                i == shownSelected, null, lines, fills, keeps, avatars);
                        // keepsIconFill 的宿主实心态本身带品牌色，选中保留原色，
                        // 不要被强调色再染一遍。
                        if (Hosts.keepsIconFill(pkg)) keeps[i] = true;
                        if (Hosts.keepsIconLine(pkg)) keepLines[i] = true;
                        // 中间官方造型（抖音双色＋/快手橙块＋）原色两态，
                        // 其余格 Remix 图标照常着色。
                        if (Hosts.keepsCenterIcon(pkg) && shown >= 5
                                && (shown & 1) == 1 && i == shown / 2) {
                            keeps[i] = true;
                            keepLines[i] = true;
                        }
                        if (lines[i] != null) haveLine++;
                        if (fills[i] != null) haveFill++;
                    }
                    if (avatarHost) {
                        boolean gotAvatarRaw = shown > 0 && avatars[shown - 1];
                        // 这次重建没拿到头像（格子暂时认不出 / 抓空），但上一批
                        // 图标里末格是好头像：原样搬过来，不许被 person 兜底覆盖。
                        // IconPick 那边还有一份按包名保留的，这里管 cell 为 null
                        // 根本没走抓取的那条路。
                        if (!gotAvatarRaw && shown > 0 && h.icons != null
                                && h.icons.length == shown && h.iconAvatar != null
                                && h.iconAvatar.length == shown
                                && h.iconAvatar[shown - 1]
                                && h.icons[shown - 1] != null) {
                            lines[shown - 1] = h.icons[shown - 1];
                            fills[shown - 1] = h.iconFills != null
                                    && h.iconFills.length == shown
                                    && h.iconFills[shown - 1] != null
                                    ? h.iconFills[shown - 1] : h.icons[shown - 1];
                            keeps[shown - 1] = true;
                            avatars[shown - 1] = true;
                        }
                        // 显示着头像 ≠ 这次抓到了：可能是保留的旧图在顶
                        // （IconPick 抓空返回上一份，或上面刚搬过来的）。
                        // 只有这次重建真走抓取且成功才等 60 秒刷新；
                        // 顶着旧图/没抓到都继续短间隔退避重试，直到抓到新的。
                        boolean freshAvatar = gotAvatarRaw && FanqieIconPick.avatarFresh(pkg);
                        if (freshAvatar) {
                            // 抓到了：60 秒后刷新一次（换头像）；日志只在刚抓到时打。
                            h.avatarRetryAt = SystemClock.uptimeMillis() + 60000L;
                            h.avatarRetryGap = 1000L;
                            if (!h.avatarWasOk) Glass.log("Dock:末格头像已抓到");
                        } else {
                            // 没抓到（头像还没加载完/这次抓空）：退避重试，
                            // 1s 起翻倍、10s 封顶，不等 60 秒缓存。
                            h.avatarRetryAt = SystemClock.uptimeMillis() + h.avatarRetryGap;
                            h.avatarRetryGap = Math.min(10000L, h.avatarRetryGap * 2);
                        }
                        h.avatarWasOk = freshAvatar;
                    }
                    h.icons = lines;
                    h.iconFills = fills;
                    h.iconKeep = keeps;
                    h.iconAvatar = avatars;
                    h.iconKeepLine = keepLines;
                    h.iconSizes = sizes;
                    // 标签恒 12sp（图标恒 24dp，全宿主统一；个别家自家声明调小）。
                    h.labelTextSizeSp = Hosts.labelTextSizeSp(act.getPackageName());
                    if (h.iconLoggedSig != sig) {
                        h.iconLoggedSig = sig;
                        // 一行诊断：这次到底取到了几格、其中几格有实心版。
                        Glass.log("Dock:图标 " + shown + " 格（线性 " + haveLine
                                + " · 实心 " + haveFill
                                + " · 取不到 " + Math.max(0, shown - haveLine) + "）");
                    }
                }
                h.tabsSig = sig;
            }
            // 只有真的变了才推给渲染层：每 200ms 无脑 setTabs 会让 Compose 每 200ms 重组一次，
            // 五格图标的进程里这就是实打实的掉帧来源（微信那边用户已经明确说卡了）。
            int pushSig = 17;
            for (int i = 0; i < shown; i++) pushSig = pushSig * 31 + labels[i].hashCode();
            pushSig = pushSig * 31 + Math.max(0, shownSelected);
            pushSig = pushSig * 31 + System.identityHashCode(h.icons);
            // 玻璃层重建过（换节点 / 重挂）也要重推一次，否则新层上是空的。
            pushSig = pushSig * 31 + System.identityHashCode(h.layer);
            if (pushSig != h.tabsPushSig) {
                h.tabsPushSig = pushSig;
                iso.setTabs(labels, h.icons, Math.max(0, shownSelected));
            }
            int fillSig = System.identityHashCode(h.iconFills) * 31
                    + System.identityHashCode(h.iconKeep)
                    + System.identityHashCode(h.iconAvatar)
                    + System.identityHashCode(h.iconKeepLine)
                    + System.identityHashCode(h.iconSizes)
                    + Float.floatToIntBits(h.labelTextSizeSp)
                    + System.identityHashCode(h.layer);
            if (fillSig != h.fillPushSig && h.iconFills != null && h.iconKeep != null) {
                h.fillPushSig = fillSig;
                iso.setTabFills(h.iconFills, h.iconKeep);
                iso.setTabAvatars(h.iconAvatar);
                iso.setTabKeepLineColors(h.iconKeepLine);
                iso.setIconSizes(h.iconSizes);
                iso.setLabelTextSizeSp(h.labelTextSizeSp);
            }

            // 角标：抖音「消息」那种未读数。数字变了才重传（含变回 0 清掉）；
            // 玻璃层重建也要重传，否则新层角标状态和签名对不上。
            int badgeSig = 17;
            for (int i = 0; i < shown; i++) {
                badgeSig = badgeSig * 31 + badges[i];
                badgeSig = badgeSig * 31 + (badgeTexts[i] == null ? 0 : badgeTexts[i].hashCode());
                badgeSig = badgeSig * 31 + System.identityHashCode(badgeImages[i]);
            }
            badgeSig = badgeSig * 31 + System.identityHashCode(h.layer);
            if (badgeSig != h.badgeSig) {
                h.badgeSig = badgeSig;
                iso.setBadges(badges);
                iso.setBadgeTexts(badgeTexts);
                iso.setBadgeImages(badgeImages);
                Glass.log("Dock:角标=" + java.util.Arrays.toString(badges));
                com.hoverbar.app.Evidence.ok("角标", 0L, "hook:badge", "Dock");
            }

            // 「＋」：抖音 / 快手是右边一颗独立的实色按钮；贴吧是排在中间那一格的实色块。
            int plusColor = Hosts.accent(pkg);
            if (plusColor == 0) plusColor = hostAccent(act, h);
            // 抖音：右边那颗独立按钮画成纯相机图标、不带文字（用户点名）。
            // 快手没提，保持加号。
            iso.setPlusCamera(false);
            // 小红书：中间那颗固定「圆角方块 + ＋」，不跟抓到的图标走（0.1.54）。
            iso.setPlusSquare(Hosts.plusSquareGlyph(pkg));
            iso.setPlusWide(Hosts.plusWideGlyph(pkg));
            iso.setIconBounce(Hosts.iconBounce(pkg));
            if (split) {
                iso.setPlus(plusColor, -1);
            } else if (fanHost && mid >= 0) {
                // 扇形：＋ 就是散开的那颗球，告诉渲染层它在第几格。
                iso.setPlus(plusColor, mid);
            } else if (real && mid >= 0 && Hosts.inlinePlus(pkg)) {
                // 0.1.52：闲鱼的中间格不一定是「发布键」，但它照样要画成那颗黄色按钮，
                // 所以这里不再要求 plusSlot（别人一律没有 inlinePlus，不受影响）。
                iso.setPlus(plusColor, mid);
            } else {
                iso.setPlus(0, -1);
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-tabs", "QQ:同步导航状态失败 " + t);
        }
    }

    /**
     * 这一格文字是不是「明确的 tab 名」。
     *
     * 抖音 / 快手拆中间那颗发布键时用：正中间那格如果不是任何已知的 tab 名，
     * 就按发布键处理。以前只认「空格」，某几版读出来是个占位字，就判不中了。
     */
    private static boolean isKnownTabWord(String nm) {
        if (nm == null) return false;
        String s = nm.trim();
        if (s.isEmpty()) return false;
        String[] words = {"首页", "朋友", "消息", "我", "我的", "精选", "发现", "进吧",
                "小卖部", "视频", "购物车", "个人中心", "推荐", "聊天", "书城", "书架",
                "短剧", "同城", "卖闲置", "得物", "购买", "社区", "游戏", "文件",
                "相册", "订阅", "资料库", "逛逛", "热搜", "关注"};
        for (String w : words) if (s.equals(w) || s.contains(w)) return true;
        return false;
    }

    /** 视频流页面里的「静态页」标签：这几个 tab 背后不是视频，照常采背景。 */
    private static boolean isStaticTab(String label) {
        if (label == null) return false;
        String s = label.trim();
        return s.contains("消息") || s.contains("私信") || s.contains("通知")
                || s.equals("我") || s.contains("我的") || s.contains("个人中心")
                || s.contains("设置");
    }

    /**
     * 这一格是不是「什么都没写」的按钮格（中间那颗发布键通常就是这样：
     * 只有一个图形，没有文字、也没有无障碍描述）。
     *
     * 注意「没文字」不等于「空格」：快手把「消息」排在中间那一格时，它是有文字的，
     * 只是没有 contentDescription —— 以前只看 contentDescription，就把它当成空格了。
     */
    private static boolean isBlankCell(View v) {
        if (v == null) return true;
        try {
            if (!TextUtils.isEmpty(textOf(v))) return false;
            CharSequence cd = v.getContentDescription();
            return TextUtils.isEmpty(cd);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 这一格里有没有未读角标（纯数字的小 TextView），有就返回数字。
     *
     * 抖音原生底栏的角标是贴在图标右上角的一个小红点 + 数字。我们把原生底栏画透明之后
     * 那个数字跟着一起没了，玻璃上就没角标了。这里把数字读出来，交给渲染层画回去。
     */
    // 角标识别（2026-12-19 用户定：现在就接，不等自然出现未读再抓）：
    // 逐格扫原生格子树，数字/纯红点/自绘指示器都认，挂回同格。
    // 编码：0 无、-1 纯红点、-2 文字（badgeTexts 同格）、-3 图片（badgeImages 同格）、
    // 1~99 数字、100 = 99+。实时跟随原生：每轮刷新重扫，出现/变化/消失同步，
    // 消失即清零不残留（签名含全形态，见各调用点）。
    // 落点门按 2026-12-19 用户清单（见 badgeIsMessageTab）；没念到的格不画。
    // 运营数字（券额/金币/折扣）靠位置
    // （图标右上）+ 小字号 + 红底/红字特征过滤，不靠写死格名。
        private static final java.util.HashMap<String, String> lastBadgeDiagMap =
            new java.util.HashMap<String, String>();
    private static final java.util.HashMap<String, Long> lastBadgeDiagAt =
            new java.util.HashMap<String, Long>();

    private static int badgeOf(View tab, String label,
            String[] badgeTexts, android.graphics.Bitmap[] badgeImages, int idx) {
        if (badgeTexts != null && idx >= 0 && idx < badgeTexts.length) badgeTexts[idx] = null;
        if (badgeImages != null && idx >= 0 && idx < badgeImages.length) badgeImages[idx] = null;
        if (tab == null || !badgeIsMessageTab(label)) return 0;
        try {
            float density = tab.getResources().getDisplayMetrics().density;
            if (density <= 0f) density = 1f;
            int[] tabLoc = new int[2];
            tab.getLocationOnScreen(tabLoc);
            int tabW = tab.getWidth(), tabH = tab.getHeight();
            int best = 0;
            int bestScore = -1;
            // 数字优先于红点：原生同格红点+数字并存，数字常是白字、红底在父层药丸上，
            // 只看 TextView 自身背景会因「白字无红底」被拒，红点先占。被特征门拒的数字
            // 先记下，同格确有红点时数字胜出。
            int rejectedNum = 0;
            String rejectedNumDiag = "";
            boolean dot = false;
            String bestText = null;
            android.graphics.Bitmap bestImage = null;
            String diag = "";
            StringBuilder cand = new StringBuilder();
            int candN = 0;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(tab);
            int budget = 120;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v.getVisibility() != View.VISIBLE
                        || FanqieSelfMask.effectiveAlpha(v) <= 0.02f
                        || Math.abs(v.getScaleX()) <= 0.01f
                        || Math.abs(v.getScaleY()) <= 0.01f) {
                    continue;
                }
                // contentDescription / stateDescription 未读数：格本身与任意子层都查
                // （Compose 语义多落在 contentDescription，Material 角标也常写这里）。
                {
                    int cdNum = badgeDescCount(v);
                    if (cdNum > 0 && cdNum != best) {
                        int sc = 60 + (v == tab ? 0 : 5);
                        if (sc > bestScore) {
                            best = cdNum;
                            bestScore = sc;
                            diag = v.getClass().getSimpleName() + " 描述未读=" + cdNum;
                        }
                    }
                    int ovNum = badgeOverlayCount(v);
                    if (ovNum > 0) {
                        int sc = 90;
                        if (sc > bestScore) {
                            best = ovNum;
                            bestScore = sc;
                            diag = v.getClass().getSimpleName() + " BadgeDrawable=" + ovNum;
                        }
                    } else if (ovNum == -1 && best == 0) {
                        dot = true;
                        if (diag.length() == 0) {
                            diag = v.getClass().getSimpleName() + " BadgeDrawable红点";
                        }
                    }
                }
                if (v != tab && v.getWidth() > 0 && v.getHeight() > 0) {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    float wDp = v.getWidth() / density;
                    float hDp = v.getHeight() / density;
                    float cx = tabW > 0 ? (loc[0] + v.getWidth() / 2f - tabLoc[0]) / tabW : 0.6f;
                    float cy = tabH > 0 ? (loc[1] + v.getHeight() / 2f - tabLoc[1]) / tabH : 0.3f;
                    String hint = badgeNameHint(v);
                    boolean strongHint = badgeStrongHint(hint);
                    boolean weakHint = hint.length() > 0 && !strongHint;
                    // 位置门收紧：角标在图标右上象限。强名字可放宽一档，
                    // 其余必须 cx>=0.52 且 cy<=0.55，挡图标本体/标签/选中指示。
                    boolean upperRight = strongHint
                            ? (cx >= 0.42f && cy <= 0.65f)
                            : (cx >= 0.52f && cy <= 0.55f);
                    boolean labelZone = cy > 0.62f;
                    int bgColor = badgeDrawableColor(v.getBackground());
                    int fgColor = badgeDrawableColor(v.getForeground());
                    boolean redBg = badgeIsBadgeColor(bgColor) || badgeIsBadgeColor(fgColor);
                    if (!redBg) {
                        // 红底药丸常在父/祖父层，数字 TextView 自身透明。
                        View anc = v.getParent() instanceof View ? (View) v.getParent() : null;
                        for (int ai = 0; anc != null && anc != tab && ai < 2; ai++) {
                            if (badgeIsBadgeColor(badgeDrawableColor(anc.getBackground()))
                                    || badgeIsBadgeColor(badgeDrawableColor(anc.getForeground()))) {
                                redBg = true;
                                break;
                            }
                            anc = anc.getParent() instanceof View ? (View) anc.getParent() : null;
                        }
                    }
                    String cls = v.getClass().getSimpleName();
                    String geo = Math.round(wDp) + "x" + Math.round(hDp) + "dp @"
                            + Math.round(cx * 100) + "%," + Math.round(cy * 100) + "%";
                    if (v instanceof TextView) {
                        TextView tv = (TextView) v;
                        CharSequence t = tv.getText();
                        String s = t == null ? "" : t.toString().trim();
                        float textSp = tv.getTextSize() / density;
                        boolean redText = badgeIsBadgeColor(tv.getCurrentTextColor());
                        boolean whiteText = badgeIsWhite(tv.getCurrentTextColor());
                        boolean isLabel = label != null && s.equals(label.trim());
                        int num = badgeParseCount(s, label);
                        if (num > 0 && !isLabel) {
                            boolean unreadWord = s.contains("未读") || s.contains("新消息")
                                    || s.toLowerCase(java.util.Locale.ROOT).contains("unread");
                            // 数字必须有角标特征：红底/红字/强名字/未读文案。
                            // 小字号 alone 不再算（运营小数字误报源）。
                            boolean feature = redBg || redText || strongHint || unreadWord;
                            String reject = null;
                            if (!upperRight) reject = "位置";
                            else if (labelZone) reject = "标签区";
                            else if (wDp > 42f || hDp > 26f) reject = "尺寸";
                            else if (textSp > 15f) reject = "字号";
                            else if (!feature) reject = "无红底红字名字";
                            else if (whiteText && !redBg && !strongHint) reject = "白字无红底";
                            if (reject == null) {
                                int sc = 50 + (redBg ? 25 : 0) + (redText ? 15 : 0)
                                        + (strongHint ? 20 : 0) + (unreadWord ? 20 : 0)
                                        + (cx >= 0.6f ? 5 : 0);
                                if (sc > bestScore) {
                                    best = num;
                                    bestScore = sc;
                                    diag = cls + " \"" + s + "\" " + geo
                                            + (redBg ? " 红底" : "") + (redText ? " 红字" : "")
                                            + (hint.length() > 0 ? " " + hint : "");
                                }
                            } else {
                                if (("无红底红字名字".equals(reject) || "白字无红底".equals(reject))
                                        && num > rejectedNum) {
                                    rejectedNum = num;
                                    rejectedNumDiag = cls + " \"" + s + "\" " + geo
                                            + " 数字优先(红点同格)";
                                }
                                if (candN < 4) {
                                candN++;
                                cand.append(" [拒:").append(cls).append(" \"").append(s)
                                        .append("\" ").append(geo).append(" ").append(reject)
                                        .append(hint.length() > 0 ? " " + hint : "").append("]");
                                }
                            }
                        } else if (best == 0 && bestText == null && s.length() >= 1
                                && s.length() <= 6 && !isLabel
                                && badgeParseCount(s, label) == 0) {
                            // 文字角标：红底药丸或强名字才认；无红底时运营文案过滤。
                            boolean operational = badgeOperationalText(s);
                            String reject = null;
                            if (!upperRight) reject = "位置";
                            else if (labelZone) reject = "标签区";
                            else if (wDp > 56f || hDp > 26f || textSp > 13f) reject = "尺寸字号";
                            else if (!redBg && !strongHint) reject = "无红底强名字";
                            else if (operational && !redBg) reject = "运营文案";
                            else if ((tv.getCurrentTextColor() >>> 24) == 0) reject = "字透明";
                            if (reject == null) {
                                bestText = s;
                                diag = cls + " 文字\"" + s + "\" " + geo
                                        + (redBg ? " 红底" : "")
                                        + (hint.length() > 0 ? " " + hint : "");
                            } else if ((redBg || redText || hint.length() > 0) && candN < 4) {
                                candN++;
                                cand.append(" [拒:").append(cls).append(" 文字\"").append(s)
                                        .append("\" ").append(geo).append(" ").append(reject)
                                        .append(hint.length() > 0 ? " " + hint : "").append("]");
                            }
                        }
                    }
                    // 纯红点 / 图片 / 自绘指示器。
                    boolean hasText = v instanceof TextView
                            && ((TextView) v).getText() != null
                            && ((TextView) v).getText().toString().trim().length() > 0;
                    boolean tintRed = false;
                    if (v instanceof ImageView) {
                        try {
                            android.content.res.ColorStateList tint =
                                    ((ImageView) v).getImageTintList();
                            tintRed = tint != null && badgeIsBadgeColor(tint.getDefaultColor());
                        } catch (Throwable ignored) {
                        }
                        if (!tintRed) {
                            tintRed = badgeIsBadgeColor(badgeDrawableColor(
                                    ((ImageView) v).getDrawable()));
                        }
                    }
                    boolean smallDot = wDp >= 3.5f && wDp <= 18f && hDp >= 3.5f && hDp <= 18f
                            && wDp <= hDp * 1.9f && hDp <= wDp * 1.9f;
                    // 图标本体：20dp 以上居中 ImageView 无强名字 = tab 图标，不是角标。
                    boolean iconItself = v instanceof ImageView && !strongHint
                            && wDp >= 19f && cx < 0.68f;
                    boolean selectedBar = wDp > hDp * 3f || cy > 0.72f;
                    if (!hasText && best == 0 && (smallDot || strongHint || weakHint
                            || redBg || tintRed)) {
                        String reject = null;
                        if (!upperRight) reject = "位置";
                        else if (labelZone) reject = "标签区";
                        else if (iconItself) reject = "图标本体";
                        else if (selectedBar && !strongHint) reject = "选中指示";
                        else if (wDp > 32f || hDp > 32f) reject = "尺寸";
                        else if (!redBg && !tintRed && !strongHint) reject = "无红色强名字";
                        if (reject == null) {
                            if (bestImage == null && v instanceof ImageView
                                    && wDp <= 22f && hDp <= 22f
                                    && (strongHint || cx >= 0.58f)) {
                                android.graphics.drawable.Drawable src =
                                        ((ImageView) v).getDrawable();
                                if (src != null) {
                                    bestImage = badgeCopyDrawable(src,
                                            v.getWidth(), v.getHeight());
                                    if (bestImage != null) {
                                        diag = cls + " 图片 " + geo
                                                + (hint.length() > 0 ? " " + hint : "");
                                    }
                                }
                            }
                            dot = true;
                            if (diag.length() == 0) {
                                diag = cls + " 红点 " + geo
                                        + (redBg ? " 红底" : "") + (tintRed ? " 红图" : "")
                                        + (hint.length() > 0 ? " " + hint : "");
                            }
                        } else if ((redBg || tintRed || hint.length() > 0) && candN < 4) {
                            candN++;
                            cand.append(" [拒:").append(cls).append(" 点 ").append(geo)
                                    .append(" ").append(reject)
                                    .append(hint.length() > 0 ? " " + hint : "").append("]");
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            if (best == 0 && dot && rejectedNum > 0) {
                best = rejectedNum;
                diag = rejectedNumDiag;
            }
            // 角标优先级顺序（用户 2026-12-19 定，21 家统一）：数字 > 红点 > 文字 > 图片。
            int result = best > 0 ? best
                    : (dot ? -1
                    : (bestText != null ? -2 : (bestImage != null ? -3 : 0)));
            if (result == -2 && badgeTexts != null && idx >= 0
                    && idx < badgeTexts.length) badgeTexts[idx] = bestText;
            if (result == -3 && badgeImages != null && idx >= 0
                    && idx < badgeImages.length) badgeImages[idx] = bestImage;
            // 诊断：每格变化时打（含拒绝候选），无变化 60s 限频打一次，
            // 用户打开一圈日志即可逐家判漏/错原因，不用逐个描述。
            String key = label + "=" + result
                    + (diag.length() > 0 ? " " + diag : " 无候选") + cand;
            long now = System.currentTimeMillis();
            String prev = lastBadgeDiagMap.get(label);
            Long prevAt = lastBadgeDiagAt.get(label);
            if (!key.equals(prev) || prevAt == null || now - prevAt > 60000L) {
                lastBadgeDiagMap.put(label, key);
                lastBadgeDiagAt.put(label, now);
                Glass.log("番茄:角标识别 " + key);
            }
            return result;
        } catch (Throwable t) {
            Glass.warnOnce("badge-scan-番茄",
                    "番茄角标扫描失败 label=" + label + ": " + t);
            return 0;
        }
    }

    private static boolean badgeStrongHint(String hint) {
        return hint.startsWith("badge") || hint.startsWith("reddot")
                || hint.startsWith("red_dot") || hint.startsWith("unread")
                || hint.startsWith("msgview") || hint.startsWith("notice")
                || hint.startsWith("optindicator");
    }

    private static boolean badgeOperationalText(String s) {
        String low = s.toLowerCase(java.util.Locale.ROOT);
        return s.contains("元") || s.contains("折") || s.contains("券")
                || s.contains("金币") || s.contains("积分") || s.contains("%")
                || s.contains("¥") || s.contains("￥") || s.contains("免费")
                || s.contains("直播") || s.contains("热") || s.contains("荐")
                || low.equals("new") || low.equals("hot") || low.equals("live");
    }

    /** contentDescription/stateDescription 里的未读数（Compose 语义常落这里）。 */
    private static int badgeDescCount(View v) {
        try {
            CharSequence cd = v.getContentDescription();
            int n = badgeParseUnreadDesc(cd == null ? null : cd.toString());
            if (n > 0) return n;
            try {
                java.lang.reflect.Method m =
                        v.getClass().getMethod("getStateDescription");
                Object sd = m.invoke(v);
                if (sd != null) return badgeParseUnreadDesc(sd.toString());
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static int badgeParseUnreadDesc(String s) {
        if (s == null || s.length() == 0 || s.length() > 80) return 0;
        String low = s.toLowerCase(java.util.Locale.ROOT);
        boolean unread = s.contains("未读") || s.contains("新消息")
                || low.contains("unread") || low.contains("new message")
                || low.contains("badge");
        if (!unread) return 0;
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("(\\d{1,3})\\s*\\+?").matcher(s);
        if (!m.find()) return 0;
        try {
            int n = Integer.parseInt(m.group(1));
            if (n <= 0) return 0;
            return (s.contains("+") || n > 99) ? 100 : n;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** Material BadgeDrawable 在 View overlay 里，反射读数；-1=无数字红点，0=无。 */
    private static int badgeOverlayCount(View v) {
        try {
            Object overlay = v.getOverlay();
            if (overlay == null) return 0;
            java.util.Iterator it = (java.util.Iterator) overlay.getClass()
                    .getMethod("iterator").invoke(overlay);
            while (it.hasNext()) {
                android.graphics.drawable.Drawable d =
                        (android.graphics.drawable.Drawable) it.next();
                if (d == null) continue;
                String cn = d.getClass().getName();
                if (!cn.contains("BadgeDrawable") && !cn.contains("Badge")) continue;
                try {
                    java.lang.reflect.Method vis = d.getClass().getMethod("isVisible");
                    Object vo = vis.invoke(d);
                    if (vo instanceof Boolean && !((Boolean) vo).booleanValue()) continue;
                } catch (Throwable ignored) {
                }
                try {
                    java.lang.reflect.Method has = d.getClass().getMethod("hasNumber");
                    Object ho = has.invoke(d);
                    if (ho instanceof Boolean && ((Boolean) ho).booleanValue()) {
                        java.lang.reflect.Method get = d.getClass().getMethod("getNumber");
                        Object no = get.invoke(d);
                        if (no instanceof Number) {
                            int n = ((Number) no).intValue();
                            if (n > 0) return n > 99 ? 100 : n;
                        }
                    }
                } catch (Throwable ignored) {
                }
                return -1;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** 角标红/橙/粉：比 badgeIsRed 宽一档，认橙色角标，仍挡品牌灰/蓝。 */
    private static boolean badgeIsBadgeColor(int c) {
        if (badgeIsRed(c)) return true;
        if ((c >>> 24) == 0) return false;
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return r >= 185 && r > g + 45 && r > b + 45 && g <= 190;
    }

/** 落点门（2026-12-19 用户清单）：番茄无消息格，只接我的/赚钱两格。没念到的格一律不接。 */
    private static boolean badgeIsMessageTab(String label) {
        if (label == null) return false;
        String s = label.trim();
        return s.equals("我的") || s.equals("赚钱");
    }

    /** 解析角标数字：纯数字/99+/「3 条未读」/「未读消息 3」；运营文案返回 0。 */
    private static int badgeParseCount(String s, String label) {
        if (s == null || s.length() == 0 || s.length() > 16) return 0;
        if (label != null && s.equals(label)) return 0;
        if (s.contains("元") || s.contains("折") || s.contains("券")
                || s.contains("金币") || s.contains("%") || s.contains("¥")
                || s.contains("￥")) return 0;
        boolean unread = s.contains("未读") || s.contains("新消息")
                || s.toLowerCase(java.util.Locale.ROOT).contains("unread");
        String num = s.replaceAll("[^0-9]", "");
        if (num.length() == 0 || num.length() > 4) return 0;
        boolean pure = s.matches("[0-9]+\\+?");
        if (!pure && !unread) return 0;
        if (!pure && s.replaceAll("[0-9+\\s]", "").length() > 6) return 0;
        try {
            int n = Integer.parseInt(num);
            if (n <= 0) return 0;
            if (s.contains("+") || n > 99) return 100;
            return n;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // 图片角标复制缓存：同一 Drawable 对象+同尺寸复用同一 Bitmap，
    // 签名才稳定，不会每轮刷新都重推渲染层；宿主换 Drawable 即重新复制。
    private static android.graphics.drawable.Drawable lastBadgeSrc;
    private static android.graphics.Bitmap lastBadgeBmp;
    private static int lastBadgeW;
    private static int lastBadgeH;

    /** 复制原生角标 Drawable 成 Bitmap（新实例+mutate 防共享状态）；失败返回 null 退红点。 */
    private static android.graphics.Bitmap badgeCopyDrawable(
            android.graphics.drawable.Drawable src, int wPx, int hPx) {
        try {
            int w = Math.max(1, Math.min(96, wPx));
            int h = Math.max(1, Math.min(96, hPx));
            if (src == lastBadgeSrc && lastBadgeBmp != null
                    && w == lastBadgeW && h == lastBadgeH) return lastBadgeBmp;
            android.graphics.drawable.Drawable copy = src.getConstantState() != null
                    ? src.getConstantState().newDrawable() : src;
            copy = copy.mutate();
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                    w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bmp);
            copy.setBounds(0, 0, w, h);
            copy.draw(canvas);
            lastBadgeSrc = src;
            lastBadgeBmp = bmp;
            lastBadgeW = w;
            lastBadgeH = h;
            return bmp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 类名/资源名里的角标语义（badge/red/dot/unread/msg/indicator）。 */
    private static String badgeNameHint(View v) {
        try {
            String name = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            String simple = name.substring(name.lastIndexOf('.') + 1);
            String idName = "";
            try {
                if (v.getId() != View.NO_ID) {
                    idName = v.getResources().getResourceEntryName(v.getId())
                            .toLowerCase(java.util.Locale.ROOT);
                }
            } catch (Throwable ignored) {
            }
            String all = simple + " " + idName;
            String[] keys = {"badge", "reddot", "red_dot", "unread", "msgview",
                    "optindicator", "notice", "indicator", "dot"};
            for (String k : keys) {
                if (all.contains(k)) return k + "(" + simple
                        + (idName.length() > 0 ? "/" + idName : "") + ")";
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static boolean badgeIsRed(int c) {
        if ((c >>> 24) == 0) return false;
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return r >= 150 && r > g * 1.55f && r > b * 1.35f;
    }

    private static boolean badgeIsWhite(int c) {
        if ((c >>> 24) == 0) return false;
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return r >= 225 && g >= 225 && b >= 225;
    }

    /** 从背景/前景 drawable 里取代表色（纯色/渐变/图层/状态），取不到返回 0。 */
    private static int badgeDrawableColor(android.graphics.drawable.Drawable d) {
        return badgeDrawableColor(d, 0);
    }

    private static int badgeDrawableColor(android.graphics.drawable.Drawable d, int depth) {
        if (d == null || depth > 3) return 0;
        try {
            if (d instanceof android.graphics.drawable.ColorDrawable) {
                return ((android.graphics.drawable.ColorDrawable) d).getColor();
            }
            if (d instanceof android.graphics.drawable.GradientDrawable) {
                android.content.res.ColorStateList c =
                        ((android.graphics.drawable.GradientDrawable) d).getColor();
                return c == null ? 0 : c.getDefaultColor();
            }
            if (d instanceof android.graphics.drawable.LayerDrawable) {
                android.graphics.drawable.LayerDrawable layer =
                        (android.graphics.drawable.LayerDrawable) d;
                for (int i = 0; i < layer.getNumberOfLayers(); i++) {
                    int c = badgeDrawableColor(layer.getDrawable(i), depth + 1);
                    if (c != 0) return c;
                }
                return 0;
            }
            if (d instanceof android.graphics.drawable.StateListDrawable) {
                return badgeDrawableColor(d.getCurrent(), depth + 1);
            }
            if (d instanceof android.graphics.drawable.InsetDrawable) {
                return badgeDrawableColor(
                        ((android.graphics.drawable.InsetDrawable) d).getDrawable(), depth + 1);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** 调 QQTabLayout 自己的切页方法（公开 API，走它完整的选择流程）。 */
    private static void setCurrentTab(ViewGroup bar, int index) {
        try {
            Method m = bar.getClass().getMethod("setCurrentTab", int.class);
            m.invoke(bar, index);
        } catch (Throwable t) {
            Glass.warnOnce("dock-settab", "QQ:切页兜底失败 " + t);
        }
    }

    private static int currentTab(ViewGroup bar) {
        try {
            Method m = bar.getClass().getMethod("getCurrentTab");
            Object v = m.invoke(bar);
            if (v instanceof Integer) return (Integer) v;
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /**
     * 中间「＋」块的兜底色（Assets.accent）。图标/文字已改原图原色不重染
     * （用户 2026-12-19 定「原图是什么就是什么」），accent 不再染图标和文字，
     * 只在中间格没有图标、要画实色块时作块色兜底。
     */
    private static int hostAccent(Activity act, Holder h) {
        return act != null ? Hosts.accent(act.getPackageName()) : 0;
    }

    private static String labelOf(View v, int index, String pkg) {
        if (v == null) return hostLabel(pkg, index);
        CharSequence cd = v.getContentDescription();
        String raw = !TextUtils.isEmpty(cd) ? cd.toString() : textOf(v);
        String clean = cleanLabel(raw);
        if (!TextUtils.isEmpty(clean)) return clean;
        // 宿主的无障碍描述里只有状态词（「未选中」这种）时不要把它当名字。
        // 以前这里退回的是序号（1/2/3/4），Dock 上就出现四个数字 —— 现在是先用
        // 这个宿主的默认标签（消息 / 我 / 首页…），实在没有才退回序号。
        return hostLabel(pkg, index);
    }

    /** 宿主这一格的默认标签（认不出真实文字时兜底）。 */
    private static String hostLabel(String pkg, int index) {
        try {
            if (pkg != null) {
                String[] def = Hosts.tabLabels(pkg);
                if (def != null && index >= 0 && index < def.length
                        && def[index] != null && def[index].length() > 0
                        && !def[index].equals(String.valueOf(index + 1))) {
                    return def[index];
                }
            }
        } catch (Throwable ignored) {
        }
        return fallbackLabel(index);
    }

    /**
     * 清理宿主给的标签文字。
     *
     * 国内 App 的 tab 常把状态写进 contentDescription —— 闲鱼的格子就是
     * 「闲鱼，未选中」这种，直接拿来当 Dock 文字，屏幕上就会多出「未选中」。
     * 这里按分隔符切段、丢掉状态词 / 计数 / 按钮说明，只留第一个有意义的片段。
     */
    private static String cleanLabel(String raw) {
        if (raw == null) return "";
        String s = raw.replace('\u00A0', ' ').trim();
        if (s.isEmpty()) return "";
        // 去掉括号里的补充（「消息(3)」「首页（第1个标签）」）
        s = s.replaceAll("[（(][^）)]{0,16}[）)]", " ");
        for (String part : s.split("[\\s，,、|/·:：;；]+")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            String low = t.toLowerCase(Locale.ROOT);
            // 「未读消息」「3 条未读」「新消息 12」这类是角标信息，不是这一格的名字。
            // 用户明确要求：消息那一格就写「消息」，未读数画到图标右上角去。
            if (low.contains("未读") || low.contains("条新") || low.contains("新消息")) {
                continue;
            }
            if (low.contains("未选中") || low.contains("已选中") || low.contains("未选择")
                    || low.contains("已选择") || low.contains("选中")
                    || low.contains("selected") || low.contains("unselected")
                    || low.contains("tab") || low.contains("标签") || low.contains("按钮")
                    || low.contains("双击") || low.contains("点击")
                    || low.contains("第") || low.matches("\\d+")) {
                continue;
            }
            t = t.replaceAll("\\d+$", "");
            if (t.isEmpty() || t.matches("\\d+")) continue;
            return t.length() > 10 ? t.substring(0, 10) : t;
        }
        return "";
    }

    private static String textOf(View v) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (!TextUtils.isEmpty(t)) return t.toString().trim();
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                String s = textOf(g.getChildAt(i));
                if (!TextUtils.isEmpty(s)) return s;
            }
        }
        return "";
    }

    private static String fallbackLabel(int index) {
        return index >= 0 ? String.valueOf(index + 1) : "";
    }

    /**
     * 这一条底栏有几格。
     *
     * 认得到真格子就用真格子；认不到时按底栏里的可见格子数兜底 ——
     * Instagram 是五格，硬按四格算的话，点最右那颗会点到第四格上。
     */
    private static int tabCountOf(Holder h) {
        if (h == null) return FALLBACK_LABELS.length;
        if (h.tabs.size() >= 3) return h.tabs.size();
        try {
            int n = h.bar == null ? 0 : visibleChildCount(h.bar);
            if (n >= 3) return Math.min(9, n);
        } catch (Throwable ignored) {
        }
        return FALLBACK_LABELS.length;
    }

    private static boolean isSelected(View v) {
        if (v == null) return false;
        if (v.isSelected()) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isSelected(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    /**
     * 把这一格「干干净净」画成图标位图。
     *
     * 这条是所有宿主最后也最稳的一条路：不依赖 ImageView、不依赖 drawable、不依赖类名，
     * 宿主怎么画底栏格子都能原样拿下来。0.1.22 改了三处（用户报的「QQ / YouTube / 淘宝 /
     * 小红书 / 得物取不到原生图标」「淘宝 / 得物的图标太小」都在这条路上）：
     *
     *   1. **先摘掉格子自己的背景 drawable**：以前带着一层不透明底色画，四角抠色抠不掉
     *      （底色是渐变 / 圆角描边时 {@link #stripCellBackground} 直接放弃），整块就废了；
     *   2. **把格子里的文字变透明**（不动布局，只改颜色）：文字混进来之后，
     *      整块位图又宽又扁，缩到 24dp 图标就只剩几个像素 —— 这就是「图标太小」；
     *   3. **按 2 倍栅格化 + 方形归一**：屏幕上 80px 的图标按 160px 画下来，缩到 24dp 才不糊。
     *
     * 全程只在主线程同步做，改完立刻还原（布局不动，最多一次重绘）。
     */
    public static Bitmap iconByDrawingCell(View cell) {
        if (cell == null) return null;
        java.util.ArrayList<android.widget.TextView> tinted = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> colors = new java.util.ArrayList<>();
        android.graphics.drawable.Drawable oldBg = null;
        boolean bgCleared = false;
        Bitmap result = null;
        try {
            int w = cell.getWidth();
            int h = cell.getHeight();
            if (w <= 0 || h <= 0) return null;
            if (w > 2048 || h > 2048) return null;
            float scale = Math.min(2f, 640f / Math.max(w, h));
            if (scale < 1f) scale = 1f;
            int bw = Math.max(1, (int) (w * scale));
            int bh = Math.max(1, (int) (h * scale));

            oldBg = cell.getBackground();
            if (oldBg != null) {
                cell.setBackground(null);
                bgCleared = true;
            }
            collectTexts(cell, tinted, colors, 0);
            for (int i = 0; i < tinted.size(); i++) {
                // 只把字变透明：compound drawable（图标就是这颗 TextView 上下 drawable 的宿主）
                // 依然会画出来，布局也不用重算。
                tinted.get(i).setTextColor(0x00000000);
            }

            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            cell.draw(c);
            stripCellBackground(b);
            Bitmap trimmed = trimTransparent(b);
            if (trimmed != null && hasInk(trimmed)) {
                result = squareUp(cropTopIfTall(trimmed));
            }
        } catch (Throwable ignored) {
        } finally {
            for (int i = 0; i < tinted.size(); i++) {
                try {
                    tinted.get(i).setTextColor(colors.get(i));
                } catch (Throwable ignored) {
                }
            }
            if (bgCleared) {
                try {
                    cell.setBackground(oldBg);
                } catch (Throwable ignored) {
                }
            }
        }
        return result;
    }

    private static void collectTexts(View v, java.util.List<android.widget.TextView> out,
                                     java.util.List<Integer> colors, int depth) {
        if (v == null || depth > 8) return;
        if (v instanceof android.widget.TextView) {
            android.widget.TextView t = (android.widget.TextView) v;
            CharSequence cs = t.getText();
            if (cs != null && cs.length() > 0) {
                out.add(t);
                colors.add(t.getCurrentTextColor());
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectTexts(g.getChildAt(i), out, colors, depth + 1);
            }
        }
    }

    /**
     * 拿到的是一整条「图标 + 文字」，又高又瘦时按上方裁一段。
     *
     * 正常情况（文字已经变透明）不会走到这里；只有宿主自己在 onDraw 里画文字时才会，
     * 这时候按比例裁掉下面那截，剩下的就是图标。
     */
    private static Bitmap cropTopIfTall(Bitmap b) {
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            if (w <= 0 || h <= 0) return b;
            if (h < w * 1.45f) return b;
            int keep = Math.max(1, (int) (h * 0.62f));
            Bitmap cut = Bitmap.createBitmap(b, 0, 0, w, keep);
            Bitmap again = trimTransparent(cut);
            return again != null ? again : cut;
        } catch (Throwable t) {
            return b;
        }
    }

    /**
     * 又宽又扁的位图＝把旁边的文字 / 留白一起框进来了，按中间裁成方形。
     *
     * 用户报的「淘宝 / 得物的原生图标太小」：整格取下来是 320x110 那么一条，
     * 玻璃按 24dp 等比缩进去，图标只剩中间一小块。裁成方形之后再交给玻璃，就填满了。
     * 图标本身横向的（很少见）也最多是左右各让一点，比缩成一条可接受得多。
     */
    private static Bitmap squareUp(Bitmap b) {
        try {
            if (b == null) return null;
            int w = b.getWidth();
            int h = b.getHeight();
            if (w <= 0 || h <= 0) return b;
            float ratio = w / (float) h;
            if (ratio <= 1.45f && ratio >= 0.69f) return b;
            int side = Math.min(w, h);
            if (side <= 0) return b;
            int left = Math.max(0, (w - side) / 2);
            int top = Math.max(0, (h - side) / 2);
            Bitmap cut = Bitmap.createBitmap(b, left, top, side, side);
            Bitmap again = trimTransparent(cut);
            return (again != null && hasInk(again)) ? again : cut;
        } catch (Throwable t) {
            return b;
        }
    }

    /** 把和四角同色的像素抠成透明（宿主给格子铺了一层纯色底时用）。 */
    private static void stripCellBackground(Bitmap b) {
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            if (w < 4 || h < 4) return;
            int c00 = b.getPixel(0, 0);
            int c10 = b.getPixel(w - 1, 0);
            int c01 = b.getPixel(0, h - 1);
            int c11 = b.getPixel(w - 1, h - 1);
            if (android.graphics.Color.alpha(c00) < 200) return; // 本来就是透明底
            if (!near(c00, c10) || !near(c00, c01) || !near(c00, c11)) return;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (near(b.getPixel(x, y), c00)) b.setPixel(x, y, 0);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean near(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) < 18
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) < 18
                && Math.abs((a & 0xFF) - (b & 0xFF)) < 18;
    }

    /** 裁掉四周的透明空白，图标本身铺满。 */
    private static Bitmap trimTransparent(Bitmap b) {
        if (b == null) return null;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            int left = w, top = h, right = -1, bottom = -1;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (android.graphics.Color.alpha(b.getPixel(x, y)) > 24) {
                        if (x < left) left = x;
                        if (x > right) right = x;
                        if (y < top) top = y;
                        if (y > bottom) bottom = y;
                    }
                }
            }
            if (right < 0 || bottom < 0) return null;
            int cw = right - left + 1;
            int ch = bottom - top + 1;
            if (cw == w && ch == h) return b;
            return Bitmap.createBitmap(b, left, top, cw, ch);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 从这一格里找原生图标 drawable。
     *
     * 覆盖三种写法：ImageView 的 src、TextView 的 compound drawable（上下左右）、
     * CompoundButton 的 button。都找不到才轮到「按几何找一块自己画的」。
     */
    private static android.graphics.drawable.Drawable findDrawable(View v) {
        if (v == null) return null;
        try {
            if (v instanceof android.widget.ImageView) {
                android.graphics.drawable.Drawable d =
                        ((android.widget.ImageView) v).getDrawable();
                if (d != null) return d;
            }
            if (v instanceof android.widget.CompoundButton) {
                android.graphics.drawable.Drawable d =
                        ((android.widget.CompoundButton) v).getButtonDrawable();
                if (d != null) return d;
            }
            if (v instanceof android.widget.TextView) {
                android.widget.TextView t = (android.widget.TextView) v;
                android.graphics.drawable.Drawable[] ds = t.getCompoundDrawables();
                for (int i = 0; ds != null && i < ds.length; i++) {
                    if (ds[i] != null) return ds[i];
                }
                android.graphics.drawable.Drawable[] dr = t.getCompoundDrawablesRelative();
                for (int i = 0; dr != null && i < dr.length; i++) {
                    if (dr[i] != null) return dr[i];
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    android.graphics.drawable.Drawable d = findDrawable(g.getChildAt(i));
                    if (d != null) return d;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 格子里没有 ImageView 时，按几何找一个「像图标」的叶子 View。
     *
     * 判据很保守：不是文字、宽高比接近 1、比整个格子小一圈、位置偏上。
     * 认错最多是抓到一个空白位图 —— 下面 {@link #hasInk} 会把它拦掉，退回线稿，
     * 不会出现「图标变成一个黑方块」。
     */
    private static View findIconByShape(View cell) {
        try {
            if (!(cell instanceof ViewGroup)) return null;
            int cw = cell.getWidth();
            int ch = cell.getHeight();
            if (cw <= 0 || ch <= 0) return null;
            int[] cl = new int[2];
            cell.getLocationInWindow(cl);
            View best = null;
            float bestScore = -1f;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(cell);
            int budget = 60;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v != cell && v.getVisibility() == View.VISIBLE
                        && !(v instanceof android.widget.TextView)) {
                    int w = v.getWidth();
                    int h = v.getHeight();
                    if (w > 0 && h > 0 && w <= cw * 0.95f && h <= ch * 0.85f) {
                        float ratio = (float) w / (float) h;
                        if (ratio > 0.5f && ratio < 2.0f) {
                            int[] vl = new int[2];
                            v.getLocationInWindow(vl);
                            float top = (vl[1] - cl[1]) / (float) ch;
                            // 越方、越靠上越像图标；类名里带 icon / image 的直接加分
                            // （淘宝 / 得物 / YouTube 的格子容器叫 ImageView、IconView 这类）。
                            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
                            float hint = (cn.contains("icon") || cn.contains("image")
                                    || cn.contains("img") || cn.contains("drawable")) ? 0.35f : 0f;
                            float score = (1f - Math.abs(ratio - 1f)) * 0.5f
                                    + (1f - Math.min(1f, Math.max(0f, top))) * 0.3f
                                    + hint;
                            if (score > bestScore) {
                                bestScore = score;
                                best = v;
                            }
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 位图里有没有像素（全透明 = 没画东西，不能当图标用）。 */
    private static boolean hasInk(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            int stepX = Math.max(1, w / 12);
            int stepY = Math.max(1, h / 12);
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    if (android.graphics.Color.alpha(b.getPixel(x, y)) > 24) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static View findIcon(View v) {
        if (v instanceof ImageView) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findIcon(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    // ------------------------------------------------------------ 背景采样

    /**
     * 0.2.7：有自带视频采样器的宿主（抖音 SurfaceControl 通道）接上采样器，
     * 并关掉窗口直采 —— 窗口 PixelCopy 在抖音上拿到的是一张发暗的整屏图，
     * 视频本身抓不到；内容树 + 采样器视频帧才是原版的合成方式。
     */
    private static void wireSampler(Activity act, FanqieBackdrop backdrop) {
        try {
            FanqieVideoSampler s = new FanqieAdapter().videoSampler();
            if (s != null) {
                backdrop.setWindow(null);
                backdrop.setVideoSampler(s, act);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 右侧竖玻璃条一轮：认原生控件列、矩形换算覆盖层坐标、采样推送。
     * 几何 tick（200ms）与快跟（40ms）共用：竖条贴原生控件走，翻页时
     * 控件随页面移动，200ms 一扫必然上下错开成重影（截图 8302），
     * 快跟 40ms 一扫（控件缓存，只读位置）跟住。
     * 竖条底边停 Dock 上方 4dp；采样与 Dock 条带分开不拼大矩形。
     * @return 竖条在不在
     */
    private static boolean updateSideRail(Activity act, Holder h, int[] overlayLoc,
                                          int top, float density, int overlayWidth,
                                          int pad) {
        DockLayer iso = h.layer;
        if (iso == null) return false;
        h.railOverlayLoc[0] = overlayLoc[0];
        h.railOverlayLoc[1] = overlayLoc[1];
        h.railTop = top;
        h.railDensity = density;
        h.railOverlayWidth = overlayWidth;
        h.railPad = pad;
        try {
            FanqieSideRail rail = new FanqieAdapter().sideRail(act, h.bar);
            if (rail != null && rail.rect != null && rail.rect.width() > 0
                    && rail.rect.height() > (int) (80f * density)) {
                Rect railRect = new Rect(rail.rect);
                railRect.offset(-overlayLoc[0], -overlayLoc[1]);
                int railBottomLimit = top - (int) (4f * density);
                int railDy = 0;
                if (railRect.bottom > railBottomLimit) {
                    railDy = railRect.bottom - railBottomLimit;
                    railRect.offset(0, -railDy);
                }
                Rect[] itemRects = new Rect[rail.itemRects.length];
                for (int i = 0; i < rail.itemRects.length; i++) {
                    itemRects[i] = new Rect(rail.itemRects[i]);
                    itemRects[i].offset(-overlayLoc[0], -overlayLoc[1] - railDy);
                    int dx = railRect.centerX() - itemRects[i].centerX();
                    if (dx != 0) itemRects[i].offset(dx, 0);
                }
                String railSig = rail.sig + "|" + railRect;
                if (!railSig.equals(h.sideRailSig)) {
                    h.sideRailSig = railSig;
                    iso.setSideRail(railRect, itemRects, rail.items);
                }
                Rect railRegion = new Rect(railRect);
                railRegion.inset(-pad, -pad);
                railRegion.left = Math.max(0, railRegion.left);
                railRegion.top = Math.max(0, railRegion.top);
                railRegion.right = Math.min(overlayWidth, railRegion.right);
                h.railRegion = railRegion;
                if (h.railBackdrop == null) {
                    h.railBackdrop = new FanqieBackdrop();
                    h.railBackdrop.setContent(h.content);
                    h.railBackdrop.setSampleScale();
                    h.railBackdrop.setVideoSampler(
                            new FanqieSurfaceVideoSampler("竖条"), act);
                    final String railPkg = act.getPackageName();
                    h.railBackdrop.setTextureLive(
                            Hosts.textureLiveBackdrop(railPkg));
                    h.railBackdrop.setFastPump(
                            Hosts.fastBackdropPump(railPkg),
                            () -> new FanqieAdapter().policy().needsBackdropPump());
                    // 新帧一到就推渲染层：以前只在 200ms 几何 tick 推，
                    // 快泵采到的新帧没人推，竖条背景 5fps 慢半拍、翻页
                    // 时还顶着上一页的黑带帧变黑（截图 8302）。
                    h.railBackdrop.setOnFrame(() -> {
                        if (h.live) pushRailBackdrop(h);
                    });
                    h.railBackdrop.setActive(true);
                }
                Rect railRegionInWindow = new Rect(railRegion);
                railRegionInWindow.offset(overlayLoc[0], overlayLoc[1]);
                h.railBackdrop.setRegion(railRegionInWindow);
                h.railBackdrop.pump();
                pushRailBackdrop(h);
                return true;
            }
            if (!h.sideRailSig.isEmpty()) {
                h.sideRailSig = "";
                h.railRegion = null;
                iso.setSideRail(new Rect(), new Rect[0], new Bitmap[0]);
                iso.setSideRailBackdrop(null, new Rect(), false);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 竖条在时逐帧跟随（Choreographer），贴原生控件走；竖条没了自动停。
     *  旧版 40ms 一扫，翻页时玻璃比控件慢约 3 帧、不跟手（用户
     *  2026-12-17 点名）。每帧只读缓存控件位置/文字，位图缓存不重抓，
     *  采样泵内部仍有 40ms 节拍门，不会逐帧抓帧。 */
    private static void ensureRailFastFollow(Activity act, Holder h) {
        if (h.railFastRunning || h.sideRailSig.isEmpty()) return;
        h.railFastRunning = true;
        Choreographer.getInstance().postFrameCallback(
                new Choreographer.FrameCallback() {
                    @Override public void doFrame(long frameTimeNanos) {
                        if (!h.live || h.sideRailSig.isEmpty()) {
                            h.railFastRunning = false;
                            return;
                        }
                        updateSideRail(act, h, h.railOverlayLoc, h.railTop,
                                h.railDensity, h.railOverlayWidth, h.railPad);
                        if (h.live && !h.sideRailSig.isEmpty()) {
                            Choreographer.getInstance().postFrameCallback(this);
                        } else {
                            h.railFastRunning = false;
                        }
                    }
                });
    }

    /**
     * 竖条采样帧推渲染层，口径同 Dock pushBackdrop：Texture 实时路
     * painter 画树带视频纹理、位图只垫底；抓帧路位图优先。
     * 黑帧/无帧直接清掉旧帧，不留上一页的黑带顶在玻璃里。
     */
    private static void pushRailBackdrop(Holder h) {
        DockLayer iso = h.layer;
        FanqieBackdrop backdrop = h.railBackdrop;
        Rect region = h.railRegion;
        if (iso == null || backdrop == null || region == null) return;
        try {
            boolean videoFrame = backdrop.hasUsableVideoFrame();
            boolean textureCapable = backdrop.textureLive();
            boolean textureLive = backdrop.hasTextureVideoLayer()
                    && !backdrop.hasSurfaceVideoLayer();
            Bitmap frame = backdrop.bitmap();
            String sig = "帧=" + videoFrame + " 纹理层=" + textureLive
                    + " 纹理路=" + textureCapable + " 黑=" + backdrop.looksBlack()
                    + " 位图=" + (frame != null && !frame.isRecycled());
            if (!sig.equals(h.railBackdropSig)) {
                h.railBackdropSig = sig;
                Glass.logPublic("Dock:竖条采样路 " + sig + " " + backdrop.desc());
            }
            if (frame == null || frame.isRecycled()
                    || (backdrop.looksBlack() && !videoFrame && !textureLive)) {
                iso.setSideRailBackdrop(null, region, false);
                return;
            }
            // 纹理路宿主没抓到真帧时，位图只是软件画树：视频区透明、
            // 控件列的黑色渐变 scrim 却画实了，垫在 painter 底下就是
            // 一条黑带（截图 8347）。这种帧不推，玻璃只靠 painter 实时
            // 画树（带视频纹理）；painter 被停采时也宁可透明透出真视频。
            if (textureCapable && !videoFrame) {
                iso.setSideRailBackdrop(null, region, false);
                return;
            }
            iso.setSideRailBackdrop(frame, region, videoFrame && !textureLive
                    && backdrop.videoCoverage() >= 0.92f);
        } catch (Throwable ignored) {
        }
    }

    private static void pushBackdrop(Holder h) {
        DockLayer iso = h.layer;
        FanqieBackdrop backdrop = h.backdrop;
        if (iso == null || backdrop == null) return;
        try {
            // 视频区（Shorts/Reels/精选/短剧/直播等）：真视频帧已抓进 backdrop
            // 合成，玻璃照常模糊，和其它页面一样（用户 2026-12-16 决定）。
            // 只有抓不到真帧时才透明兜底：连 painter 一起停，只留玻璃半透明
            // 材质透出真实视频，绝不拿黑块合成灰板分层。
            boolean videoFrame = backdrop.hasUsableVideoFrame();
            // TextureView 实时路：painter 画树实时带视频纹理（40fps 重录），
            // 抓帧位图只垫底。以前位图合成无条件优先，pump 又只在 200ms
            // 轮询里跑，玻璃背景 5fps 跟不上视频（IG 采样延迟）。
            boolean textureLive = backdrop.hasTextureVideoLayer()
                    && !backdrop.hasSurfaceVideoLayer();
            // 只在真有 SurfaceView 视频面且抓不到帧时停采防黑块；视频格
            // 误判的非视频页（静态频道/格序读错）照常 painter+位图模糊，
            // 不整页没模糊。TextureView 路翻页瞬间层还没认到（日志
            // 12:53:23 视频层0）也不停采：painter 画树带纹理，停了
            // 收起圆和竖条一起没画面（用户 2026-12-17 收起画面不见）。
            boolean suppress = h.videoPage && !videoFrame && !textureLive
                    && backdrop.hasSurfaceVideoLayer();
            String sig = "帧=" + videoFrame + " 纹理层=" + textureLive
                    + " Surface层=" + backdrop.hasSurfaceVideoLayer()
                    + " 视频页=" + h.videoPage + " 收起=" + h.feedCollapsed
                    + " 覆盖=" + Math.round(backdrop.videoCoverage() * 100) + " 停采=" + suppress;
            if (!sig.equals(h.dockBackdropSig)) {
                h.dockBackdropSig = sig;
                Glass.logPublic("Dock:Dock采样路 " + sig + " " + backdrop.desc());
            }
            if (suppress) {
                // 停采只停 painter（防 SurfaceView 黑块），不清空上一帧
                // 位图：清空后玻璃只剩半透明材质透出真画面、没有模糊
                // （用户 2026-12-17「有时回退透出画面没模糊」）。保留
                // 上一帧垫底，玻璃对它照常模糊，抓到新帧即替换。
                iso.setBackdropSuppressed(true);
                h.lastBackdropEmpty = true;
                return;
            }
            iso.setBackdropSuppressed(false);
            Bitmap sampled = backdrop.bitmap();
            if (sampled == null || sampled.isRecycled()
                    || (backdrop.looksBlack() && !videoFrame && !textureLive)) {
                iso.clearBackdrop();
                h.lastBackdropEmpty = true;
                return;
            }
            iso.setBackdrop(sampled, videoFrame && !textureLive
                    && backdrop.videoCoverage() >= 0.92f);
            h.lastBackdropEmpty = false;
        } catch (Throwable t) {
            Glass.warnOnce("dock-backdrop", "QQ:玻璃背景采样失败 " + t);
        }
    }

    /**
     * 把一次「真实的手指点击」送到 target 的中心（host 是接收事件的那个容器）。
     *
     * 为什么不能只 performClick：抖音 / 快手 / 小红书 / 淘宝 / 拼多多这些底栏的点击
     * 不在格子自己的 OnClickListener 上，是父容器统一处理触摸。performClick 走不到那条链，
     * 日志里就是「切页兜底失败 NoSuchMethodException: ...setCurrentTab [int]」——
     * 点了没反应。送一对真实的 DOWN / UP，等于用户自己用手指点了一下。
     */
    private static void tapCenterIn(View target, View host) {
        if (target == null || host == null) return;
        try {
            int[] hl = new int[2];
            int[] tl = new int[2];
            host.getLocationInWindow(hl);
            target.getLocationInWindow(tl);
            float x = tl[0] - hl[0] + target.getWidth() / 2f;
            float y = tl[1] - hl[1] + target.getHeight() / 2f;
            if (x < 0f || y < 0f || x > host.getWidth() || y > host.getHeight()) return;
            long now = SystemClock.uptimeMillis();
            android.view.MotionEvent down = android.view.MotionEvent.obtain(
                    now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            android.view.MotionEvent up = android.view.MotionEvent.obtain(
                    now, now + 40, android.view.MotionEvent.ACTION_UP, x, y, 0);
            try {
                host.dispatchTouchEvent(down);
                host.dispatchTouchEvent(up);
            } finally {
                down.recycle();
                up.recycle();
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-tap-real", "Dock:点击转发失败 " + t);
        }
    }

    /** 当下这一排格子（宿主会换实例，点之前必须重新取一次）。 */
    private static List<View> freshTabs(Holder h) {
        try {
            List<View> fresh = tabItems(h.bar);
            if (fresh != null && fresh.size() >= 3) {
                if (fresh.size() == h.tabs.size()) {
                    h.tabs.clear();
                    h.tabs.addAll(fresh);
                }
                return fresh;
            }
        } catch (Throwable ignored) {
        }
        return h.tabs;
    }

    /** 这一排里当前选中的是第几格（认不出来返回 -1）。 */
    private static int selectedIndexOf(ViewGroup bar, List<View> list) {
        try {
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    if (isSelected(list.get(i))) return i;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /*
     * 淘宝购物车结算栏抬高（0.1.73）—— **已下线**（0.2.3）。
     *
     * 0.1.76 起这一件事只由移植层那一处写（{@code apps/taobao/TaobaoChrome}），
     * 这里的第二份实现调用点早就注释掉了，函数和它那两个静态表一直烂在文件里：
     * 这就是「平台层还认识淘宝是谁」的最后几处之一。删掉不影响任何行为
     * （宿主换页时移植层那条照旧会还内边距）。
     */

    /**
     * 点一格底栏：按下 / 抬起分两帧送（跟手指一样），没切过去再补一次、最后按比例兜底。
     *
     * 为什么必须分帧：以前 DOWN 和 UP 在同一个 loop 里连着 dispatch，很多宿主
     * （YouTube 的 PivotBar、快手的 BottomActionBar）会把它当成一次无效触摸 ——
     * 日志里就是「点了没反应，但也没有报错」。分帧之后它们才会走完整的按下 / 抬起流程。
     */
    /**
     * 等底栏真的量出尺寸之后再派发那一击（0.1.52）。
     *
     * 闲鱼 / 番茄 / 小红书 / 阿里云盘这四家的底栏高度被我们归零了，点的时候临时还原，
     * 但宿主要下一帧才重新量。「90ms 后递归」在慢一点的机器上量不到，格子的宽高还是 0，
     * 触摸就派发到视图外面 —— 用户看到的就是「点了没反应」。
     * 这里改成按真实尺寸判断：量到就走正常派发，量不到就再等，最后兜底 performClick。
     */
    private static void tapAfterLayout(final Holder h, final View tab, final int want,
                                       final int attempt, final int tries) {
        if (h == null || !h.live) return;
        boolean laid = tab != null && tab.getWidth() > 0 && tab.getHeight() > 0
                && h.bar != null && h.bar.getHeight() > 0;
        if (!laid && tries < 4) {
            final int next = tries + 1;
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    tapAfterLayout(h, tab, want, attempt, next);
                }
            }, 70L);
            return;
        }
        if (!laid) {
            // 还是量不到：直接调格子自己的 performClick，再按比例在底栏里补一下。
            // 有的宿主把监听挂在格子上，这条路不依赖尺寸。
            tapNoLayout(h, tab, want);
            Glass.log("Dock:底栏还原后仍量不到尺寸，已按 performClick 兜底");
            return;
        }
        tapTabRobust(h, tab, want, attempt);
    }

    /**
     * 底栏量不到尺寸时的两条路（0.1.57）。
     *
     * 一条是格子自己的 performClick（宿主挂在格子上的监听），
     * 一条是直接翻页面容器（闲鱼 / 番茄真正装页面的是 ViewPager2，底栏只是个指示器）。
     * 这两条都不看宽高，所以底栏还是 0 高也能用 —— 以前只试第一条，
     * 而这两家恰恰没在格子上挂监听。
     */
    private static void tapNoLayout(final Holder h, final View tab, final int want) {
        String pkg = null;
        try {
            pkg = pkgOfView(h == null ? null : h.bar);
        } catch (Throwable ignored) {
        }
        // 0.1.72：闲鱼 / 番茄连这条也不翻页了 —— 只点真实控件一次。
        // （用户第 2 / 4 条：动作全部恢复官方默认，不许我们再 setCurrentItem 插手。）
        if (Hosts.tapRealCellOnly(pkg)) {
            if (tapRealCell(h, want)) return;
            try {
                int n = h == null || h.tabs == null ? 0 : h.tabs.size();
                if (n >= 3 && h.bar != null) tapRatio(h.bar, want, n);
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            if (tab != null) tab.performClick();
        } catch (Throwable ignored) {
        }
        try {
            int n = h == null || h.tabs == null ? 0 : h.tabs.size();
            if (n >= 3 && h.bar != null) tapRatio(h.bar, want, n);
        } catch (Throwable ignored) {
        }
    }

    private static void tapTabRobust(final Holder h, final View tab, final int want,
                                     final int attempt) {
        if (h == null || tab == null || !h.live || h.bar == null) return;
        // 0.1.51（用户报「闲鱼点 tab 没反应」）：闲鱼 / 小红书 / 番茄 / 阿里云盘这四家
        // 的底栏高度被我们归零了（为了让内容铺到屏底），格子跟着量成 0 高 ——
        // 而点击转发是按「格子现在的中心点」派发触摸的，高度 0 直接落在宿主视图外面，
        // 一下都点不进去。所以点之前先把它临时恢复成原高度，等布局落定再派发，之后再归零。
        if (h.barZeroed) {
            final boolean ok = unzeroForTap(h);
            // 0.1.57（用户第 1 条）：还原失败以前是**直接 return** —— 这一下就凭空消失了，
            // 用户点了没反应、日志里一个字都没有（闲鱼 / 番茄连报四版就是这个）。
            // 现在无论还原成没成，都照旧往下走一帧：量不到尺寸会自动落到
            // performClick / 直接翻页面那两条不依赖尺寸的路上。
            Glass.log("Dock:点格子前还原底栏 " + (ok ? "成功" : "失败")
                    + "（现在 " + (h.bar == null ? 0 : h.bar.getHeight()) + "px，"
                    + "归零前 " + h.barOrigH + "px）");
            if (ok) {
                // 0.1.54：布局已经在 unzeroForTap 里同步摆好了，这里只等一个短帧
                // （16ms）让宿主的触摸分发线程处于正常状态，再派发那一下。
                // 以前是 100ms + 最多 4×70ms 轮询，用户按下去要等半秒才有反应；
                // 更糟的是那几家根本不重排，轮询到底还是 0 尺寸，直接点空。
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        tapAfterLayout(h, tab, want, attempt, 0);
                    }
                }, 16L);
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!h.live) return;
                        rezeroAfterTap(h);
                    }
                }, 1500L);
            } else {
                // 还原不了：格子永远量不到尺寸，只能走不依赖尺寸的两条路。
                tapNoLayout(h, tab, want);
            }
            return;
        }
        // 0.1.32：小红书 / YouTube / 拼多多 中间那颗是**弹出型**按钮（发布面板、创建、
        // 领券页），点了不切 tab，选中态也不变。以前「没切过去 → 300ms 后再点一次」
        // 正好把刚弹出来的面板又点掉了 —— 用户看到的就是「中间那颗按钮没反应」。
        // 这一格只认第一次点击，之后一律不补。必须在 try 外面取，下面的延时 Runnable 要用。
        final boolean popSlot = isPopupSlot(pkgOfView(h.bar), want);
        try {
            final String hostPkg = pkgOfView(h.bar);
            if (attempt == 0 && popSlot) {
                final String p = pkgOfView(h.bar);
                // 0.1.72：闲鱼中间那颗「卖」先按 LiquidTab 的方式真点一次
                // （`post_wrapper` 的 performClick），不再先发合成触摸 ——
                // 触摸 + 宿主自己那一下，用户看到的就是「点一次卖，动两次」。
                if (Hosts.tapRealCellOnly(p)) {
                    boolean ok = tapRealCell(h, want);
                    Glass.log("Dock:点第 " + want + " 格（" + Hosts.label(p)
                            + "，" + (ok ? "原生 performClick 一次" : "回退坐标触摸一次") + "）");
                    if (!ok) {
                        int n1 = h.tabs == null ? 0 : h.tabs.size();
                        tapRatio(h.bar, want, n1 >= 3 ? n1 : Math.max(3, tabCountOf(h)));
                    }
                    return;
                }
                // 先按坐标找真正接住这一下的那个 view（弹出键常浮在格子上，不是格子本身），
                // 找到就直接点它；找不到再走原来的格子触摸。
                if (!tapDeepestAt(h.bar, tab)) tapCenterIn2(tab, h.bar);
                return;
            }
            if (attempt == 0 && Hosts.tapRealCellOnly(hostPkg)) {
                // 0.1.72（用户第 2 / 4 条）：这两家按 LiquidTab 的做法来 —— **只点真实控件，一次**。
                //
                // LiquidTab 的 `XianyuAdapter#dispatchNavigationTap` 就是：
                //   闲鱼中间那颗 → 找 `post_wrapper` 调 performClick；
                //   其它格       → 找底栏里那一行 `indicator_itmes` 的第 N 个子 View 调 performClick。
                // 全程不派合成触摸、不翻 ViewPager、不补点。
                //
                // 我们以前是「派一次触摸 + 240ms 后读不到页就 setCurrentItem 翻页」。
                // 日志里那串「点第 3 格 → 触摸没切页 → 直接翻到第 3 页」就是两次动作：
                // 原生那一下其实已经响应了（动画还没走完、pagerPos 读到旧值），
                // 我们又强制翻一次 —— 用户看到的就是「点一下动两次」「点卖触发两次」，
                // 而且动画被硬切，番茄那边就是「点 tab 有点卡」。
                boolean ok = tapRealCell(h, want);
                Glass.log("Dock:点第 " + want + " 格（" + Hosts.label(hostPkg)
                        + "，" + (ok ? "原生 performClick 一次" : "回退坐标触摸一次") + "）");
                if (!ok) {
                    int n0 = h.tabs == null ? 0 : h.tabs.size();
                    tapRatio(h.bar, want, n0 >= 3 ? n0 : Math.max(3, tabCountOf(h)));
                }
                // 一次就结束：不补点、不翻页。切没切过去由原生自己决定。
                return;
            } else if (attempt == 1 && Hosts.tapRealCellOnly(hostPkg)) {
                // 0.1.72：这条路完全停用（这两家已经在 attempt 0 里 return，走不到这里）。
                // 保留一个真点击兜底，不再 setCurrentItem 插手官方行为。
                tapRealCell(h, want);
            } else if (attempt == 0 && Hosts.clickFirst(hostPkg)) {
                // YouTube：PivotBar 的点击挂在容器上，先送假触摸会被它当成滑动手势的起点，
                // 第一下不切页，要等 300ms 的补点才动 —— 用户感觉就是「点 tab 有延迟」。
                // 这一家直接 performClick，一次到位；没切过去 300ms 后照旧走触摸 + 比例兜底。
                tab.performClick();
            } else if (attempt == 0 || attempt == 1) {
                tapCenterIn2(tab, h.bar);
                if (attempt == 1) tab.performClick();
            } else {
                // 0.1.72：最后一轮对闲鱼 / 番茄只补一次真点击，不再 setCurrentItem。
                if (Hosts.tapRealCellOnly(hostPkg)) {
                    tapRealCell(h, want);
                    return;
                }
                int n = h.tabs == null ? 0 : h.tabs.size();
                if (n >= 3) tapRatio(h.bar, want, n);
                else if (attempt == 2) tab.performClick();
            }
        } catch (Throwable t) {
            Glass.warnOnce("dock-tap-robust", "Dock:格子点击转发失败 " + t);
        }
        if (attempt >= 2) return;
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!h.live) return;
                // 弹出型中间格（小红书发布 / YouTube 创建 / 拼多多领券）一律不补点：
                // 它们本来就不切 tab，补那一下只会把刚弹出来的面板点掉。
                if (popSlot) return;
                // 已经弹出面板 / 对话框了就不用补点。
                // 小红书中间那颗「＋」弹的是发布面板、根本不切 tab，选中态一直是原来那一格 ——
                // 以前会被判成「没点中」再补一下，刚弹出来的面板当场被点掉，
                // 用户看到的就是「中间那颗按钮没反应」。其它弹出型的格子同理。
                if (h.popups > 0) return;
                int cur = selectedIndexOf(h.bar, h.tabs);
                // 选中态读不出来就别乱补点（再点一次首页在 YouTube 上会回顶部）。
                //
                // 0.1.55（闲鱼 / 番茄）：这两家的选中态是自绘的，selected 标记经常读不到
                // （cur = -1）。以前这里直接 return，于是「第一下没点中」之后再没有任何补救 ——
                // 用户怎么点都是没反应。这两家继续补，最多补到第二轮。
                if (cur == want) return;
                boolean selfDrawn = Hosts.selectionSelfDrawn(pkgOfView(h.bar));
                if (cur < 0 && !selfDrawn) return;
                tapTabRobust(h, tab, want, attempt + 1);
            }
        }, attempt == 0 ? 300L : 420L);
    }

    /**
     * 这一格是不是「弹出型」的中间按钮（点了不切 tab，而是弹一个面板）。
     *
     * 这三家的中间格都是这样：小红书＝发布、YouTube＝创建、拼多多＝点我领券。
     * 弹出型格子的补点逻辑必须关掉，否则面板刚起来就被补的那一下点没了。
     */
    private static boolean isPopupSlot(String pkg, int index) {
        // 0.2.3：这一条也收进能力位了（{@link HostAdapter#popupSlot}：
        // 小红书 / YouTube 的中间键、闲鱼那顆「卖闲置」、拼多多「点我领券」）。
        // 平台层不再认识任何一家的包名 —— 以前闲鱼那句漏在外面，
        // 结果是「点一次卖触发两次动作」（发布页弹出来 + 底栏顺手切到第 3 页）。
        return pkg != null && Hosts.popupSlot(pkg, index);
    }

    /**
     * 按坐标把这一下送到**真正接住它的那个 view**。
     *
     * 弹出键（小红书的红圆＋、YouTube 的＋、拼多多的领券）是浮在格子上面的一层，
     * 有的还不在底栏的格子列表里。以前一律对「格子中心」发触摸，格子中心未必落在
     * 那颗按钮上（按钮可能偏上、偏小），点了就没反应。
     *
     * @return false = 没找到合适的落点，调用方自己兜底
     */
    /**
     * 照 LiquidTab 的做法点一次真实控件（闲鱼 / 番茄）。
     *
     * 闲鱼中间那颗「卖」是浮在格子上的一层 `post_wrapper`，点格子中心未必命中它，
     * 所以按名字单独找一次（LiquidTab `XianyuAdapter#dispatchNavigationTap` 也是这么写的）。
     * 其余格：从格子里往下找第一个真正接点击的 View 调 performClick。
     *
     * @return true = 已经用真实控件的点击处理掉了
     */
    private static boolean tapRealCell(Holder h, int want) {
        if (h == null || h.bar == null) return false;
        try {
            String pkg = pkgOfView(h.bar);
            if (Hosts.popupSlot(pkg, want)) {
                View post = Hosts.popupTarget(pkg, h.bar);
                if (post != null && post.isShown() && post.performClick()) return true;
            }
            View tab = (h.tabs != null && want >= 0 && want < h.tabs.size())
                    ? h.tabs.get(want) : null;
            if (tab == null) return false;
            View deepest = deepestClickable(tab, 0);
            if (deepest != null && deepest != tab && deepest.performClick()) return true;
            return tab.performClick();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 格子里第一个自己接点击的子 View（宿主常把监听挂在内层那颗图标上）。 */
    private static View deepestClickable(View v, int depth) {
        if (v == null || depth > 6) return null;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == null || !c.isShown()) continue;
                View deep = deepestClickable(c, depth + 1);
                if (deep != null) return deep;
                if (c.isClickable()) return c;
            }
        }
        return v.isClickable() ? v : null;
    }

    private static boolean tapDeepestAt(View bar, View tab) {
        try {
            if (!(bar instanceof ViewGroup) || tab == null) return false;
            int[] tl = new int[2];
            tab.getLocationInWindow(tl);
            float x = tl[0] + tab.getWidth() / 2f;
            float y = tl[1] + tab.getHeight() / 2f;
            View hit = deepestAt((ViewGroup) bar, x, y, 0);
            if (hit == null) return false;
            // 往上找第一个能接点击的（很多宿主把点击挂在容器的 OnClickListener 上）。
            View clickable = hit;
            while (clickable != null && !clickable.isClickable() && clickable != bar) {
                android.view.ViewParent p = clickable.getParent();
                clickable = (p instanceof View) ? (View) p : null;
            }
            if (clickable == null) clickable = hit;
            if (clickable == bar) return false;
            clickable.performClick();
            return true;
        } catch (Throwable t) {
            Glass.warnOnce("dock-tap-deep", "Dock:定位点击失败 " + t);
            return false;
        }
    }

    /** 在 root 这棵树里找屏幕上包含 (x,y) 的最深的那一层 view。 */
    private static View deepestAt(ViewGroup root, float x, float y, int depth) {
        if (depth > 24) return null;
        try {
            for (int i = root.getChildCount() - 1; i >= 0; i--) {
                View c = root.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE || c.getAlpha() <= 0.02f) continue;
                int[] l = new int[2];
                c.getLocationInWindow(l);
                if (x < l[0] || y < l[1] || x > l[0] + c.getWidth() || y > l[1] + c.getHeight()) continue;
                if (c instanceof ViewGroup) {
                    View deep = deepestAt((ViewGroup) c, x, y, depth + 1);
                    if (deep != null) return deep;
                }
                return c;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 把 DOWN / UP 拆到两帧去送：同一帧连发的触摸不少宿主直接忽略。 */
    private static void tapCenterIn2(View target, View host) {
        if (target == null || host == null) return;
        try {
            int[] hl = new int[2];
            int[] tl = new int[2];
            host.getLocationInWindow(hl);
            target.getLocationInWindow(tl);
            final float x = tl[0] - hl[0] + target.getWidth() / 2f;
            final float y = tl[1] - hl[1] + target.getHeight() / 2f;
            if (x < 0f || y < 0f || x > host.getWidth() || y > host.getHeight()) return;
            final long now = SystemClock.uptimeMillis();
            final android.view.MotionEvent down = android.view.MotionEvent.obtain(
                    now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            boolean downSent = false;
            try {
                host.dispatchTouchEvent(down);
                downSent = true;
            } finally {
                if (!downSent) down.recycle();
            }
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    android.view.MotionEvent up = null;
                    try {
                        up = android.view.MotionEvent.obtain(
                                now, SystemClock.uptimeMillis(),
                                android.view.MotionEvent.ACTION_UP, x, y, 0);
                        host.dispatchTouchEvent(up);
                    } catch (Throwable ignored) {
                    } finally {
                        if (up != null) up.recycle();
                        down.recycle();
                    }
                }
            }, 60L);
        } catch (Throwable t) {
            Glass.warnOnce("dock-tap-real2", "Dock:点击转发失败 " + t);
        }
    }

    /**
     * 点「被我们压成 alpha=0 的那颗原生＋」。
     *
     * 宿主做命中检测时会跳过 alpha≈0 的层，所以直接递触摸会落到它背后的东西上 ——
     * 点之前先临时还原成不透明，点完 400ms 再压回去。小红书那颗红圆＋就是这个坑。
     */
    private static boolean tapMaskedCenter(final Holder h) {
        if (h == null || h.centerAction == null) return false;
        final View target = h.centerAction;
        final ViewParent p0 = target.getParent();
        final View parent = p0 instanceof View ? (View) p0 : null;
        final boolean wasMasked = FanqieSelfMask.masked(target);
        final boolean parentMasked = parent != null && FanqieSelfMask.masked(parent);
        if (wasMasked) FanqieSelfMask.restore(target);
        if (parentMasked) FanqieSelfMask.restore(parent);
        // 0.1.37：现在「＋」是「图 + 容器 + 阴影」一串连着压的（见 maskCenterAction），
        // 只还原两层的话外圈那几层还是 alpha=0，宿主的命中检测照样跳过去。
        // 往上把这一串里被我们压过的都临时还原，点完再一起压回去。
        final java.util.List<View> chainRestored = new java.util.ArrayList<View>();
        try {
            View cur = parent != null ? parent : target;
            for (int up = 0; up < 4; up++) {
                ViewParent pp = cur.getParent();
                if (!(pp instanceof View)) break;
                View anc = (View) pp;
                if (anc == h.bar || inside(h.bar, anc)) break;
                if (FanqieSelfMask.masked(anc)) {
                    FanqieSelfMask.restore(anc);
                    chainRestored.add(anc);
                }
                cur = anc;
            }
        } catch (Throwable ignored) {
        }
        // 0.1.38：先走宿主自己那条点击回调。
        // 小红书那颗「＋」是底栏自己 onDraw 画出来的，合成触摸落进去只点亮了选中态，
        // 没走到发布逻辑（用户报「点中间＋不触发原生发布」）。performClick 调的就是
        // 宿主自己挂的 onClickListener，和手指点是一个效果；返回 false 再退回合成触摸。
        boolean hit = false;
        try {
            View c = target;
            for (int up = 0; up < 7 && c != null; up++) {
                if (c.isClickable() || c.hasOnClickListeners()) {
                    hit = c.performClick();
                    if (hit) break;
                }
                ViewParent pp = c.getParent();
                if (!(pp instanceof View)) break;
                View nxt = (View) pp;
                if (nxt == h.bar || (h.bar != null && inside(h.bar, nxt))) break;
                c = nxt;
            }
        } catch (Throwable ignored) {
        }
        if (!hit) {
            try {
                hit = h.bar != null && tapDeepestAt(h.bar, target);
                if (!hit) {
                    if (parent != null) tapCenterIn2(target, parent);
                    else if (h.bar != null) tapCenterIn2(target, h.bar);
                }
            } catch (Throwable ignored) {
            }
        }
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (wasMasked && target.isAttachedToWindow()) FanqieSelfMask.mask(target);
                    if (parentMasked && parent != null && parent.isAttachedToWindow()) {
                        FanqieSelfMask.mask(parent);
                    }
                    for (View anc : chainRestored) {
                        if (anc != null && anc.isAttachedToWindow()) FanqieSelfMask.mask(anc);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, 400L);
        return hit;
    }

    /**
     * 直接翻页面容器（0.1.56，用户第 1 条）。
     *
     * 闲鱼 / 番茄的底栏是「指示器」：它自己只画图标文字，真正装页面的是 ViewPager2。
     * 底栏那层不接触摸的时候，我们派多少次触摸都不会切页 —— 用户看到的就是
     * 「一直固定在打开的那个界面」。这里直接找到那个分页容器、setCurrentItem。
     *
     * 只在「触摸那条路试完还没切过去」时才走（attempt == 1），所以不会重复切。
     * 找不到分页容器就返回 false，调用方维持原样的兜底，不会误切。
     */
    /**
     * 读「大分页容器」现在停在第几页，读不到返回 -1。
     *
     * 只用来判断一次点击有没有真的生效 —— 0.1.59 起点击改成阶梯式，
     * 必须知道前一步成没成，才不会像以前那样一口气点三次（闲鱼 tab 三连点 = 刷新）。
     */
    private static int pagerPos(Holder h) {
        try {
            ViewGroup bar = h == null ? null : h.bar;
            if (bar == null) return -1;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return -1;
            int sw = root.getWidth();
            int sh = root.getHeight();
            if (sw <= 0 || sh <= 0) return -1;
            View best = null;
            int bestArea = 0;
            // 0.1.68：同 pagerJump —— 同父兄弟优先，其次「包含底栏」，最后面积最大。
            View holderSame = null;
            int sameArea = 0;
            View holderWrap = null;
            int wrapArea = 0;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            int budget = 400;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v == h.shield || v == bar || inside(v, bar)) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                if (v.getClass().getName().contains("ViewPager")) {
                    Rect r = windowRectOf(v);
                    if (r.width() >= sw * 0.7f && r.height() >= sh * 0.4f
                            && r.height() <= sh * 1.05f) {
                        int area = r.width() * r.height();
                        if (area > bestArea) {
                            bestArea = area;
                            best = v;
                        }
                        if (v.getParent() != null && v.getParent() == bar.getParent()
                                && area > sameArea) {
                            sameArea = area;
                            holderSame = v;
                        }
                        if (inside(bar, v) && area > wrapArea) {
                            wrapArea = area;
                            holderWrap = v;
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            View holder = holderSame != null ? holderSame : holderWrap;
            if (holder != null) best = holder;
            if (best == null) {
                Glass.log("Dock:pager 读不到（没找到 ViewPager 容器）");
                return -1;
            }
            for (Class<?> c = best.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method m = c.getMethod("getCurrentItem");
                    Object o = m.invoke(best);
                    if (o instanceof Integer) {
                        Glass.log("Dock:pager 页=" + o + " 类=" + best.getClass().getName());
                        return (Integer) o;
                    }
                } catch (Throwable ignored) {
                }
                for (String fn : new String[]{"mCurrentItem", "mCurItem"}) {
                    try {
                        java.lang.reflect.Field f = c.getDeclaredField(fn);
                        f.setAccessible(true);
                        Object o = f.get(best);
                        if (o instanceof Integer) {
                            Glass.log("Dock:pager 页=" + o + " 字段=" + fn + " 类=" + best.getClass().getName());
                            return (Integer) o;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            Glass.log("Dock:pager 读不到 currentItem 类=" + best.getClass().getName());
            return -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static boolean pagerJump(Holder h, int want) {
        try {
            ViewGroup bar = h == null ? null : h.bar;
            if (bar == null || h.tabs == null) return false;
            int n = h.tabs.size();
            if (n <= 2 || want < 0 || want >= n) return false;
            String pkg = pkgOfView(bar);
            // 中间那颗是「卖闲置 / 发布」：它本来就不切页，不能拿它去翻页面。
            boolean midSlot = (n % 2 == 1)
                    && (Hosts.inlinePlus(pkg) || isPopupSlot(pkg, want));
            if (midSlot && want == n / 2) return false;
            int idx = want;
            // 有占位格时，右侧那几格在分页容器里的下标要往前挪一位。
            if (midSlot && want > n / 2) idx = want - 1;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return false;
            int sw = root.getWidth();
            int sh = root.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            View best = null;
            int bestArea = 0;
            // 0.1.68：底栏和页面容器的关系有两种 ——
            //   · 闲鱼：底栏长在主容器 MainNavigateTabViewPager 里面（父子）
            //   · 番茄：底栏和页面容器是兄弟，挂在同一个父级下（日志 ActiveFrameLayout 子=5）
            // 0.1.67 只认父子，番茄上 holder 永远是 null，于是又退回「面积最大」，
            // 选中了书架自己的 InterceptSelectViewPager —— 用户点书架跳到子页面。
            // 现在两档都认：同父兄弟优先，其次「包含底栏」，最后才是面积最大。
            View holderSame = null;
            int sameArea = 0;
            View holderWrap = null;
            int wrapArea = 0;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            int budget = 500;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v == h.shield || v == bar || inside(v, bar)) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                String cn = v.getClass().getName();
                if (cn.contains("ViewPager")) {
                    Rect r = windowRectOf(v);
                    if (r.width() >= sw * 0.7f && r.height() >= sh * 0.4f
                            && r.height() <= sh * 1.05f) {
                        int area = r.width() * r.height();
                        if (area > bestArea) {
                            bestArea = area;
                            best = v;
                        }
                        if (v.getParent() != null && v.getParent() == bar.getParent()
                                && area > sameArea) {
                            sameArea = area;
                            holderSame = v;
                        }
                        if (inside(bar, v) && area > wrapArea) {
                            wrapArea = area;
                            holderWrap = v;
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            View holder = holderSame != null ? holderSame : holderWrap;
            if (holder != null) {
                if (holder != best) {
                    Glass.log("Dock:主容器优先 " + holder.getClass().getSimpleName()
                            + (holder == holderSame ? "（同父兄弟）" : "（包含底栏）")
                            + "，放弃按面积选中的 "
                            + (best == null ? "无" : best.getClass().getSimpleName()));
                }
                best = holder;
            }
            if (best == null) return false;
            if (!callSetCurrentItem(best, idx)) return false;
            Glass.log("Dock:直接翻页 " + best.getClass().getSimpleName() + " → " + idx);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean callSetCurrentItem(View pager, int idx) {
        for (Class<?> c = pager.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Method m = c.getMethod("setCurrentItem", int.class);
                m.setAccessible(true);
                m.invoke(pager, idx);
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static void tapRatio(View bar, int index, int count) {
        if (bar == null) return;
        try {
            int w = bar.getWidth();
            int hgt = bar.getHeight();
            if (w <= 0 || hgt <= 0) return;
            // 注意：dispatchTouchEvent 要的是「相对这个 View」的坐标，不是窗口坐标。
            final float x = w * (index + 0.5f) / Math.max(1, count);
            final float y = hgt * 0.5f;
            final long downAt = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent down = android.view.MotionEvent.obtain(
                    downAt, downAt, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            try {
                bar.dispatchTouchEvent(down);
            } finally {
                down.recycle();
            }
            // 0.1.55：UP 必须真的分帧发出去。
            //
            // 以前 DOWN / UP 在同一个 loop 里连着 dispatch，事件时间戳写的是 +40ms，
            // 但实际间隔是 0 —— 自绘底栏（闲鱼 MainNavigateTabIndicator、番茄那条、
            // 小红书 TabBarView）按真实帧算手指位移和点击时长，这种情况直接当「无效触摸」
            // 丢掉：不报错、也不切页，用户看到的就是「点 tab 没反应」。
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        long upAt = android.os.SystemClock.uptimeMillis();
                        android.view.MotionEvent up = android.view.MotionEvent.obtain(
                                downAt, upAt, android.view.MotionEvent.ACTION_UP, x, y, 0);
                        try {
                            bar.dispatchTouchEvent(up);
                        } finally {
                            up.recycle();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, 70L);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 把「底栏那一条」里的关键 View 打一遍（0.1.59）。
     *
     * 用户报「消息 / 我的页底下那条白 / 灰还在」，单看截图没法区分是
     * ①列表已经滚到底、下面本来就是页面的白底；
     * ②列表 paddingBottom 还是底栏高、最后一项根本到不了玻璃下面；
     * ③某个子 View 自己带了一层背景。
     * 这三个的修法完全不同，所以先把事实打出来。
     */
    private static void dumpBand(Holder h) {
        try {
            View bar = h == null ? null : h.bar;
            if (bar == null) return;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            int sw = root.getWidth();
            int sh = root.getHeight();
            if (sw <= 0 || sh <= 0) return;
            int[] loc = new int[2];
            bar.getLocationInWindow(loc);
            int bandTop = loc[1] - Math.max(1, h.barOrigH);
            StringBuilder sb = new StringBuilder();
            int hit = 0;
            int scrHit = 0;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            int budget = 1200;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                if (v == h.shield) continue;
                if (h.layer != null && v == h.layer.view()) continue;
                if (v.getVisibility() != View.VISIBLE) continue;
                Rect r = windowRectOf(v);
                if (r.height() > 0 && r.width() >= sw * 0.6f
                        && r.bottom >= bandTop - dp(v, 24)) {
                    if (hit < 20) {
                        sb.append(" [").append(v.getClass().getSimpleName())
                                .append(' ').append(r.width()).append('x').append(r.height())
                                .append(" @").append(r.top);
                        if (v instanceof ViewGroup) {
                            ViewGroup g = (ViewGroup) v;
                            sb.append(" padB=").append(g.getPaddingBottom())
                                    .append(" clipPad=").append(g.getClipToPadding() ? 1 : 0);
                        }
                        sb.append(" bg=").append(v.getBackground() == null ? "-"
                                        : v.getBackground().getClass().getSimpleName())
                                .append(" a=").append(Math.round(v.getAlpha() * 100))
                                .append(" 子=")
                                .append(v instanceof ViewGroup ? ((ViewGroup) v).getChildCount() : 0)
                                .append(']');
                    }
                    hit++;
                }
                // 0.1.65：滚动容器单独列一行，不占上面 hit 的名额。
                // 「内容透不到底」到底是 paddingBottom 挡着、还是 clipToPadding 裁掉、
                // 还是内容本来就少，只看这一行的 padB / clipPad 就能分清楚。
                if (scrollable(v) && r.width() >= sw * 0.6f && scrHit < 6) {
                    if (v instanceof ViewGroup) {
                        ViewGroup sg = (ViewGroup) v;
                        sb.append(" [滚动 ").append(v.getClass().getSimpleName())
                                .append(' ').append(r.width()).append('x').append(r.height())
                                .append(" padB=").append(sg.getPaddingBottom())
                                .append(" clipPad=").append(sg.getClipToPadding() ? 1 : 0)
                                .append(']');
                        // 0.1.66：单独再打一行。拼进上面那串会被系统截断，
                        // 之前 padB 一直看不到就是这个原因。
                        Glass.log("Dock:滚动容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height()
                                + " top=" + r.top + " bottom=" + r.bottom
                                + " padB=" + sg.getPaddingBottom()
                                + " clipPad=" + (sg.getClipToPadding() ? 1 : 0)
                                + " 子=" + sg.getChildCount());
                        scrHit++;
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            Glass.log("Dock:带内诊断 屏高=" + sh + " 带=" + bandTop + "~" + sh
                    + " 命中=" + hit + sb);
        } catch (Throwable t) {
            Glass.warnOnce("dock-dumpband", "Dock:带内诊断出错 " + t);
        }
    }

    /**
     * 认不到底栏时把「底部那一带的候选」打出来：类名 + 尺寸 + 子 View 数。
     * 下次用户把日志发回来，一眼就能看出是他的版本换了结构，还是尺寸判据卡住了。
     */
    private static String describeCandidates(Activity act) {
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return "";
            final int sh = decor.getHeight();
            final int sw = decor.getWidth();
            if (sh <= 0 || sw <= 0) return "";
            final StringBuilder sb = new StringBuilder("；底部候选：");
            final int[] count = new int[]{0};
            walkCandidates((ViewGroup) decor, sh, sw, sb, count);
            return count[0] == 0 ? "；底部候选：一个都没有" : sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static void walkCandidates(ViewGroup g, int sh, int sw,
                                       StringBuilder sb, int[] count) {
        if (count[0] >= 5) return;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            int[] loc = new int[2];
            c.getLocationInWindow(loc);
            int bottom = loc[1] + c.getHeight();
            if (c.getWidth() >= sw * 0.4f && bottom >= sh * 0.80f
                    && c.getHeight() > 0 && c.getHeight() <= sh * 0.35f
                    && count[0] < 5) {
                count[0]++;
                sb.append(" [").append(c.getClass().getSimpleName())
                        .append(' ').append(c.getWidth()).append('x').append(c.getHeight())
                        .append(" @").append(loc[1]).append(" 子=")
                        .append(c instanceof ViewGroup ? ((ViewGroup) c).getChildCount() : 0)
                        .append(']');
            }
            if (c instanceof ViewGroup) walkCandidates((ViewGroup) c, sh, sw, sb, count);
        }
    }

    private static String describe(ViewGroup bar) {
        try {
            int[] loc = new int[2];
            bar.getLocationInWindow(loc);
            return bar.getClass().getName() + " " + bar.getWidth() + "x" + bar.getHeight()
                    + " @" + loc[0] + "," + loc[1] + " tabs=" + tabItems(bar).size();
        } catch (Throwable t) {
            return bar.getClass().getName();
        }
    }

    /**
     * 热重载：把本家所有已挂在本进程页面上的 Dock 拆干净。
     *
     * <p>走的是各家用了几百次的 {@code detach} —— 视图 dispose、轮询 removeCallbacks、
     * 遮罩/导航栏/内边距还原全部覆盖，拆完就是「从没挂过」的状态。新代随后重新挂载，
     * 页面上下不会出现两份 Dock。
     */
    static void detachAllForReload() {
        java.util.List<Activity> activities;
        synchronized (ALL) {
            activities = new java.util.ArrayList<Activity>(ALL.keySet());
        }
        for (Activity a : activities) {
            try {
                detach(a);
            } catch (Throwable t) {
                Glass.warn("Dock:热重载拆除失败 " + t);
            }
        }
    }

    static {
        Reload.register(new Runnable() {
            @Override
            public void run() {
                detachAllForReload();
            }
        });
    }
}
