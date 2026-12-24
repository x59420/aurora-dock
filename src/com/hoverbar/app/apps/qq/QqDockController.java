package com.hoverbar.app.apps.qq;
import com.hoverbar.app.Reload;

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
import com.hoverbar.app.IsoDock;
import com.hoverbar.app.Hosts;
import com.hoverbar.app.Glass;
import com.hoverbar.app.FallbackDock;
import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.DockLayer;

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
public final class QqDockController {

    /** QQ 底栏容器的类名（跨版本不变）。 */
    private static final String TAB_LAYOUT = "com.tencent.mobileqq.widget.QQTabLayout";
    /** QQ 自带的那层原生模糊底，和底栏是兄弟节点。 */
    private static final String BLUR_HINT = "QQBlurViewWrapper";

    /** 认不到真实格子时的兜底文案。 */
    private static final String[] FALLBACK_LABELS = {"消息", "频道", "联系人", "动态"};

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /**
     * 低频兜底轮询间隔：发现/显隐/几何的主通道是框架信号
     * （setContentView、decor layout、底栏 attach/addView、Fragment
     * 事务、侧栏/弹层钩子，见 onFrameworkSignal，合并后即时 tick）；
     * poll 只兜信号全漏，从 200ms 降到 400ms。tick 分频按墙钟校准：
     * 设置同步/底栏换人检查 %5=2s（原 %10@200ms）、底带清扫每轮
     * 400ms（原 %2@200ms）、心跳 %25=10s（原 %50@200ms）。
     * 按轮去抖（hideStreak 3 轮/okStreak 2 轮）语义：信号 tick 有
     * 100ms 最小间隔，3 轮至少跨 200ms；poll 兜底时 3 轮跨 800ms，
     * 强信号（抽屉/弹层/聊天布局）当帧收，不走去抖。
     */
    private static final long POLL_MS = 400L;
    /**
     * 信号脉冲窗口（0.2.100）：只在收到信号后的这段时间里跑 400ms 兜底拍，
     * 窗口一过彻底停表，没有常驻轮询。
     */
    private static final long PULSE_MS = 2000L;
    /** 信号 tick 最小间隔：连发信号合并成一轮。 */
    private static final long SIGNAL_TICK_MIN_MS = 100L;
    /** 找底栏的重试次数与间隔。QQ 首屏要等 ViewPager2 布局完。 */
    private static final int MAX_TRIES = 40;
    private static final long RETRY_MS = 250L;

    private static final WeakHashMap<Activity, Holder> ALL = new WeakHashMap<>();
    /** 正在重试安装的页面：onCreate / onResume 会重复叫 attach，这里去重。 */
    private static final WeakHashMap<Activity, Boolean> TRYING = new WeakHashMap<>();
    /** 正在等待执行的安装重试：信号来了提前跑，不叠链。 */
    private static final WeakHashMap<Activity, Runnable> ATTEMPT_PENDING = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Long> SIGNAL_TICK_AT = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> SIGNAL_TICK_PENDING =
            new WeakHashMap<>();
    /** decor 布局/attach 监听（装上之前就挂，发现底栏靠它）。 */
    private static final WeakHashMap<View, Object[]> DECOR_WATCHERS = new WeakHashMap<>();
    private static final WeakHashMap<View, int[]> DECOR_SIZES = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> BAR_ATTACH_WATCHED = new WeakHashMap<>();
    /** Compose 隔离层在本页画不出来时，整页改走 Canvas 兜底（只记本家页面）。 */
    private static final WeakHashMap<Activity, Boolean> FORCE_FALLBACK = new WeakHashMap<>();

    public static final class Holder {
        /** 所属页面：守卫登记归属、拆除时整页解除用。 */
        Activity act;
        final ViewGroup bar;
        View blur;
        /** 压在原生底栏那一条上的透明挡板：原生已经透明了，但绝不能再让它吃到点击。 */
        View shield;
        DockLayer layer;
        /** 本次挂的是 Canvas 兜底层（Compose 已判定画不出来，不再反复重装它）。 */
        boolean fallbackUsed;
        QqBackdrop backdrop;
        final List<View> tabs = new ArrayList<>();
        /** 轮询还活着吗。 */
        boolean live = true;
        /** 信号脉冲窗口截止时刻：过点即停表，常驻轮询归零（0.2.100）。 */
        long pulseUntil;
        Runnable poll;
        /** 上一次量到的窗口尺寸，变了就重量位置。 */
        int lastW = -1;
        int lastH = -1;
        /** 日志去抖：同一句只在值变化时打一次。 */
        String lastSig = "";
        /** 上次画图标那批格子的身份签名：没换人就不重画位图（200ms 一轮，重画太费）。 */
        int tabsSig = 0;
        /** 角标签名：变了才重传 setBadges。 */
        int badgeSig = 0;
        Bitmap[] icons;
        /** 高亮（选中 / 拖动跟随）那一格的原生实心图标，和 icons（线性版）一一对应。 */
        Bitmap[] iconFills;
        /** 照片型图标不要着色。 */
        boolean[] iconKeep;
        /**
         * 原生图标是两套：选中那颗实心填色、其余线框（深浅色还各有一套）。
         * 选中态一变就重新取一轮，否则选中那颗还顶着上一态的图标。
         */
        int iconSelIndex = -1;
        long iconRefreshUntil;
        long iconLastAt;
        /** 每格图标是在什么状态下取的：1 = 未选中（线框版，可长期用），0 = 选中（实心版，暂用）。 */
        int[] iconState;
        /** 切完 tab 头 0.7 秒宿主还在换图标：这段窗口内抓到的一律只当临时用。 */
        long iconSettleUntil;
        /** 图标诊断日志打过没有（同一个签名只打一次，别刷屏）。 */
        int iconLoggedSig = Integer.MIN_VALUE;
        /** 上一次推给渲染层的签名：没变就不推，省掉每 200ms 一次重组。 */
        int tabsPushSig;
        int fillPushSig;
        /** 深浅判定缓存（700ms，同其它 19 家 hostDark 口径）。 */
        boolean dark;
        long darkAt;

        /** Activity 已经 pause（被别的窗口盖住 / 切后台）：轮询不许再把玻璃拉回来。 */
        boolean paused;
        /** 连续几轮判定「首页在前」：抖一下不算，稳两轮再显示。 */
        int okStreak;
        /** 连续几轮判定「不该显示」：单帧误判不许把玻璃打掉。 */
        int hideStreak;
        /** 最近一次收起的时间 + 短时间内来回收放了几次：用来发现判据自激。 */
        long lastFlipAt;
        int flips;
        /** 判据自激熔断：这段时间内只按底栏可见性判断，到点自动恢复（绝不再永久停用）。 */
        boolean deepDisabled;
        long deepDisabledUntil;
        /** 「整页压上来」连续命中的轮数：一帧不算，稳两轮再收。 */
        int pageHits;
        boolean pageStrong;
        /** 上一次重装玻璃层的时间：底栏节点抖动时不许连续重装。 */
        long lastAttachAt;
        /** 底栏那几个采样点能不能用来判「被页面盖住」（装上时先量一次，量不准就整条不用）。 */
        boolean hitReliable = true;
        /** 轮询计数：给「隔几轮才做一次的活」用。 */
        int tick;
        /** 性能优化（2026-12-19）：冷启动挂载后 1.8s/切格后 450ms 沉降期延后重活。 */
        long perfSettleUntil;
        /** 底色急扫窗（2026-12-19 审计恢复）：挂载2.5s/切格1.5s内底带清扫豁免沉降、每拍400ms跑。 */
        long baseUrgentUntil;
        long lastTabsScanAt;
        int lastBarChildCount = -1;
        int[] perfBadgeCache;
        String[] perfBadgeTextCache;
        Bitmap[] perfBadgeImageCache;
        /** 这一次判定的原因，进日志用。 */
        String lastWhy = "";
        /** 侧栏/聊天页/被盖住这三条比较费，隔一轮算一次，结果缓存在这。 */
        boolean deepHide;
        /** 导航栏原状态，收起 / 拆除的时候还回去。 */
        boolean navSaved;
        int navColor;
        int navFlags;
        boolean navContrast;
        /** 窗口 flags 原值（导航栏透明要动到 DRAWS_SYSTEM_BAR_BACKGROUNDS）。 */
        boolean navWinSaved;
        int navWinFlags;
        /** 底栏那一条上被我们压掉的伴生层 / 容器（拆除时逐个还原）。 */
        final List<View> bandMasked = new ArrayList<>();
        /** 只被我们摘掉背景的容器（拆除时把原来的 drawable 还回去）。 */
        final List<View> bgCleared = new ArrayList<>();
        /** 侧边栏打开这种「一定是整页压上来」的信号：不走 600ms 去抖，当轮就收。 */
        boolean hardHide;
        /**
         * 现在真的显示着的「侧栏 / 个人中心」层，以及它们各自是什么时候显示的。
         *
         * 以前这里是 onCoverLayer(shown) 一个布尔：只要收到一次 setVisibility(GONE) 就
         * 立刻把闸门打开。QQ 的侧栏容器在打开/关闭动画里会连着刷好几次可见性 ——
         * 日志里「收起 → 3 毫秒后侧栏关闭、Dock 放回」就是这么来的，用户看到的是
         * 「闪一下又出来了」。
         * 现在改成记账：只认真的在屏幕上的那一层；关掉也要 400ms 缓冲，短暂闪烁不放开。
         */
        final java.util.IdentityHashMap<View, Long> coverViews = new java.util.IdentityHashMap<>();
        /** 侧栏层全部关掉之后再等这么久才放 Dock 回来（挡关闭动画里的抖动）。 */
        long coverReleaseAt;
        /** 宿主自己的 DrawerLayout 刚 openDrawer 过（三种挂法里最明确的一种信号）。 */
        boolean drawerLatch;
        long drawerLatchAt;
        /** 底栏那一条还有几个采样点归底栏自己占着（-1 = 量不出来）。 */
        int spotHits;
        /** 采样点上"盖着底栏的整页"有几个。 */
        int spotBig;
        /** 侧栏候选诊断是不是已经打过（限频，别刷屏）。 */
        long drawerLoggedAt;
        /** 「底栏位置被占住」连续成立的轮数。 */
        int spotStreak;
        /** 占住底栏的是谁（进日志用）。 */
        String spotWhy = "";
        /** 每次绘制前把原生底栏压回去的钩子：宿主自己刷回 alpha 也来不及露脸。 */
        android.view.ViewTreeObserver.OnPreDrawListener guard;
        View guardDecor;
        /** 最近一次「发起新页面、提前收起」的时间。 */
        long lastLeavingAt;
        /** 底栏那一条扫过几轮（给"每 N 轮做一次的活"用）。 */
        int bandSweeps;
        /** 导航栏那条的候选诊断是不是已经打过（每页只打一次，别刷屏）。 */
        boolean navLogged;
        long navLoggedAt;
        int navLoggedTab = -999;
        /**
         * 装上那一刻，底栏采样点最顶层「这一页」都是谁。
         *
         * QQ 有些版本在底栏上面常驻一层透明装饰（触摸层、浮层），按几何采样会一直被算成
         * 「有页面盖住底栏」，Dock 就会永久收着不出来。装上那一刻已经存在的层记成基线，
         * 之后只有「新压上来的层」才算遮挡 —— 头像侧栏、二级页都是新层，一定会被认出来，
         * 而常驻装饰不会再把 Dock 判死。
         */
        final List<View> baselineLayers = new ArrayList<>();
        /**
         * 基线真的记上了没有。信号认栏当帧装上时底栏可能还是 0x0（没布局完），
         * 那一刻 captureBaseline 记不到任何层；基线为空时遮挡判据会把首页自己的
         * FragmentContainerView 判成「整页盖住底栏」把 Dock 永久收掉（0.2.37 日志
         * 17:23 实证：挂上即收起、采样 0/5、心跳一直显示=0）。没记上之前不许
         * 启用遮挡判据，底栏一布局完就在 hostShowsDock 里补记。
         */
        boolean baselineReady;
        /** 有没有见过窗口拿到焦点：从没拿到过焦点的机型，不能用"失焦"当收起判据。 */
        boolean sawFocus;
        /** 连续失焦的轮数。 */
        int blurStreak;
        /** 收起时刻：连续收着太久要自愈，绝不让 Dock 永久消失。 */
        long hiddenSince;
        /** 这一轮快速判据认到的聊天页（每轮都算，不等隔轮）。 */
        boolean fastChat;
        /** 布局监听的节流时间。 */
        long lastLayoutAt;
        android.view.ViewTreeObserver.OnGlobalLayoutListener layout;
        View layoutDecor;

        /** 最近一次收起的时刻：刚收起来的 300ms 内先等一轮（防转场闪），之后第一轮 ok 就立刻摆回来。 */
        long lastHideAt;
        /** 基线层各自的位置：侧栏 / 抽屉滑进来之后位置变了，就不再算「常驻装饰」。 */
        final List<Rect> baselineRects = new ArrayList<>();
        /** 页面内容容器（android.R.id.content）：判「有整页盖在内容上」（头像侧栏、二级页）。 */
        View content;
        /** 正在显示的弹层 / 对话框个数：有的话 Dock 一直收着，全部关掉才放回来。 */
        int popups;
        /** 最近一次弹层打开的时间：用来兜「dismiss 钩子没吃到」的僵尸计数。 */
        long popupAt;
        /** 内容区被判成「被整页盖住」的连续轮数。 */
        int overlayStreak;
        /** 最近一次弹层收起的时间：收起后给一轮缓冲，别让 Dock 在关闭动画中间冒出来。 */
        long popupClosedAt;
        /** 底栏带矩形（窗口坐标）：绘制前薄层守卫用，applyGeometry 每轮刷新。 */
        Rect bandRect;
        /** 上一轮选中格：切 tab 那一刻立刻清扫底色，不等 400ms 周期。 */
        int lastTabSel = -999;
        /** 认到的抽屉容器（DrawerFrame 这类含底栏的整屏容器）：缓存后每帧只查它的子层几何。 */
        View drawerCandidate;
        /** 这次收起是抽屉/侧栏造成的：关掉后才允许快速放回，别和聊天/弹层抢。 */
        boolean drawerHidden;
        boolean showCheckScheduled;
        long lastDrawerCheckAt;
        /** 绘制前底带容器守卫的节流时间（stripGuard 只认叶子，容器靠这道）。 */
        long lastBandGuardAt;
        /** 底带近失诊断的限频时间（判据又漏时日志直接说漏在哪一层）。 */
        long bandDiagAt;
        /** 页面背景保护诊断限频。 */
        long protectDiagAt;
        /** 内容铺底改过的下边距原值（hide/detach 还原）。 */
        final java.util.IdentityHashMap<View, Integer> fillMarginOrig =
                new java.util.IdentityHashMap<>();
        /** 内容铺底改过的精确高原值（hide/detach 还原）。 */
        final java.util.IdentityHashMap<View, Integer> fillHeightOrig =
                new java.util.IdentityHashMap<>();
        /** 内容铺底已施加的延高量 px（自校正：期望延高=已施加+当前缺口）。 */
        final java.util.IdentityHashMap<View, Integer> fillExt =
                new java.util.IdentityHashMap<>();
        /** 内容铺底改过的 paddingBottom 原值（hide/detach 还原）。 */
        final java.util.IdentityHashMap<View, Integer> fillPadOrig =
                new java.util.IdentityHashMap<>();
        /** 内容铺底放开的祖先裁剪原值 bit0=clipChildren bit1=clipToPadding。 */
        final java.util.IdentityHashMap<View, Integer> fillClipOrig =
                new java.util.IdentityHashMap<>();
        /** 联系人页铺底延高前容器原顶边（只锚顶部防上移被切，底部铺底不动）。 */
        final java.util.IdentityHashMap<View, Integer> fillTopOrig =
                new java.util.IdentityHashMap<>();
        /** 联系人页顶锚改过的 translationY 原值（hide/detach/切走还原）。 */
        final java.util.IdentityHashMap<View, Float> fillTransOrig =
                new java.util.IdentityHashMap<>();
        /** 已挂顶锚布局监听的容器（防重复挂）。 */
        final java.util.IdentityHashMap<View, Boolean> fillTopAnchored =
                new java.util.IdentityHashMap<>();
        /** 顶锚已施加的补回量（绝对量非累加；只动我们补过的容器，
         *  不跟宿主自己的 translationY 动画打架）。 */
        final java.util.IdentityHashMap<View, Float> fillTopApplied =
                new java.util.IdentityHashMap<>();
        /** 内容铺底诊断限频（按 tab：切 tab 立刻打，同 tab 20s 一条）。 */
        long fillDiagAt;
        int fillDiagTab = -999;
        /** 动态格胶囊 alpha 诊断限频（变了才打）。 */
        float lastCapsuleAlpha = -1f;

        Holder(ViewGroup bar) {
            this.bar = bar;
        }
    }

    private QqDockController() {
    }

    // ------------------------------------------------------------ 生命周期

    /** 页面回到前台：已经有玻璃就只显示，没有就重新装。 */
    public static void attach(final Activity act) {
        if (act == null) return;
        if (!DockPrefs.qqEnabled(act)) {
            detach(act);
            return;
        }
        Glass.setVerbose(DockPrefs.logEnabled(act));
        ensureDecorWatcher(act);
        Holder h;
        synchronized (ALL) { h = ALL.get(act); }
        if (h != null && h.live) {
            View lv = h.layer == null ? null : h.layer.view();
            boolean orphan = lv == null || lv.getParent() == null || !lv.isAttachedToWindow();
            if (!orphan) {
                h.paused = false;
                h.okStreak = 0;
                show(act, h);
                signalTick(act, false);
                return;
            }
            // 切后台再回来时宿主有时会把玻璃整层摘掉：holder 还在、底栏也还在，
            // 但画面上的玻璃没了 —— 用户看到的就是「退后台回来 Dock 消失了」。
            // 这种情况直接拆了重装，别让一个没挂在窗口上的层继续假装显示。
            Glass.log("QQ:回来时玻璃层已经不在窗口里，重装");
            detach(act);
        }
        synchronized (TRYING) {
            if (TRYING.containsKey(act)) return;
            TRYING.put(act, Boolean.TRUE);
        }
        attempt(act, 0);
    }


    // ------------------------------------------------------------ 信号驱动 + 守卫登记

    /**
     * 宿主层让位/铺底的唯一入口：SelfMask 记原值，布局守卫登记期望值，
     * 宿主写回在 View 分发点当场拦截（见 QqLayoutGuard）；predraw 与
     * 低频 poll 是第二、三层兜底。placeholder=true 只给底栏本体
     * （占位防塌陷，正常改尺寸放行）。
     */
    static void maskLayer(View v, Activity act, boolean placeholder) {
        if (v == null) return;
        QqLayoutGuard.installHooks();
        QqSelfMask.mask(v);
        QqLayoutGuard.registerAlpha(v, QqSelfMask.effectiveAlpha(v), act);
        if (placeholder) {
            QqLayoutGuard.registerBarPlaceholder(v, act);
            ensureBarAttachWatcher(v, act);
        }
    }

    static void restoreLayer(View v) {
        if (v == null) return;
        QqLayoutGuard.release(v);
        QqSelfMask.restore(v);
    }

    static void restoreBg(View v) {
        if (v == null) return;
        QqLayoutGuard.release(v);
        QqSelfMask.restoreBackground(v);
    }

    private static void ensureBarAttachWatcher(final View bar, final Activity owner) {
        if (bar == null) return;
        synchronized (BAR_ATTACH_WATCHED) {
            if (BAR_ATTACH_WATCHED.containsKey(bar)) return;
            BAR_ATTACH_WATCHED.put(bar, Boolean.TRUE);
        }
        try {
            bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    Activity act = activityOf(v.getContext());
                    if (act == null) act = owner;
                    if (act != null) onFrameworkSignal(act, "底栏attach", true);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    if (owner != null && !owner.isFinishing() && !owner.isDestroyed()) {
                        onFrameworkSignal(owner, "底栏detach", true);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * decor 布局/attach 监听：装上之前就挂。setContentView 后内容铺开、
     * 底栏被 add 进来都会触发 decor 全局布局，这是「底栏出现了」最稳的
     * 框架信号；装上之后只在 decor 尺寸变化时 tick，滚动不刷采样。
     */
    private static void ensureDecorWatcher(final Activity act) {
        if (act == null) return;
        final View decor;
        try {
            decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        } catch (Throwable t) {
            return;
        }
        if (decor == null) return;
        synchronized (DECOR_WATCHERS) {
            if (DECOR_WATCHERS.containsKey(decor)) return;
        }
        final android.view.ViewTreeObserver.OnGlobalLayoutListener layout =
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        try {
                            int w = decor.getWidth();
                            int h = decor.getHeight();
                            boolean sizeChanged;
                            synchronized (DECOR_SIZES) {
                                int[] last = DECOR_SIZES.get(decor);
                                sizeChanged = last == null || last[0] != w || last[1] != h;
                                if (sizeChanged) DECOR_SIZES.put(decor, new int[]{w, h});
                            }
                            Holder holder;
                            synchronized (ALL) { holder = ALL.get(act); }
                            boolean trying;
                            synchronized (ATTEMPT_PENDING) {
                                trying = ATTEMPT_PENDING.containsKey(act);
                            }
                            // 没装上又没在重试的页面布局连发不发信号，免得空转。
                            if (sizeChanged || trying
                                    || (holder != null && holder.live)) {
                                onFrameworkSignal(act, "decor layout", false);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                };
        final View.OnAttachStateChangeListener attach =
                new View.OnAttachStateChangeListener() {
                    @Override
                    public void onViewAttachedToWindow(View v) {
                        onFrameworkSignal(act, "decor attach", false);
                    }

                    @Override
                    public void onViewDetachedFromWindow(View v) {
                        synchronized (DECOR_WATCHERS) { DECOR_WATCHERS.remove(decor); }
                        synchronized (DECOR_SIZES) { DECOR_SIZES.remove(decor); }
                    }
                };
        try {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(layout);
            decor.addOnAttachStateChangeListener(attach);
            synchronized (DECOR_WATCHERS) {
                DECOR_WATCHERS.put(decor, new Object[]{layout, attach});
            }
        } catch (Throwable ignored) {
        }
    }

    private static void removeDecorWatcher(Activity act) {
        if (act == null) return;
        View decor;
        try {
            decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        } catch (Throwable t) {
            return;
        }
        if (decor == null) return;
        Object[] pair;
        synchronized (DECOR_WATCHERS) { pair = DECOR_WATCHERS.remove(decor); }
        synchronized (DECOR_SIZES) { DECOR_SIZES.remove(decor); }
        if (pair == null) return;
        try {
            decor.getViewTreeObserver().removeOnGlobalLayoutListener(
                    (android.view.ViewTreeObserver.OnGlobalLayoutListener) pair[0]);
        } catch (Throwable ignored) {
        }
        try {
            decor.removeOnAttachStateChangeListener(
                    (View.OnAttachStateChangeListener) pair[1]);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 框架信号统一入口（LiquidTab 对齐第 5 项）：setContentView/
     * addContentView、decor layout/attach、底栏 addView/removeView/
     * attach/detach、Fragment 生命周期/事务都汇到这里，合并后即时
     * discovery/tick；poll 降为低频兜底。
     *
     * strong=true 是底栏本体出现/消失的硬证据，直接 attach 发现；
     * 弱信号只在已装上时 tick、或把正在等的重试提前跑——QQ 每个页面
     * 生命周期都会 attach 一次，弱信号不新建重试链，免得聊天页也
     * 反复全树找底栏。
     */
    public static void onFrameworkSignal(final Activity act, String why, boolean strong) {
        if (act == null) return;
        try {
            if (act.isFinishing() || act.isDestroyed()) return;
            ensureDecorWatcher(act);
            Holder h;
            synchronized (ALL) { h = ALL.get(act); }
            if (h != null && h.live) {
                h.pulseUntil = SystemClock.uptimeMillis() + PULSE_MS;
                signalTick(act, false);
                return;
            }
            if (strong) {
                Runnable pending;
                synchronized (ATTEMPT_PENDING) { pending = ATTEMPT_PENDING.get(act); }
                if (pending != null) {
                    MAIN.removeCallbacks(pending);
                    pending.run();
                } else {
                    attach(act);
                }
                return;
            }
            long now = SystemClock.uptimeMillis();
            synchronized (SIGNAL_TICK_AT) {
                Long last = SIGNAL_TICK_AT.get(act);
                if (last != null && now - last < SIGNAL_TICK_MIN_MS) return;
                SIGNAL_TICK_AT.put(act, now);
            }
            Runnable pending;
            synchronized (ATTEMPT_PENDING) { pending = ATTEMPT_PENDING.get(act); }
            if (pending != null) {
                MAIN.removeCallbacks(pending);
                pending.run();
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 信号驱动的一轮 tick：把 poll 提前跑，跑完它自己按低频续排，
     * 全程一条链（先 removeCallbacks 再 run）。100ms 内连发合并。
     */
    private static boolean signalTick(final Activity act, boolean force) {
        Holder h;
        synchronized (ALL) { h = ALL.get(act); }
        if (h == null || !h.live || h.poll == null) return false;
        final Runnable poll = h.poll;
        long now = SystemClock.uptimeMillis();
        if (!force) {
            long wait;
            synchronized (SIGNAL_TICK_AT) {
                Long last = SIGNAL_TICK_AT.get(act);
                wait = last == null ? 0L : SIGNAL_TICK_MIN_MS - (now - last);
                if (wait <= 0L) SIGNAL_TICK_AT.put(act, now);
            }
            if (wait > 0L) {
                synchronized (SIGNAL_TICK_PENDING) {
                    if (SIGNAL_TICK_PENDING.containsKey(act)) return true;
                    SIGNAL_TICK_PENDING.put(act, Boolean.TRUE);
                }
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        synchronized (SIGNAL_TICK_PENDING) {
                            SIGNAL_TICK_PENDING.remove(act);
                        }
                        signalTick(act, true);
                    }
                }, wait);
                return true;
            }
        } else {
            synchronized (SIGNAL_TICK_AT) { SIGNAL_TICK_AT.put(act, now); }
        }
        MAIN.removeCallbacks(poll);
        poll.run();
        return true;
    }

    /**
     * 宿主自己把某一层显出来了（QqEntry 盯 View.setVisibility 调的）。
     *
     * 头像侧栏 / 抽屉不一定是 PopupWindow，也不一定换 Activity，有些版本就是
     * 主界面里的一层 View：show 出来、盖在内容上，底栏还在它下面。几何采样能认到，
     * 但那要等一轮（200ms + 两轮去抖）；这里在它显示的那一刻直接收，最干脆。
     */
    public static void onCoverLayer(Activity act, View layer, boolean shown) {
        if (act == null) return;
        Holder h;
        synchronized (ALL) { h = ALL.get(act); }
        if (h == null || !h.live) return;
        if (shown) {
            // DrawerFrame 这类整屏容器含着底栏，plausibleCover 会把它排除——
            // 日志里「DrawerFrame 1280x2772 采样=00 在底栏里」就是它。容器本身常驻，
            // 真正滑进来的是它的子层：缓存容器，查子层几何，认到当帧收。
            if (layer instanceof ViewGroup && h.bar != null && inside(h.bar, layer)) {
                h.drawerCandidate = layer;
                if (drawerFrameOpen(h)) hideForDrawer(act, h, "侧栏滑入（DrawerFrame 子层）");
                return;
            }
            if (!plausibleCover(act, layer, h)) return;
            synchronized (h.coverViews) { h.coverViews.put(layer, SystemClock.uptimeMillis()); }
            h.coverReleaseAt = 0L;
            // 类名已过滤、尺寸够整页：显示那一刻就收，不再等 150ms 稳定 + 200ms 轮询。
            try {
                int sw = h.bar.getResources().getDisplayMetrics().widthPixels;
                int sh = h.bar.getResources().getDisplayMetrics().heightPixels;
                if (layer.getWidth() >= sw * 0.45f && layer.getHeight() >= sh * 0.45f) {
                    hideForDrawer(act, h, "侧栏 / 个人中心显示");
                }
            } catch (Throwable ignored) {
            }
        } else {
            boolean had;
            synchronized (h.coverViews) { had = h.coverViews.remove(layer) != null; }
            // 只给「真的关掉过一层」加缓冲。QQ 首页上带 drawer 字样的容器会时不时刷一次
            // GONE，无条件加缓冲的话 Dock 会被反复压住 400ms，看起来就是一直在闪。
            if (had) {
                boolean empty;
                synchronized (h.coverViews) { empty = h.coverViews.isEmpty(); }
                if (empty) { h.coverReleaseAt = SystemClock.uptimeMillis() + 180L; scheduleShowCheck(act, h, 200L); }
            }
        }
    }

    /** 宿主 DrawerLayout 的 open/close（QQ 有些版本就是用标准 DrawerLayout 做的侧栏）。 */
    public static void onDrawerState(Activity act, boolean open) {
        if (act == null) return;
        Holder h;
        synchronized (ALL) { h = ALL.get(act); }
        if (h == null || !h.live) return;
        h.drawerLatch = open;
        if (open) {
            h.drawerLatchAt = SystemClock.uptimeMillis();
            hideForDrawer(act, h, "侧栏（DrawerLayout）打开");
        } else {
            h.coverReleaseAt = SystemClock.uptimeMillis() + 180L;
            scheduleShowCheck(act, h, 200L);
        }
    }

    /**
     * 这一层像不像「盖上来的一整页」。
     *
     * 侧栏容器在 QQ 的树上花样很多，光看类名会误伤（有些容器一直在刷可见性）。
     * 这里只认真的占着屏幕一大块、而且真的显示着的那一层。
     */
    private static boolean plausibleCover(Activity act, View v, Holder h) {
        if (v == null || !v.isAttachedToWindow() || !v.isShown()) return false;
        // 页面根 / 内容容器（底栏就在它里面）永远不算「侧栏」：
        // 这类容器在 QQ 里会跟着布局反复刷可见性，把它当侧栏，Dock 会一直收着不出来。
        if (h != null && h.bar != null && (inside(v, h.bar) || inside(h.bar, v))) return false;
        if (v.getWindowVisibility() != View.VISIBLE) return false;
        // 尺寸不在这里卡：刚 setVisibility(VISIBLE) 的那一帧面板往往还没布局（0x0），
        // 卡了就会把真正的侧栏漏掉。尺寸交给 coverLatch 在后面几轮核（拿到尺寸才算数）。
        try {
            if (QqSelfMask.effectiveAlpha(v) < 0.35f) return false;
        } catch (Throwable t) {
            return false;
        }
        return true;
    }

    /**
     * 侧栏 / 个人中心是不是真的在前台。
     *
     * 三个条件任一成立就算：记账里有一层还显示着（稳定 150ms 以上，挡掉布局里的假可见）、
     * 关闭后的 400ms 缓冲期，或者刚收到宿主 DrawerLayout 的 openDrawer。
     */
    private static boolean coverLatch(Holder h) {
        long now = SystemClock.uptimeMillis();
        if (h.drawerLatch) {
            if (now - h.drawerLatchAt < 10000L) {
                h.coverReleaseAt = now + 180L;
                h.lastWhy = "侧栏（DrawerLayout）在前台";
                return true;
            }
            h.drawerLatch = false;
        }
        boolean any = false;
        synchronized (h.coverViews) {
            java.util.Iterator<java.util.Map.Entry<View, Long>> it = h.coverViews.entrySet().iterator();
            int sw = 0;
            int sh = 0;
            try {
                sw = h.bar.getResources().getDisplayMetrics().widthPixels;
                sh = h.bar.getResources().getDisplayMetrics().heightPixels;
            } catch (Throwable ignored) {
            }
            while (it.hasNext()) {
                java.util.Map.Entry<View, Long> e = it.next();
                View v = e.getKey();
                if (v == null || !v.isAttachedToWindow() || !v.isShown()) {
                    it.remove();
                    continue;
                }
                long age = now - e.getValue();
                boolean big = sw > 0 && sh > 0
                        && v.getWidth() >= sw * 0.45f && v.getHeight() >= sh * 0.45f;
                if (!big) {
                    // 一直是 0 尺寸 / 小碎块：不是一页，别让它把 Dock 压着。
                    if (age > 400L) it.remove();
                    continue;
                }
                // 显示事件已经过类名过滤且尺寸够整页，不再等 150ms 稳定——
                // 那 150ms + 200ms 轮询就是用户说的「显隐不快」。抖动靠关后 180ms 缓冲挡。
                any = true;
            }
        }
        if (any) {
            h.coverReleaseAt = now + 180L;
            h.lastWhy = "侧栏 / 个人中心页面在前台";
            return true;
        }
        if (now < h.coverReleaseAt) {
            h.lastWhy = "侧栏刚关，等一帧";
            return true;
        }
        return false;
    }

    /** 抽屉/侧栏认到就当帧收（不等轮询去抖），并记下这次收起的原因。 */
    private static void hideForDrawer(Activity act, Holder h, String why) {
        h.hardHide = true;
        h.deepHide = true;
        h.drawerHidden = true;
        h.lastWhy = why;
        if (isVisible(h)) {
            hide(act, h);
            Glass.log("QQ:Dock 收起（" + why + "，当帧收）");
        }
    }

    /** 抽屉关掉后快速复查放回：180ms 缓冲后判一次，不等下一轮 200ms 轮询 + okStreak。 */
    private static void scheduleShowCheck(final Activity act, final Holder h, long delay) {
        if (h == null || h.showCheckScheduled) return;
        h.showCheckScheduled = true;
        MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                h.showCheckScheduled = false;
                try {
                    if (!h.live || isVisible(h) || !h.drawerHidden) return;
                    if (h.paused || h.popups > 0 || h.fastChat) return;
                    long now = SystemClock.uptimeMillis();
                    if (now < h.coverReleaseAt) {
                        scheduleShowCheck(act, h, h.coverReleaseAt - now + 20L);
                        return;
                    }
                    if (drawerFrameOpen(h) || coverLatch(h)) return;
                    if (hostShowsDock(act, h)) {
                        show(act, h);
                        Glass.log("QQ:Dock 恢复显示（侧栏关闭，快速放回）");
                    }
                } catch (Throwable ignored) {
                }
            }
        }, delay);
    }

    /**
     * DrawerFrame 这类整屏抽屉容器是不是已经滑开：容器含底栏、常驻可见，
     * 只能看子层——左侧面板子层露进屏内且真在最上层，或含底栏的主页子层被推右。
     * 缓存容器后每帧只查直接子层几何，开销几十个节点，滑入动画中途就能认到。
     */
    private static boolean drawerFrameOpen(Holder h) {
        try {
            if (h == null || h.bar == null) return false;
            View decor = h.bar.getRootView();
            if (decor == null) return false;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            // 主页被推右（底栏左缘离开屏左）本身就是抽屉滑开的硬信号。
            Rect br = rectIn(h.bar, decor);
            if (br.left >= sw * 0.06f) {
                h.lastWhy = "侧栏滑入（主页被推右）";
                return true;
            }
            View cand = h.drawerCandidate;
            if (!(cand instanceof ViewGroup) || !cand.isAttachedToWindow()) return false;
            ViewGroup g = (ViewGroup) cand;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == null || c.getVisibility() != View.VISIBLE) continue;
                if (QqSelfMask.effectiveAlpha(c) < 0.35f) continue;
                Rect r = rectIn(c, decor);
                if (inside(h.bar, c)) {
                    if (r.left >= sw * 0.06f) {
                        h.lastWhy = "侧栏滑入（主页子层被推右）";
                        return true;
                    }
                    continue;
                }
                boolean panel = r.width() >= sw * 0.40f && r.width() <= sw * 0.98f
                        && r.height() >= sh * 0.5f
                        && r.left <= sw * 0.08f && r.right >= sw * 0.12f;
                if (!panel) continue;
                int x = Math.max(1, Math.min((int) (sw * 0.16f), r.right - 8));
                if (x > r.left && coversPoint(decor, c, h, x, (int) (sh * 0.34f))) {
                    h.lastWhy = "侧栏滑入（" + c.getClass().getSimpleName() + "）";
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 页面切走（进聊天页 / 切后台）。
     *
     * 这里**不再主动隐藏**：切到最近任务卡片时，系统截的就是这一帧，
     * 一 pause 就 hide 的话卡片里没有 Dock，回来还得重新长出来 —— 用户报的
     * 「返回后台卡片 Dock 消失了」就是这条。
     *
     * 真正进聊天页 / 二级页时，onPageStarted / onLeaving 已经在转场开始前收掉了；
     * 弹层 / 侧栏由弹层钩子收。这里只记一个「暂停」标记，让轮询停下来别乱显示。
     */
    public static void pause(Activity act) {
        if (act == null) return;
        Holder h;
        synchronized (ALL) { h = ALL.get(act); }
        if (h != null) {
            h.paused = true;
            // 页面切走时侧栏的可见性事件可能收不到（有的版本直接把整层 detach 掉），
            // 记账留着会让 Dock 回来以后一直收着 —— 这里清一次，回来重新判断。
            synchronized (h.coverViews) { h.coverViews.clear(); }
            h.coverReleaseAt = 0L;
            h.drawerLatch = false;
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
            h.hardHide = true;
            if (isVisible(h)) {
                hide(a, h);
                Glass.log("QQ:Dock 收起（宿主弹层 / 对话框打开）");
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
            Glass.log("QQ:Dock 收起（" + act.getClass().getSimpleName() + " 启动）");
            // 这个 pause 是"先收着"的临时标记：新页面要是半透明弹层 / 独立窗口，
            // 主界面根本不会 pause，也就不会有人把它解掉 —— Dock 会永久消失。
            // 1.6 秒后复查一次，主界面已经回到前台就放回来。
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!h.live || !h.paused) return;
                        // 新页面还在最上面（哪怕它没抢焦点）就不能放回来：
                        // 上一版只看「主界面有焦点」，侧栏那种不抢焦点的页面就被判成
                        // 「没盖住」，1.6 秒后 Dock 自己又冒出来了。
                        Activity topNow = QqEntry.topActivity();
                        if (topNow != null && topNow != a && !topNow.isFinishing()) return;
                        if (hostBackInFront(a, h)) {
                            h.paused = false;
                            Glass.log("QQ:Dock 自愈（新页面没盖住主界面）");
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
        final Holder h;
        synchronized (ALL) { h = ALL.get(from); }
        if (h == null || !h.live || h.paused) return;
        long now = SystemClock.uptimeMillis();
        if (now - h.lastLeavingAt < 400L) return;
        h.lastLeavingAt = now;
        h.paused = true;
        hide(from, h);
        Glass.log("QQ:Dock 收起（发起新页面，提前收）");
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!h.live || !h.paused) return;
                    // 新页面真起来了：焦点不在本页，保持收起。
                    if (!from.hasWindowFocus()) return;
                    if (from.isFinishing() || from.isDestroyed()) return;
                    // 除了焦点，还要确认系统记的前台就是本页：侧栏 / 半透明页面
                    // 不抢焦点，只按焦点判断会把 Dock 又摆出来。
                    Activity topNow = QqEntry.topActivity();
                    if (topNow != null && topNow != from && !topNow.isFinishing()) return;
                    h.paused = false;
                    show(from, h);
                    Glass.log("QQ:Dock 恢复显示（新页面没起来）");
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
            android.view.ViewTreeObserver.OnPreDrawListener l =
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            try {
                                if (!h.live) return true;
                                if (h.bar != null && h.bar.getAlpha() > 0.01f) maskLayer(h.bar, act, true);
                                if (h.blur != null && h.blur.getAlpha() > 0.01f) maskLayer(h.blur, act, false);
                                // QQ 是专属控制器，不走平台 GlassDockController 的绘制前守卫：
                                // 以前摘掉的底色被宿主写回要等 400ms 清扫，频道/联系人/动态
                                // 三页就是这么一直有底色。每帧先发现新薄层、再压住已登记层，
                                // 这一帧画出来就是干净的。
                                View decor = act.getWindow() == null ? null
                                        : act.getWindow().getDecorView();
                                if (decor != null && h.bandRect != null && isVisible(h)) {
                                    // 频道页底色带是晚到的容器层：一开始没有、稍后盖上来
                                    // （2026-12-18 真机）。叶子守卫够不着容器，放行
                                    // 「只装底栏的包装容器」且每帧扫；真列表内容由
                                    // stripGuard 内的 insideContentList 排除，不误伤。
                                    QqSelfMask.stripGuard(decor, h.bandRect,
                                            h.bar == null ? 0 : h.bar.getHeight(),
                                            decor.getWidth(), decor.getHeight(), true, true);
                                }
                                // stripGuard 只摘叶子薄层，频道页那块底色是带子 View 的
                                // 容器、每帧守卫够不着，只能等 400ms 清扫，宿主换新实例
                                // 就露一截。32ms 节流补一道底带容器扫描（只摘背景），
                                // 新实例第一两帧就压住；Dock 收着时不扫，别误伤聊天页。
                                long guardNow = SystemClock.uptimeMillis();
                                if (decor != null && isVisible(h)
                                        && guardNow - h.lastBandGuardAt >= 32L) {
                                    h.lastBandGuardAt = guardNow;
                                    if (decor instanceof ViewGroup) {
                                        sweepBottomStrip((ViewGroup) decor, h,
                                                decor.getWidth(), decor.getHeight(), 3000);
                                        if (h.bar != null) {
                                            sweepNavStrip((ViewGroup) decor, h.bar, h,
                                                    decor.getWidth(), decor.getHeight(), 3000);
                                        }
                                    }
                                }
                                // 抽屉滑入不触发布局（纯 translation），只能在绘制前查：
                                // 32ms 节流查缓存容器子层，面板一露头这一帧就收，不等轮询。
                                long now = SystemClock.uptimeMillis();
                                if (now - h.lastDrawerCheckAt >= 32L) {
                                    h.lastDrawerCheckAt = now;
                                    if (isVisible(h)) {
                                        if (drawerFrameOpen(h)) {
                                            hideForDrawer(act, h, h.lastWhy);
                                        }
                                    } else if (h.drawerHidden && !h.drawerLatch
                                            && !drawerFrameOpen(h)) {
                                        // 右滑关抽屉没有可见性/DrawerLayout 事件：
                                        // 绘制前发现面板已滑出就排快速放回，不等轮询。
                                        boolean coverEmpty;
                                        synchronized (h.coverViews) {
                                            coverEmpty = h.coverViews.isEmpty();
                                        }
                                        if (coverEmpty) scheduleShowCheck(act, h, 180L);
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
            Glass.warnOnce("qq-guard", "QQ:绘制前压底栏的钩子没挂上 " + t);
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
                                boolean chat = fastChatLayer(decorRef);
                                h.fastChat = chat;
                                if (!chat && isVisible(h) && drawerFrameOpen(h)) {
                                    hideForDrawer(act, h, h.lastWhy);
                                }
                                if (chat && isVisible(h)) {
                                    hide(act, h);
                                    Glass.log("QQ:Dock 收起（聊天页已铺开，当帧收）");
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    };
            decor.getViewTreeObserver().addOnGlobalLayoutListener(l);
            h.layout = l;
            h.layoutDecor = decor;
        } catch (Throwable t) {
            Glass.warnOnce("qq-layout-watch", "QQ:布局监听没挂上 " + t);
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
        removeDecorWatcher(act);
        Runnable pendingAttempt;
        synchronized (ATTEMPT_PENDING) { pendingAttempt = ATTEMPT_PENDING.remove(act); }
        if (pendingAttempt != null) MAIN.removeCallbacks(pendingAttempt);
        Holder h;
        synchronized (ALL) { h = ALL.remove(act); }
        if (h == null) return;
        h.live = false;
        try {
            if (h.poll != null) MAIN.removeCallbacks(h.poll);
        } catch (Throwable ignored) {
        }
        removeGuard(h);
        removeLayoutWatcher(h);
        try {
            if (h.layer != null) h.layer.dispose();
        } catch (Throwable ignored) {
        }
        try {
            if (h.backdrop != null) h.backdrop.setActive(false);
        } catch (Throwable ignored) {
        }
        removeShield(h);
        restoreNavBar(act, h);
        // 这个页面名下的守卫登记全部还原解除，再逐层 SelfMask 还原（幂等）。
        QqLayoutGuard.releaseOwner(act);
        for (int i = 0; i < h.bandMasked.size(); i++) {
            try {
                restoreLayer(h.bandMasked.get(i));
            } catch (Throwable ignored) {
            }
        }
        h.bandMasked.clear();
        for (int i = 0; i < h.bgCleared.size(); i++) {
            try {
                restoreBg(h.bgCleared.get(i));
            } catch (Throwable ignored) {
            }
        }
        h.bgCleared.clear();
        restoreFill(h);
        try {
            restoreLayer(h.bar);
        } catch (Throwable ignored) {
        }
        try {
            if (h.blur != null) restoreLayer(h.blur);
        } catch (Throwable ignored) {
        }
        Glass.log("QQ:玻璃层已拆除");
    }

    /** 设置页改了开关：关掉的那个进程立刻复原。 */
    public static void applySettings() {
        List<Activity> list = new ArrayList<>();
        synchronized (ALL) { list.addAll(ALL.keySet()); }
        for (Activity a : list) {
            try {
                if (!DockPrefs.qqEnabled(a)) detach(a);
                else attach(a);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void show(Activity act, Holder h) {
        com.hoverbar.app.Evidence.ok("显隐", 0L, "show", act.getClass().getName());
        h.drawerHidden = false;
        try {
            h.layer.view().setVisibility(View.VISIBLE);
            h.layer.view().setAlpha(1f);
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
    }

    private static void hide(Activity act, Holder h) {
        com.hoverbar.app.Evidence.ok("显隐", 0L, "hide", act.getClass().getName());
        try {
            h.lastHideAt = SystemClock.uptimeMillis();
            View v = h.layer.view();
            v.animate().cancel();
            v.setAlpha(0f);
            // 用 INVISIBLE 不用 GONE：GONE 会把这一层退出布局/绘制，从聊天页回来时
            // 要重新测量、重画第一帧，那一帧就是空的（"Dock 回来慢半拍"）。
            v.setVisibility(View.INVISIBLE);
        } catch (Throwable ignored) {
        }
        // 挡板跟着一起让开，否则玻璃都收了它还在底栏那一条上吃触摸。
        try {
            if (h.shield != null) h.shield.setVisibility(View.GONE);
        } catch (Throwable ignored) {
        }
        // 页面在后台就别再采了：采样是这一层最费电的部分。
        try {
            if (h.backdrop != null) h.backdrop.setActive(false);
        } catch (Throwable ignored) {
        }
        // Dock 收着时不许继续改原生内容：底带伴生层/容器底色全部还原，
        // 回首页 show 后下一轮 tick 会按当时页面重新清扫。原生底栏本体
        // 仍保持压掉，避免收放之间闪回原生栏。
        for (int i = 0; i < h.bandMasked.size(); i++) {
            try { restoreLayer(h.bandMasked.get(i)); } catch (Throwable ignored) { }
        }
        h.bandMasked.clear();
        for (int i = 0; i < h.bgCleared.size(); i++) {
            try { restoreBg(h.bgCleared.get(i)); } catch (Throwable ignored) { }
        }
        h.bgCleared.clear();
        restoreFill(h);
        // 我们改过的窗口底色不留在宿主页面上，收起来就还它原样。
        restoreNavBar(act, h);
    }

    private static boolean isVisible(Holder h) {
        try {
            return h.layer != null && h.layer.view().getVisibility() == View.VISIBLE;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------ 安装

    private static void attempt(final Activity act, final int n) {
        synchronized (ATTEMPT_PENDING) {
            if (n == 0 && ATTEMPT_PENDING.containsKey(act)) return;
        }
        Runnable task = new Runnable() {
            @Override
            public void run() {
                synchronized (ATTEMPT_PENDING) {
                    if (ATTEMPT_PENDING.get(act) == this) ATTEMPT_PENDING.remove(act);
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
                    if (install(act)) {
                        doneTrying(act);
                        return;
                    }
                    if (n + 1 >= triesFor(act)) {
                        doneTrying(act);
                        Glass.warn("QQ:重试 " + triesFor(act) + " 次仍未认到底栏（"
                                + act.getClass().getName() + "）");
                        return;
                    }
                    attempt(act, n + 1);
                } catch (Throwable t) {
                    Glass.warn("QQ:安装出错 " + t);
                    // 出错也必须把"正在装"的标记放掉，否则这个页面这辈子都不会再重试。
                    doneTrying(act);
                }
            }
        };
        synchronized (ATTEMPT_PENDING) { ATTEMPT_PENDING.put(act, task); }
        // 首次 attempt 不再固定等 250ms：信号到就当帧试，认不到靠
        // decor layout/底栏 addView 信号提前重试，250ms 重试链只兜底。
        MAIN.postDelayed(task, n == 0 ? 0L : RETRY_MS);
    }

    /** 主界面多等一会儿（首屏布局慢）；聊天页这类没有底栏的页面少等，别白耗。 */
    private static int triesFor(Activity act) {
        try {
            // 4 次（1 秒）在 QQ 上偏短：底栏被宿主重建时，这一秒正好赶上重排就再也装不回来。
            // 10 次（2.5 秒）稳妥一些，聊天页这类认不到底栏的页面也不会多耗太多。
            return act.getClass().getName().contains("Splash") ? MAX_TRIES : 10;
        } catch (Throwable t) {
            return 10;
        }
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
        synchronized (TRYING) { TRYING.remove(act); }
    }

    private static boolean install(final Activity act) {
        ensureDecorWatcher(act);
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

        final ViewGroup bar = findTabLayout(decor);
        if (bar == null) return false;

        List<View> items = tabItems(bar);
        if (items.size() < 3) {
            // 格子还没布局完：底栏本身认到了就先接管，位置按等分算，后面轮询会换成真格子。
            Glass.log("QQ:底栏已认出，格子暂只 " + items.size() + " 个，先按等分接管");
        }

        // 先把原生底栏和它下面那层原生模糊底藏掉，再建玻璃；失败的话下面会还原。
        maskLayer(bar, act, true);
        final View blur = findBlur(bar);
        if (blur != null) maskLayer(blur, act, false);

        final Holder h = new Holder(bar);
        h.act = act;
        h.blur = blur;
        h.content = content;
        h.lastAttachAt = SystemClock.uptimeMillis();
        h.perfSettleUntil = h.lastAttachAt + 1800L;
        h.baseUrgentUntil = h.lastAttachAt + 2500L;

        // 采样可行性只当诊断用：底栏还没量出尺寸时量一次必然落空，
        // 上一版就是把这个结果当成"永久关闭遮挡判据"的开关，于是侧栏怎么开都不收。
        h.hitReliable = bar.getWidth() > 0 && barCoversSamples(decor, bar);
        if (!h.hitReliable) {
            Glass.log("QQ:装上那一刻底栏采样没落准（底栏还没布局完），判据照旧按实时采样走");
        }

        final QqBackdrop backdrop = new QqBackdrop();
        backdrop.setContent(content);
        backdrop.setSampleScale();

        // 31+ 把内容树画进 GraphicsLayer，玻璃直接采样纹理（滚动/视频都是实时的）；
        // 老系统退回窗口直采。
        final boolean livePaint = Build.VERSION.SDK_INT >= 31;
        Consumer<Canvas> painter = null;
        if (livePaint) {
            painter = new Consumer<Canvas>() {
                @Override
                public void accept(Canvas canvas) {
                    try {
                        if (!content.isAttachedToWindow() || !content.isShown()) return;
                        int[] loc = new int[2];
                        content.getLocationInWindow(loc);
                        int save = canvas.save();
                        canvas.translate(loc[0], loc[1]);
                        for (android.graphics.Rect sr : backdrop.surfaceWindowRects()) {
                            canvas.clipOutRect(sr.left - loc[0], sr.top - loc[1],
                                    sr.right - loc[0], sr.bottom - loc[1]);
                        }
                        content.draw(canvas);
                        canvas.restoreToCount(save);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-painter", "QQ:内容画进玻璃图层失败 " + t);
                    }
                }
            };
        } else {
            backdrop.setWindow(act.getWindow());
        }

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
                    h.perfSettleUntil = Math.max(h.perfSettleUntil,
                            SystemClock.uptimeMillis() + 450L);
                    h.baseUrgentUntil = Math.max(h.baseUrgentUntil,
                            SystemClock.uptimeMillis() + 1500L);
                    List<View> list = h.tabs;
                    if (list != null && index >= 0 && index < list.size()) {
                        View tab = list.get(index);
                        // 先按原生那条链走：TabView.performClick → TabLayout 自己切页。
                        tab.performClick();
                        // 没切过去（有些版本 TabView 的点击是父容器统一处理的），
                        // 直接调 QQTabLayout 的公开方法，走的还是它自己的切换逻辑。
                        if (currentTab(h.bar) != index) {
                            setCurrentTab(h.bar, index);
                        }
                        // 切页之后 QQ 会给新页面重设导航栏底色（联系人 / 动态这两页最明显），
                        // 这里立刻压一次、120ms 后再补一次，别等下一轮 200ms 轮询露出色带。
                        applyNavBar(act, h);
                        // 切到频道/联系人/动态那一刻宿主才把那页底色铺出来：
                        // 立刻清扫 + 120/360ms 补扫（页面还没布局完时第一扫会漏），
                        // 不等 400ms 周期清扫露出色带。
                        scheduleBandSweeps(act, h);
                        MAIN.postDelayed(new Runnable() {
                            @Override public void run() { signalTick(act, true); }
                        }, 80L);
                        return;
                    }
                    // 格子没认全：按比例点到底栏对应位置，走 QQ 自己的触摸链。
                    int n = (list == null || list.size() < 3) ? FALLBACK_LABELS.length : list.size();
                    tapRatio(h.bar, index, n);
                } catch (Throwable t) {
                    Glass.warnOnce("qq-tab-click", "QQ:转发导航点击失败 " + t);
                }
            }
        };

        boolean forceFallback;
        synchronized (FORCE_FALLBACK) {
            forceFallback = Boolean.TRUE.equals(FORCE_FALLBACK.get(act));
        }
        DockLayer layer = forceFallback ? null : IsoDock.create(act, glassLog, onTab,
                new Runnable() { @Override public void run() { } },
                new Runnable() { @Override public void run() { } },
                new Runnable() { @Override public void run() { } },
                new Runnable() { @Override public void run() { } },
                painter);
        if (layer == null) {
            if (!forceFallback) Glass.warn("QQ:Compose 渲染器没起来，改用兜底玻璃层");
            layer = FallbackDock.create(act, glassLog, onTab);
            h.fallbackUsed = layer != null;
        }
        if (layer == null) {
            Glass.warn("QQ:两套渲染器都没起来，保留 QQ 原生底栏");
            restoreLayer(bar);
            if (blur != null) restoreLayer(blur);
            return true;
        }
        h.layer = layer;
        h.backdrop = backdrop;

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
                    return true;
                }
            });
            FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(0, 0);
            decor.addView(shield, slp);
            QqLayoutGuard.registerShield(shield, act);
            h.shield = shield;
        } catch (Throwable t) {
            Glass.warn("QQ:挡板挂不上，继续用玻璃层 " + t);
        }

        try {
            decor.addView(layer.view(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) {
            Glass.error("QQ:玻璃层挂不上窗口", t);
            layer.dispose();
            removeShield(h);
            QqLayoutGuard.releaseOwner(act);
            restoreLayer(bar);
            if (blur != null) restoreLayer(blur);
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
        ensureGuard(act, h);
        ensureLayoutWatcher(act, h);

        // 先把外观 / 位置 / 格子刷一遍，再起轮询。
        applyGeometry(act, h);
        refreshTabs(act, h);
        // 位图采样也要泵：QQ 此前只有 painter，位图垫底永远是空的，
        // painter 一抛错被永久停用就整页没模糊、无采样可回。pump 自带
        // 节流+变化检测，同微信口径。
        if (h.backdrop != null) {
            try { h.backdrop.pump(); } catch (Throwable ignored) { }
        }
        pushBackdrop(h);
        applyNavBar(act, h);
        // 这一步必须在底栏已经压透明、玻璃已经挂上之后：记的是"首页本来就该有的样子"。
        captureBaseline(decor, h);
        maskBandLayers(h);

        h.poll = new Runnable() {
            @Override
            public void run() {
                if (!h.live) return;
                try {
                    tick(act, h);
                } catch (Throwable t) {
                    Glass.warnOnce("qq-poll", "QQ:轮询出错 " + t);
                }
                if (h.live && SystemClock.uptimeMillis() < h.pulseUntil) MAIN.postDelayed(this, POLL_MS);
            }
        };
        h.pulseUntil = SystemClock.uptimeMillis() + PULSE_MS;
        MAIN.postDelayed(h.poll, POLL_MS);

        Glass.log("QQ:Dock 已挂上（" + describe(bar) + "）");
        com.hoverbar.app.Evidence.ok("替换", 0L, "attach", describe(bar));
        return true;
    }

    private static void tick(Activity act, Holder h) {
        boolean perfSettling = SystemClock.uptimeMillis() < h.perfSettleUntil;
        // 0.1.37：设置页跑在模块进程，这边靠远程配置的版本号兜底（API 102 起走框架仓库）。
        // 以前只有微信那边做了这一步，QQ 里没有 —— 结果「日志开关」这类设置在
        // QQ 冷启动（没收到广播）时永远读的是旧值：开了不记录、关了还在记。
        if (h.tick % 13 == 0 && !perfSettling) {
            try {
                DockPrefs.syncFromModule(act);
            } catch (Throwable ignored) {
            }
        }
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
        // 整棵树找一遍新的 QQTabLayout 很贵（QQ 首页上千个节点），2 秒查一次足够：
        // 宿主真重建底栏时，上面那条 isAttachedToWindow 检查多半已经先把它逮住了。
        View decorV = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decorV instanceof ViewGroup && h.tick % 13 == 0 && !perfSettling) {
            ViewGroup latest = findTabLayout((View) decorV);
            if (latest != null && latest != h.bar
                    && latest.isAttachedToWindow() && latest.getWidth() > 0
                    && SystemClock.uptimeMillis() - h.lastAttachAt > 3000L) {
                Glass.log("QQ:底栏节点换了（" + h.bar.getClass().getSimpleName()
                        + " → " + latest.getClass().getSimpleName() + "），重装");
                detach(act);
                attach(act);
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
                Glass.log("QQ:玻璃层已不在窗口里（宿主移出），重新挂一次");
                detach(act);
                attempt(act, 0);
                return;
            }
        }

        // 渲染层挂上了却一直没画出来（隔离 Compose 在本进程起不来/更新后旧
        // 类加载器失效）：原生底栏已被压掉、底带清扫还在改内容，用户看到的
        // 就是「没有 Dock、内容还受影响」。QQ 此前没有这道自愈（微信/拆分
        // 控制器都有），现在 2.5 秒没画出来就拆掉、还原原生内容，改走
        // Canvas 兜底重装；兜底也画不出来则只还原原生底栏，不循环重装。
        if (h.layer != null && isVisible(h)
                && SystemClock.uptimeMillis() - h.lastAttachAt > 2500L) {
            boolean broken = false;
            boolean drawn = true;
            try {
                broken = h.layer.isBroken();
                drawn = h.layer.hasDrawn();
            } catch (Throwable ignored) {
            }
            if (broken || !drawn) {
                boolean wasFallback = h.fallbackUsed;
                Glass.warn("QQ:玻璃层" + (broken ? "已异常" : "超时没画出来")
                        + "（兜底=" + (wasFallback ? 1 : 0)
                        + "），拆掉还原原生内容"
                        + (wasFallback ? "" : "，改走 Canvas 兜底重装"));
                detach(act);
                if (!wasFallback) {
                    synchronized (FORCE_FALLBACK) { FORCE_FALLBACK.put(act, Boolean.TRUE); }
                    attempt(act, 0);
                }
                return;
            }
        }

        // 上面又压了一整页（头像侧栏 / 独立窗口的抽屉 / 二级页）：主界面还停在 resumed，
        // 视图树里也采样不到它 —— 只看"最上面那一页是不是我"最准。
        try {
            Activity top = QqEntry.topActivity();
            // 只在「那一页真的拿到了窗口焦点」时才认：弹层关掉后主界面不会重新 onResume，
            // TOP 还停在弹层上，不加这一条 Dock 就永远回不来了。
            // 以前还要求「那一页拿到了窗口焦点」，可 QQ 的头像侧栏 / 抽屉很多是
            // 半透明窗口，压根不抢焦点 —— 于是永远判不出来，Dock 就一直挂着。
            // 现在只要系统记的前台不是本页、而且那一页还没结束，就当它压在上面。
            if (top != null && top != act && !top.isFinishing() && !top.isDestroyed()
                    && top.getWindow() != null
                    && top.getWindow().getDecorView().getWindowVisibility() == View.VISIBLE) {
                if (isVisible(h)) {
                    h.lastWhy = "上面压了另一页（" + top.getClass().getSimpleName() + "）";
                    hide(act, h);
                    noteFlip(h);
                    Glass.log("QQ:Dock 收起（上面压了 " + top.getClass().getSimpleName() + "）");
                }
                return;
            }
        } catch (Throwable ignored) {
        }

        // QQ 自己会时不时把底栏 alpha / 背景刷回来：分发点守卫先拦，
        // 这里每轮再压一次兜底（子类重写 setter 时靠这层）。
        maskLayer(h.bar, act, true);
        if (h.blur != null) maskLayer(h.blur, act, false);
        QqLayoutGuard.refreshBarPlaceholder(h.bar);
        ensureGuard(act, h);
        h.tick++;
        // 每 10 秒一条心跳：下次出问题时，日志里能直接看到"当时是哪条判据把它按住的"。
        if (h.tick % 25 == 0) {
            boolean hasFocus = false;
            try { hasFocus = act.hasWindowFocus(); } catch (Throwable ignored) { }
            Glass.log("QQ:心跳 显示=" + (isVisible(h) ? 1 : 0)
                    + " 暂停=" + (h.paused ? 1 : 0)
                    + " 深判=" + (h.deepHide ? 1 : 0)
                    + " 采样=" + h.spotHits + "/5 大层=" + h.spotBig
                    + " 基线=" + (h.baselineReady ? h.baselineLayers.size() : -1)
                    + " 聊天=" + (h.fastChat ? 1 : 0)
                    + " 焦点=" + (hasFocus ? 1 : 0)
                    + " 原因=" + h.lastWhy);
        }
        // 上面那些压不住的伴生层（频道页那块灰、导航栏那条底色）400ms 扫一遍：
        // 频道页在顶部用力下拉时那层半透明是跟着手势出来的，600ms 一轮会明显慢半拍。
        int selNow = currentTab(h.bar);
        if (selNow != h.lastTabSel) {
            boolean firstSel = h.lastTabSel == -999;
            h.lastTabSel = selNow;
            if (firstSel) scheduleBandSweeps(act, h);
            else scheduleBandSweeps(act, h);
        } else if ((!perfSettling && h.tick % 3 == 0)
                || SystemClock.uptimeMillis() < h.baseUrgentUntil) {
            // 底带清扫稳态 1.2s；急扫窗（挂载2.5s/切格1.5s）内豁免沉降每拍跑，
            // 底色出现即定不慢一拍（2026-12-19 审计恢复）。
            maskBandLayers(h);
        }

        // 暂停标记自己会失效：QQ 有些页面（半透明弹层、独立窗口的抽屉）起来了却没有把
        // 主界面 pause 掉，标记一挂就再也不复位，Dock 会永久消失。宿主重新拿到焦点的
        // 那一刻就把它解掉，后面交给正常判据。
        if (h.paused) {
            if (hostBackInFront(act, h)) {
                h.paused = false;
                Glass.log("QQ:Dock 自愈（宿主回到前台）");
            } else {
                return;
            }
        }

        // 聊天页判据每轮都算一遍（很便宜的那一版），认到就当场收，不再等隔轮 + 三轮去抖。
        if (decorV != null) h.fastChat = fastChatLayer(decorV);
        if (h.fastChat && isVisible(h)) {
            h.lastWhy = "聊天页已铺开";
            hide(act, h);
            noteFlip(h);
            Glass.log("QQ:Dock 收起（聊天页已铺开）");
        }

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
        if (h.popups > 0 && SystemClock.uptimeMillis() - h.popupAt > 8000L) {
            h.popups = 0;
            Glass.log("QQ:弹层记账超时，自动复位");
        }

        boolean ok = hostShowsDock(act, h);
        boolean visible = isVisible(h);
        if (!ok) {
            h.okStreak = 0;
            if (visible) {
                // 侧边栏这种「整页已经压上来了」的信号不走去抖，当轮就收；
                // 其余判据仍然要连续 3 轮（600ms）确认，单帧误判不许把玻璃打掉。
                if (!h.hardHide && ++h.hideStreak < 3) {
                    h.hiddenSince = 0L;
                    return;
                }
                h.hideStreak = 0;
                Glass.log("QQ:Dock 收起（" + h.lastWhy + "）");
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
            boolean justHid = SystemClock.uptimeMillis() - h.lastHideAt < 300L;
            if (++h.okStreak < 2 && justHid) return;
            show(act, h);
            h.hiddenSince = 0L;
            Glass.log("QQ:Dock 恢复显示");
            h.lastFlipAt = SystemClock.uptimeMillis();
        }
        h.okStreak = 0;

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
        pushBackdrop(h);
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
            return;
        }
        if (h.hiddenSince == 0L) {
            h.hiddenSince = now;
            return;
        }
        if (now - h.hiddenSince < 4500L) return;
        h.hiddenSince = now;
        if (h.fastChat) return;
        // 明确判出「有一整页压上来 / 侧栏开着 / 弹层在前台」时不许自愈。
        // 上一版这里无条件放回来，于是头像侧栏开着的时候，Dock 收起来 4.5 秒又自己
        // 冒出来 —— 用户看到的就是「点头像 Dock 还是不收」。
        // 基线没记上时 deepHide/hardHide 本身就是误判产物（首页内容层被当整页），
        // 不能拿它挡自愈，否则 Dock 收下就再也出不来。
        if ((h.baselineReady && (h.deepHide || h.hardHide)) || h.popups > 0) return;
        if (!barGeometryOk(act, h)) return;
        h.deepHide = false;
        h.hardHide = false;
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
        Glass.warn("QQ:Dock 被页面判据卡住，已按底栏可见性放回来（12 秒内只走硬件判据）");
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
            Glass.warn("QQ:页面判据反复误判（Dock 出现就消失），15 秒内只按底栏可见性判断");
        }
    }

    // ------------------------------------------------------------ 页面状态

    /**
     * 这一帧该不该显示 Dock。
     *
     * 0.21.1 原来只有一条判据：Activity 有没有 pause。QQ 的头像侧栏、私聊/群聊都是同一个
     * Activity 里换页，pause 根本不会来，所以玻璃就一直挂在最上层 —— 用户看到的
     * 「侧栏打开了 Dock 不收起」「进私聊了 Dock 还在」都是这一条造成的。
     *
     * 现在按四条判：
     *   1. 原生底栏自己/祖先还被宿主显示着（宿主把整块藏了，我们也不该露头）；
     *   2. 底栏还在不在原来的位置（全宽、贴屏幕下沿）—— 页面切换时它会被挪走/改宽；
     *   3. 左侧头像侧栏（QQSettingMe / Drawer 这类）有没有盖上来；
     *   4. 聊天页（私聊/群聊）有没有压上来：输入栏在屏上，或者底栏那几个点被别的页面盖住。
     */
    private static boolean hostShowsDock(Activity act, Holder h) {
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!barGeometryOk(act, h)) return false;
        if (decor == null) return true;

        // ⓪-1 宿主弹了一个弹层 / 对话框 / 侧栏（这类东西常常是另一个 window，
        //      在视图树里根本采样不到，几何判据全瞎）。由 QqEntry 的 show/dismiss 钩子记账，
        //      只要还开着一个就收着 —— 这是「点头像弹出来的界面 Dock 不收」最硬的一条。
        if (h.popups > 0) { h.lastWhy = "宿主弹层/对话框在前台"; return false; }

        // ⓪-2 侧栏 / 个人中心（点头像、消息列表右滑出来的那一页）。
        //      这一层在 QQ 里压在底栏下面，几何采样永远摸到的是底栏自己，认不出来；
        //      所以按「宿主的可见性事件」记账，并且只在它真的显示着的时候收着。
        if (coverLatch(h)) { h.hardHide = true; h.deepHide = true; return false; }

        // ⓪ 聊天页（私聊 / 群聊 / 频道会话）已经铺开：这是最硬的一条，每轮都在 tick 里算，
        //    认到就当轮收，不等去抖。
        if (h.fastChat) { h.lastWhy = "聊天页已铺开"; return false; }

        // ⓪-3 基线补记：装上那一刻底栏还没布局（0x0）时基线是空的。底栏几何
        //      已经过 barGeometryOk（尺寸/位置都对）就当场补记首页基线；补记
        //      成功前，采样/整页遮挡判据一律不启用——它们全靠基线区分「首页
        //      常驻层」和「新压上来的页」，没基线必然把首页判成被盖住。
        //      弹层/侧栏记账/聊天三条硬信号在上面已经判过，不受影响。
        if (!h.baselineReady && !captureBaseline(decor, h)) {
            h.deepHide = false;
            h.hardHide = false;
            h.spotStreak = 0;
            h.pageHits = 0;
            h.lastWhy = "基线未落准，先按底栏可见性显示";
            return true;
        }

        // ① 窗口失焦：以前这里直接收起 Dock。
        //
        //    这条已经删掉了。原因是它在真机上全是误报：切最近任务（后台卡片）、下拉通知栏、
        //    输入法弹出、系统权限弹窗、转场动画，都会让主界面失焦 —— 用户点开后台卡片，
        //    看到的就是一个没有 Dock 的缩略图（「dock 还是没有锁定」就是这么来的）。
        //    真正该收的三种情况现在各有更准的信号：
        //      · 弹层 / 对话框  → 上面 ⓪-1 的记账；
        //      · 头像侧栏 / 抽屉 → 上面 ⓪-2 的可见性记账 + ② 的采样判据；
        //      · 聊天 / 二级页  → ⓪ 的 fastChat + 页面启动钩子。
        //    宁可多显示，也不许把 Dock 按没 —— 这是用户反复强调的一条。

        // ② 先看最硬的一条：底栏那一条还归不归底栏自己。
        //
        // 头像侧栏（点头像 / 消息列表右滑）、同一 Activity 里换出来的二级页、搜索结果页，
        // 都是"整层盖在底栏上面"——不管它叫什么类名、在不在这个窗口里、是不是常驻节点，
        // 只要底栏那一排采样点上摸到的已经不是底栏，就说明被盖住了。
        //
        // 这条判据纯几何、不认类名，也不受装上那一刻采样准不准的影响（上一版把
        // hitReliable 一次性量死，量歪了整套判据就永久空转，侧栏怎么开都不收）。
        //
        // 光"不是底栏"还不够：底栏上面本来就可能有装饰层。所以还要求盖上来的是
        // 一整页（宽高都过 45%）才算 —— 侧栏、二级页都是整页，渐变小条不算。
        // 装上那一刻就存在的那几层记在 baselineLayers 里，不算遮挡（否则常驻装饰层
        // 会把 Dock 永远判成"被盖住"，用户看到的就是"Dock 直接没了"）。
        if (SystemClock.uptimeMillis() - h.lastAttachAt > 600L) {
            int spots = barSpotHits(decor, h);
            h.spotHits = spots;
            if (spots >= 0 && spots <= 2 && h.spotBig >= 2) {
                if (++h.spotStreak >= 2) {
                    h.lastWhy = "底栏位置被盖住（" + h.spotWhy + " " + spots + "/5）";
                    h.deepHide = true;
                    h.hardHide = true;
                    return false;
                }
            } else {
                h.spotStreak = 0;
            }
        }

        // 这三条要遍历视图树（QQ 的树很大），隔一轮算一次（400ms），结果缓存；
        // 每 200ms 全树扫一遍会把主线程拖出掉帧。
        //
        // 熔断：万一哪一版 QQ 的树上有个常驻节点让这几条判据一直成立，Dock 就会
        // 「出现一下立马消失」再也不回来。真出现这种自激，本次会话直接只按底栏可见性走。
        if (h.deepDisabled) {
            if (SystemClock.uptimeMillis() >= h.deepDisabledUntil) {
                h.deepDisabled = false;
                Glass.log("QQ:页面深判据已恢复");
            } else {
                h.deepHide = false;
                h.hardHide = false;
                return true;
            }
        }
        if ((h.tick & 1) == 0) {
            h.hardHide = false;
            boolean drawer = drawerOpen(decor, h);
            if (!drawer && pageCoversBar(decor, h)) {
                // 强命中（>=4/5 点被整页盖）当轮收；弱命中仍连续两轮，避免转场闪一下。
                if (h.pageStrong || ++h.pageHits >= 2) drawer = true;
            } else if (!drawer) {
                h.pageHits = 0;
            }
            // 头像 / 个人中心那种「整页盖在内容上、但 z 序在底栏下面」的页面：
            // 底栏自己还是最上层，barSpotHits 那五个点永远命中的是底栏，判不出来。
            // 这条改从内容区取点，谁盖在内容上就是谁。
            if (!drawer && contentOverlay(decor, h)) drawer = true;
            // 头像侧栏还有第三种挂法：不在内容容器里，而是直接挂在窗口下（和内容容器平级）。
            // 上面那条只看内容容器内部，这种就永远看不见 —— 用户报的「点头像 / 列表右滑
            // 那个界面 Dock 还是不收」多半就是这一种。这里改成看「窗口下最上层的那一页」。
            if (!drawer && topLayerCover(decor, h)) drawer = true;
            // 聊天页输入框是强信号：一出现就当轮收，不再等 600ms 的三轮去抖
            // （用户报的「进聊天/群聊 Dock 收得不及时」就是这三轮 + 隔轮采样的叠加）。
            boolean chat = !drawer && hasChatInput(decor, h);
            if (chat) h.lastWhy = "聊天输入栏在屏上";
            h.deepHide = drawer || chat;
            // 侧栏 / 整页 / 聊天页都是「整页真的压上来了」，当轮就收；其余判据仍走去抖。
            if (h.deepHide) h.hardHide = true;
        }
        return !h.deepHide;
    }

    /** 底栏本身还在不在、位置对不对（和页面无关的"硬件判据"）。 */
    private static boolean barGeometryOk(Activity act, Holder h) {
        ViewGroup bar = h.bar;
        if (!visibleChain(bar)) { h.lastWhy = "原生底栏被宿主隐藏"; return false; }
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        Rect r = decor == null ? windowRect(bar) : rectIn(bar, decor);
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

    /** 宿主重新回到前台（拿到焦点、还是当前页面）：用来解掉可能卡住的暂停标记。 */
    private static boolean hostBackInFront(Activity act, Holder h) {
        try {
            if (act.isFinishing() || act.isDestroyed()) return false;
            if (!act.hasWindowFocus()) return false;
            if (h.layer == null) return false;
            View v = h.layer.view();
            if (v.getWindowVisibility() != View.VISIBLE) return false;
            Activity resumed = com.hoverbar.app.apps.wechat.WxDockController.resumedActivity();
            return resumed == null || resumed == act;
        } catch (Throwable t) {
            return false;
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
                if (QqSelfMask.effectiveAlpha(cur) <= 0.02f
                        && !QqSelfMask.originallyInvisible(cur)) {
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

    private static Rect windowRect(View v) {
        int[] loc = new int[2];
        try {
            v.getLocationInWindow(loc);
        } catch (Throwable ignored) {
        }
        return new Rect(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
    }

    /** v 的矩形，换算到 root 的坐标系里（判断"是不是同一块地方"必须同一个坐标系）。 */
    private static Rect rectIn(View v, View root) {
        int[] vl = new int[2];
        int[] rl = new int[2];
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
        if (QqSelfMask.effectiveAlpha(v) <= 0.02f && !QqSelfMask.masked(v)) return null;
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
                View page = pageLayerFrom(hit, h);
                if (page == null) continue;
                // 装上那一刻就已经在这里的层（常驻透明装饰 / 触摸层）不算遮挡：
                // 算进去的话这条判据在那一版 QQ 上永远成立，Dock 会永久收着不出来。
                if (inBaseline(h, page)) continue;
                if (QqSelfMask.masked(page)) continue;
                if (QqSelfMask.effectiveAlpha(page) < 0.3f) continue;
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

    /**
     * 底栏那一条上横着取五个点，看是不是有一整页压在上面（抽屉、二级页、搜索页都会盖）。
     *
     * 和上一版的区别：
     *   1. 上一版拿「命中的那一个 View」量尺寸，命中的往往是侧栏里的一行文字，
     *      宽高都不够，被当成"小装饰"跳过 —— 所以侧栏开满了也判不出来。
     *      现在从命中点往上爬到「这一页」那一层再量。
     *   2. 采样点从三个加到五个，要求三个以上命中，转场动画里的单帧不会误判。
     */
    private static boolean pageCoversBar(View decor, Holder h) {
        Rect br = rectIn(h.bar, decor);
        if (br.width() <= 0 || br.height() <= 0) return false;
        int sw = decor.getWidth();
        int sh = decor.getHeight();
        if (sw <= 0 || sh <= 0) return false;
        int y = br.centerY();
        float[] ratios = { 0.10f, 0.25f, 0.40f, 0.55f, 0.70f };
        int hits = 0;
        String name = "";
        for (int i = 0; i < ratios.length; i++) {
            int x = br.left + (int) (br.width() * ratios[i]);
            View page = pageLayerAt(decor, x, y, h);
            if (page == null) continue;
            // 被我们自己压掉的那几层（原生模糊底 / 伴生层）已经画不出来了，
            // 不能拿它当"有页面盖住底栏"的证据，否则 Dock 会自己把自己判没。
            if (QqSelfMask.masked(page)) continue;
            if (inBaseline(h, page)) continue;
            Rect r = rectIn(page, decor);
            // 必须是「一整页」：够宽够高。底栏边上的小装饰、细条遮罩不算。
            if (r.width() < sw * 0.45f || r.height() < sh * 0.45f) continue;
            if (QqSelfMask.effectiveAlpha(page) < 0.3f) continue;
            hits++;
            if (name.isEmpty()) name = page.getClass().getSimpleName();
        }
        h.pageStrong = hits >= 4;
        if (hits >= 3) {
            h.lastWhy = "底栏被页面盖住（" + name + " " + hits + "/5）";
            return true;
        }
        return false;
    }

    /**
     * 这一点上「最上面那一页」：从命中的 View 往上爬，爬到「再往上就是首页本身」为止。
     *
     * 首页那一层包含底栏，`inside(bar, cur)` 直接断掉，所以首页永远不算"被页面盖住"，
     * 只有真的另有一页压上来（侧栏 / 二级页 / 聊天页）才会爬到那一层。
     */
    private static View pageLayerAt(View decor, int x, int y, Holder h) {
        View hit = topAt(decor, x, y, h);
        return pageLayerFrom(hit, h);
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
            if (!QqSelfMask.masked(cur)) best = cur;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return best;
    }

    /**
     * 「有一整页盖在内容区上」。
     *
     * 用户报的「点头像弹出来的界面 Dock 还是不收」就是这条能抓的：QQ 的个人中心 / 头像侧栏
     * 是**盖在内容区上的一整页**，但它的 z 序在底栏之前 —— 底栏仍然是那一带最上层的 View，
     * 所以 {@link #barSpotHits} 五个点命中的永远是底栏自己，怎么采样都判不出来。
     *
     * 这里改从内容区取点（屏幕上方三分处、45% 宽），爬到「内容容器下面那一层」再量尺寸：
     * 盖上来的是整页（够宽够高）就认。首页自己的内容层在装上那一刻记进基线，不计。
     */
    /**
     * 「窗口下最上面那一层」被一整页占着。
     *
     * 头像侧栏 / 个人中心在 QQ 里有三种挂法：
     *   1. 独立窗口（PopupWindow / Dialog）→ 弹层钩子记账，已经能收；
     *   2. 内容容器里的一个子层 → contentOverlay 能认；
     *   3. 直接挂在窗口下、和内容容器平级 → 前两条都看不见。
     *
     * 第 3 种就是「点了头像、或者消息列表右滑，那个界面出来了 Dock 却还在」。
     * 这里不看类名、也不看基线，只问一件事：内容区那一片最上面那一层是谁，
     * 它是不是一整页、并且不含底栏（含底栏的就是首页自己）。
     */
    private static boolean topLayerCover(View decor, Holder h) {
        if (!(decor instanceof ViewGroup) || h == null) return false;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            float[] xs = { 0.16f, 0.38f, 0.60f };
            float[] ys = { 0.20f, 0.45f, 0.70f };
            int hits = 0;
            String name = "";
            for (int i = 0; i < xs.length; i++) {
                for (int j = 0; j < ys.length; j++) {
                    View layer = topLayer(decor, Math.max(1, (int) (sw * xs[i])),
                            Math.max(1, (int) (sh * ys[j])), h);
                    if (layer == null) continue;
                    if (inBaseline(h, layer)) continue;
                    if (QqSelfMask.masked(layer)) continue;
                    if (QqSelfMask.effectiveAlpha(layer) < 0.3f) continue;
                    Rect r = rectIn(layer, decor);
                    if (r.width() < sw * 0.45f || r.height() < sh * 0.45f) continue;
                    hits++;
                    if (name.isEmpty()) name = layer.getClass().getSimpleName();
                }
            }
            if (hits >= 6) {
                h.lastWhy = "整页盖在内容上（" + name + "）";
                return true;
            }
        } catch (Throwable t) {
            Glass.warnOnce("qq-toplayer", "QQ:整页判据出错 " + t);
        }
        return false;
    }

    /** 命中点往上爬到「比首页那一层再下一层」：也就是真正盖在内容上的那一层。 */
    private static View topLayer(View decor, int x, int y, Holder h) {
        View hit = topAt(decor, x, y, h);
        if (hit == null) return null;
        if (h != null && h.bar != null && inside(hit, h.bar)) return null;
        View best = hit;
        View cur = hit;
        ViewParent p = cur.getParent();
        int guard = 0;
        while (p instanceof View && guard++ < 40) {
            View parent = (View) p;
            if (parent == decor) break;
            // 再往上就是「含底栏的首页那一层」了：停在这里，盖着它的这一层才是"一页"。
            if (h != null && h.bar != null && inside(h.bar, parent)) break;
            best = parent;
            cur = parent;
            p = parent.getParent();
        }
        if (best == hit && cur == hit && h != null && h.bar != null && inside(h.bar, best)) {
            return null;
        }
        return best;
    }

    private static boolean contentOverlay(View decor, Holder h) {
        int hits = contentOverlayHits(decor, h);
        if (hits < 0) return false;
        if (hits >= 2) {
            h.overlayStreak++;
        } else {
            h.overlayStreak = 0;
        }
        // 3/3 强命中当轮认；2/3 连续两轮才认，切 tab 转场里那一帧不算。
        return hits >= 3 || (hits >= 2 && h.overlayStreak >= 2);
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
                if (QqSelfMask.masked(page)) continue;
                if (QqSelfMask.effectiveAlpha(page) < 0.3f) continue;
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
    private static View pageInContent(View hit, Holder h) {        if (hit == null || h == null || h.content == null) return null;
        if (hit != h.content && !inside(hit, h.content)) return null;
        View best = null;
        View cur = hit;
        int guard = 0;
        while (cur != null && cur != h.content && guard++ < 40) {
            if (!QqSelfMask.masked(cur)) best = cur;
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
    /** 记基线；底栏还没布局完（尺寸/位置不对）返回 false 且不清空旧基线，等补记。 */
    private static boolean captureBaseline(View decor, Holder h) {
        try {
            if (!(decor instanceof ViewGroup) || h.bar == null) return false;
            Rect br = rectIn(h.bar, decor);
            int dw = decor.getWidth();
            int dh = decor.getHeight();
            if (br.width() <= 0 || br.height() <= 0 || dw <= 0 || dh <= 0
                    || br.width() < dw * 0.5f || br.bottom < dh * 0.55f) {
                return false;
            }
            h.baselineLayers.clear();
            h.baselineRects.clear();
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
            h.baselineReady = true;
            Glass.log("QQ:底栏采样基线 " + h.baselineLayers.size() + " 层");
            return true;
        } catch (Throwable t) {
            Glass.warnOnce("qq-baseline", "QQ:底栏采样基线记录失败 " + t);
            return false;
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
     * 左侧头像侧栏 / 个人中心抽屉：类名带 Drawer / SettingMe / SideBar 这类，
     * 可见、够大、横向已经滑进屏幕里了，就算打开。
     */
    private static boolean drawerOpen(View decor, Holder h) {
        if (drawerFrameOpen(h)) return true;
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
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
                boolean hint = cn.contains("drawer") || cn.contains("settingme")
                        || cn.contains("sidebar") || cn.contains("slidepanel")
                        || cn.contains("slidingmenu") || cn.contains("sideslip")
                        || cn.contains("leftpanel") || cn.contains("personalcenter");
                if (hint && v.getVisibility() == View.VISIBLE) {
                    // 整屏含底栏的容器就是 DrawerFrame：缓存下来给每帧子层几何查，
                    // 它自己永远过不了下面的 coversPoint（采样点上是主页内容）。
                    if (h != null && h.bar != null && inside(h.bar, v)) h.drawerCandidate = v;
                    Rect r = rectIn(v, decor);
                    // 上一版只看类名 + 尺寸 + alpha：QQ 首页那个侧栏容器在树里是常驻的，
                    // 尺寸就是整屏，于是「侧栏打开」永远成立 —— Dock 一出现就被收掉，
                    // 用户看到的就是"出现一下立马不见了"。
                    // 现在必须真的盖在屏幕上：尺寸够、位置在屏内、不包含底栏本身，
                    // 而且这一层真的是屏幕最上层（被主页盖着的时候不算打开）。
                    if (r.width() >= sw * 0.55f && r.height() >= sh * 0.5f
                            && QqSelfMask.effectiveAlpha(v) > 0.4f
                            && r.left >= -sw * 0.02f && r.right >= sw * 0.45f
                            && (h == null || !inside(h.bar, v))
                            && coversPoint(decor, v, h, Math.max(1, (int) (sw * 0.16f)),
                                    Math.max(1, (int) (sh * 0.34f)))
                            && coversPoint(decor, v, h, Math.max(1, (int) (sw * 0.16f)),
                                    Math.max(1, (int) (sh * 0.62f)))) {
                        if (h != null) h.lastWhy = "侧边栏打开（" + v.getClass().getSimpleName() + "）";
                        return true;
                    }
                    diagDrawer(h, v, r, sw, sh);
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("qq-drawer", "QQ:侧边栏判定出错 " + t);
        }
        return false;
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
        Glass.log("QQ:侧栏候选没算打开 " + v.getClass().getSimpleName()
                + " " + r.width() + "x" + r.height() + " @" + r.left + "," + r.top
                + " alpha=" + QqSelfMask.effectiveAlpha(v)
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
            Glass.warnOnce("qq-chat", "QQ:聊天页判定出错 " + t);
        }
        return false;
    }

    /** 切 tab 底色清扫三连：当刻 + 120ms + 360ms，覆盖页面布局/换实例的时序。 */
    private static void scheduleBandSweeps(final Activity act, final Holder h) {
        try {
            // 切格当帧先扫一遍+压导航栏底色，450/900ms 再补两扫
            // （2026-12-19 审计恢复：旧版全树清扫延到沉降后，底色慢一拍）。
            h.baseUrgentUntil = Math.max(h.baseUrgentUntil,
                    SystemClock.uptimeMillis() + 1500L);
            maskBandLayers(h);
            applyNavBar(act, h);
            MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!h.live) return;
                    int before = h.bandMasked.size() + h.bgCleared.size();
                    maskBandLayers(h);
                    applyNavBar(act, h);
                    int after = h.bandMasked.size() + h.bgCleared.size();
                    Glass.log("QQ:切页底色清扫 tab=" + currentTab(h.bar)
                            + " 新增=" + Math.max(0, after - before)
                            + " 累计压掉=" + h.bandMasked.size()
                            + " 摘底色=" + h.bgCleared.size());
                }
            }, 450L);
            MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    if (h.live) maskBandLayers(h);
                }
            }, 900L);
        } catch (Throwable ignored) {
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
    private static void maskBandLayers(Holder h) {
        // Dock 没显示时绝不清扫底带：清扫会摘原生容器底色/压伴生层，
        // 玻璃不在画面上时这就是纯粹影响原生内容（2026-12-18 真机反馈）。
        if (h == null || !isVisible(h)) return;
        try {
            // 已误摘/误压的真列表内容先救援：行回收复用后不在底带里，
            // 靠底带清扫再遇不到它，必须按登记表逐个查祖先还原。
            // 底带壳（bandShell）不救援：它本就是要摘的底带层，救援还原后
            // 下一扫又摘，tab3 行在还原/重摘之间循环、计数净 0（2026-12-19
            // 审计）。与 QqSelfMask/QqLayoutGuard 其它救援判据同口径。
            for (int i = h.bgCleared.size() - 1; i >= 0; i--) {
                View v = h.bgCleared.get(i);
                if (v != null && ((QqSelfMask.insideContentList(v) && !isBandPlaceholder(v)
                        && !QqSelfMask.bandShell(v))
                        || isDynamicContentContainer(v, h))) {
                    restoreProtected(v, h, "真列表内容救援");
                }
            }
            for (int i = h.bandMasked.size() - 1; i >= 0; i--) {
                View v = h.bandMasked.get(i);
                if (v != null && QqSelfMask.insideContentList(v) && !isBandPlaceholder(v)
                        && !QqSelfMask.bandShell(v)) {
                    restoreProtected(v, h, "真列表内容救援");
                }
            }
            ViewGroup bar = h.bar;
            Rect band = windowRect(bar);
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
            // 内容先铺到屏底，底色清扫才有东西可透：频道/联系人/动态三页
            // 内容容器底边停在原生底栏上沿，Dock 与导航栏那一条下面是窗口
            // 黑底，清扫摘什么都摘不掉这条（切页清扫新增=0 实证）。
            fillContentBottom(h, root0, sw, sh, band);

            View cur = bar;
            for (int depth = 0; depth < 3; depth++) {
                ViewParent p = cur.getParent();
                if (!(p instanceof ViewGroup)) break;
                cur = (View) p;
                sweepBand((ViewGroup) cur, bar, expanded, h, sw);
            }
            // 包住底栏的那几层容器自己带底色时，也一起压掉。
            maskStripAncestors(h, expanded, sw, sh);
            // 按层级扫「画在底栏上面」的装饰层：频道页下拉时那层半透明、导航栏上那层
            // 底色、原生模糊底的替身，全都在这里。不认类名，所以换版本也跑得掉。
            if (root0 instanceof ViewGroup) {
                sweepAboveBar((ViewGroup) root0, h, expanded, sh);
            }
            // 系统导航栏那一条上宿主自己铺的底色 / 占位 View。
            if (root0 instanceof ViewGroup) {
                sweepNavStrip((ViewGroup) root0, bar, h, sw, sh, 4000);
            }
            // 屏幕最底下那一条（底栏 + 系统导航栏）上任何不透明的宽条：
            // 频道页底部那块灰、联系人/动态页导航栏底色，很多是这样一个"素"容器，
            // 既有背景又是叶子的情况上一版都没收干净。这里按几何收一遍。
            if (root0 instanceof ViewGroup) {
                sweepBottomStrip((ViewGroup) root0, h, sw, sh, 4000);
            }
            // 每 2 秒在整棵树上找一遍模糊 / 遮罩类层：频道页换页会换实例，
            // 装上时抓到的那个已经不是画面上那一个了，只扫底栏往上三层够不着。
            if (++h.bandSweeps % 5 == 0 && root0 instanceof ViewGroup) {
                sweepBlurEverywhere(h, (ViewGroup) root0, expanded, sw);
            }
        } catch (Throwable t) {
            Glass.warnOnce("qq-band", "QQ:底栏伴生层清扫出错 " + t);
        }
    }

    /**
     * 内容铺底：整宽大容器（页面根 / 列表 / 分页）底边停在原生底栏附近、
     * 没到屏底的，用负下边距把它延到屏底，内容真画到 Dock 后面。
     * 消息页列表本来就铺满（行底 2805/2772），频道/联系人/动态三页
     * 容器为原生底栏让了位，Dock 下方露窗口黑底——用户报了十几次的
     * 「三界面底色」就是这条，清扫类判据对它无效（没有层可摘）。
     * 不碰底栏祖先（延高会把底栏顶下去）、不碰小容器；原值记账，
     * hide/detach 还原，布局守卫拦宿主写回。
     */
    private static void fillContentBottom(Holder h, View root, int sw, int sh, Rect band) {
        if (h == null || root == null || sw <= 0 || sh <= 0) return;
        try {
            // 联系人页（tab=2）顶锚校正/切走还原：只锚顶部，铺底照旧。
            correctTopAnchor(h);
            int tabNow = tabOf(h);
            int channelItemSkip = 0;
            int wrapSkip = 0;
            int nestedDefer = 0;
            // 本趟已改布局的外层容器：内层同趟再延会双倍顶移顶部，
            // 推迟到下一趟按布局落定后的真实缺口延（联系人顶部被切/黑屏审计）。
            java.util.IdentityHashMap<View, Boolean> filledChangedThisPass =
                    new java.util.IdentityHashMap<>();
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            int budget = 4000;
            int visited = 0;
            int filled = 0;
            String diag = null;
            int nearestBottom = -1;
            String nearest = null;
            int nearMissH = -1;
            String nearMiss = null;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                visited++;
                boolean isLayer = false;
                try {
                    isLayer = h.layer != null && v == h.layer.view();
                } catch (Throwable ignored) {
                }
                // 根节点只跳处理、照常入队子节点：旧写法 v==root 直接
                // continue，子节点入队在循环末尾永远够不着，整棵树一个
                // 节点都没扫到，铺底从未跑过（2026-12-19 审计）。
                // 底栏/挡板/玻璃层与不可见子树不下钻（玻璃层是整屏容器，
                // 下钻会把 Dock 自己的层当页面容器延高）。
                boolean skipProcess = v == root || v == h.bar || v == h.shield || isLayer
                        || v.getVisibility() != View.VISIBLE;
                boolean descend = v != h.bar && v != h.shield && !isLayer
                        && v.getVisibility() == View.VISIBLE;
                // 已延高容器照常下钻（2026-12-21 审计）：旧写法外层填过
                // 就不再下钻，外层延高被祖先裁剪/内层 padding 挡住时
                // 内层真正停在底栏上沿的容器永远够不着，三页底色一直在。
                // 叠加顶过屏底由延高量自校正兜底（见下 fillExt）。
                boolean filledHere = false;
                if (!skipProcess) {
                    Rect r = windowRect(v);
                    // 2026-12-20 日志（21:22 切三页）：频道/动态最近容器=无，
                    // 旧判据高>=50%屏+顶<=25%屏把带频道头/页签的页面容器
                    // 挡在门外；放宽到高>=35%屏+顶<=40%屏，仍只认整宽大
                    // 容器+底边停底栏附近，卡片/行够不着这个尺寸。
                    boolean bigEnough = r.width() >= sw * 0.92f
                            && r.height() >= sh * 0.35f && r.top <= sh * 0.40f;
                    if (r.width() >= sw * 0.80f && !bigEnough && !inside(h.bar, v)
                            && r.bottom < sh && r.bottom >= band.top - dp(v, 120)
                            && r.height() > nearMissH) {
                        nearMissH = r.height();
                        nearMiss = v.getClass().getSimpleName() + " " + r.width()
                                + "x" + r.height() + " top=" + r.top
                                + " bottom=" + r.bottom + "/" + sh;
                    }
                    if (bigEnough && !inside(h.bar, v)) {
                        if (r.bottom > nearestBottom && r.bottom < sh) {
                            nearestBottom = r.bottom;
                            nearest = v.getClass().getSimpleName() + " " + r.width() + "x"
                                    + r.height() + " bottom=" + r.bottom + "/" + sh;
                        }
                        // 底边门槛放宽到 band 上方 120dp：联系人容器底边
                        // 距屏底 233px≈66dp，旧 64dp 门槛贴线，频道/动态
                        // 容器停得更高就整条够不着（最近容器=无）。整宽+
                        // 高>=35%屏+顶<=40%屏已挡住卡片/行。
                        // 已登记容器底边越过屏底也要进来，自校正缩回。
                        boolean registered = h.fillMarginOrig.containsKey(v);
                        boolean stopsNearBar = r.bottom >= band.top - dp(v, 120)
                                && (r.bottom < sh - dp(v, 4)
                                        || (registered && r.bottom > sh + dp(v, 4)));
                        // 频道页（tab=1）只填列表/页面容器本身：帖子卡片在
                        // 滚动列表内部，延高卡片+放开裁剪会让图片溢出叠字
                        // （2026-12-21 频道截图帖子混乱叠在一起）。卡片保持
                        // 原生排版，只摘底栏底色（清扫照旧）。
                        boolean channelItem = tabNow == 1 && hasScrollAncestor(v);
                        if (channelItem && stopsNearBar) channelItemSkip++;
                        boolean deferNested = false;
                        if (tabNow == 2 && stopsNearBar && !filledChangedThisPass.isEmpty()) {
                            ViewParent par0 = v.getParent();
                            int g0 = 0;
                            while (par0 instanceof View && g0++ < 40) {
                                if (filledChangedThisPass.containsKey(par0)) {
                                    deferNested = true;
                                    break;
                                }
                                par0 = par0.getParent();
                            }
                        }
                        if (deferNested) nestedDefer++;
                        if (stopsNearBar && !channelItem && !deferNested && filled < 12
                                && v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                                && ((ViewGroup.MarginLayoutParams) v.getLayoutParams()).height
                                        != ViewGroup.LayoutParams.WRAP_CONTENT) {
                            // 联系人页只锚顶部（2026-12-21 对照图：搜索框贴
                            // 状态栏被切、感兴趣一行左上角被切，原生标题正常）：
                            // 延高前记原顶边，延高把顶边顶上去就用 translationY
                            // 补回原位，底部照常铺到底；其它格不记不锚。
                            // 顶边在任何格首次延高前就记：容器多半先在
                            // 消息/频道/动态格延高登记，切到联系人时底边
                            // 已到屏底、stopsNearBar 不再成立，旧写法只在
                            // tab=2 记顶边永远记不上、顶锚从没生效
                            // （0.2.61 真机联系人顶部还是上移被切）。
                            // 校正仍只在联系人页做，其它格不动。
                            if (!h.fillTopOrig.containsKey(v)
                                    && r.top >= 0 && r.top <= sh * 0.40f
                                    && r.left > -sw / 2 && r.left < sw / 2) {
                                h.fillTopOrig.put(v, r.top);
                                h.fillTransOrig.put(v, v.getTranslationY());
                                anchorTop(h, v);
                            }
                            ViewGroup.MarginLayoutParams mlp =
                                    (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                            Integer orig = h.fillMarginOrig.get(v);
                            if (orig == null) {
                                orig = mlp.bottomMargin;
                                h.fillMarginOrig.put(v, orig);
                            }
                            // 延高量自校正：期望=已施加+当前缺口。外层延高
                            // 后内层再延、或宿主重排把底边推过屏底，下一趟
                            // 按当前几何缩回，不叠加顶过屏底。
                            Integer appliedBox = h.fillExt.get(v);
                            int applied = appliedBox == null ? 0 : appliedBox;
                            int desired = Math.max(0, applied + (sh - r.bottom));
                            // 延高封顶：缺口最多是底带高+120dp 门槛余量，
                            // 超出必是底边没真动却在累加（WRAP/宿主钉死），
                            // 不许一路累加顶移顶部。
                            int maxDesired = Math.max(0, sh - band.top) + dp(v, 128);
                            if (desired > maxDesired) desired = maxDesired;
                            h.fillExt.put(v, desired);
                            int target = orig - desired;
                            boolean changed = false;
                            if (mlp.bottomMargin != target) {
                                QqDockLayoutGuard.ownBottomMargin(v, orig, target);
                                mlp.bottomMargin = target;
                                changed = true;
                            }
                            // 延高画不出来的一半在裁剪：祖先停在底栏上沿
                            // 且 clipChildren 默认开，延出去的那截被裁掉，
                            // 底边量着到屏底、画面上还是底色带。祖先链
                            // 裁剪放开并记账；容器自身 paddingBottom 是
                            // 给原生底栏留的位，不归零行就停在 Dock 上沿，
                            // 带内露的正是容器底色。原值记账 hide 还原。
                            // 联系人页（tab=2）只放开「容器自己 + 它的滚动容器」这几层：
                            // 以前整条祖先链全放，滚动的行就画到页面根外面，盖住
                            // 标题/搜索栏、一直画到状态栏（用户报的「内容盖住顶栏、
                            // 顶到状态栏、顶栏消失」）。顶部固定区的裁剪保持原生。
                            int clipMode = tabNow == 2 ? 2 : (tabNow == 1 ? 1 : 0);
                            if (releaseFillClip(h, v, clipMode, sw)) changed = true;
                            if (v.getPaddingBottom() > 0
                                    && !h.fillPadOrig.containsKey(v)) {
                                int origPad = v.getPaddingBottom();
                                h.fillPadOrig.put(v, origPad);
                                QqDockLayoutGuard.ownPaddingBottom(v, origPad, 0);
                                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                                        v.getPaddingRight(), 0);
                                changed = true;
                            }
                            // 精确高容器光改负边距延不下去（2026-12-20 日志：
                            // 联系人 RecyclerViewImpl 1280x2534 bottom=2539
                            // 已登记延高、底边纹丝不动）：同步把精确高补到
                            // 屏底，守卫钉住防宿主写回；MATCH_PARENT 靠负
                            // 边距、WRAP_CONTENT 内容块不补高防压缩布局。
                            if (mlp.height > 0) {
                                Integer origHBox = h.fillHeightOrig.get(v);
                                int origH = origHBox == null ? mlp.height : origHBox;
                                if (origHBox == null) h.fillHeightOrig.put(v, origH);
                                int targetH = origH + desired;
                                if (mlp.height != targetH) {
                                    QqDockLayoutGuard.ownHeight(v, origH, targetH);
                                    mlp.height = targetH;
                                    changed = true;
                                }
                            }
                            if (changed) {
                                v.requestLayout();
                                filled++;
                                if (diag == null) {
                                    diag = v.getClass().getSimpleName() + " " + r.width()
                                            + "x" + r.height() + " bottom=" + r.bottom
                                            + "->" + sh + " margin=" + orig + "->" + target
                                            + " height=" + mlp.height;
                                }
                            }
                            // 命中处理过也照常下钻内层（见上审计注）。
                            filledHere = true;
                            if (changed) filledChangedThisPass.put(v, Boolean.TRUE);
                        } else if (stopsNearBar && !channelItem && !deferNested
                                && v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                                && ((ViewGroup.MarginLayoutParams) v.getLayoutParams()).height
                                        == ViewGroup.LayoutParams.WRAP_CONTENT) {
                            // WRAP_CONTENT 容器负下边距延不了自己的底边，
                            // desired 每趟按缺口累加、边距越来越负，把
                            // 后面的兄弟层（标题/搜索框）一路往上拽被切，
                            // 甚至整页顶出黑屏。只延 MATCH_PARENT/精确高。
                            wrapSkip++;
                        }
                    }
                }
                if (descend && v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            // 本趟延高落定后再校正一次顶锚（布局监听之外兜底）。
            correctTopAnchor(h);
            // 诊断无条件打（限频按 tab）：旧写法要求 filled>0 或
            // nearest!=null，BFS 死了的时候两个恒假、日志永远没有，
            // 三界面底色查了十几版没证据就是这一条。
            long now = SystemClock.uptimeMillis();
            int tab = tabNow;
            if (tab != h.fillDiagTab || now - h.fillDiagAt >= 20000L) {
                h.fillDiagTab = tab;
                h.fillDiagAt = now;
                int regBottom = -1;
                for (View rv : h.fillMarginOrig.keySet()) {
                    Rect rr = windowRect(rv);
                    if (rr.bottom > regBottom) regBottom = rr.bottom;
                }
                Glass.log("QQ:内容铺底 tab=" + tab
                        + " 延高=" + filled + " " + (diag == null ? "无" : diag)
                        + " 最近容器=" + (nearest == null ? "无" : nearest)
                        + " 已延高登记=" + h.fillMarginOrig.size()
                        + " 近失=" + (nearMiss == null ? "无" : nearMiss)
                        + " 遍历=" + visited + " bandTop=" + band.top + " sh=" + sh
                        + " 已延高底边=" + regBottom
                        + (tab == 2 ? topAnchorDiag(h) : "")
                        + (tab == 1 ? " 频道帖子跳过=" + channelItemSkip : "")
                        + " wrap跳过=" + wrapSkip + " 嵌套推迟=" + nestedDefer);
            }
        } catch (Throwable t) {
            Glass.warnOnce("qq-fill", "QQ:内容铺底出错 " + t);
        }
    }

    /** 联系人页顶锚监听：延高布局一落定，顶边被顶上去立刻补回原位。 */
    private static void anchorTop(final Holder h, View v) {
        if (h.fillTopAnchored.containsKey(v)) return;
        h.fillTopAnchored.put(v, Boolean.TRUE);
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View view, int l, int t, int r, int b,
                    int ol, int ot, int orr, int ob) {
                correctTopAnchor(h);
            }
        });
    }

    /**
     * 联系人页顶锚校正：延高容器顶边低于原顶边（被顶上去）就用
     * translationY 补回，标题/搜索框保持原生位置；切走联系人页
     * 还原 translationY，不影响其它格。底部铺底量不变。
     */
    private static void correctTopAnchor(Holder h) {
        if (h == null || h.fillTopOrig.isEmpty()) return;
        try {
            boolean contacts = tabOf(h) == 2;
            // 浅到深逐个校正：外层补回后内层 windowRect 已含外层位移，
            // 内层只补自己还差的那截，不双倍下移也不漏内层容器
            // （旧写法只校最外层，外层顶边没动、内层搜索框被切时
            // 永远补不到，0.2.62 联系人顶部还是老样子）。
            java.util.List<java.util.Map.Entry<View, Integer>> entries =
                    new java.util.ArrayList<>(h.fillTopOrig.entrySet());
            java.util.Collections.sort(entries, (a, b) ->
                    Integer.compare(depthOf(a.getKey()), depthOf(b.getKey())));
            for (java.util.Map.Entry<View, Integer> e : entries) {
                View v = e.getKey();
                Float origTrans = h.fillTransOrig.get(v);
                float base = origTrans == null ? 0f : origTrans;
                Float appliedBox = h.fillTopApplied.get(v);
                float applied = appliedBox == null ? 0f : appliedBox;
                if (!contacts) {
                    // 只还原我们补过的，不碰宿主自己的 translationY。
                    if (applied != 0f) {
                        v.setTranslationY(base);
                        h.fillTopApplied.put(v, 0f);
                    }
                    continue;
                }
                // 绝对量校正、绝不累加：自然顶边 = 当前顶边 - 已施加补回，
                // 目标补回 = 原顶边 - 自然顶边。旧写法每趟把差值加到
                // translationY 上，windowRect 不含位移时逐趟累加，
                // 内容被推出屏外整页黑（0.2.62 联系人黑屏只剩头像）。
                Rect vr = windowRect(v);
                View rootV = v.getRootView();
                int rootW = rootV == null ? 0 : rootV.getWidth();
                int rootH = rootV == null ? 0 : rootV.getHeight();
                // 只锚当前屏内的容器：离屏页容器的顶边不是联系人页的
                // 顶边，拿它补 translationY 会把联系人内容整页下推。
                if (rootW > 0 && (vr.left <= -rootW / 2 || vr.left >= rootW / 2)) continue;
                if (!v.isShown() || vr.height() <= 0) continue;
                int naturalTop = vr.top - Math.round(applied);
                int want = e.getValue() - naturalTop;
                // 日志 2026-12-22 20:55 tab=2：四层容器原顶边 313、
                // 当前顶边 0、底边 2459，自身 ext 只有 0~65。顶移
                // 不是本容器延高顶的，是祖先延高/负边距把整页上拽，
                // 旧门槛「底边须落到屏底」+「补回≤ext+8dp」把四层
                // 全拦掉、补回恒 0，顶部还是老样子。补回 313 后底边
                // 正好 2459+313=2772=屏底，铺底与顶锚同时成立。
                // 新封顶认几何本身：补回不许把顶边推过原顶边（want
                // 本身即差值），也不许把底边推出屏底+8dp；160dp
                // 绝对上限保留防原顶边记错格时整页下推露黑带。
                int cap = dp(v, 160);
                if (rootH > 0) {
                    int room = rootH + dp(v, 8) - (vr.bottom - Math.round(applied));
                    if (room < cap) cap = room;
                }
                if (want < 0) want = 0;
                if (want > cap) want = cap;
                if (cap < 0) want = 0;
                if (Math.abs(want - applied) > 1f) {
                    v.setTranslationY(base + want);
                    h.fillTopApplied.put(v, (float) want);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 容器在树里的深度（顶锚浅到深排序用）。 */
    private static int depthOf(View v) {
        int d = 0;
        try {
            ViewParent par = v == null ? null : v.getParent();
            while (par instanceof View && d < 60) {
                d++;
                par = par.getParent();
            }
        } catch (Throwable ignored) {
        }
        return d;
    }

    /** v 的祖先里有没有已登记顶锚的容器。 */
    private static boolean hasAnchoredAncestor(Holder h, View v) {
        try {
            ViewParent par = v == null ? null : v.getParent();
            int guard = 0;
            while (par instanceof View && guard++ < 40) {
                if (h.fillTopOrig.containsKey(par)) return true;
                par = par.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 联系人页顶锚诊断：原顶边->当前顶边+补回量，日志判顶部锚没锚住。 */
    private static String topAnchorDiag(Holder h) {
        if (h.fillTopOrig.isEmpty()) {
            return " 顶锚=无 已延高登记=" + h.fillMarginOrig.size();
        }
        StringBuilder sb = new StringBuilder(" 顶锚登记=")
                .append(h.fillTopOrig.size()).append(' ');
        int n = 0;
        for (java.util.Map.Entry<View, Integer> e : h.fillTopOrig.entrySet()) {
            if (n++ > 0) sb.append(',');
            View v = e.getKey();
            Float appliedBox = h.fillTopApplied.get(v);
            sb.append(v.getClass().getSimpleName()).append(' ')
                    .append(e.getValue()).append("->").append(windowRect(v).top)
                    .append(" 补").append(appliedBox == null ? 0
                            : Math.round(appliedBox))
                    .append(" ext=").append(h.fillExt.get(v) == null ? 0 : h.fillExt.get(v))
                    .append(" bottom=").append(windowRect(v).bottom)
                    .append(" transY=").append(Math.round(v.getTranslationY()))
                    .append(" alpha=").append(v.getAlpha());
            if (n >= 4) break;
        }
        return sb.toString();
    }

    /** 严格在滚动列表内部（不含列表本体）：帖子卡片/行就是这种。 */
    private static boolean hasScrollAncestor(View v) {
        try {
            ViewParent par = v == null ? null : v.getParent();
            int guard = 0;
            while (par instanceof View && guard++ < 40) {
                String cn = par.getClass().getName()
                        .toLowerCase(java.util.Locale.ROOT);
                if ((cn.contains("recyclerview") || cn.contains("listview")
                        || cn.contains("gridview") || cn.contains("scrollview")
                        || cn.contains("nestedscroll") || cn.contains("adapterview"))
                        && !cn.contains("viewpager")) return true;
                par = par.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 放开延高容器祖先链裁剪（记账原值，hide/detach 还原）。
     *  频道页 limited：只放整宽页面容器，帖子卡片祖先裁剪保持原生，
     *  图片不许溢出叠字。 */
    private static boolean releaseFillClip(Holder h, View v, int mode, int sw) {
        // mode: 0=整条祖先链（消息/动态页），1=频道页只放整宽页面容器（帖子卡片保持原生），
        //       2=联系人页只放「容器自己 + 它的滚动祖先」，到页面根就停 ——
        //       页面根一放开，滚动的行就画到顶栏上面、直顶状态栏（用户报的顶栏消失）。
        boolean changed = false;
        View cur = v;
        int guard = 0;
        while (cur != null && guard++ < 40) {
            if (mode == 2) {
                // 联系人页：只放开「列表本身 + 它到页面根之前的滚动祖先」。
                // 页面级容器（不在任何滚动容器里的那层）一律不放：那层一放开，
                // 滚动的行就画到页面根外面，盖住标题/搜索栏、直顶状态栏。
                if (cur == v) {
                    if (!isScrollContainer(v) && !hasScrollAncestor(v)) break;
                } else if (!isScrollContainer(cur)) {
                    break;
                }
            }
            if (mode == 1 && (cur.getWidth() < sw * 0.92f || hasScrollAncestor(cur))) {
                ViewParent p0 = cur.getParent();
                cur = p0 instanceof View ? (View) p0 : null;
                continue;
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                if (!h.fillClipOrig.containsKey(g)) {
                    h.fillClipOrig.put(g, (g.getClipChildren() ? 1 : 0)
                            | (g.getClipToPadding() ? 2 : 0));
                }
                if (g.getClipChildren()) { g.setClipChildren(false); changed = true; }
                if (g.getClipToPadding()) { g.setClipToPadding(false); changed = true; }
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return changed;
    }

    /** 还原内容铺底改过的下边距（hide/detach）。 */
    private static void restoreFill(Holder h) {
        if (h == null || (h.fillMarginOrig.isEmpty() && h.fillHeightOrig.isEmpty()
                && h.fillPadOrig.isEmpty() && h.fillClipOrig.isEmpty()
                && h.fillTopOrig.isEmpty())) return;
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<>(h.fillMarginOrig.entrySet())) {
                View v = e.getKey();
                QqDockLayoutGuard.release(v, QqDockLayoutGuard.BOTTOM_MARGIN);
                if (v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp =
                            (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                    if (mlp.bottomMargin != e.getValue()) {
                        mlp.bottomMargin = e.getValue();
                        v.requestLayout();
                    }
                }
            }
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<>(h.fillHeightOrig.entrySet())) {
                View v = e.getKey();
                QqDockLayoutGuard.release(v, QqDockLayoutGuard.HEIGHT);
                if (v.getLayoutParams() != null
                        && v.getLayoutParams().height != e.getValue()) {
                    v.getLayoutParams().height = e.getValue();
                    v.requestLayout();
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<>(h.fillPadOrig.entrySet())) {
                View v = e.getKey();
                QqDockLayoutGuard.release(v, QqDockLayoutGuard.PADDING_BOTTOM);
                if (v.getPaddingBottom() != e.getValue()) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), e.getValue());
                }
            }
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<>(h.fillClipOrig.entrySet())) {
                if (e.getKey() instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) e.getKey();
                    g.setClipChildren((e.getValue() & 1) != 0);
                    g.setClipToPadding((e.getValue() & 2) != 0);
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            for (java.util.Map.Entry<View, Float> e : h.fillTransOrig.entrySet()) {
                if (e.getKey().getTranslationY() != e.getValue()) {
                    e.getKey().setTranslationY(e.getValue());
                }
            }
        } catch (Throwable ignored) {
        }
        h.fillMarginOrig.clear();
        h.fillHeightOrig.clear();
        h.fillExt.clear();
        h.fillPadOrig.clear();
        h.fillClipOrig.clear();
        h.fillTopOrig.clear();
        h.fillTransOrig.clear();
        h.fillTopApplied.clear();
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
            Glass.warnOnce("qq-above", "QQ:底栏上方清扫出错 " + t);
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
        if (QqSelfMask.effectiveAlpha(v) <= 0.02f) return;
        Rect r = windowRect(v);
        if (r.width() <= 0 || r.height() <= 0) return;
        if (!Rect.intersects(r, band)) return;

        // 只处理严格贴在底部这一带的层：往上盖一大片的是页面本身，绝不碰。
        boolean nearBand = r.top >= band.top - band.height() - dp(v, 32)
                && r.bottom <= sh + dp(v, 4)
                && r.height() <= Math.max(band.height() * 7 / 2, dp(v, 200));
        boolean interactive = v.isClickable() || v instanceof TextView
                || v instanceof ImageView || v instanceof EditText
                || v instanceof android.widget.Button;
        boolean wide = r.width() >= band.width() * 0.5f;
        // 容器只摘背景不伤内容，可点/带文字也摘（频道页底部容器就是这种）；
        // 叶子压 alpha 才要求不可点。
        if (nearBand && wide && (hasChildren(v) || !interactive)
                && !QqSelfMask.masked(v) && !QqSelfMask.backgroundCleared(v)) {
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
                    // 容器只摘背景、子 View 不动，是不是滚动容器都安全；旧判据把
                    // 类名带 scroll/pager 的底带容器整条放过，频道底色就漏在这。
                    if (hasBg) {
                        // 容器只摘底色，里面的东西照常画。
                        maskBgOnly(v, h, "底栏上方容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                } else {
                    maskOnce(v, h, "底栏上方装饰 " + v.getClass().getSimpleName()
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
    private static void sweepBottomStrip(ViewGroup root, Holder h, int sw, int sh,
                                         int budget) {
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
        int barH = h.bar == null ? 0 : h.bar.getHeight();
        // 频道页底部容器常是「底栏 + 导航栏 + 一截装饰」整条，旧上限 bar+nav+8
        // 经常差一截够不着；放宽到 +32dp，仍远小于页面内容高度。
        // 纯装饰底带放宽到 160dp（频道那块 238px≈88dp、模糊包装 313px≈116dp 都在内）；
        // 带内容的页面容器由 maskBgOnly 中央保护闸拦下，放宽不会误摘页面背景。
        int maxH = Math.max(Math.max(navH * 3, barH + navH + dp(root, 32)), dp(root, 160));
        // 容器底边不一定贴到屏底：有的页底带只到导航栏上沿（底边 = sh-navH），
        // 旧判据 bottom>=sh-4 整条漏掉。贴到导航栏那一条就算到底。
        int bottomLine = sh - navH - dp(root, 4);
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        String nearMiss = null;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            boolean isLayer = false;
            try {
                isLayer = h.layer != null && v == h.layer.view();
            } catch (Throwable ignored) {
            }
            // 根节点只跳处理、照常入队子节点：旧写法 v==root 直接
            // continue，子节点入队在循环末尾永远够不着，这道底带清扫
            // 从未真扫过（2026-12-19 审计）。救活后 preDraw 32ms 节流
            // 真扫，判据不放宽，带内容页面容器靠 maskBgOnly 中央保护
            // 闸兜底。底栏分支/挡板/玻璃层/不可见/视频面不下钻。
            boolean inBar = v == h.bar || inside(v, h.bar);
            boolean descend = v != h.shield && !isLayer && !inBar
                    && v.getVisibility() == View.VISIBLE
                    && !(v instanceof android.view.SurfaceView)
                    && !(v instanceof android.view.TextureView);
            if (descend && v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                Rect vr = windowRect(v);
                if (!(vr.height() > 0 && vr.bottom < sh - maxH - dp(v, 8))
                        && vr.right > 0 && vr.left < sw) {
                    // 只入队真正压到底带的子层：BFS 预算先花在整棵树上时，
                    // 底下那层装饰常常还没轮到预算就没了（频道/联系人底色漏扫）。
                    for (int i = 0; i < g.getChildCount(); i++) {
                        View c = g.getChildAt(i);
                        if (c == null || c.getVisibility() != View.VISIBLE) continue;
                        Rect cr = windowRect(c);
                        if (cr.height() > 0 && cr.bottom < sh - maxH - dp(c, 8)) continue;
                        if (cr.right <= 0 || cr.left >= sw) continue;
                        q.add(c);
                    }
                }
            }
            if (v == root || v == h.shield || isLayer || inBar) continue;
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof android.view.SurfaceView
                    || v instanceof android.view.TextureView) continue;
            Rect r = windowRect(v);
            if (r.width() <= 0 || r.height() <= 0) continue;
            boolean hasBg = v.getBackground() != null || v.getForeground() != null;
            boolean strip = r.width() >= sw * 0.80f
                    && r.height() <= maxH
                    && r.bottom >= bottomLine
                    && r.top >= sh - maxH - dp(v, 8);
            if (strip && QqSelfMask.effectiveAlpha(v) > 0.01f) {
                if (hasChildren(v)) {
                    // 容器只摘背景，滚动容器也安全（子 View 一个不动）。
                    if (hasBg) {
                        maskBgOnly(v, h, "底部条容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                } else if (!scrollable(v) && !insideScrolling(v) && !v.isClickable()
                        && !(v instanceof TextView)
                        && !(v instanceof ImageView) && !(v instanceof EditText)) {
                    maskOnce(v, h, "底部条 " + v.getClass().getSimpleName()
                            + " " + r.width() + "x" + r.height());
                }
            } else if (nearMiss == null && hasBg && !QqSelfMask.backgroundCleared(v)
                    && !QqSelfMask.masked(v)
                    && r.width() >= sw * 0.7f && r.bottom >= sh - navH * 2
                    && r.height() <= dp(v, 240)) {
                // 近失诊断：底带里够宽、带底色、却没被判据收掉的第一层，
                // 下次日志直接说它卡在宽/高/底边哪一条，不再猜。
                nearMiss = "tab=" + currentTab(h.bar) + " "
                        + v.getClass().getSimpleName() + " " + r.width() + "x" + r.height()
                        + " top=" + r.top + (hasContentDescendant(v) ? " 带内容" : " 纯装饰")
                        + " bottom=" + r.bottom + "/" + sh
                        + " maxH=" + maxH + " navH=" + navH
                        + (hasChildren(v) ? " 容器" : " 叶子")
                        + (scrollable(v) ? " 滚动类" : "")
                        + (insideScrolling(v) ? " 在滚动容器里" : "");
            }
        }
        if (nearMiss != null) {
            long now = SystemClock.uptimeMillis();
            if (now - h.bandDiagAt >= 20000L) {
                h.bandDiagAt = now;
                Glass.log("QQ:底带近失 " + nearMiss);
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
    private static void sweepNavStrip(ViewGroup root, ViewGroup bar, Holder h, int sw, int sh,
                                      int budget) {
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
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (v == h.shield) continue;
            try {
                if (h.layer != null && v == h.layer.view()) continue;
            } catch (Throwable ignored) {
            }
            boolean inBarBranch = inside(v, bar);
            if (!inBarBranch && !QqSelfMask.masked(v) && !QqSelfMask.backgroundCleared(v)
                    && v.getVisibility() == View.VISIBLE
                    && QqSelfMask.effectiveAlpha(v) > 0.01f) {
                Rect r = windowRect(v);
                int barH2 = h.bar == null ? 0 : h.bar.getHeight();
                boolean band = r.width() >= sw * 0.80f && r.height() > 0
                        && r.height() <= Math.max(Math.max(navH * 3.2f, barH2 + navH + dp(v, 32)), dp(v, 160))
                        && r.bottom >= sh - navH - dp(v, 4);
                boolean plainNavLeaf = band && !hasChildren(v) && !v.isClickable()
                        && !(v instanceof TextView) && !(v instanceof ImageView)
                        && r.bottom >= sh - dp(v, 4) && r.height() <= navH * 1.6f;
                if (band && (v.getBackground() != null || v.getForeground() != null
                        || plainNavLeaf)) {
                    // 诊断：这一层是什么、为什么没压（每页只打一次，别刷屏）。
                    diagNav(h, v, r, sw, sh);
                    if (hasChildren(v)) {
                        // 容器只摘底色：**不管它在不在滚动容器里都安全** ——
                        // 只摘背景 drawable，子 View 一个都不动。
                        // 上一版这里要求"不在滚动容器里"，而导航栏那一条上的占位层
                        // 恰恰常常挂在列表 / 分页里，于是整条判据一直被跳过。
                        maskBgOnly(v, h, "导航栏容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    } else if (!insideScrolling(v)
                            || (r.bottom >= sh - dp(v, 3)
                                && r.height() <= navH * 1.6f
                                && !v.isClickable() && !(v instanceof TextView)
                                && !(v instanceof ImageView))) {
                        maskOnce(v, h, "导航栏底色 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                }
            }
            if (v instanceof ViewGroup) {
                Rect vr = windowRect(v);
                if (v.getVisibility() != View.VISIBLE) continue;
                if (vr.height() > 0 && !Rect.intersects(vr, strip)) continue;
                if (vr.right <= 0 || vr.left >= sw) continue;
                ViewGroup g = (ViewGroup) v;
                // 只入队压到导航带的子层：BFS 预算花在整棵树上时，晚到的
                // 频道/联系人底带层还没轮到预算就没了，底色延迟盖上来。
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    if (c == null || c.getVisibility() != View.VISIBLE) continue;
                    Rect cr = windowRect(c);
                    if (cr.height() > 0 && cr.bottom < sh - navH * 4) continue;
                    if (cr.right <= 0 || cr.left >= sw) continue;
                    q.add(c);
                }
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
        int budget = 3000;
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
                    && !inside(v, h.bar) && !QqSelfMask.masked(v)
                    && QqSelfMask.effectiveAlpha(v) > 0.01f) {
                Rect r = windowRect(v);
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
        int tabNow = currentTab(h.bar);
        if (h.navLogged && tabNow == h.navLoggedTab
                && now - h.navLoggedAt < 20000L) return;
        h.navLogged = true;
        h.navLoggedAt = now;
        h.navLoggedTab = tabNow;
        int bgc = badgeDrawableColor(v.getBackground());
        Glass.log("QQ:导航栏那条上的层 tab=" + currentTab(h.bar) + " "
                + v.getClass().getName()
                + " " + r.width() + "x" + r.height() + " top=" + r.top
                + " bottom=" + r.bottom + "/" + sh
                + " bg=" + (v.getBackground() == null ? "null"
                        : v.getBackground().getClass().getSimpleName()
                        + "#" + Integer.toHexString(bgc))
                + " fg=" + (v.getForeground() == null ? "null"
                        : v.getForeground().getClass().getSimpleName())
                + " alpha=" + v.getAlpha()
                + (QqSelfMask.insideContentList(v) ? " 真列表内" : "")
                + (isPageContentContainer(v, h) ? " 页面容器保护" : "")
                + (isBandPlaceholder(v) ? " 底带占位(照清)" : "")
                + (QqSelfMask.backgroundCleared(v) ? " 已登记摘底" : "")
                + (QqSelfMask.masked(v) ? " 已登记压alpha" : "")
                + (hasContentDescendant(v) ? " 带内容" : " 纯装饰")
                + (insideScrolling(v) ? " 在滚动容器里" : "")
                + " 父=" + (v.getParent() instanceof View
                        ? ((View) v.getParent()).getClass().getSimpleName() : "null"));
    }

    /** 包住底栏、而且高度就是底部那一条的容器（一般是底栏外层），它自己带底色就压掉它。 */
    private static void maskStripAncestors(Holder h, Rect band, int sw, int sh) {
        View cur = h.bar;
        for (int depth = 0; depth < 6; depth++) {
            ViewParent p = cur.getParent();
            if (!(p instanceof ViewGroup)) return;
            cur = (View) p;
            if (cur == h.layer.view() || cur == h.shield) return;
            if (cur.getParent() == null) return;
            Rect r = windowRect(cur);
            if (r.width() <= 0 || r.height() <= 0) continue;
            // 包装层常比底栏高一截（底栏+导航栏+装饰），旧判据 height<=band 够不着
            // （快手/YouTube 同病，改 2.6 倍）。只摘背景，子内容照常画。
            boolean strip = r.width() >= sw * 0.88f
                    && r.height() <= band.height() * 3.2f
                    && r.bottom >= band.bottom - dp(cur, 4)
                    && r.top >= band.top - band.height() - dp(cur, 32);
            if (!strip || (cur.getBackground() == null && cur.getForeground() == null)) continue;
            if (QqSelfMask.effectiveAlpha(cur) <= 0.01f) continue;
            maskBgOnly(cur, h, "底栏容器 " + cur.getClass().getSimpleName());
        }
    }

    /** 这个 View 是不是在列表 / 分页这类会滚动的容器里（那种属于页面内容，不能压）。 */
    private static boolean insideScrolling(View v) {
        View cur = v;
        int guard = 0;
        while (cur != null && guard++ < 8) {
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


    /** 类名带装饰语义（模糊/导航/底栏壳）：这类层就是要清的，不进页面保护。 */
    private static boolean hintClass(View v) {
        String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
        return cn.contains("blur") || cn.contains("scrim") || cn.contains("mask")
                || cn.contains("shadow") || cn.contains("gradient") || cn.contains("tabbar")
                || cn.contains("bottomview") || cn.contains("bottombar")
                || cn.contains("systembar") || cn.contains("navbar")
                || cn.contains("navigationbar") || cn.contains("placeholder");
    }

    /** 子树里有没有真内容（文字/图标/可点），有界扫描。 */
    private static boolean hasContentDescendant(View v) {
        if (!(v instanceof ViewGroup)) return false;
        ArrayDeque<View> q = new ArrayDeque<View>();
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
        int budget = 80;
        while (!q.isEmpty() && budget-- > 0) {
            View c = q.poll();
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof TextView
                    && ((TextView) c).getText() != null
                    && ((TextView) c).getText().length() > 0) return true;
            if (c instanceof ImageView || c instanceof EditText || c.isClickable()) return true;
            if (c instanceof ViewGroup) {
                ViewGroup cg = (ViewGroup) c;
                for (int i = 0; i < cg.getChildCount(); i++) q.add(cg.getChildAt(i));
            }
        }
        return false;
    }

    /**
     * 页面内容容器：高过 72dp、带真内容、上沿伸到底栏上方 48dp 以上、不是底栏祖先、
     * 类名无装饰语义。它的背景是原生页面背景（消息/动态那层淡蓝），摘掉就露灰底——
     * 2026-12-18 用户报「消息和动态背景色被消失了」就是几何清扫把它摘了。
     * 底栏壳/频道底带上沿贴着底栏、或带装饰类名，不进保护，照清。
     */
    private static boolean isPageContentContainer(View v, Holder h) {
        if (v == null || !hasChildren(v) || hintClass(v)) return false;
        if (h != null && (v == h.bar || v == h.blur || v == h.shield)) return false;
        if (h != null && h.bar != null && inside(h.bar, v)) return false;
        // 真列表里的带内容容器：行高常不足 72dp、滚进底带时上沿贴底栏，
        // 高/上沿判据天然不成立（0.2.41 保护闸从未触发、背景照样消失的根因）。
        // 按祖先认：不在真列表里的频道底带壳不受此保护，照清。
        if (QqSelfMask.insideContentList(v)) {
            // 底带壳（整宽贴屏底矮条、非列表行直子）带内容也只摘背景：
            // 频道底带/联系人动态导航栏底色就是这种层，被整条保护放过。
            if (QqSelfMask.bandShell(v)) return false;
            return !isBandPlaceholder(v) && hasContentDescendant(v);
        }
        Rect r = windowRect(v);
        if (r.height() <= dp(v, 72)) return false;
        if (h != null && h.bar != null) {
            Rect br = windowRect(h.bar);
            if (br.height() > 0 && r.top >= br.top - dp(v, 48)) return false;
        }
        return hasContentDescendant(v);
    }

    /** 叶子真内容（文字/图标/可点）：压 alpha 就是删内容，不许。 */
    private static boolean isContentLeaf(View v) {
        if (v == null || hintClass(v)) return false;
        if (v instanceof EditText || v instanceof ImageView) return true;
        if (v instanceof TextView && ((TextView) v).getText() != null
                && ((TextView) v).getText().length() > 0) return true;
        return v.isClickable();
    }

    /** 误摘/误压过的页面层当场还原并注销守卫，诊断限频。 */
    private static void restoreProtected(View v, Holder h, String why) {
        boolean wasCleared = QqSelfMask.backgroundCleared(v);
        boolean wasMasked = QqSelfMask.masked(v);
        if (wasCleared || wasMasked) {
            QqLayoutGuard.release(v);
            QqSelfMask.restoreBackground(v);
            QqSelfMask.restore(v);
            if (h != null) {
                h.bgCleared.remove(v);
                h.bandMasked.remove(v);
            }
        }
        if (h != null) {
            long now = SystemClock.uptimeMillis();
            if (now - h.protectDiagAt >= 20000L) {
                h.protectDiagAt = now;
                Rect r = windowRect(v);
                Glass.log("QQ:页面背景保护 tab=" + currentTab(h.bar) + " "
                        + v.getClass().getSimpleName() + " " + r.width() + "x" + r.height()
                        + " top=" + r.top + " 还原=" + ((wasCleared || wasMasked) ? 1 : 0)
                        + " " + why);
            }
        }
    }

    /** 容器只摘底色，不动 alpha、不动子 View（底栏外层、导航栏那条占位层用这个）。 */
    /** 底带纯装饰占位层：整宽、贴屏底、矮、无真内容。挂在真列表里也照清——
     *  联系人/动态导航栏底色、频道底带壳就是这种层，此前被真列表/页面保护整条放过，
     *  改了十几次没命中。带文字/图标/可点后代的一律不算（列表行安全）。 */
    private static boolean isBandPlaceholder(View v) {
        try {
            if (v == null || hintClass(v) && hasContentDescendant(v)) return false;
            View root = v.getRootView();
            if (root == null) return false;
            int sw = root.getWidth(), sh = root.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            Rect r = windowRect(v);
            if (r.width() < sw * 0.8f || r.height() <= 0 || r.height() > dp(v, 160)) return false;
            if (r.bottom < sh - dp(v, 52) || r.top < sh - dp(v, 220)) return false;
            if (v.isClickable() || v instanceof TextView || v instanceof ImageView) return false;
            return !hasContentDescendant(v);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 子树里有没有滚动容器（有界）：动态页内容段的语义标志。 */
    private static boolean containsScrollable(View v) {
        if (!(v instanceof ViewGroup)) return false;
        ArrayDeque<View> q = new ArrayDeque<View>();
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
        int budget = 80;
        while (!q.isEmpty() && budget-- > 0) {
            View c = q.poll();
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            if (scrollable(c)) return true;
            if (c instanceof ViewGroup) {
                ViewGroup cg = (ViewGroup) c;
                for (int i = 0; i < cg.getChildCount(); i++) q.add(cg.getChildAt(i));
            }
        }
        return false;
    }

    /**
     * 动态页（tab=3）带真内容的内容段容器：它的背景是页面背景，
     * 几何清扫按「整宽贴底矮条」摘掉后，带内露深色下层、分界正落在
     * 原生底栏带上沿（用户：动态 Dock 带背景压深、底色已去除勿动）。
     * 认语义不认几何：带文字/图标/可点后代 + 自己/祖先/后代有滚动
     * 容器 + 非装饰类名 + 非底栏祖先 + 非纯装饰占位。底栏壳（底栏
     * 祖先）和纯装饰层不在此列，照清，底色去除不受影响。
     */
    private static boolean isDynamicContentContainer(View v, Holder h) {
        if (v == null || h == null || !hasChildren(v) || hintClass(v)) return false;
        if (currentTab(h.bar) != 3) return false;
        if (h.bar != null && inside(h.bar, v)) return false;
        if (isBandPlaceholder(v)) return false;
        if (!hasContentDescendant(v)) return false;
        return scrollable(v) || insideScrolling(v) || containsScrollable(v);
    }

    private static void maskBgOnly(View v, Holder h, String why) {
        if (v == null) return;
        if (isDynamicContentContainer(v, h)) {
            restoreProtected(v, h, why + " 动态内容段保护");
            return;
        }
        if (!isBandPlaceholder(v) && isPageContentContainer(v, h)) {
            restoreProtected(v, h, why);
            return;
        }
        boolean fresh = !QqSelfMask.backgroundCleared(v);
        if (fresh) Glass.log("QQ:底栏底色摘掉 " + why);
        // 先登记守卫（记原 drawable），再摘：宿主写回背景在分发点被拦成 null。
        QqLayoutGuard.installHooks();
        QqLayoutGuard.registerBackground(v, h == null ? null : h.act);
        QqSelfMask.clearBackground(v);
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

    private static void maskOnce(View v, Holder h, String why) {
        if (isDynamicContentContainer(v, h)) {
            restoreProtected(v, h, why + " 动态内容段保护");
            return;
        }
        if (!isBandPlaceholder(v) && (QqSelfMask.insideContentList(v)
                || isContentLeaf(v) || isPageContentContainer(v, h))) {
            restoreProtected(v, h, why);
            return;
        }
        boolean fresh = !QqSelfMask.masked(v);
        if (fresh) Glass.log("QQ:底栏伴生层压掉 " + why);
        QqSelfMask.mask(v);
        QqLayoutGuard.registerAlpha(v, QqSelfMask.effectiveAlpha(v),
                h == null ? null : h.act);
        if (fresh && h != null && v != h.bar && v != h.blur
                && !h.bandMasked.contains(v) && h.bandMasked.size() < 80) {
            h.bandMasked.add(v);
        }
    }

    private static void sweepBand(ViewGroup root, ViewGroup bar, Rect band, Holder h, int sw) {
        if (root == null) return;
        ArrayDeque<View> q = new ArrayDeque<View>();
        q.add(root);
        int budget = 2500;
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

                if (v.getVisibility() == View.VISIBLE && QqSelfMask.effectiveAlpha(v) > 0.01f) {
                    Rect r = windowRect(v);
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
                        maskOnce(v, h, v.getClass().getSimpleName()
                                + " " + v.getWidth() + "x" + v.getHeight());
                    } else if (!leaf
                            && (v.getBackground() != null || v.getForeground() != null)
                            && r.width() >= sw * 0.88f
                            && r.height() > 0 && r.height() <= band.height() * 3.2f
                            && r.top >= band.top - band.height() - dp(v, 32)
                            && r.bottom >= band.bottom - dp(v, 8)) {
                        // 整宽底部容器（频道/联系人/动态页那块底色）：只摘背景。
                        maskBgOnly(v, h, "底部容器 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                }
            }

            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                // 不在这一带里的子树整棵跳过：QQ 首页上千个节点，全扫会掉帧。
                Rect vr = windowRect(v);
                if (v.getVisibility() != View.VISIBLE) continue;
                if (vr.height() > 0 && !Rect.intersects(vr, band)) continue;
                if (vr.right <= 0 || vr.left >= sw) continue;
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
            int want = f | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (want != f) {
                // 同样记下宿主这一轮写进来的 flag，收起时还的是它的最新值。
                h.navFlags = f;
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
            Glass.warnOnce("qq-nav", "QQ:导航栏透明处理失败 " + t);
        }
    }

    private static void restoreNavBar(Activity act, Holder h) {
        if (h == null || !h.navSaved) return;
        h.navSaved = false;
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
            if (decor.getSystemUiVisibility() != h.navFlags) {
                decor.setSystemUiVisibility(h.navFlags);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 找底栏 / 格子

    /** 认 QQ 的底栏容器：先按类名精确命中，再退到「Material TabLayout 且贴在屏幕下方」。 */
    private static ViewGroup findTabLayout(View root) {
        View exact = findByClassName(root, TAB_LAYOUT);
        if (exact instanceof ViewGroup && looksLikeBottomBar((ViewGroup) exact)) {
            com.hoverbar.app.BarProbe.onBar(exact);
            return (ViewGroup) exact;
        }
        com.hoverbar.app.BarProbe.onMiss(com.hoverbar.app.Hosts.QQ, root,
                "类名=未命中(QQTabLayout) 形状=已删");
        return null;
    }

    private static boolean looksLikeBottomBar(ViewGroup g) {
        try {
            int h = g.getHeight();
            if (h <= 0) h = g.getMeasuredHeight();
            if (h <= 0) return true; // 还没布局：先认下来，位置后面再量
            View rootView = g.getRootView();
            int screenH = rootView == null ? 0 : rootView.getHeight();
            int screenW = rootView == null ? 0 : rootView.getWidth();
            if (screenH <= 0 || screenW <= 0) return true;
            int[] loc = new int[2];
            g.getLocationInWindow(loc);
            // 底栏：够宽、够矮、贴在屏幕下半部分
            return g.getWidth() >= screenW * 0.5f
                    && h <= screenH * 0.22f
                    && (loc[1] + h) >= screenH * 0.55f;
        } catch (Throwable t) {
            return true;
        }
    }

            private static View findByClassName(View root, String className) {
        ArrayDeque<View> q = new ArrayDeque<>();
        q.add(root);
        // QQ 的视图树很深（首页 + ViewPager2 + 各种包装层），预算给足。
        int budget = 12000;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            if (v.getClass().getName().equals(className)) return v;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                int n = g.getChildCount();
                for (int i = 0; i < n; i++) q.add(g.getChildAt(i));
            }
        }
        return null;
    }

    /** 底栏下面那层原生模糊底（QQBlurViewWrapper），不藏掉玻璃后面就是一块灰。 */
    private static View findBlur(View bar) {
        try {
            ViewParent p = bar.getParent();
            if (p instanceof ViewGroup) {
                ViewGroup parent = (ViewGroup) p;
                for (int i = 0; i < parent.getChildCount(); i++) {
                    View c = parent.getChildAt(i);
                    if (c == bar) continue;
                    if (c != null && c.getClass().getName().contains(BLUR_HINT)) return c;
                }
            }
            // 兄弟没找到：只在同一层父容器里按类名+尺寸找，绝不满树乱认
            // （认错一层设成透明，用户看到的就是"某块区域突然没了"）。
            View any = findByClassNameContaining(bar.getRootView(),
                    BLUR_HINT, bar.getWidth(), bar.getHeight());
            if (any != null) return any;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static View findByClassNameContaining(View root, String hint, int refW, int refH) {
        if (root == null) return null;
        ArrayDeque<View> q = new ArrayDeque<>();
        q.add(root);
        int budget = 4000;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null) continue;
            if (v.getClass().getName().contains(hint) && sameSize(v, refW, refH)) return v;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return null;
    }

    /**
     * 取底栏里的格子（每个 tab 的 View）。
     *
     * 首选读 TabLayout 的公开 API：getTabCount / getTabAt(i) → Tab.view。
     * 拿不到再退到"底栏里可点的、等高的一排子 View"。
     */
    private static List<View> tabItems(ViewGroup bar) {
        List<View> out = new ArrayList<>();
        try {
            Method count = bar.getClass().getMethod("getTabCount");
            Method at = bar.getClass().getMethod("getTabAt", int.class);
            int n = (Integer) count.invoke(bar);
            if (n > 0) {
                for (int i = 0; i < n; i++) {
                    Object tab = at.invoke(bar, i);
                    if (tab == null) continue;
                    View v = tabView(tab);
                    if (v != null && v.getVisibility() == View.VISIBLE) out.add(v);
                }
                if (out.size() >= 3) return out;
            }
        } catch (Throwable ignored) {
        }
        out.clear();
        // 兜底：TabLayout 里能点的、高度一致的那一排。
        ViewGroup row = deepestRow(bar);
        if (row != null) {
            int n = row.getChildCount();
            for (int i = 0; i < n; i++) {
                View c = row.getChildAt(i);
                if (c != null && c.getVisibility() == View.VISIBLE) out.add(c);
            }
        }
        return out;
    }

    private static View tabView(Object tab) {
        Class<?> c = tab.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField("view");
                f.setAccessible(true);
                Object v = f.get(tab);
                if (v instanceof View) return (View) v;
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static ViewGroup deepestRow(ViewGroup bar) {
        if (bar.getChildCount() == 1 && bar.getChildAt(0) instanceof ViewGroup) {
            ViewGroup inner = (ViewGroup) bar.getChildAt(0);
            if (inner.getChildCount() >= 3) return inner;
        }
        return bar.getChildCount() >= 3 ? bar : null;
    }

    /** 两个 View 尺寸是否属于「同一层」（模糊底和底栏高度会差几个 dp）。 */
    private static boolean sameSize(View v, int w, int h) {
        if (v == null || w <= 0 || h <= 0) return false;
        int vw = v.getWidth();
        int vh = v.getHeight();
        if (vw <= 0 || vh <= 0) return false;
        return Math.abs(vw - w) <= Math.max(24, w / 5)
                && Math.abs(vh - h) <= Math.max(24, h * 2);
    }

    private static boolean isAttached(View v) {
        try {
            return v != null && v.isAttachedToWindow();
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------ 深浅判定

    /**
     * 宿主此刻是不是深色（2026-12-19 补齐：QQ 以前只看系统夜间模式，
     * App 内单独切深色、系统浅色时 Dock 深浅和 App 对不上；其它 19 家
     * 早已是这套）。顺序：原生底栏文字色优先（文字浅=深色主题，不受
     * 画面内容影响）→ 采样帧明暗（灰区不表态防抖）→ 底栏纯色底 →
     * 系统栏标志 → 系统夜间模式最后兜底。只在 QQ 分类内补一份。
     */
    private static boolean hostDark(Activity act, Holder h) {
        long now = SystemClock.uptimeMillis();
        if (h != null && h.darkAt != 0L && now - h.darkAt < 700L) return h.dark;
        boolean dark;
        try {
            Boolean byInk = darkByBarInk(h);
            if (byInk != null) {
                dark = byInk;
            } else {
                Boolean fromFrame = frameDark(h);
                Integer solid = solidBg(h == null ? null : h.bar);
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
            h.dark = dark;
            h.darkAt = now;
        }
        return dark;
    }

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

    private static Boolean frameDark(Holder h) {
        if (h == null || h.backdrop == null) return null;
        try {
            Bitmap b = h.backdrop.bitmap();
            if (b == null || b.isRecycled() || b.getWidth() <= 0 || b.getHeight() <= 0) {
                return null;
            }
            int w = b.getWidth();
            int ht = b.getHeight();
            long sum = 0L;
            int n = 0;
            for (int i = 1; i <= 5; i++) {
                for (int j = 1; j <= 5; j++) {
                    int px = b.getPixel(Math.min(w - 1, w * i / 6),
                            Math.min(ht - 1, ht * j / 6));
                    sum += (long) (luma(px) * 1000f);
                    n++;
                }
            }
            if (n == 0) return null;
            float avg = (sum / (float) n) / 1000f;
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

    // ------------------------------------------------------------ 位置 / 外观

    private static void applyGeometry(Activity act, Holder h) {
        DockLayer iso = h.layer;
        if (iso == null) return;
        try {
            boolean dark = hostDark(act, h);
            iso.setAppearance(false, dark ? 2 : 1);
            // 长按拖动的高亮色：取底栏选中那一格的原生颜色（QQ 就是那颗蓝），
            // 实心图标蓝 #0099FF，文字同蓝。以前这条路径一次都没设过，accent 一直是 0，
            // 所以拖动时一格都不变色 —— 用户报的「QQ 还是没有高亮色」。

            int[] overlayLoc = new int[2];
            iso.view().getLocationInWindow(overlayLoc);

            Rect band = new Rect();
            int[] loc = new int[2];
            h.bar.getLocationInWindow(loc);
            int barH = h.bar.getHeight();
            if (barH <= 0) {
                // 还没布局：按 56dp 兜一个，后面轮询会换成真实值。
                barH = (int) (56f * act.getResources().getDisplayMetrics().density);
            }
            // 底栏压成 0 高时 loc 是底边：按「底边 − 原栏高」还原带顶。
            int bandTopY = loc[1] + h.bar.getHeight() - barH;
            band.set(0, bandTopY, h.bar.getWidth() > 0 ? h.bar.getWidth() : 1080, bandTopY + barH);

            float density = act.getResources().getDisplayMetrics().density;
            int count = h.tabs.size() >= 3 ? h.tabs.size() : FALLBACK_LABELS.length;
            int edge = (int) (DockPrefs.sideMarginDp(count) * density);
            int pill = (int) (DockPrefs.HEIGHT_DP * density);
            int gapPx = (int) (DockPrefs.BOTTOM_GAP_DP * density);

            int bandTop = band.top - overlayLoc[1];

            int baseWidth = iso.view().getWidth() > 0 ? iso.view().getWidth() : band.width();
            if (baseWidth <= 0) return;
            int available = baseWidth - edge * 2;
            if (available <= 0) return;
            // 和微信同一套算法：胶囊占满「屏宽 - 左右留白」，格子在里面均分。
            int tabsWidth = available;
            int left = edge + Math.max(0, (available - tabsWidth) / 2);
            int top = bandTop + barH - gapPx - pill;

            // 以窗口可见区域底边为准，离底固定 8dp。
            try {
                Rect visible = new Rect();
                View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
                if (decor != null) {
                    decor.getWindowVisibleDisplayFrame(visible);
                    int visibleBottom = visible.bottom - overlayLoc[1];
                    if (visibleBottom > 0) top = visibleBottom - gapPx - pill;
                }
            } catch (Throwable ignored) {
            }

            int navBottom = navigationBarInsetBottom(act);
            int overlayHeight = iso.view().getHeight();
            if (overlayHeight > 0 && navBottom > 0) {
                int limit = overlayHeight - navBottom - pill;
                if (top > limit) top = limit;
            }

            Rect tabsRect = new Rect(left, top, left + tabsWidth, top + pill);
            Rect plusRect = new Rect();
            int pad = (int) (40f * density);
            Rect region = new Rect(tabsRect.left - pad, top - pad,
                    tabsRect.right + pad, top + pill + pad);
            Rect regionInWindow = new Rect(region);
            regionInWindow.offset(overlayLoc[0], overlayLoc[1]);

            h.bandRect = new Rect(0, band.top, Math.max(band.width(), baseWidth),
                    Math.max(band.bottom, overlayLoc[1] + overlayHeight));
            if (h.backdrop != null) h.backdrop.setRegion(regionInWindow);
            iso.setGeometry(region, tabsRect, plusRect);

            // 挡板跟着原生底栏走：位置变了就挪，别让它盖到内容区。
            // 底栏还没量出高度时（loc/高度都是 0）宁可不拦，也不能在屏幕顶上铺一块吃触摸的透明层。
            if (h.shield != null && h.bar.getHeight() > 0 && h.bar.getWidth() > 0) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) h.shield.getLayoutParams();
                int shTop = band.top - overlayLoc[1];
                int shHeight = h.bar.getHeight();
                if (lp.width != baseWidth || lp.height != shHeight || lp.topMargin != shTop) {
                    lp.width = baseWidth;
                    lp.height = shHeight;
                    lp.topMargin = shTop;
                    lp.leftMargin = 0;
                    QqLayoutGuard.applyLayoutParams(h.shield, lp);
                }
            }

            String sig = tabsRect.toString();
            if (!sig.equals(h.lastSig)) {
                h.lastSig = sig;
                Glass.log("QQ:玻璃位置 " + sig + "（原生底栏 " + band + "）");
            }
        } catch (Throwable t) {
            Glass.warnOnce("qq-geometry", "QQ:玻璃定位失败 " + t);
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
                    if (bars != null) return Math.max(0, bars.bottom);
                }
            }
            int id = act.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
            if (id > 0) return act.getResources().getDimensionPixelSize(id);
        } catch (Throwable ignored) {
        }
        return 0;
    }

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
            // 数字优先于红点：QQ 原生同格红点+数字并存，数字常是白字、红底在父层药丸上，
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
                        || QqSelfMask.effectiveAlpha(v) <= 0.02f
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
                            // QUIBadge 自绘数字：23x18dp 药丸（原生 19）无 TextView
                            // 子层，旧逻辑直接当红点，数字优先没生效（2026-12-19
                            // 真机日志 消息=-1 QUIBadge 23x18dp）。强名字自绘层
                            // 先反射读文字/计数，读到数字按数字走；药丸形
                            // （宽明显大于高）读不到也打字段诊断，不冒充红点结论。
                            // 形态以原生几何为准：动态原生只有红点时 QUIBadge 是
                            // 10x10dp 点尺寸，字段里可能还留着计数/类型值，反射
                            // 读到也不能画数字（2026-12-19 真机 0.2.50 动态误报
                            // 数字）。只有数字药丸尺寸（高/宽≥14dp，单数字约
                            // 18x18、两位数 23x18）才反射，点尺寸直接红点。
                            boolean numberSized = hDp >= 14f && wDp >= 14f;
                            int reflNum = 0;
                            String reflDiag = "";
                            if (strongHint && numberSized && !(v instanceof ImageView)) {
                                String[] rd = new String[1];
                                reflNum = badgeViewReflect(v, label, rd);
                                reflDiag = rd[0] == null ? "" : rd[0];
                            }
                            if (reflNum > 0) {
                                if (reflNum > best) {
                                    best = reflNum;
                                    diag = cls + " 自绘数字=" + reflNum + " " + geo
                                            + " " + hint + reflDiag;
                                }
                            } else {
                            dot = true;
                            if (diag.length() == 0) {
                                diag = cls + " 红点 " + geo
                                        + (wDp > hDp * 1.15f && wDp >= 19f
                                                ? " 药丸形未读到数字" + reflDiag
                                                : (strongHint && !numberSized
                                                        ? " 点尺寸不读数字" : ""))
                                        + (redBg ? " 红底" : "") + (tintRed ? " 红图" : "")
                                        + (hint.length() > 0 ? " " + hint : "");
                            }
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
                Glass.log("QQ:角标识别 " + key);
            }
            return result;
        } catch (Throwable t) {
            Glass.warnOnce("badge-scan-QQ",
                    "QQ角标扫描失败 label=" + label + ": " + t);
            return 0;
        }
    }

    /** 反射读自绘角标 View（QUIBadge 等）的文字/计数：String 字段解析数字优先，
     *  其次名字含 count/num/badge/text 的 int 字段与无参 getter。
     *  rd[0] 回填字段摘要供诊断（药丸形读不到时下轮日志定位）。 */
    private static final java.util.HashMap<Class<?>, java.lang.reflect.Field[]>
            BADGE_FIELD_CACHE = new java.util.HashMap<Class<?>, java.lang.reflect.Field[]>();

    private static int badgeViewReflect(View v, String label, String[] rd) {
        StringBuilder dump = new StringBuilder();
        int intFound = 0;
        Class<?> c = v.getClass();
        for (int depth = 0; c != null && depth < 5; depth++, c = c.getSuperclass()) {
            if (c.getName().startsWith("android.")) break;
            try {
                java.lang.reflect.Field[] fields = BADGE_FIELD_CACHE.get(c);
                if (fields == null) {
                    fields = c.getDeclaredFields();
                    BADGE_FIELD_CACHE.put(c, fields);
                }
                for (java.lang.reflect.Field f : fields) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    String n = f.getName();
                    String low = n.toLowerCase(java.util.Locale.ROOT);
                    try {
                        f.setAccessible(true);
                        Object val = f.get(v);
                        if (val instanceof CharSequence) {
                            String str = val.toString().trim();
                            if (str.length() > 0 && str.length() <= 16) {
                                dump.append(" ").append(n).append("=\"").append(str).append("\"");
                                int num = badgeParseCount(str, label);
                                if (num > 0) {
                                    rd[0] = dump.toString();
                                    return num;
                                }
                            }
                        } else if (val instanceof Number
                                && (low.contains("count") || low.contains("num")
                                || low.contains("badge") || low.contains("unread")
                                || low.equals("mtext") || low.contains("value"))) {
                            int num = ((Number) val).intValue();
                            dump.append(" ").append(n).append("=").append(num);
                            if (num > 0 && num <= 999 && intFound == 0) {
                                intFound = Math.min(num, 100);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (intFound > 0) {
            rd[0] = dump.toString();
            return intFound;
        }
        try {
            for (java.lang.reflect.Method m : v.getClass().getMethods()) {
                if (m.getParameterTypes().length != 0) continue;
                String n = m.getName().toLowerCase(java.util.Locale.ROOT);
                if (!(n.contains("text") || n.contains("count") || n.contains("num")
                        || n.contains("badge") || n.contains("unread"))) continue;
                if (n.equals("gettextsize") || n.contains("color")) continue;
                try {
                    Object val = m.invoke(v);
                    if (val instanceof CharSequence) {
                        int num = badgeParseCount(val.toString().trim(), label);
                        if (num > 0) {
                            rd[0] = dump + " " + m.getName() + "=\"" + val + "\"";
                            return num;
                        }
                    } else if (val instanceof Number) {
                        int num = ((Number) val).intValue();
                        if (num > 0 && num <= 999) {
                            rd[0] = dump + " " + m.getName() + "=" + num;
                            return Math.min(num, 100);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        rd[0] = dump.length() > 0 ? " 字段:" + dump : " 字段:无文字计数字段";
        return 0;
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

/** 落点门（2026-12-19 用户清单）：QQ 四格全接：消息/频道/联系人/动态。没念到的格一律不接。 */
    private static boolean badgeIsMessageTab(String label) {
        if (label == null) return false;
        String s = label.trim();
        return s.contains("消息") || s.contains("频道")
                || s.contains("联系人") || s.contains("动态");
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

    // ------------------------------------------------------------ 角标信号（0.2.94）

    /** 0.2.94：宿主改角标（setText / setVisibility）时当帧触发一次 refreshTabs，不等下一轮轮询。 */
    private static volatile boolean badgeSignalPending = false;
    private static long badgeSignalAt = 0L;

    private static final Runnable BADGE_SIGNAL_RUN = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();
            long wait = 60L - (now - badgeSignalAt);
            if (wait > 0) {
                MAIN.postDelayed(this, wait);
                return;
            }
            badgeSignalAt = now;
            badgeSignalPending = false;
            ArrayList<Activity> acts;
            synchronized (ALL) { acts = new ArrayList<Activity>(ALL.keySet()); }
            for (int i = 0; i < acts.size(); i++) {
                Activity a = acts.get(i);
                Holder h;
                synchronized (ALL) { h = ALL.get(a); }
                if (h == null || !h.live || h.bar == null) continue;
                try {
                    refreshTabs(a, h);
                } catch (Throwable ignored) {
                }
            }
        }
    };

    /** 由 QqBadgeSignal 的宿主写入钩子回调（主线程）。只认底栏格子子树里的改动。 */
    static void onNativeBadgeChanged(View v) {
        if (v == null) return;
        try {
            boolean hit = false;
            synchronized (ALL) {
                for (java.util.Map.Entry<Activity, Holder> e : ALL.entrySet()) {
                    Holder h = e.getValue();
                    if (h == null || !h.live || h.bar == null) continue;
                    if (inTabsTree(h, v)) { hit = true; break; }
                }
            }
            if (!hit) return;
            if (badgeSignalPending) return;
            badgeSignalPending = true;
            MAIN.post(BADGE_SIGNAL_RUN);
        } catch (Throwable ignored) {
        }
    }

    private static boolean inTabsTree(Holder h, View v) {
        View p = v;
        for (int i = 0; p != null && i < 16; i++) {
            for (int k = 0, n = h.tabs.size(); k < n; k++) {
                if (h.tabs.get(k) == p) return true;
            }
            if (p == h.bar) return false;
            ViewParent par = p.getParent();
            p = par instanceof View ? (View) par : null;
        }
        return false;
    }

    private static void refreshTabs(Activity act, Holder h) {
        DockLayer iso = h.layer;
        if (iso == null) return;
        boolean perfSettlingR = SystemClock.uptimeMillis() < h.perfSettleUntil;
        try {
            boolean real = h.tabs.size() >= 3;
            int count = real ? h.tabs.size() : FALLBACK_LABELS.length;
            String[] labels = new String[count];
            String[] names = new String[count];
            int sig = real ? 0 : 1;
            int selected = -1;
            for (int i = 0; i < count && real; i++) {
                View tab = h.tabs.get(i);
                names[i] = labelOf(tab, i);
                labels[i] = names[i];
                sig = sig * 31 + System.identityHashCode(tab)
                        + (names[i] == null ? 0 : names[i].hashCode());
                if (selected < 0 && isSelected(tab)) selected = i;
            }
            if (selected < 0) selected = currentTab(h.bar);

            // 格子没换人就不重画位图；换了（首次 / 页面重建 / tab 增减）才重画。
            if (!real) {
                for (int i = 0; i < count; i++) labels[i] = FALLBACK_LABELS[i];
            }
            long nowMs = SystemClock.uptimeMillis();
            if (selected >= 0 && selected != h.iconSelIndex) {
                h.iconSelIndex = selected;
                h.iconRefreshUntil = nowMs + 2500L;
                h.iconSettleUntil = nowMs + 700L;
            }
            boolean sigChanged = sig != h.tabsSig;
            boolean missingLine = false;
            for (int i = 0; h.icons != null && i < h.icons.length; i++) {
                if (h.icons[i] == null) {
                    missingLine = true;
                    break;
                }
            }
            boolean missingFill = real && selected >= 0
                    && (h.iconFills == null || h.iconFills.length != count
                        || h.iconFills[selected] == null);
            // 刚切过 tab（宿主换上另一套图标）每轮重取；另外每 5 秒兜底重取一次，
            // 跟上深浅色切换 / 宿主自己换图标。
            boolean periodic = nowMs - h.iconLastAt > 5000L;
            // 性能优化：切格后 iconRefreshUntil 窗口内原每拍重建图标，
            // 沉降期已有图标就延后，沉降后一轮补齐两态。
            boolean needIcons = h.icons == null || h.icons.length != count || sigChanged
                    || missingLine || missingFill
                    || nowMs < h.iconRefreshUntil || periodic;
            if (needIcons && perfSettlingR && h.icons != null
                    && h.icons.length == count && !missingLine) needIcons = false;
            if (needIcons) {
                h.iconLastAt = nowMs;
                // 一格两套（未点击线性 / 点击实心），全部自绘。
                // 形状按 QQ 原生那四颗（气泡 / 通讯录 / 星 / 单人）画，不再从底栏截图。
                Bitmap[] lines = new Bitmap[count];
                Bitmap[] fills = new Bitmap[count];
                boolean[] keeps = new boolean[count];
                float density = act.getResources().getDisplayMetrics().density;
                String pkg = act.getPackageName();
                int haveLine = 0, haveFill = 0;
                for (int i = 0; i < count; i++) {
                    String nm = (names != null && i < names.length) ? names[i] : null;
                    if (nm == null || nm.length() == 0) nm = FALLBACK_LABELS[i];
                    // 形状取自 QQ 自己的图标资源（官方包那套原生图），颜色由渲染层涂。
                    View cell = h.tabs != null && i < h.tabs.size() ? h.tabs.get(i) : null;
                    QqIconPick.put(pkg, nm, i, count, density, cell, i == selected, null,
                            lines, fills, keeps, null);
                    if (lines[i] != null) haveLine++;
                    if (fills[i] != null) haveFill++;
                }
                h.icons = lines;
                h.iconFills = fills;
                h.iconKeep = keeps;
                h.tabsSig = sig;
                if (h.iconLoggedSig != sig) {
                    h.iconLoggedSig = sig;
                    Glass.log("QQ:图标 " + count + " 格（线性 " + haveLine
                            + " · 实心 " + haveFill + "）");
                }
            }
            // 没变就不推给渲染层（每 200ms 无脑推一次会让 Compose 每 200ms 重组一次）。
            int pushSig = 17;
            for (int i = 0; i < count; i++) pushSig = pushSig * 31 + labels[i].hashCode();
            pushSig = pushSig * 31 + Math.max(0, selected);
            pushSig = pushSig * 31 + System.identityHashCode(h.icons);
            // 玻璃层重建过（换节点 / 重挂）也要重推一次，否则新层上是空的。
            pushSig = pushSig * 31 + System.identityHashCode(h.layer);
            if (pushSig != h.tabsPushSig) {
                h.tabsPushSig = pushSig;
                iso.setTabs(labels, h.icons, Math.max(0, selected));
            }
            // 只动态格（最后一格）：选中胶囊灰压掉图标原色。0.03
            // 真机还是灰（0.2.61）——灰主要来自胶囊采样层容器色
            // 叠加，表面色降到 0 并由渲染层按比例撤采样层容器色，
            // 透出蓝色原图；其它格恢复默认 0.1。
            float capsuleAlpha = selected == 3 ? 0f : 0.1f;
            iso.setCapsuleSurfaceAlpha(capsuleAlpha);
            if (capsuleAlpha != h.lastCapsuleAlpha) {
                h.lastCapsuleAlpha = capsuleAlpha;
                Glass.log("QQ:胶囊alpha tab=" + selected
                        + " alpha=" + capsuleAlpha);
            }
            // 角标：逐格扫原生格（消息格数字/红点等），变了才重传。
            int[] badges = new int[count];
            String[] badgeTexts = new String[count];
            android.graphics.Bitmap[] badgeImages = new android.graphics.Bitmap[count];
            int badgeSig = 17;
            for (int i = 0; i < count; i++) {
                if (perfSettlingR && h.perfBadgeCache != null
                        && h.perfBadgeCache.length == count) {
                    badges[i] = h.perfBadgeCache[i];
                    badgeTexts[i] = h.perfBadgeTextCache == null ? null : h.perfBadgeTextCache[i];
                    badgeImages[i] = h.perfBadgeImageCache == null ? null : h.perfBadgeImageCache[i];
                } else {
                    badges[i] = real && i < h.tabs.size() ? badgeOf(h.tabs.get(i), labels[i], badgeTexts, badgeImages, i) : 0;
                }
                badgeSig = badgeSig * 31 + badges[i];
                badgeSig = badgeSig * 31 + (badgeTexts[i] == null ? 0 : badgeTexts[i].hashCode());
                badgeSig = badgeSig * 31 + System.identityHashCode(badgeImages[i]);
            }
            if (!perfSettlingR) {
                h.perfBadgeCache = badges.clone();
                h.perfBadgeTextCache = badgeTexts.clone();
                h.perfBadgeImageCache = badgeImages.clone();
            }
            badgeSig = badgeSig * 31 + System.identityHashCode(h.layer);
            if (badgeSig != h.badgeSig) {
                h.badgeSig = badgeSig;
                iso.setBadges(badges);
                iso.setBadgeTexts(badgeTexts);
                iso.setBadgeImages(badgeImages);
                com.hoverbar.app.Evidence.ok("角标", 0L, "hook:badge",
                        "Dock " + java.util.Arrays.toString(badges));
            }
            int fillSig = System.identityHashCode(h.iconFills) * 31
                    + System.identityHashCode(h.iconKeep)
                    + System.identityHashCode(h.layer);
            if (fillSig != h.fillPushSig && h.iconFills != null && h.iconKeep != null) {
                h.fillPushSig = fillSig;
                iso.setTabFills(h.iconFills, h.iconKeep);
            }
        } catch (Throwable t) {
            Glass.warnOnce("qq-tabs", "QQ:同步导航状态失败 " + t);
        }
    }

    /** 调 QQTabLayout 自己的切页方法（公开 API，走它完整的选择流程）。 */
    private static void setCurrentTab(ViewGroup bar, int index) {
        try {
            Method m = bar.getClass().getMethod("setCurrentTab", int.class);
            m.invoke(bar, index);
        } catch (Throwable t) {
            Glass.warnOnce("qq-settab", "QQ:切页兜底失败 " + t);
        }
    }

    /**
     * 本页 tab 号：联系人页有 {@link QqNativePages} 的精确信号时以它为准，
     * 其余页仍按原生 tab 选中态（{@link #currentTab}）。
     * 精确信号就是为了治「猜错 tab → 联系人页当成别的格延高 → 整页上移」。
     */
    private static int tabOf(Holder h) {
        try {
            if (QqNativePages.contactsForeground()) return 2;
        } catch (Throwable ignored) {
        }
        return currentTab(h == null ? null : h.bar);
    }

    /** 滚动容器（RecyclerView / ListView / ScrollView 系）。裁剪放开只认这几层。 */
    private static boolean isScrollContainer(View v) {
        if (v == null) return false;
        try {
            String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            return cn.contains("recyclerview") || cn.contains("listview")
                    || cn.contains("gridview") || cn.contains("scrollview")
                    || cn.contains("nestedscroll") || cn.contains("adapterview");
        } catch (Throwable t) {
            return false;
        }
    }

    private static int currentTab(ViewGroup bar) {
        try {
            Method m = bar.getClass().getMethod("getCurrentTab");
            Object v = m.invoke(bar);
            if (v instanceof Integer) return (Integer) v;
        } catch (Throwable ignored) {
        }
        // 反射不到 getCurrentTab 时恒返回 0，切 tab 永远测不到、
        // scheduleBandSweeps 不触发、diagNav 全打 tab=0（2026-12-19
        // 日志实证）。兜底按选中子格下标认。
        try {
            if (bar != null) {
                int idx = 0;
                for (int i = 0; i < bar.getChildCount(); i++) {
                    View c = bar.getChildAt(i);
                    if (c == null || c.getVisibility() != View.VISIBLE) continue;
                    if (isSelected(c)) return idx;
                    idx++;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static String labelOf(View v, int index) {
        if (v == null) return fallbackLabel(index);
        CharSequence cd = v.getContentDescription();
        if (!TextUtils.isEmpty(cd)) return cd.toString();
        String t = textOf(v);
        if (!TextUtils.isEmpty(t)) return t;
        return fallbackLabel(index);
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
        return index >= 0 && index < FALLBACK_LABELS.length ? FALLBACK_LABELS[index] : "";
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

    /** 位图里有没有像素（全透明 = 没画东西）。 */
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

    /** 从这一格里找原生图标 drawable（ImageView 的 src / TextView 的 compound drawable）。 */
    private static android.graphics.drawable.Drawable drawableOf(View v) {
        if (v == null) return null;
        try {
            if (v instanceof android.widget.ImageView) {
                android.graphics.drawable.Drawable d =
                        ((android.widget.ImageView) v).getDrawable();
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
                    android.graphics.drawable.Drawable d = drawableOf(g.getChildAt(i));
                    if (d != null) return d;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 格子里没有 ImageView 时，按几何找「像图标」的那一块（不碰文字、比格子小、偏上）。 */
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
                    if (w > 0 && h > 0 && w <= cw * 0.85f && h <= ch * 0.75f) {
                        float ratio = (float) w / (float) h;
                        if (ratio > 0.55f && ratio < 1.8f) {
                            int[] vl = new int[2];
                            v.getLocationInWindow(vl);
                            float top = (vl[1] - cl[1]) / (float) ch;
                            float score = (1f - Math.abs(ratio - 1f)) * 0.6f
                                    + (1f - Math.min(1f, Math.max(0f, top))) * 0.4f;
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

    private static void pushBackdrop(Holder h) {
        DockLayer iso = h.layer;
        QqBackdrop backdrop = h.backdrop;
        if (iso == null || backdrop == null) return;
        try {
            Bitmap sampled = backdrop.bitmap();
            if (sampled == null || sampled.isRecycled() || backdrop.looksBlack()) {
                iso.clearBackdrop();
                return;
            }
            iso.setBackdrop(sampled);
        } catch (Throwable t) {
            Glass.warnOnce("qq-backdrop", "QQ:玻璃背景采样失败 " + t);
        }
    }

    private static void tapRatio(View bar, int index, int count) {
        try {
            // 注意：dispatchTouchEvent 要的是「相对这个 View」的坐标，不是窗口坐标。
            float x = bar.getWidth() * (index + 0.5f) / Math.max(1, count);
            float y = bar.getHeight() * 0.5f;
            long now = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent down = android.view.MotionEvent.obtain(
                    now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            android.view.MotionEvent up = android.view.MotionEvent.obtain(
                    now, now + 40, android.view.MotionEvent.ACTION_UP, x, y, 0);
            bar.dispatchTouchEvent(down);
            bar.dispatchTouchEvent(up);
            down.recycle();
            up.recycle();
        } catch (Throwable ignored) {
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
