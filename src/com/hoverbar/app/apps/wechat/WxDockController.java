package com.hoverbar.app.apps.wechat;
import com.hoverbar.app.Reload;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.text.TextUtils;
import android.view.ViewParent;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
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
 * 把微信底部那条原生导航栏换成悬浮液态玻璃 Dock。
 *
 * 与 dydock 的关系：玻璃渲染（Compose + Miuix、折射 / 色散 / 高光 / 弹簧）
 * 和几何参数完全沿用 dydock，这边只重写"宿主适配层"——找微信底栏、量位置、
 * 让原生底栏让位、把点击转发回原生导航项。
 *
 * 三条硬约束：
 *   1. **不动微信的交互逻辑**：点击一律模拟真实触摸给原生底栏，模块不接管切换；
 *      原生底栏只把 alpha 归零（SelfMask 登记原值），绝不 setVisibility(GONE)，
 *      否则会触发微信重新布局、底栏位置和状态都会跟着变。
 *   2. **先确认玻璃画出来了，再藏原生底栏**：反过来做，中途任何一步失败就是
 *      "原生没了、玻璃也没上来"，用户看到整条底栏消失。另外带一个看门狗兜底。
 *   3. **位置量一次就钉住**：只在窗口尺寸变化（转屏 / 分屏）时重量，
 *      不跟着微信底栏每帧漂。
 */
public final class WxDockController {

    /** 彻底停用 Dock：不再安装、不再藏原生底栏，保证聊天页永远不被盖住。 */
    public static final boolean DISABLED = false;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /**
     * 低频兜底轮询间隔：发现/显隐/几何的主通道是框架信号（setContentView、
     * decor layout、底栏 attach、Fragment 事务等，见 onFrameworkSignal，
     * 合并后即时 tick）；poll 只兜信号全漏的情况，所以从 200ms 降到
     * 400ms。按「轮」计的去抖（SUB_HITS、warmStreak）语义随之校准：
     * 信号 tick 有 100ms 最小间隔，连续两轮至少跨 100ms，poll 兜底时
     * 两轮跨 400ms——软判据最慢 800ms 生效，强判据（聊天/换页/大弹层）
     * 走信号当帧收，不受影响。
     */
    private static final long POLL_MS = 200L;
    /** 信号脉冲窗口（0.2.101）：信号/触摸/页面变化到达才开窗，窗口内跑兜底拍，窗口外停表。 */
    private static final long PULSE_MS = 2000L;
    private static final WeakHashMap<Activity, Long> PULSE_UNTIL =
            new WeakHashMap<Activity, Long>();
    private static void pulse(Activity a) {
        if (a == null) return;
        synchronized (PULSE_UNTIL) { PULSE_UNTIL.put(a, SystemClock.uptimeMillis() + PULSE_MS); }
    }
    private static boolean pulseAlive(Activity a) {
        if (a == null) return false;
        synchronized (PULSE_UNTIL) {
            Long t = PULSE_UNTIL.get(a);
            return t != null && SystemClock.uptimeMillis() < t;
        }
    }
    /** 信号 tick 的最小间隔：布局回调连发时合并成一轮，防全扫刷屏。 */
    private static final long SIGNAL_TICK_MIN_MS = 16L;
    /** 找底栏的重试：微信首屏要等布局，最多重试这么多次。 */
    private static final int MAX_TRIES = 60;
    private static final long RETRY_MS = 350L;
    /** 玻璃多久没画出来就认为失败，把原生底栏还回去。 */
    private static final long WATCHDOG_MS = 9000L;
    /** 显示 / 隐藏的过渡，和 dydock 一致：150ms / 110ms。 */
    private static final long IN_MS = 150L;
    private static final long OUT_MS = 110L;
    /** 这么短时间内又该显示，就算「返回」：瞬间显示，不放淡入动画，免得看着闪。 */
    private static final long RETURN_GRACE_MS = 3000L;

    private static final WeakHashMap<Activity, Boolean> KNOWN =
            new WeakHashMap<Activity, Boolean>();
    private static final WeakHashMap<Activity, DockLayer> OVERLAYS =
            new WeakHashMap<Activity, DockLayer>();
    private static final WeakHashMap<Activity, WechatBackdrop> BACKDROPS =
            new WeakHashMap<Activity, WechatBackdrop>();
    private static final WeakHashMap<Activity, ViewGroup> BARS =
            new WeakHashMap<Activity, ViewGroup>();
    /** 压在原生底栏那一条上的透明挡板：原生透明了但还吃点击，不拦就会出现"点了个寂寞"。 */
    private static final WeakHashMap<Activity, View> SHIELDS =
            new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, Boolean> FORCE_FALLBACK =
            new WeakHashMap<Activity, Boolean>();
    private static final WeakHashMap<Activity, android.view.ViewTreeObserver.OnGlobalLayoutListener> CHAT_WATCHERS =
            new WeakHashMap<Activity, android.view.ViewTreeObserver.OnGlobalLayoutListener>();
    private static final WeakHashMap<Activity, Long> CHAT_WATCH_AT =
            new WeakHashMap<Activity, Long>();
    /** Dock 是因为进聊天/群聊被收的：返回时走当帧摆回快路，不等 200ms 轮询。 */
    private static final WeakHashMap<Activity, Boolean> CHAT_HIDDEN =
            new WeakHashMap<Activity, Boolean>();
    /** 聊天退场信号时刻与诊断节流：返回慢时日志能说清卡在哪道闸、卡了多久。 */
    private static final WeakHashMap<Activity, Long> CHAT_LEAVE_AT =
            new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, Long> RETURN_DIAG_AT =
            new WeakHashMap<Activity, Long>();
    /** 返回确认全扫的节流：退场期间布局回调很密，全扫最多约两帧一次。 */
    private static final WeakHashMap<Activity, Long> CHAT_SHOW_CHECK_AT =
            new WeakHashMap<Activity, Long>();
    /** 从聊天返回首页的短暂快速模式：只影响显示动画。 */
    private static final WeakHashMap<Activity, Boolean> QUICK_RETURN =
            new WeakHashMap<Activity, Boolean>();
    /** 刚回到首页的时间：这一小段时间里判据放宽，回来立刻把玻璃摆出来，不等布局。 */
    private static final WeakHashMap<Activity, Long> RETURN_AT = new WeakHashMap<Activity, Long>();
    /** 最近一次收起的时间：短时间返回的，直接瞬间显示，不再放淡入动画。 */
    private static final WeakHashMap<Activity, Long> HIDDEN_AT =
            new WeakHashMap<Activity, Long>();
    /**
     * 收起之后的静默期：这段时间里轮询不许把玻璃又摆出来。
     *
     * 频繁进出聊天页时，上一轮"返回首页"的判据会在转场中间把 Dock 摆一下，
     * 下一轮"进聊天"又把它收掉 —— 用户看到的就是那一下闪。收起之后先静默 400~600ms，
     * 让转场走完再决定，最多只会晚半拍出现，不会再闪。
     */
    private static final WeakHashMap<Activity, Long> SHOW_LOCK =
            new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, List<View>> ITEMS =
            new WeakHashMap<Activity, List<View>>();
    private static final WeakHashMap<Activity, Rect> BANDS =
            new WeakHashMap<Activity, Rect>();
    private static final WeakHashMap<Activity, Runnable> POLLERS =
            new WeakHashMap<Activity, Runnable>();
    private static final WeakHashMap<Activity, Boolean> LIVE =
            new WeakHashMap<Activity, Boolean>();
    /** 每次绘制前把原生底栏按回透明的钩子（微信自己会刷回来，200ms 轮询之间有缝）。 */
    private static final WeakHashMap<Activity, android.view.ViewTreeObserver.OnPreDrawListener> GUARDS =
            new WeakHashMap<Activity, android.view.ViewTreeObserver.OnPreDrawListener>();
    private static final WeakHashMap<Activity, View> GUARD_DECOR =
            new WeakHashMap<Activity, View>();
    /** 正在等待执行的安装重试：信号来了直接提前跑，不再叠新的重试链。 */
    private static final WeakHashMap<Activity, Runnable> ATTEMPT_PENDING =
            new WeakHashMap<Activity, Runnable>();
    /** 上次信号 tick / 信号分类的时间：合并连发信号。 */
    private static final WeakHashMap<Activity, Long> SIGNAL_TICK_AT =
            new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, Boolean> SIGNAL_TICK_PENDING =
            new WeakHashMap<Activity, Boolean>();
    /** decor 布局/attach 监听（装上之前就挂，发现底栏靠它，不靠轮询）。 */
    private static final WeakHashMap<View, Object[]> DECOR_WATCHERS =
            new WeakHashMap<View, Object[]>();
    private static final WeakHashMap<View, int[]> DECOR_SIZES =
            new WeakHashMap<View, int[]>();
    /** 已经挂过 attach/detach 监听的底栏节点。 */
    private static final WeakHashMap<View, Boolean> BAR_ATTACH_WATCHED =
            new WeakHashMap<View, Boolean>();

    /**
     * 当前真正在前台的那个页面。
     *
     * 只靠「原生底栏还在不在」判断显隐是不够的：微信把底栏留在自己的窗口里，
     * 聊天页、添加朋友页压上来之后，挂在首页 decor 上的玻璃层在部分机型/转场方式下
     * 依然会被画出来（用户看到的就是「进了聊天页 Dock 还在」）。
     * 所以在系统生命周期里记一份「谁在最上面」，不是首页就一律收起来。
     */
    private static volatile Activity TOP;
    /** 最后一个 resume 的页面不是首页：在它退出前，轮询不允许把 Dock 再显示出来。 */
    private static volatile boolean NON_HOST;
    /** 已经进入聊天/二级页：标题滚出屏幕后仍要保持收起，直到重新看到主 tab 标题。 */
    private static volatile boolean SUB_PAGE;
    /** 软判据（SUB_PAGE）连续成立的轮数：判错一帧不许把 Dock 打掉。 */
    private static volatile int SUB_HITS;
    /** 非首页期间持续把微信原生底栏压成透明，防止微信重建节点后重新露出来。 */
    private static Runnable SUPPRESS_GUARD;
    /** 首页 watchdog：微信从资料页/二级页回来时不一定走 Activity.onResume，
     *  这里定期检查首页是否该有 Dock，没有就补装。 */
    private static Runnable HOST_WATCH;

    /**
     * 系统自己记的「当前前台是哪个页面」。
     *
     * 上一版只靠我们自己记的 TOP 判断，而 TOP 依赖生命周期回调 / onResume 钩子 ——
     * 微信一旦在哪条路上没调 super，或者回调比转场晚一拍，聊天页、添加朋友页压上来时
     * Dock 就还挂在首页上不动。这里直接读 ActivityThread 里的 mResumedActivity，
     * 它由系统在转场时写入，跟微信怎么写自己的生命周期完全无关。
     */
    private static volatile java.lang.reflect.Field RESUMED_FIELD;

    /** 读不到（字段改名 / 隐藏 API 限制）时返回 null，由调用方退回 TOP 判断。 */
    public static Activity resumedActivity() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread == null) return null;
            java.lang.reflect.Field f = RESUMED_FIELD;
            if (f == null) {
                java.lang.reflect.Field found = null;
                Class<?> c = at;
                while (c != null && found == null) {
                    try {
                        found = c.getDeclaredField("mResumedActivity");
                    } catch (NoSuchFieldException ignored) {
                        c = c.getSuperclass();
                    }
                }
                if (found == null) return null;
                found.setAccessible(true);
                RESUMED_FIELD = f = found;
            }
            Object value = f.get(thread);
            return value instanceof Activity ? (Activity) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 最近一次 resume 的时间：用来给「刚进页面、焦点还没给过来」留一点宽限。 */
    private static final WeakHashMap<Activity, Long> RESUMED_AT = new WeakHashMap<Activity, Long>();
    /** 首页上叠了通用大弹层时 Dock 先收起来；右上角「＋」菜单不在此列。 */
    private static final WeakHashMap<Activity, Boolean> COVERED = new WeakHashMap<Activity, Boolean>();
    /** 首页窗口当前有没有焦点。失焦基本等于「被别的页面/弹窗盖住了」。 */
    private static final WeakHashMap<Activity, Boolean> FOCUSED = new WeakHashMap<Activity, Boolean>();

    private WxDockController() {
    }

    // ------------------------------------------------------------ 页面生命周期

    /** 微信首页（LauncherUI）才会挂 Dock。 */
    public static boolean isHost(Activity act) {
        if (act == null) return false;
        try {
            String name = act.getClass().getName();
            if (name.endsWith("LauncherUI")) return true;
            // 文章/阅读页绝不当首页：不扫它的树找底栏（ReaderAppUI
            // onCreate 里 setContentView 信号会走到这里，扫树+挂监听
            // 都不许碰非首页布局，2026-12-19 ReaderAppUI 崩溃后收窄）。
            if (isArticlePage(act)) return false;
            // 聊天页 / 添加朋友页就算窗口里刚好还留着底栏节点，也绝不能当首页。
            if (isBlockedPage(act)) return false;
            // 类名对不上也不能直接放弃：这条窗口里真有微信那条底栏，就是首页。
            return com.hoverbar.app.apps.wechat.WxTabBar.hasTabBar(act);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 明确不该显示 Dock 的页面：聊天、聊天室、添加朋友 / 更多。 */
    public static boolean isBlockedPage(Activity act) {
        if (act == null) return false;
        try {
            String name = act.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            return name.contains("chatting")
                    || name.contains("chatroom")
                    || name.contains("findmorefriends")
                    || name.contains("addmorefriends")
                    || name.contains("addfriend")
                    || name.contains("addcontact")
                    || name.contains("selectcontact")
                    || name.contains("moretabui");
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 公众号文章 / WebView 页（BrandServiceTimelineUI、MMWebViewUI 等）。
     * 2026-12-19 0.2.42 日志：子进程已摘干净，仍是主进程在文章页启动
     * 约 7 秒后冷重启、无 Java 崩溃栈。文章页在前台时我们全面安静：
     * 首页轮询不扫树、不泵采样、守卫/看门狗不跑、不给文章页 decor
     * 挂监听，把主进程在 xweb 渲染期间的活动降到零。
     */
    public static boolean isArticlePage(Activity act) {
        if (act == null) return false;
        try {
            String name = act.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            return name.contains("brandservice") || name.contains("webview")
                    || name.contains("readerapp");
        } catch (Throwable t) {
            return false;
        }
    }

    /** 文章页正在前台（且没在退场）：各条后台链都只续排、不干活。 */
    private static boolean articleOnTop() {
        Activity top = TOP;
        return top != null && isArticlePage(top)
                && !top.isFinishing() && !top.isDestroyed();
    }

    /** 立刻收起所有首页上的 Dock，不等轮询。 */
    public static void suppress(boolean value) {
        NON_HOST = value;
        if (value) {
            hideAll();
            startSuppressGuard();
        } else {
            stopSuppressGuard();
        }
    }

    private static void startSuppressGuard() {
        stopSuppressGuard();
        Runnable guard = new Runnable() {
            @Override
            public void run() {
                if (!NON_HOST) return;
                if (articleOnTop()) { MAIN.postDelayed(this, 600L); return; }
                java.util.List<Activity> hosts;
                synchronized (KNOWN) { hosts = new ArrayList<Activity>(KNOWN.keySet()); }
                for (Activity a : hosts) {
                    try {
                        if (a == null || a.isFinishing() || a.isDestroyed()) continue;
                        View decor = safeDecor(a);
                        if (decor == null) continue;
                        ViewGroup bar = com.hoverbar.app.apps.wechat.WxTabBar.find(decor, a);
                        if (bar != null) maskBar(bar, a);
                    } catch (Throwable ignored) {
                    }
                }
                MAIN.postDelayed(this, 600L);
            }
        };
        SUPPRESS_GUARD = guard;
        MAIN.postDelayed(guard, 60L);
    }

    private static void stopSuppressGuard() {
        Runnable old = SUPPRESS_GUARD;
        SUPPRESS_GUARD = null;
        if (old != null) MAIN.removeCallbacks(old);
    }

    private static void startHostWatch() {
        if (HOST_WATCH != null) return;
        Runnable watch = new Runnable() {
            @Override
            public void run() {
                try {
                    if (articleOnTop()) { MAIN.postDelayed(this, 600L); return; }
                    java.util.List<Activity> hosts;
                    synchronized (KNOWN) { hosts = new ArrayList<Activity>(KNOWN.keySet()); }
                    for (Activity a : hosts) {
                        if (a == null || a.isFinishing() || a.isDestroyed()) continue;
                        if (!isHost(a)) continue;
                        // decor 窗口不可见（切后台/被整页盖住）只续排：
                        // 不自愈不补装，后台振荡就是看门狗在不可见窗口
                        // 里反复摆回、poll 再收掉（2026-12-19 审计）。
                        View decorWatch = safeDecor(a);
                        if (decorWatch == null || !decorWatch.isAttachedToWindow()
                                || decorWatch.getWindowVisibility() != View.VISIBLE) {
                            continue;
                        }
                        // 别的页面真在前台或 NON_HOST 抑制中：看门狗不许
                        // 越过 poll 判据摆回（旧写法不查这两条）。
                        Activity resumedWatch = resumedActivity();
                        Activity topWatch = resumedWatch != null ? resumedWatch : TOP;
                        if (NON_HOST) continue;
                        if (topWatch != null && topWatch != a
                                && !topWatch.isFinishing() && !topWatch.isDestroyed()) {
                            continue;
                        }
                        boolean hasOverlay;
                        synchronized (OVERLAYS) { hasOverlay = OVERLAYS.containsKey(a); }
                        if (hasOverlay) {
                            // poll 死了也要自愈：首页标题在、Dock 藏着，
                            // 直接摆回（600ms 看门狗兜底）。
                            View d2 = safeDecor(a);
                            long hiddenAt2;
                            synchronized (HIDDEN_AT) {
                                Long v = HIDDEN_AT.get(a);
                                hiddenAt2 = v == null ? 0L : v;
                            }
                            boolean longHidden = hiddenAt2 > 0L
                                    && SystemClock.uptimeMillis() - hiddenAt2 > 900L;
                            if (d2 != null && !isVisibleNow(a)
                                    && (hasMainTitle(d2)
                                            || negativeHomeConfirmed(a, d2, null)
                                            || longHidden)
                                    && !hasChatInput(d2) && !chatProbePresent(d2)
                                    && !hasExplicitNonMainTitle(d2)
                                    && !isAddFriendPage(d2)) {
                                Glass.log("底栏:看门狗自愈摆回 source=host-watch");
                                NON_HOST = false; SUB_PAGE = false; SUB_HITS = 0;
                                // 自愈写 RETURN_AT+宽限锁存防振荡：不写
                                // 下一轮 poll 又 hideNow，看门狗再摆回。
                                latchBackReturn(a);
                                showNowSoft(a);
                            }
                            continue;
                        }
                        View decor = safeDecor(a);
                        if (decor == null) continue;
                        if ((hasMainTitle(decor)
                                        || negativeHomeConfirmed(a, decor, null))
                                && !hasChatInput(decor)
                                && !hasExplicitNonMainTitle(decor)) {
                            NON_HOST = false;
                            SUB_PAGE = false;
                            attempt(a, 0);
                        }
                    }
                } catch (Throwable ignored) {
                }
                MAIN.postDelayed(this, 600L);
            }
        };
        HOST_WATCH = watch;
        MAIN.postDelayed(watch, 600L);
    }

    /** 聊天输入框一出现就立刻收 Dock，不等 200ms 轮询。只认聊天输入框。 */
    private static void watchChatLayout(final Activity act, final View decor) {
        // 钩子全挂上（信号层 5/5）：聊天进出已经有当帧信号（聊天页 Activity 生命周期 /
        // 聊天容器 setVisibility / 原生关聊天方法），这条「每次全局布局扫一遍树找聊天节点」
        // 的探针不再注册。2026-12-23 用户定：换完一层删一层，不许钩子与扫描长期并行。
        // 钩子没全挂上（宿主换版本、类名失效）才回到这条老兜底。
        if (WxNativePages.signalsActive()) return;
        synchronized (CHAT_WATCHERS) {
            if (CHAT_WATCHERS.containsKey(act)) return;
        }
        if (!(decor instanceof ViewGroup)) return;
        final android.view.ViewTreeObserver.OnGlobalLayoutListener listener =
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        try {
                            long now = android.os.SystemClock.uptimeMillis();
                            synchronized (CHAT_WATCH_AT) {
                                Long last = CHAT_WATCH_AT.get(act);
                                if (last != null && now - last < 16L) return;
                                CHAT_WATCH_AT.put(act, now);
                            }
                            // 浅层探针不走 200ms 扫描缓存：缓存里还是进聊天前的快照时，
                            // hasChatInput 会多等一拍（用户说的慢一拍就是这一段）。
                            if (chatProbePresent(decor) || hasChatInput(decor)) {
                                // 探针真见过聊天节点才登记：返回分支靠它区分
                                // 「进聊天转场中节点还没出现」和「真从聊天回来」。
                                synchronized (CHAT_NODE_SEEN) {
                                    CHAT_NODE_SEEN.put(act, Boolean.TRUE);
                                }
                                // 布局探针是兜底信号：走到这里说明事务/生命周期/
                                // addView/底栏让位等早信号都没先收，日志标明来源。
                                onChatFragmentEnter(act, "layout-probe");
                                return;
                            }
                            // 从聊天返回：探针已无聊天节点且 Dock 是被聊天收的，
                            // 当帧摆回，不等 200ms 轮询（轮询相位+扫描缓存叠起来就是慢一拍）。
                            // 前提是探针先真见过聊天节点：点击同帧收起后转场里
                            // 节点还没出现时探针也「无节点」，旧写法这时就摆回、
                            // 下一帧探针命中再收，就是进聊天闪回一下。
                            boolean chatHidden;
                            synchronized (CHAT_HIDDEN) { chatHidden = CHAT_HIDDEN.containsKey(act); }
                            boolean nodeSeen;
                            synchronized (CHAT_NODE_SEEN) {
                                nodeSeen = CHAT_NODE_SEEN.containsKey(act);
                            }
                            if (chatHidden && !nodeSeen) {
                                diagSignalReject(act, "layout-probe-return",
                                        "chat-node-never-seen");
                            } else if (chatHidden && !isVisibleNow(act)
                                    && tryShowAfterChat(act)) {
                                synchronized (CHAT_NODE_SEEN) {
                                    CHAT_NODE_SEEN.remove(act);
                                }
                                return;
                            }
                            // 从聊天返回首页：输入框消失后就立刻补装。
                            // 不再要求 SUB_PAGE 一定为 true，也不再等 200ms 轮询。
                            if (isOnMainTab(act, decor)
                                    && !isKnownSubPage(decor) && !isAddFriendPage(decor)) {
                                SUB_PAGE = false;
                                NON_HOST = false;
                                synchronized (QUICK_RETURN) { QUICK_RETURN.put(act, Boolean.TRUE); }
                                synchronized (OVERLAYS) {
                                    if (!OVERLAYS.containsKey(act)) attempt(act, 0);
                                }
                                // 返回动画期间第一次 attempt 可能还认不到原生底栏，补两次。
                                MAIN.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        synchronized (OVERLAYS) {
                                            if (!OVERLAYS.containsKey(act)
                                                    && !hasChatInput(decor)) attempt(act, 0);
                                        }
                                    }
                                }, 0L);
                                MAIN.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        synchronized (OVERLAYS) {
                                            if (!OVERLAYS.containsKey(act)
                                                    && !hasChatInput(decor)) attempt(act, 0);
                                        }
                                    }
                                }, 60L);
                                MAIN.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        synchronized (QUICK_RETURN) { QUICK_RETURN.remove(act); }
                                    }
                                }, 700L);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                };
        try {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(listener);
            synchronized (CHAT_WATCHERS) { CHAT_WATCHERS.put(act, listener); }
        } catch (Throwable ignored) {
        }
    }

    /** 最近一次聊天进入信号：事务/attach/createView/start/resume 会连发五次，只收一次。 */
    private static final WeakHashMap<Activity, Long> CHAT_ENTER_AT =
            new WeakHashMap<Activity, Long>();
    /** 点击同帧收起时刻：1s 后还没真进页（误点不导航）就自愈摆回。 */
    private static final WeakHashMap<Activity, Long> CLICK_HIDE_AT =
            new WeakHashMap<Activity, Long>();
    /** 返回键/返回箭头同帧摆回时刻：退场动画里聊天节点还在，900ms 内轮询不许再收。 */
    private static final WeakHashMap<Activity, Long> BACK_RETURN_AT =
            new WeakHashMap<Activity, Long>();
    /** 返回宽限时长：宽限期内 poll 不许 hideNow（聊天页真还在前台/大弹层除外）。 */
    private static final long BACK_GRACE_MS = 900L;
    /** 布局探针真见过聊天节点：探针返回分支的前提，没见过不许摆回（防进聊天转场误摆回闪回）。 */
    private static final WeakHashMap<Activity, Boolean> CHAT_NODE_SEEN =
            new WeakHashMap<Activity, Boolean>();
    /** 显隐信号被拒诊断节流：被拒原因进日志，2s 一条不刷屏。 */
    private static final WeakHashMap<Activity, Long> SIGNAL_DIAG_AT =
            new WeakHashMap<Activity, Long>();

    /** 返回宽限锁存：pause 退场/resume/leave/返回信号都写，宽限期内 poll 不许再收。 */
    private static void latchBackReturn(Activity host) {
        if (host == null) return;
        long now = SystemClock.uptimeMillis();
        synchronized (BACK_RETURN_AT) { BACK_RETURN_AT.put(host, now); }
        synchronized (RETURN_AT) { RETURN_AT.put(host, now); }
    }

    private static boolean backGraceActive(Activity act) {
        if (act == null) return false;
        synchronized (BACK_RETURN_AT) {
            Long at = BACK_RETURN_AT.get(act);
            return at != null && SystemClock.uptimeMillis() - at < BACK_GRACE_MS;
        }
    }

    /** 显隐信号被哪道闸拒了：日志里直接说原因（2s 节流），不再靠猜信号到没到。 */
    private static void diagSignalReject(Activity act, String source, String reason) {
        if (act == null) return;
        long now = SystemClock.uptimeMillis();
        synchronized (SIGNAL_DIAG_AT) {
            Long last = SIGNAL_DIAG_AT.get(act);
            if (last != null && now - last < 2000L) return;
            SIGNAL_DIAG_AT.put(act, now);
        }
        Glass.log("底栏:显隐信号被拒 source=" + source + " reason=" + reason
                + " page=" + act.getClass().getSimpleName());
    }

    /**
     * 主标题降级确认首页：主标题恒认不到时（2026-12-19 审计 warm 恒假），
     * 负判据全无（无聊天输入框/聊天节点/添加朋友/明确二级标题/已知二级页）
     * 且原生底栏可见在位，就确认是首页。bar 传 null 时用登记的底栏。
     */
    private static boolean negativeHomeConfirmed(Activity act, View decor, View bar) {
        if (act == null || decor == null) return false;
        View b = bar;
        if (b == null) {
            synchronized (BARS) { b = BARS.get(act); }
        }
        if (b == null || !b.isAttachedToWindow()
                || b.getVisibility() != View.VISIBLE || b.getWidth() <= 0) {
            return false;
        }
        return !hasChatInput(decor) && !isAddFriendPage(decor)
                && !hasExplicitNonMainTitle(decor) && !isKnownSubPage(decor);
    }

    /**
     * 聊天开始进入：当帧收 Dock。信号源已提前到事务构建/perform 生命周期/
     * 聊天节点 addView/原生底栏让位（点击处理里、转场第一帧之前），
     * 布局探针与轮询只兜底。source 进日志，下次慢一拍能直接看是哪条信号
     * 先到、还是早信号全漏只剩探针。
     */
    // ------------------------------------------------------------ 小程序 / 第三方页

    /**
     * 小程序 / 小程序列表在前台。
     *
     * 信号来自 {@link WxNativePages} 的精确钩子（官方 8.0.81 包实证类名
     * {@code com.tencent.mm.plugin.appbrand.ui.AppBrandUI} / {@code AppBrandLauncherUI}）。
     *
     * 这段只做两件事：Dock 整条让开、采样全停。小程序不在微信首页那棵视图树上，
     * 采样继续跑就会把小程序窗口拍进玻璃（用户报的「Dock 采样采到小程序层」），
     * 轮询的首页判据也会在小程序页上乱认（主标题、聊天输入框全是别的页面）。
     */
    private static volatile boolean THIRD_PARTY;

    public static boolean thirdPartyOnTop() {
        return THIRD_PARTY;
    }

    public static void onThirdPartyPageEnter(Activity act, String source) {
        if (THIRD_PARTY) return;
        THIRD_PARTY = true;
        synchronized (THIRD_PARTY_DEPTH) { THIRD_PARTY_DEPTH.put(act, Boolean.TRUE); }
        Glass.log("小程序/第三方页进入：Dock 让开、采样停 source=" + source);
        java.util.List<Activity> acts;
        synchronized (OVERLAYS) {
            acts = new ArrayList<Activity>(OVERLAYS.keySet());
        }
        for (Activity a : acts) {
            try {
                WechatBackdrop bd;
                synchronized (BACKDROPS) { bd = BACKDROPS.get(a); }
                if (bd != null) bd.setActive(false);
                hideNow(a);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void onThirdPartyPageLeave(Activity act, String source) {
        boolean otherOpen;
        synchronized (THIRD_PARTY_DEPTH) {
            THIRD_PARTY_DEPTH.remove(act);
            otherOpen = !THIRD_PARTY_DEPTH.isEmpty();
        }
        if (otherOpen) return;
        if (!THIRD_PARTY) return;
        THIRD_PARTY = false;
        Glass.log("小程序/第三方页离开：恢复首页 source=" + source);
        Activity host = resolveHost(act);
        if (host == null) return;
        NON_HOST = false;
        stopSuppressGuard();
        onHostResume(host);
    }

    private static final WeakHashMap<Activity, Boolean> THIRD_PARTY_DEPTH =
            new WeakHashMap<Activity, Boolean>();

    public static void onChatFragmentEnter(Activity act) {
        onChatFragmentEnter(act, "fragment");
    }

    public static void onChatFragmentEnter(Activity act, String source) {
      long enterT0 = SystemClock.uptimeMillis();
      try {
        Activity host = resolveHost(act);
        boolean wasVisible = host != null && isVisibleNow(host);
        if (host != null) {
            long now = SystemClock.uptimeMillis();
            synchronized (CHAT_ENTER_AT) {
                Long last = CHAT_ENTER_AT.get(host);
                boolean already;
                synchronized (CHAT_HIDDEN) { already = CHAT_HIDDEN.containsKey(host); }
                boolean leavePending;
                synchronized (CHAT_LEAVE_AT) {
                    leavePending = CHAT_LEAVE_AT.containsKey(host);
                }
                // 已收且 Dock 没露着的重复信号直接吞掉（布局探针在聊天内
                // 每 32ms 都会命中，不能刷日志/重启守卫）；刚退场过又回来
                // （leavePending）或 Dock 又露出来了则照常再收，快速进出不漏。
                if (already && !wasVisible && !leavePending) return;
                CHAT_ENTER_AT.put(host, now);
            }
        }
        if (host != null && (source.startsWith("native:")
                || source.startsWith("container:"))) {
            // 钩子在发信号了：首页上那条每 16ms 扫树的布局探针当场撤掉，
            // 不留「钩子报一次、探针再扫一遍」的并行（2026-12-23 用户定）。
            stopChatLayout(host);
        }
        if (host != null) {
            synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.put(host, Boolean.TRUE); }
            synchronized (CHAT_LEAVE_AT) { CHAT_LEAVE_AT.remove(host); }
            // 真进页了：点击误收自愈作废，别在聊天里把 Dock 摆回来。
            synchronized (CLICK_HIDE_AT) { CLICK_HIDE_AT.remove(host); }
            View decor = safeDecor(host);
            if (decor != null) invalidateScan(decor);
        }
        SUB_PAGE = true;
        suppress(true);
        Glass.log("底栏:聊天进入，当帧收起 source=" + source + " wasVisible=" + wasVisible
                + " hideCost=" + (SystemClock.uptimeMillis() - enterT0) + "ms");
        com.hoverbar.app.Evidence.ok("显隐", SystemClock.uptimeMillis() - enterT0, "hook:" + source,
                act.getClass().getName());
      } catch (Throwable t) {
        Glass.warnOnce("wx-chat-enter", "聊天进入信号处理失败 source=" + source + ": " + t);
      }
    }

    /** 原生底栏被宿主藏起（进聊天/二级页让位）：与原生同帧收 Dock。 */
    public static void onNativeBarHidden(Activity act) {
        Activity host = resolveHost(act);
        if (host == null) return;
        if (!isVisibleNow(host)) {
            // Dock 本来就不可见也要登记 CHAT_HIDDEN：旧写法直接返回，
            // 返回时 tryShowAfterChat/探针返回分支都因没登记走不通，
            // 只剩轮询自愈（2026-12-19 审计进聊天信号覆盖窄）。
            boolean already;
            synchronized (CHAT_HIDDEN) {
                already = CHAT_HIDDEN.containsKey(host);
                CHAT_HIDDEN.put(host, Boolean.TRUE);
            }
            if (!already) {
                synchronized (CHAT_NODE_SEEN) { CHAT_NODE_SEEN.remove(host); }
                Glass.log("底栏:原生底栏让位，Dock 已不可见只登记 source=native-bar-gone");
            }
            return;
        }
        onChatFragmentEnter(host, "native-bar-gone");
    }

    /** 原生底栏被宿主摆回（返回首页）：立刻走返回确认，不等轮询相位。 */
    public static void onNativeBarShown(Activity act) {
        Activity host = resolveHost(act);
        if (host == null) return;
        boolean chatHidden;
        synchronized (CHAT_HIDDEN) { chatHidden = CHAT_HIDDEN.containsKey(host); }
        if (chatHidden && !isVisibleNow(host)) {
            // 原生底栏被宿主摆回 = 首页已回来硬证据：先显隐后验证，
            // 当帧用上一帧玻璃摆回，不等 tryShow 全扫确认（全扫+节流
            // 叠加就是返回慢一拍）。摆错了下一轮 poll 会收回去。
            long t0 = SystemClock.uptimeMillis();
            View decor = safeDecor(host);
            if (decor != null && !isAddFriendPage(decor) && showNowSoft(host)) {
                synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(host); }
                long leaveAt;
                synchronized (CHAT_LEAVE_AT) {
                    Long v = CHAT_LEAVE_AT.remove(host);
                    leaveAt = v == null ? 0L : v;
                }
                NON_HOST = false; stopSuppressGuard(); SUB_PAGE = false; SUB_HITS = 0;
                latchBackReturn(host);
                Glass.log("底栏:原生底栏摆回，Dock 同帧摆回 source=native-bar-shown"
                        + " showCost=" + (SystemClock.uptimeMillis() - t0) + "ms"
                        + " elapsed=" + (leaveAt > 0L ? (t0 - leaveAt) + "ms" : "unknown"));
                signalTick(host, true);
                return;
            }
            if (tryShowAfterChat(host)) return;
            // 底栏已回但聊天节点还没摘干净：补两档短检查接住摘除时刻。
            final Activity h = host;
            for (long delay : new long[]{16L, 32L, 60L, 160L}) {
                MAIN.postDelayed(new Runnable() {
                    @Override public void run() {
                        try { tryShowAfterChat(h); } catch (Throwable ignored) {}
                    }
                }, delay);
            }
            return;
        }
        signalTick(host, true);
    }

    /**
     * 点击分发同帧显隐（用户 2026-12-19 讲清的时序）：没问题的页面是
     * 手指点下去 Dock 立马没/立马出来——那是 startActivity/退场 pause
     * 在点击处理里同步触发。聊天是 LauncherUI 内 Fragment，没有
     * startActivity，事务/perform* 钩子日志里一次没出现过（0.2.49 日志
     * 聊天进入只有 layout-probe 17 次、addView 2 次），等布局探针必然
     * 慢一拍。所以信号提前到点击分发本身：首页内容行 performClick /
     * performItemClick 的 before 钩子（监听器还没跑、转场第一帧之前）
     * 同帧收；Dock 藏着时点左上角返回箭头同帧摆回，不等页面确认。
     * 排除：原生底栏/Dock 本体（切 tab 不收）、右上角「＋」（菜单不
     * 隐藏，通讯录添加图标同位置靠原信号收）、弹层窗口里的点击
     * （长按菜单/＋菜单条目，窗口 token 与 decor 不同，导航靠
     * startActivity 收）。误点不导航的，1s 后自愈摆回。
     */
    public static void onHostClick(Activity act, View view, String source) {
        try {
            if (act == null || view == null || DISABLED) return;
            boolean hostPage = isHostByName(act);
            boolean blockedPage = !hostPage && isBlockedPage(act);
            if (!hostPage && !blockedPage) {
                diagSignalReject(act, source, "not-host-or-blocked-page");
                return;
            }
            // 聊天是独立 ChattingUI Activity：点击发生在聊天窗口，
            // Dock 挂在首页窗口，箭头分支 resolveHost 摆回首页那层。
            Activity host = hostPage ? act : resolveHost(act);
            if (host == null || !isHostByName(host)) {
                diagSignalReject(act, source, "no-host-resolved");
                return;
            }
            DockLayer iso;
            synchronized (OVERLAYS) { iso = OVERLAYS.get(host); }
            if (iso == null) {
                diagSignalReject(act, source, "no-overlay");
                return;
            }
            View decor = safeDecor(act);
            if (decor == null) {
                diagSignalReject(act, source, "no-decor");
                return;
            }
            // 弹层/对话框窗口的点击不算首页导航。
            if (view.getWindowToken() == null
                    || view.getWindowToken() != decor.getWindowToken()) {
                diagSignalReject(act, source, "popup-window");
                return;
            }
            if (isDescendantOf(view, iso.view())) {
                diagSignalReject(act, source, "dock-itself");
                return;
            }
            ViewGroup bar;
            synchronized (BARS) { bar = BARS.get(host); }
            if (bar != null && isDescendantOf(view, bar)) {
                diagSignalReject(act, source, "native-bar-itself");
                return;
            }
            View shield;
            synchronized (SHIELDS) { shield = SHIELDS.get(host); }
            if (shield != null && isDescendantOf(view, shield)) {
                diagSignalReject(act, source, "shield-itself");
                return;
            }
            float density = act.getResources().getDisplayMetrics().density;
            int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            int decorW = decor.getWidth();
            int decorH = decor.getHeight();
            if (decorW <= 0 || decorH <= 0) {
                diagSignalReject(act, source, "decor-no-size");
                return;
            }
            // 返回箭头判定移到 visible 分支之前：可见时点箭头只摆回
            // 不收（旧写法可见分支先走，箭头点击落进收起分支把 Dock
            // 打掉）；不可见时同帧摆回。聊天页同理。
            if (loc[0] < 64 * density && loc[1] < 110 * density) {
                showFromBack(host, blockedPage
                        ? "back-arrow-click-chat" : "back-arrow-click");
                return;
            }
            if (blockedPage) {
                // 聊天页非箭头点击不收不摆（进更深页面靠 startActivity/
                // 生命周期收），只留被拒原因诊断。
                diagSignalReject(act, source, "blocked-page-non-arrow");
                return;
            }
            // 底部 tab 带不收（切 tab / 点 Dock）。
            if (loc[1] + view.getHeight() > decorH - 72 * density) {
                diagSignalReject(act, source, "bottom-tab-band");
                return;
            }
            // 右上角「＋」不收（菜单打开 Dock 保持显示，用户定）。
            if (loc[1] < 110 * density && loc[0] > decorW - 64 * density) {
                diagSignalReject(act, source, "plus-menu");
                return;
            }
            long t0 = SystemClock.uptimeMillis();
            boolean visible = isVisibleNow(host);
            synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.put(host, Boolean.TRUE); }
            synchronized (CHAT_NODE_SEEN) { CHAT_NODE_SEEN.remove(host); }
            synchronized (CHAT_LEAVE_AT) { CHAT_LEAVE_AT.remove(host); }
            synchronized (CLICK_HIDE_AT) { CLICK_HIDE_AT.put(host, t0); }
            final Activity hostFinal = host;
            final long clickAt = t0;
            MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    try { recoverClickHide(hostFinal, clickAt); } catch (Throwable ignored) {}
                }
            }, 1000L);
            if (!visible) {
                // Dock 本来就不可见（被弹层/锁/二级页压着）也要登记
                // CHAT_HIDDEN：旧写法直接返回，返回时快路因没登记走
                // 不通。只登记不重复收（hideNow 会重置 HIDDEN_AT+锁），
                // 误点不导航靠上面 1s 自愈摆回。
                Glass.log("底栏:点击登记（Dock 已不可见） source=" + source);
                return;
            }
            SUB_PAGE = true;
            suppress(true);
            // 预备口径：点击只切换已备好的状态（玻璃层常驻、几何钉住、
            // 图标/角标轮询里一直刷新、原生底栏一直压着），收起本身是
            // 一次显隐翻转。suppress 守卫的全树找底栏扫描是点击后才
            // 开始的准备活，60ms 后跑正撞转场帧——推迟到 300ms，
            // 这段时间原生底栏靠 preDraw 守卫压着，不会露。
            stopSuppressGuard();
            MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    if (NON_HOST) startSuppressGuard();
                }
            }, 300L);
            // 转场里主标题/原生底栏都还在，轮询 strictShow 会把 Dock
            // 摆回来再被探针收掉——900ms 显示锁压住这一段，返回键/
            // 返回箭头摆回会清锁，不影响快速返回。
            lockShow(host, 900L);
            Glass.log("底栏:点击同帧收起 source=" + source
                    + " hideCost=" + (SystemClock.uptimeMillis() - t0) + "ms");
            com.hoverbar.app.Evidence.ok("显隐", SystemClock.uptimeMillis() - t0, "hook:" + source,
                    host.getClass().getName());
        } catch (Throwable t) {
            Glass.warnOnce("wx-click-signal", "点击显隐信号失败: " + t);
        }
    }

    private static boolean isDescendantOf(View view, View ancestor) {
        View v = view;
        for (int depth = 0; v != null && depth < 40; depth++) {
            if (v == ancestor) return true;
            ViewParent parent = v.getParent();
            v = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    /** 点击收起后 1s 还在首页（误点不导航/点的是原地控件）：摆回，不许一直藏着。 */
    private static void recoverClickHide(Activity act, long clickAt) {
        synchronized (CLICK_HIDE_AT) {
            Long at = CLICK_HIDE_AT.get(act);
            if (at == null || at != clickAt) return;
            CLICK_HIDE_AT.remove(act);
        }
        if (act.isFinishing() || act.isDestroyed() || isVisibleNow(act)) return;
        Activity resumed = resumedActivity();
        if (resumed != null && resumed != act && !resumed.isFinishing()) return;
        View decor = safeDecor(act);
        if (decor == null) return;
        invalidateScan(decor);
        if ((!hasMainTitle(decor) && !negativeHomeConfirmed(act, decor, null))
                || hasChatInput(decor) || chatProbePresent(decor)
                || isAddFriendPage(decor) || hasExplicitNonMainTitle(decor)) {
            diagSignalReject(act, "click-recover", "home-not-confirmed");
            return;
        }
        boolean covered;
        synchronized (COVERED) {
            Boolean flag = COVERED.get(act);
            covered = flag != null && flag;
        }
        if (covered) return;
        NON_HOST = false;
        stopSuppressGuard();
        SUB_PAGE = false;
        SUB_HITS = 0;
        synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(act); }
        // 自愈摆回写 RETURN_AT+宽限锁存：不写的话下一轮 poll 判据
        // 还没稳住又 hideNow，摆回/收起振荡。
        latchBackReturn(act);
        if (showNowSoft(act)) {
            Glass.log("底栏:点击未进页，自愈摆回 source=click-recover");
        }
    }

    /**
     * 返回信号同帧摆回：返回键按下（dispatchKeyEvent/onBackPressed 的
     * before 钩子，页面还没开始退场）就把 Dock 摆出来，和没问题页面
     * 「手指点下去立马出来」同一时序，不等退场确认/节点摘除/主标题
     * 扫描——那些闸正是返回慢一拍、老是不出现的原因（0.2.49 日志
     * 聊天退场信号一次没出现，返回靠 600ms 看门狗救了 7 次）。
     * 输入法开着时返回键先关键盘，不摆；下一次返回再摆。
     */
    public static void onHostBackKey(Activity act) {
        try {
            if (act == null || DISABLED) return;
            boolean hostPage = isHostByName(act);
            boolean blockedPage = !hostPage && isBlockedPage(act);
            if (!hostPage && !blockedPage) {
                diagSignalReject(act, "back-key", "not-host-or-blocked-page");
                return;
            }
            // 聊天是独立 ChattingUI Activity：返回键在聊天窗口按下，
            // resolveHost 摆回首页 Dock（旧过滤只放 LauncherUI，
            // 聊天返回信号 0 次触发，2026-12-19 审计）。
            Activity host = hostPage ? act : resolveHost(act);
            if (host == null || !isHostByName(host)) {
                diagSignalReject(act, "back-key", "no-host-resolved");
                return;
            }
            synchronized (OVERLAYS) {
                if (!OVERLAYS.containsKey(host)) {
                    diagSignalReject(act, "back-key", "no-overlay");
                    return;
                }
            }
            if (imeVisible(act)) {
                Glass.log("底栏:返回键先关输入法，Dock 不摆 source=back-key");
                return;
            }
            if (hostPage && isVisibleNow(host)) {
                diagSignalReject(act, "back-key", "already-visible");
                return;
            }
            showFromBack(host, blockedPage ? "back-key-chat" : "back-key");
        } catch (Throwable t) {
            Glass.warnOnce("wx-back-signal", "返回显隐信号失败: " + t);
        }
    }

    private static boolean imeVisible(Activity act) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 30) return false;
            View decor = safeDecor(act);
            if (decor == null) return false;
            android.view.WindowInsets insets = decor.getRootWindowInsets();
            return insets != null
                    && insets.isVisible(android.view.WindowInsets.Type.ime());
        } catch (Throwable t) {
            return false;
        }
    }

    /** 返回同帧摆回的共同出口：清一切返回闸，900ms 内轮询不许再收。 */
    private static void showFromBack(Activity act, String source) {
        long t0 = SystemClock.uptimeMillis();
        // dispatchKeyEvent 与 onBackPressed、箭头点击与返回键会连发：
        // 已摆回且宽限刚锁存的重复信号只留被拒原因，不重复摆/刷日志。
        if (isVisibleNow(act)) {
            long backAt;
            synchronized (BACK_RETURN_AT) {
                Long v = BACK_RETURN_AT.get(act);
                backAt = v == null ? 0L : v;
            }
            if (backAt > 0L && t0 - backAt < 400L) {
                diagSignalReject(act, source, "duplicate-back-signal");
                return;
            }
        }
        // 添加朋友页按返回就是回首页，照样同帧摆回；摆错了轮询
        // knownSubNow 会再收（900ms 返回宽限不豁免添加朋友）。
        if (!showNowSoft(act)) return;
        NON_HOST = false;
        stopSuppressGuard();
        SUB_PAGE = false;
        SUB_HITS = 0;
        synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(act); }
        synchronized (CHAT_LEAVE_AT) { CHAT_LEAVE_AT.remove(act); }
        synchronized (CLICK_HIDE_AT) { CLICK_HIDE_AT.remove(act); }
        synchronized (CHAT_NODE_SEEN) { CHAT_NODE_SEEN.remove(act); }
        latchBackReturn(act);
        Glass.log("底栏:返回同帧摆回 source=" + source
                + " showCost=" + (SystemClock.uptimeMillis() - t0) + "ms");
        com.hoverbar.app.Evidence.ok("显隐", SystemClock.uptimeMillis() - t0, "hook:" + source,
                act.getClass().getName());
        // 预备口径：摆回只是翻转常驻玻璃层（帧/几何/图标/角标在
        // 聊天期间轮询一直备着，采样停在进聊天前的首页帧，摆回第一
        // 帧就是对的）。验证轮询（全扫+角标刷新）是点击后的准备活，
        // 推迟 120ms 不与退场转场抢帧；采样立刻重启，退场中就开始
        // 采首页内容，转场结束帧已备好。
        WechatBackdrop bd = BACKDROPS.get(act);
        if (bd != null) {
            bd.setActive(true);
            bd.pump();
        }
        final Activity host = act;
        MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                try { signalTick(host, true); } catch (Throwable ignored) {}
            }
        }, 120L);
    }

    /**
     * 聊天退场（pause/destroyView/事务 hide/remove）：安排返回检查。
     * 退场动画中聊天节点还在树里，探针会拦住提前摆回；节点一摘掉，
     * 各档检查谁先确认首页就当帧摆回。档位延长到 700ms，避免四档全错过
     * 后掉进 400ms 轮询相位（返回慢一拍的一段）。
     */
    public static void onChatFragmentLeave(Activity act) {
        onChatFragmentLeave(act, "fragment");
    }

    public static void onChatFragmentLeave(Activity act, String source) {
      try {
        suppress(false);
        final Activity host = resolveHost(act);
        if (host == null) return;
        // leave 即返回宽限锁存：退场动画里 poll 的 otherOnTop/
        // strongBlocked 不许把已摆回的 Dock 再 hideNow 重置
        // HIDDEN_AT+150ms 锁（2026-12-19 审计返回慢主因）。
        latchBackReturn(host);
        // 退场信号去重：performPause/onPause/事务 hide 同一退场会连发多条，
        // 每条都打日志+排 6 档检查，洪泛时堵主线程。250ms 内只处理第一条。
        synchronized (CHAT_LEAVE_AT) {
            Long lastLeave = CHAT_LEAVE_AT.get(host);
            long nowLeave = SystemClock.uptimeMillis();
            if (lastLeave != null && nowLeave - lastLeave < 250L
                    && !isVisibleNow(host)) return;
        }
        synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.put(host, Boolean.TRUE); }
        synchronized (CHAT_LEAVE_AT) {
            CHAT_LEAVE_AT.put(host, SystemClock.uptimeMillis());
        }
        Glass.log("底栏:聊天退场信号 source=" + source);
        // 退场只排 3 档短确认（0/32/96ms），长尾不再逐档全扫：
        // 原生底栏一摆回就走 onNativeBarShown 当帧摆回，剩下交给 200ms 轮询兜底。
        // 旧写法 8 档（0/16/32/60/120/240/450/700）每档一次全树确认，返回慢的主因。
        long[] delays = new long[]{0L, 32L, 96L};
        for (int i = 0; i < delays.length; i++) {
            MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    try { tryShowAfterChat(host); } catch (Throwable ignored) {}
                }
            }, delays[i]);
        }
      } catch (Throwable t) {
        Glass.warnOnce("wx-chat-leave", "聊天退场信号处理失败 source=" + source + ": " + t);
      }
    }

    /** 返回被某道闸拦住且已慢过 280ms 时打一条诊断（250ms 节流，不刷屏）。 */
    private static void diagReturnBlocked(Activity act, String reason) {
        long now = SystemClock.uptimeMillis();
        long leaveAt;
        synchronized (CHAT_LEAVE_AT) {
            Long v = CHAT_LEAVE_AT.get(act);
            leaveAt = v == null ? 0L : v;
        }
        if (leaveAt <= 0L || now - leaveAt < 280L) return;
        synchronized (RETURN_DIAG_AT) {
            Long last = RETURN_DIAG_AT.get(act);
            if (last != null && now - last < 250L) return;
            RETURN_DIAG_AT.put(act, now);
        }
        Glass.log("底栏:聊天返回仍被拦 reason=" + reason
                + " elapsed=" + (now - leaveAt) + "ms locked=" + showLocked(act));
    }

    private static Activity resolveHost(Activity act) {
        if (act != null && isHost(act)) return act;
        java.util.List<Activity> hosts;
        synchronized (OVERLAYS) { hosts = new ArrayList<Activity>(OVERLAYS.keySet()); }
        for (Activity a : hosts) {
            if (a != null && !a.isFinishing() && !a.isDestroyed() && isHost(a)) return a;
        }
        return act;
    }

    /** 聊天退场后确认首页已回来就当帧摆回；没确认返回 false，交给下一档/轮询。 */
    private static boolean tryShowAfterChat(Activity act) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return false;
        synchronized (CHAT_HIDDEN) {
            if (!CHAT_HIDDEN.containsKey(act)) return false;
        }
        if (isVisibleNow(act)) {
            synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(act); }
            synchronized (CHAT_LEAVE_AT) { CHAT_LEAVE_AT.remove(act); }
            return true;
        }
        View decor = safeDecor(act);
        if (decor == null) return false;
        if (chatProbePresent(decor)) {
            diagReturnBlocked(act, "chat-node-still-present");
            return false;
        }
        long now = SystemClock.uptimeMillis();
        synchronized (CHAT_SHOW_CHECK_AT) {
            Long last = CHAT_SHOW_CHECK_AT.get(act);
            if (last != null && now - last < 8L) return false;
            CHAT_SHOW_CHECK_AT.put(act, now);
        }
        // 一次新鲜全扫确认：主标题回来、无聊天输入框/添加朋友。
        // 只在退场检查档位跑，不进布局节流的常态路径。
        invalidateScan(decor);
        boolean mainTitle = hasMainTitle(decor);
        boolean chatInput = hasChatInput(decor);
        boolean addFriend = isAddFriendPage(decor);
        boolean explicitSub = hasExplicitNonMainTitle(decor);
        // 主标题降级：认不到主标题但负判据全无+底栏可见，也确认首页。
        boolean negativeHome = !mainTitle && negativeHomeConfirmed(act, decor, null);
        if ((!mainTitle && !negativeHome) || chatInput || addFriend || explicitSub) {
            diagReturnBlocked(act, "mainTitle=" + mainTitle
                    + " negativeHome=" + negativeHome + " chatInput=" + chatInput
                    + " addFriend=" + addFriend + " explicitSub=" + explicitSub);
            return false;
        }
        Activity resumed = resumedActivity();
        if (resumed != null && resumed != act && !resumed.isFinishing()) {
            diagReturnBlocked(act, "resumed=" + resumed.getClass().getSimpleName());
            return false;
        }
        boolean covered;
        synchronized (COVERED) {
            Boolean flag = COVERED.get(act);
            covered = flag != null && flag;
        }
        if (covered) {
            diagReturnBlocked(act, "covered");
            return false;
        }
        NON_HOST = false;
        stopSuppressGuard();
        SUB_PAGE = false;
        SUB_HITS = 0;
        latchBackReturn(act);
        synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(act); }
        synchronized (CHAT_NODE_SEEN) { CHAT_NODE_SEEN.remove(act); }
        synchronized (OVERLAYS) {
            if (!OVERLAYS.containsKey(act)) {
                synchronized (CHAT_LEAVE_AT) { CHAT_LEAVE_AT.remove(act); }
                attempt(act, 0);
                return true;
            }
        }
        if (!showNowSoft(act)) {
            diagReturnBlocked(act, "show-soft-refused");
            return false;
        }
        long leaveAt;
        synchronized (CHAT_LEAVE_AT) {
            Long v = CHAT_LEAVE_AT.remove(act);
            leaveAt = v == null ? 0L : v;
        }
        Glass.log("底栏:聊天退场，Dock 当帧摆回（不等轮询） elapsed="
                + (leaveAt > 0L ? (SystemClock.uptimeMillis() - leaveAt) + "ms" : "unknown"));
        com.hoverbar.app.Evidence.ok("显隐", leaveAt > 0L ? SystemClock.uptimeMillis() - leaveAt : 0L,
                "hook:chatLeave", act.getClass().getName());
        return true;
    }

    private static void invalidateScan(View decor) {
        if (decor == null) return;
        synchronized (SCANS) { SCANS.remove(decor); }
    }

    /**
     * 浅层聊天探针：只走可见节点、深度封顶、命中即停，不读 200ms 扫描缓存。
     * 进聊天那一帧缓存里还是首页快照，全扫判据必然慢一拍；探针认聊天独有节点
     * （输入栏/聊天列表/头像）和 chat/footer 祖先下的输入框，出现即收。
     */
    private static boolean chatProbePresent(View root) {
        if (!(root instanceof ViewGroup)) return false;
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            java.util.ArrayDeque<Integer> depths = new java.util.ArrayDeque<Integer>();
            java.util.ArrayDeque<Boolean> inChat = new java.util.ArrayDeque<Boolean>();
            q.add(root); depths.add(0); inChat.add(Boolean.FALSE);
            int budget = 7000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                int depth = depths.poll();
                boolean ancestorChat = inChat.poll();
                if (v == null || !v.isShown()) continue;
                String cn = v.getClass().getName();
                if (cn.startsWith(Glass.PKG)) continue;
                if ((cn.contains("ChattingFooter") || cn.contains("MMChattingListView")
                        || cn.contains("ChattingAvatar") || cn.contains("chatting.viewitems"))
                        && v.getWidth() > 0 && v.getHeight() > 0) {
                    return true;
                }
                String low = cn.toLowerCase(java.util.Locale.ROOT);
                boolean hereChat = ancestorChat || low.contains("chat") || low.contains("footer");
                if (hereChat && v instanceof android.widget.EditText
                        && v.getWidth() > 0 && v.getHeight() > 0) {
                    return true;
                }
                if (depth >= 12 || !(v instanceof ViewGroup)) continue;
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    if (c == null || !c.isShown()) continue;
                    q.add(c); depths.add(depth + 1); inChat.add(hereChat);
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void stopChatLayout(Activity act) {
        if (act == null) return;
        android.view.ViewTreeObserver.OnGlobalLayoutListener listener;
        synchronized (CHAT_WATCHERS) { listener = CHAT_WATCHERS.remove(act); }
        synchronized (CHAT_WATCH_AT) { CHAT_WATCH_AT.remove(act); }
        if (listener == null) return;
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor != null) decor.getViewTreeObserver().removeOnGlobalLayoutListener(listener);
        } catch (Throwable ignored) {
        }
    }


    // ------------------------------------------------------------ 信号驱动 + 守卫登记

    /**
     * 原生底栏让位的唯一入口：SelfMask 记原值压 alpha，布局守卫登记
     * alpha=0 + 占位防塌陷，宿主写回在 View 分发点当场被拦（见
     * WxLayoutGuard）；predraw 压制和低频 poll 是第二、三层兜底。
     */
    static void maskBar(View bar, Activity act) {
        if (bar == null) return;
        WxLayoutGuard.installHooks();
        WechatSelfMask.mask(bar);
        WxLayoutGuard.registerAlpha(bar, WechatSelfMask.effectiveAlpha(bar), act);
        WxLayoutGuard.registerBarPlaceholder(bar, act);
        ensureBarAttachWatcher(bar, act);
    }

    /** 还原底栏：先解除守卫登记（还原原值），再 SelfMask 还原，幂等。 */
    static void restoreBar(View bar) {
        if (bar == null) return;
        WxLayoutGuard.release(bar);
        WechatSelfMask.restore(bar);
    }

    /** 底栏节点一被创建（构造钩子）就让位 + 挂 attach 监听 + 即时发现，不等固定延时。 */
    public static void onTabBarCreated(Activity act, View bar) {
        if (bar == null || DISABLED) return;
        maskBar(bar, act);
        if (act != null) onFrameworkSignal(act, "底栏创建", true);
    }

    private static Activity activityOfView(View v) {
        try {
            android.content.Context c = v.getContext();
            while (c instanceof android.content.ContextWrapper) {
                if (c instanceof Activity) return (Activity) c;
                c = ((android.content.ContextWrapper) c).getBaseContext();
            }
            if (c instanceof Activity) return (Activity) c;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 底栏 attach/detach 信号：微信重建/挪动底栏节点时当帧重新发现，
     * 不等低频 poll 发现节点换人。detach 时用登记时的页面（节点已经
     * 离开窗口，顺 Context 找可能还是对的，但登记值更稳）。
     */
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
                    Activity act = activityOfView(v);
                    if (act == null) act = owner;
                    if (act != null) {
                        // 构造时可能还找不到 Activity、守卫登记没归属：
                        // attach 时补登记归属，关开关/拆除才解除得掉。
                        maskBar(v, act);
                        onFrameworkSignal(act, "底栏attach", true);
                    }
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
     * decor 布局/attach 监听：装上 Dock 之前就挂。setContentView 之后
     * 内容树铺开、底栏被 add 进来，都会触发 decor 全局布局——这是
     * 「底栏出现了」最稳的框架信号，不依赖微信类名。装上之后只在
     * decor 尺寸变化（转屏/分屏）时才 tick，滚动布局不刷全扫。
     */
    /** 类名即首页（不扫树）：非首页不挂 decor 监听、不扫布局。 */
    private static boolean isHostByName(Activity act) {
        try {
            return act != null && act.getClass().getName().endsWith("LauncherUI");
        } catch (Throwable t) {
            return false;
        }
    }

    private static void ensureDecorWatcher(final Activity act) {
        if (act == null || isArticlePage(act)) return;
        boolean known;
        synchronized (KNOWN) { known = KNOWN.containsKey(act); }
        if (!known && !isHostByName(act)) return;
        final View decor = safeDecor(act);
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
                            boolean installed;
                            synchronized (OVERLAYS) { installed = OVERLAYS.containsKey(act); }
                            boolean known;
                            synchronized (KNOWN) { known = KNOWN.containsKey(act); }
                            if (!known) {
                                try {
                                    known = act.getClass().getName().endsWith("LauncherUI");
                                } catch (Throwable ignored) { }
                            }
                            // 未知页面（聊天等二级页）布局连发时不反复分类扫描：
                            // 只在尺寸变化时发信号，content/fragment 信号负责分类。
                            if (sizeChanged || (!installed && known)) {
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
                        // 窗口被摘掉：监听跟着 decor 一起失效，登记清掉，
                        // 下次 resume/content 信号会按新 decor 重挂。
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
        View decor = act == null ? null : safeDecor(act);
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
     * addContentView、decor layout/attach、底栏创建/attach/detach/
     * addView/removeView、Fragment 生命周期/事务都汇到这里，合并后
     * 即时 discovery/tick；poll 降为低频兜底。
     *
     * strong=true 是「底栏本体出现了」这类硬证据（构造/addView/attach），
     * 直接发现；弱信号（content/layout/fragment）先确认是首页再发现，
     * 免得每个二级页都触发一轮全树扫描。连发信号按 100ms 合并。
     */
    public static void onFrameworkSignal(final Activity act, String why, boolean strong) {
        if (act == null || DISABLED || isArticlePage(act)) return;
        try {
            if (act.isFinishing() || act.isDestroyed()) return;
            // 弱信号（setContentView/fragment/layout）只服务首页：
            // 非首页 Activity 启动时完全不碰其布局（不挂监听不扫树），
            // 只靠 onAnyStart/onAnyResume 收 Dock。强信号是底栏本体
            // 出现，本身即首页证据，放行。
            if (!strong && !isHostByName(act)) {
                boolean knownHost;
                synchronized (KNOWN) { knownHost = KNOWN.containsKey(act); }
                if (!knownHost) return;
            }
            ensureDecorWatcher(act);
            boolean installed;
            synchronized (OVERLAYS) { installed = OVERLAYS.containsKey(act); }
            if (installed) {
                signalTick(act, false);
                return;
            }
            if (!strong) {
                // 先节流再分类：isHost 可能全树找底栏，连发弱信号不能反复扫。
                long now = SystemClock.uptimeMillis();
                synchronized (SIGNAL_TICK_AT) {
                    Long last = SIGNAL_TICK_AT.get(act);
                    if (last != null && now - last < SIGNAL_TICK_MIN_MS) return;
                    SIGNAL_TICK_AT.put(act, now);
                }
            }
            boolean known;
            synchronized (KNOWN) { known = KNOWN.containsKey(act); }
            if (!strong && !known && !isHost(act)) return;
            requestDiscovery(act);
        } catch (Throwable ignored) {
        }
    }

    /** 即时发现：已有重试在等就提前跑它（不叠链），没有就立刻 attempt。 */
    private static void requestDiscovery(Activity act) {
        Runnable pending;
        synchronized (ATTEMPT_PENDING) { pending = ATTEMPT_PENDING.get(act); }
        if (pending != null) {
            // 不在 addView/setContentView 钩子或布局回调里同步跑：
            // 那时宿主正在遍历/改视图树，同步改树可能崩宿主。投到下一拍。
            MAIN.removeCallbacks(pending);
            MAIN.post(pending);
            return;
        }
        attempt(act, 0);
    }

    /**
     * 信号驱动的一轮 tick：把 poll 提前跑，跑完它自己按低频间隔续排，
     * 全程只有一条链（先 removeCallbacks 再 run，旧代码直接 run 会
     * 叠出多条 poll 链）。100ms 内连发的信号合并成一轮。
     */
    private static boolean signalTick(final Activity act, boolean force) {
        pulse(act);
        final Runnable poll;
        synchronized (POLLERS) { poll = POLLERS.get(act); }
        if (poll == null) return false;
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
        // 同上：decor onGlobalLayout 里同步跑 poll 会在布局遍历中改树
        // （显隐/挡板/几何），投到主线程下一拍再跑，链仍只有一条。
        MAIN.removeCallbacks(poll);
        MAIN.post(poll);
        return true;
    }

    public static void hideAll() {
        java.util.List<Activity> acts;
        synchronized (OVERLAYS) {
            acts = new java.util.ArrayList<Activity>(OVERLAYS.keySet());
        }
        // 常驻模式：只收起来（GONE），不卸载玻璃层。
        //
        // 以前这里是 teardown —— 整层 dispose，回首页再重新建一遍 Compose。
        // 结果就是用户看到的「微信的 Dock 像临时贴上去的」：切个页面回来要重新长出来一段，
        // 原生底栏也会在中间那一瞬间闪回来。现在玻璃和宿主窗口同生共死，
        // 只有页面销毁才拆，原生底栏则一直压着（下面再 mask 一次，防止微信自己刷回来）。
        for (Activity a : acts) {
            hideNow(a);
            lockShow(a, 150L);
            ViewGroup bar;
            synchronized (BARS) { bar = BARS.get(a); }
            if (bar != null) maskBar(bar, a);
            View shield;
            synchronized (SHIELDS) { shield = SHIELDS.get(a); }
            if (shield != null) shield.setVisibility(View.GONE);
        }
    }

    public static void onHostResume(final Activity act) {
        if (DISABLED) return;
        if (!isHost(act)) return;
        startHostWatch();
        synchronized (KNOWN) {
            KNOWN.put(act, Boolean.TRUE);
        }
        // 从聊天页 / 二级页回来：系统记的前台就是这个首页、而且不是聊天页时，
        // 把上一页留下的「非首页」抑制解掉，否则轮询会一直判成不该显示，
        // 要等焦点回调或者下一轮布局才恢复 —— 那段时间玻璃一会儿有一会儿没有，就是闪。
        Activity resumed = resumedActivity();
        if ((resumed == null || resumed == act) && !isBlockedPage(resumed)) {
            NON_HOST = false;
            stopSuppressGuard();
            // 上一页（聊天 / 二级页）留下的软判据也一起清掉：不清的话回来还要再等
            // 两轮（400ms）才认回首页，那 400ms 就是"频繁进出时闪一下"的第二段。
            View decorNow = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decorNow != null && !hasChatInput(decorNow)) {
                SUB_PAGE = false;
                SUB_HITS = 0;
            }
        }
        // 首页 resume 即返回宽限锁存：退场期 poll 不许再 hideNow
        // 把刚摆回的 Dock 打掉重置 HIDDEN_AT。
        latchBackReturn(act);
        // 先把原生底栏压住：轮询最多要等 200ms 才跑，这段时间原生那条会露出来一下。
        ViewGroup known;
        synchronized (BARS) { known = BARS.get(act); }
        ensureDecorWatcher(act);
        if (known != null && known.getVisibility() == View.VISIBLE) maskBar(known, act);
        if (OVERLAYS.containsKey(act)) {
            // 从聊天页 / 二级页返回首页：这一下必须当帧就摆出来。
            //
            // 以前的时序是：上一页把 Dock 收起来时上了 500ms 的显示锁，回来还要等轮询
            // 连续两轮（400ms）判据稳定 —— 用户看到的就是「返回列表，Dock 慢一拍才出来」。
            // 现在只要系统记的前台已经是首页、没有聊天输入框 / 添加朋友面板，就立刻显示；
            // 80ms 后再补一次，兜住「首页先 resume、聊天页还在退场」的那一帧。
            // 首页 resume 本身即返回硬证据（支付/运动/团队等二级页退场）：
            // 先当帧摆回上一帧玻璃，再 kickShow/poll 异步验证收回错摆，
            // 不等 homeReadyNow 全扫（扫描缓存还是二级页快照时必慢一拍）。
            if (!isVisibleNow(act)) {
                long t0 = SystemClock.uptimeMillis();
                View decorFast = safeDecor(act);
                if (decorFast != null && !isAddFriendPage(decorFast)
                        && showNowSoft(act)) {
                    Glass.log("底栏:首页resume，Dock 同帧摆回 source=host-resume"
                            + " showCost=" + (SystemClock.uptimeMillis() - t0) + "ms");
                    com.hoverbar.app.Evidence.ok("显隐", SystemClock.uptimeMillis() - t0, "hook:host-resume",
                            act.getClass().getName());
                }
            }
            kickShow(act, 0L);
            kickShow(act, 16L);
            if (signalTick(act, true)) return;
            // 玻璃层还在但轮询已经停了（看门狗、渲染失败都可能把它清掉）：
            // 这种情况下以前会一直黑着不回来，现在直接重装一次。
            teardown(act, "轮询已停，回前台重装");
            attempt(act, 0);
            return;
        }
        attempt(act, 0);
    }

    public static void release(Activity act) {
        if (act == null) return;
        WechatGlassTopBar.release(act);
        stopChatLayout(act);
        teardown(act, "页面销毁");
        synchronized (KNOWN) {
            KNOWN.remove(act);
        }
    }

    /**
     * 任何页面回到前台都走这里。
     *
     * 是首页 → 正常接管；不是首页（聊天页、添加朋友页、扫一扫…）→ 记下"最上面是谁"，
     * Dock 的轮询会因为 TOP 对不上而立刻收起来。
     */
    public static void onAnyResume(Activity act) {
        if (act == null) return;
        TOP = act;
        // 顶栏玻璃（2026-12-22）：首页接管「微信/通讯录/发现」三个主界面，
        // 二级页/聊天页直接收掉。只动顶栏，底栏 Dock 那套不受影响。
        try {
            WechatGlassTopBar.onResume(act);
        } catch (Throwable t) {
            Glass.warnOnce("wx-topbar-resume", "顶栏:接管失败 " + t);
        }
        synchronized (RESUMED_AT) { RESUMED_AT.put(act, SystemClock.uptimeMillis()); }
        if (!isHost(act)) {
            // 任何非首页 Activity 压上来，先把首页的 Dock 收掉。
            NON_HOST = true;
            hideAll();
            return;
        }
        // 首页 resume 一定要走安装流程；install 内部会根据主标题 / 聊天输入框
        // 决定是清掉旧状态重新挂 Dock，还是继续跳过。
        onHostResume(act);
    }

    /** 页面创建：先记一笔，方便后面判断谁在最上面。 */
    public static void onAnyCreate(Activity act) {
        if (act == null) return;
        synchronized (RESUMED_AT) { RESUMED_AT.put(act, SystemClock.uptimeMillis()); }
        // 页面一创建就挂 decor 监听：setContentView 后内容一铺开就发现底栏，
        // 不等 onResume + 固定延时。
        ensureDecorWatcher(act);
    }

    /**
     * 任何页面「已经开始启动」就调一次。
     *
     * 聊天 / 群聊 / 添加朋友这些页面是独立的 Activity，它们的 onResume 要等窗口真正显示
     * 才来，用户看到的转场那零点几秒里 Dock 还挂在上面 —— 这就是「进聊天页收起来不及时」。
     * onStart 比 onResume 早，系统生命周期回调（onActivityStarted）又跟宿主有没有调 super 无关，
     * 所以在这里就把 Dock 收掉，转场还没开始玻璃就已经撤了。
     */
    public static void onAnyStart(Activity act) {
        if (act == null) return;
        boolean blocked = isBlockedPage(act);
        if (!blocked && isHost(act)) return;
        TOP = act;
        NON_HOST = true;
        hideAll();
        if (blocked) {
            Glass.log("底栏:聊天/二级页启动信号 " + act.getClass().getSimpleName()
                    + "，当帧收起");
        }
        Glass.warnOnce("page-hide-" + act.getClass().getName(),
                "底栏:" + act.getClass().getSimpleName() + " 启动，已收起（不等 onResume）");
    }

    /** 窗口焦点：首页被盖住 / 弹窗抢焦点时，立刻把 Dock 收起来。 */
    public static void onFocusChanged(Activity act, boolean focused) {
        if (act == null) return;
        synchronized (FOCUSED) { FOCUSED.put(act, focused); }
        if (!focused && isHost(act)) {
            // 以前这里是无条件 hideNow：微信自己的弹窗、输入法弹出、转场都会让首页短暂失焦，
            // 玻璃被打掉再重新长出来 —— 用户看到的就是「从某些界面返回时 dock 闪一下」。
            // 现在只有「系统记的前台已经换成别的页面」才立刻收，其余交给轮询按窗口状态判断。
            Activity top = resumedActivity();
            if (top != null && top != act) {
                // 但还是要抖一下：快速进出聊天页时，系统记的前台可能还是上一页，
                // 这一刻收起、200ms 后又摆出来，就是"闪"。确认它 300ms 后还在上面才收。
                final Activity self = act;
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Activity now = resumedActivity();
                            if (now == null || now == self) return;
                            if (now.isFinishing() || now.isDestroyed()) return;
                            if (self.hasWindowFocus()) return;
                            // 返回宽限期内不打掉刚摆回的 Dock。
                            if (backGraceActive(self)) return;
                            hideNow(self);
                        } catch (Throwable ignored) {
                        }
                    }
                }, 300L);
            }
        }
        if (focused && isHost(act)) {
            // 只有首页真的拿到焦点，才解除「非首页」抑制；
            // 聊天页是半透明/叠层时，首页会先 resume 但拿不到焦点。
            //
            // 反过来也一样：焦点先回来、前一个页面还在退场的这一下不算回到首页 ——
            // 这时候解抑制会把 Dock 摆到正在关掉的聊天页上面，看着就是"闪一下"。
            // 交给轮询等它退干净（轮询里有"主标题回来了就解抑制"的兜底，不会一直不显示）。
            Activity onTop = resumedActivity();
            if (onTop != null && onTop != act && !onTop.isFinishing() && !onTop.isDestroyed()) {
                return;
            }
            NON_HOST = false;
            stopSuppressGuard();
            synchronized (RESUMED_AT) { RESUMED_AT.put(act, SystemClock.uptimeMillis()); }
            onHostResume(act);
        }
    }

    /** 通用大弹层开 / 关：开着的时候 Dock 让位（「＋」菜单已在入口豁免）。 */
    public static void setCovered(Activity act, boolean covered) {
        if (act == null) return;
        synchronized (COVERED) { COVERED.put(act, covered); }
        if (covered) hideNow(act);
    }

    public static void onAnyPause(Activity act) {
        if (act == null) return;
        try {
            WechatGlassTopBar.onPause(act);
        } catch (Throwable t) {
            Glass.warnOnce("wx-topbar-pause", "顶栏:退场处理失败 " + t);
        }
        // 非首页页退场 pause 即给首页锁存返回宽限（文章页不碰，
        // articleOnTop 路径保持原样）：showHostAfterLeave 摆回后
        // poll 在退场期不许再 hideNow。摆不回（弹层/添加朋友）
        // 时宽限只防 hideNow 重置，knownSub/covered 仍拦摆回。
        if (act.isFinishing() && !isArticlePage(act) && !isHost(act)) {
            Activity host = resolveHost(act);
            if (host != null && host != act && isHostByName(host)) {
                latchBackReturn(host);
            }
        }
        // 聊天页 / 二级页正在退场：这一刻就把首页的玻璃摆回去。
        // 等首页 onResume + 下一轮 200ms 轮询才显示，用户看到的就是"返回列表慢一拍"；
        // 实际上首页的窗口一直活着，提前摆好完全看不见，退场一结束它就是现成的一帧。
        boolean shownAfterLeave = !isHost(act) && act.isFinishing()
                && showHostAfterLeave(act);
        if (shownAfterLeave) {
            // 退场页已把首页 Dock 摆回：不能紧接着 hideAll 又收掉并上
            // 700ms 显示锁——首页 resume 的 kickShow 撞锁放弃、轮询也被锁拦，
            // 这正是返回慢一拍/有时不出现的量级。TOP 仍是退场页，但它
            // isFinishing，轮询 otherOnTop 已排除，不需要靠 hideAll 兜。
            Glass.log("底栏:退场页 pause 已摆回首页 Dock，不再 hideAll 上锁 leaving="
                    + act.getClass().getSimpleName());
            return;
        }
        // 故意不清空 TOP：清空之后「有没有别的页面压在上面」就变成未知，
        // 轮询里会被判成"没人盖住"而把 Dock 又显示出来。保留最后一个前台页面更安全。
        //
        // 常驻模式：切后台 / 换页不再无条件收玻璃。玻璃挂在页面自己的 decor 上，
        // 页面不可见它自然看不见；主动收只会在回来时多一次"重新出现"。
        // 只有明确判定「有别的页面压上来」时才收。
        if (NON_HOST || (TOP != null && TOP != act)) hideAll();
    }

    /** 页面要走了（onPause / onStop），立刻收起，不等轮询。 */
    public static void onAnyStop(Activity act) {
        if (act == null) return;
        if (!isHost(act) && act.isFinishing()) showHostAfterLeave(act);
        // 同上：切后台不主动收，回来就不用重建；被别的页面盖住的那次收起交给 resume / focus。
        if (NON_HOST && isHost(act)) hideNow(act);
    }

    /** 挡板跟玻璃一起显隐：玻璃收着的时候绝不能留一层吃触摸的透明区。 */
    private static void setShield(Activity act, boolean visible) {
        View shield;
        synchronized (SHIELDS) { shield = SHIELDS.get(act); }
        if (shield == null) return;
        try {
            int want = visible ? View.VISIBLE : View.GONE;
            if (shield.getVisibility() != want) shield.setVisibility(want);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 宿主马上要开一个新页面（startActivity）：当帧收起 Dock。
     *
     * 「＋ → 添加朋友」是最典型的一条：面板里点下去到 AddFriendUI 的 onStart
     * 中间有转场，Dock 会露一下再消失 —— 用户说的「闪一下」就是这一段。
     * 这里在发车那一刻就收，并且压 500ms 不许显示（Intent 没起来轮询会自己放回来）。
     */
    public static void onLeaving(Activity from) {
        if (from == null || !isHost(from)) return;
        synchronized (CLICK_HIDE_AT) { CLICK_HIDE_AT.remove(from); }
        hideNow(from);
        setShield(from, false);
        lockShow(from, 150L);
        Glass.log("底栏:发起新页面，提前收起");
        com.hoverbar.app.Evidence.ok("显隐", 0L, "hook:onLeaving", from.getClass().getName());
    }

    /** 立刻收起 Dock（不拆玻璃层，回来还能接着用）。 */
    private static void hideNow(Activity act) {
        if (act == null) return;
        DockLayer iso;
        synchronized (OVERLAYS) { iso = OVERLAYS.get(act); }
        if (iso == null) return;
        try {
            View v = iso.view();
            v.animate().cancel();
            v.setAlpha(0f);
            // 用 INVISIBLE 而不是 GONE：GONE 会把这一层退出布局/绘制，
            // 从聊天页回来时得重新测量、重新画第一帧，那一帧就是用户看到的"闪一下"。
            // INVISIBLE 只是不画，合成还在，回来把 alpha 拉回 1 就是现成的一帧。
            v.setVisibility(View.INVISIBLE);
            synchronized (HIDDEN_AT) { HIDDEN_AT.put(act, SystemClock.uptimeMillis()); }
            lockShow(act, 150L);
        } catch (Throwable ignored) {
        }
    }

    /** 收起之后的静默期：转场走完之前不许再摆出来（频繁进出时那一下闪就是从这来的）。 */
    private static void lockShow(Activity act, long ms) {
        if (act == null) return;
        synchronized (SHOW_LOCK) {
            SHOW_LOCK.put(act, SystemClock.uptimeMillis() + Math.max(0L, ms));
        }
    }

    private static boolean showLocked(Activity act) {
        if (act == null) return false;
        synchronized (SHOW_LOCK) {
            Long until = SHOW_LOCK.get(act);
            return until != null && SystemClock.uptimeMillis() < until;
        }
    }

    /**
     * 刚收起没多久就又该显示（从聊天页 / 二级页 / «＋» 面板返回）。
     *
     * 这种情况直接瞬间显示：再放一次淡入，用户看到的就是"闪一下"。
     */
    /**
     * 是不是「刚回到首页」（900ms 内）。
     *
     * 从聊天 / 二级页返回时，窗口刚可见那几帧里底栏可能还没量出宽高、焦点还没给过来，
     * 严格判据会判成"不该显示"把玻璃收掉，下一帧又判该显示再摆出来 —— 频繁进出时
     * 用户看到的就是那一下闪。这段时间里只要不是明确被别的页面压着，就按"该显示"处理。
     */
    private static boolean justReturned(Activity act) {
        synchronized (RETURN_AT) {
            Long at = RETURN_AT.get(act);
            return at != null && SystemClock.uptimeMillis() - at < 900L;
        }
    }

    private static boolean returningSoon(Activity act) {
        long at;
        synchronized (HIDDEN_AT) {
            Long value = HIDDEN_AT.get(act);
            at = value == null ? 0L : value;
        }
        return at > 0L && SystemClock.uptimeMillis() - at < RETURN_GRACE_MS;
    }

    // ------------------------------------------------------------ 安装

    private static void attempt(final Activity act, final int n) {
        // 重试链合并：已经有一轮在等时，新的 attempt(0) 不再叠链，
        // 信号路径会把在等的那轮提前跑（requestDiscovery）。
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
                    if (act.isFinishing() || act.isDestroyed()) return;
                    if (OVERLAYS.containsKey(act)) return;
                    if (install(act)) return;
                    if (n + 1 >= MAX_TRIES) {
                        Glass.warn("底栏:重试 " + MAX_TRIES + " 次仍未认到微信底栏"
                                + "（类名=" + com.hoverbar.app.apps.wechat.WxTabBar.describe(safeDecor(act)) + "）");
                        Glass.toast(act, "HoverBar：没认到微信底栏");
                        return;
                    }
                    attempt(act, n + 1);
                } catch (Throwable t) {
                    Glass.error("底栏:安装过程出错", t);
                }
            }
        };
        synchronized (ATTEMPT_PENDING) { ATTEMPT_PENDING.put(act, task); }
        // 首次 attempt 不再固定等 300ms：信号到就当帧试，认不到靠
        // decor layout/底栏 attach 信号提前重试，350ms 重试链只兜底。
        MAIN.postDelayed(task, n == 0 ? 0L : RETRY_MS);
    }

    private static View safeDecor(Activity act) {
        try {
            return act.getWindow() == null ? null : act.getWindow().getDecorView();
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean install(final Activity act) {
        if (DISABLED) return true;
        ensureDecorWatcher(act);
        Glass.setVerbose(DockPrefs.logEnabled(act));
        if (!DockPrefs.wxEnabled(act)) {
            // 用户在设置里关掉了：把之前压掉的原生底栏恢复。
            for (Activity a : new ArrayList<Activity>(BARS.keySet())) {
                ViewGroup b = BARS.get(a);
                if (b != null) restoreBar(b);
            }
            // 底栏构造钩子先行登记过的层也要解除守卫，别把 alpha 钉死在 0。
            WxLayoutGuard.releaseOwner(act);
            return true;
        }
        final View decor = safeDecor(act);
        // 通讯录页标题是主 tab，但会带搜索框 / 软件渲染，先把二级页状态清掉，
        // 否则会误判成聊天页，Dock 和兜底层都装不上。
        if (isContactsPage(decor)) {
            SUB_PAGE = false;
            NON_HOST = false;
        }
        boolean knownSub = isKnownSubPage(decor) || isAddFriendPage(decor);
        if (knownSub) {
            SUB_PAGE = true;
            try {
                ViewGroup b = com.hoverbar.app.apps.wechat.WxTabBar.find((ViewGroup) decor, act);
                if (b != null) maskBar(b, act);
            } catch (Throwable ignored) {
            }
            return true;
        }
        // 明确不是二级页后，四主 tab 才允许清掉旧 SUB_PAGE。
        if (isOnMainTab(act, decor) && !hasChatInput(decor)) {
            SUB_PAGE = false;
            NON_HOST = false;
        }
        final View content = act.findViewById(android.R.id.content);
        if (!(decor instanceof ViewGroup) || content == null) return false;
        if (content.getWidth() < 50 || content.getHeight() < 50) return false;
        // 从聊天点头像进资料页，再一路返回首页时，NON_HOST 可能还留着。
        // 只要当前确实是主 tab（有主标题、没有聊天输入框/二级标题），就清掉。
        if (NON_HOST && hasMainTitle(decor) && !hasChatInput(decor)
                && !hasExplicitNonMainTitle(decor)) {
            NON_HOST = false;
            SUB_PAGE = false;
        }
        if (NON_HOST) return true;

        // 已经在聊天 / 添加朋友 / 二级页：不要安装 Dock。
        // 但回到主 tab 时，标题已经是“微信/通讯录/发现/我”，必须清掉旧状态，
        // 否则 SUB_PAGE 会永久卡住，首页也再也不出 Dock。
        if (SUB_PAGE) {
            if (hasMainTitle(decor) && !hasChatInput(decor)
                    && !hasNonMainPageTitle(decor)) {
                SUB_PAGE = false;
            } else {
                return true;
            }
        }
        if ((!hasMainTitle(decor) && hasChatInput(decor))
                || hasExplicitNonMainTitle(decor)
                || (hasNonMainPageTitle(decor) && !hasMainTitle(decor))) {
            SUB_PAGE = true;
            return true;
        }

        ViewGroup bar = com.hoverbar.app.apps.wechat.WxTabBar.find(decor, act);
        if (bar == null) return false;

        // 先藏原生底栏，再慢慢建玻璃。否则冷启动时原生底栏会一直露着，
        // 直到用户滑一下触发玻璃绘制才被藏掉。
        maskBar(bar, act);

        List<View> items = com.hoverbar.app.apps.wechat.WxTabBar.items(bar);
        if (items.size() < 3) {
            // 认到底栏本身就够了：格子可能还没布局完，先按等分接管，
            // 之后每一轮轮询都会重新认一次，认到了就换成真实格子。
            Glass.warn("底栏:暂时只认出 " + items.size() + " 个格子，先按等分接管"
                    + "（" + com.hoverbar.app.apps.wechat.WxTabBar.describe(bar) + "）");
        }

        final WechatBackdrop backdrop = new WechatBackdrop();
        backdrop.setContent(content);
        backdrop.setSampleScale();

        // 背景走 Kyant 那一套：把这一页的内容画进 GraphicsLayer，玻璃直接采样这层纹理。
        // 好处是全程在 GPU 上 —— 不用每隔 33ms 把屏幕像素拷回内存（那一步才是卡的根源），
        // 滚动、翻页、视频都是实时的，玻璃里也就是真画面而不是一张旧截图。
        final boolean livePaint = android.os.Build.VERSION.SDK_INT >= 31;
        final Consumer<Canvas> hostPainter;
        if (livePaint) {
            hostPainter = new Consumer<Canvas>() {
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
                        Glass.warnOnce("host-painter", "内容画进玻璃图层失败: " + t);
                    }
                }
            };
        } else {
            hostPainter = null;
            // 老系统（没有 RuntimeShader / GraphicsLayer 录制）：仍用窗口直采。
            backdrop.setWindow(act.getWindow());
        }

        final List<View>[] targets = new List[]{new ArrayList<View>(items)};
        final ViewGroup[] barRef = new ViewGroup[]{bar};

        final Consumer<String> glassLog = new Consumer<String>() {
            @Override
            public void accept(String message) {
                Glass.log("[玻璃] " + message);
            }
        };
        final IntConsumer onTab = new IntConsumer() {
            @Override
            public void accept(int index) {
                try {
                    perfSettle(act, 450L);
                    List<View> list = targets[0];
                    if (list != null && list.size() >= 3
                            && index >= 0 && index < list.size()) {
                        com.hoverbar.app.apps.wechat.WxTabBar.tap(barRef[0], list.get(index), index);
                        return;
                    }
                    // 格子还没认出来：按等分位置转发，交互照样是微信原生那条链。
                    com.hoverbar.app.apps.wechat.WxTabBar.tapRatio(barRef[0], index, tabCount(list));
                } catch (Throwable t) {
                    Glass.warnOnce("iso-tab-click", "转发导航点击失败: " + t);
                }
                // 切 tab 后选中态/图标靠 tick 同步：信号即时跑一轮，
                // 不等低频 poll（poll 已降为兜底）。
                MAIN.postDelayed(new Runnable() {
                    @Override public void run() { signalTick(act, true); }
                }, 80L);
            }
        };
        final Runnable onPlus = new Runnable() {
            @Override
            public void run() {
                // 微信没有「＋」，这个回调用不到。
            }
        };
        final Runnable onLongPress = new Runnable() {
            @Override
            public void run() {
                // 长按不作为设置入口。
            }
        };

        // 先上 Kyant Compose 渲染器；它要是起不来，就退到 Canvas 版，
        // 总之不能让用户看到「底栏一点没变」。
        // FORCE_FALLBACK 不能在这里清：isBroken/看门狗正是靠它切兜底重装，
        // install 一清就又去撞 Compose、坏了再切、永远没有 Dock（通讯录
        // 软件渲染切的兜底由 poll 离开通讯录时清并恢复 Compose）。
        DockLayer created = null;
        if (!Boolean.TRUE.equals(FORCE_FALLBACK.get(act))) {
            created = IsoDock.create(act, glassLog, onTab, onPlus, onLongPress,
                    new Runnable() { @Override public void run() { } },
                    new Runnable() { @Override public void run() { } }, hostPainter);
        }
        if (created == null) {
            Glass.warn("底栏:Compose 渲染器没起来，改用兜底玻璃层");
            created = FallbackDock.create(act, glassLog, onTab);
        }
        if (created == null) {
            Glass.warn("底栏:两套渲染器都没起来，保留微信原生底栏");
            restoreBar(bar);
            return true;
        }
        final DockLayer iso = created;
        perfSettle(act, 1800L);
        // 微信 Duo 实心图标是黑/白、不是品牌绿：文字跟图标走黑白内容色
        // （用户2026-12-19定取消品牌强调色文字），accent 传 0。
        try {
        } catch (Throwable t) {
            Glass.warnOnce("wx-accent", "底栏着色失败 " + t);
        }

        // 挡板：原生底栏被压成透明之后照样能接收点击，不拦的话用户点到玻璃外面
        // 就会点中一条"看不见的 tab"，莫名其妙切页。这块透明层只盖底栏那一条，
        // 在玻璃层下面（先加），Dock 收起时一起 GONE。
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
            ((ViewGroup) decor).addView(shield, new FrameLayout.LayoutParams(0, 0));
            WxLayoutGuard.registerShield(shield, act);
            shield.setVisibility(View.GONE);
            synchronized (SHIELDS) { SHIELDS.put(act, shield); }
        } catch (Throwable t) {
            Glass.warn("底栏:挡板挂不上，继续用玻璃层 " + t);
        }

        try {
            ((ViewGroup) decor).addView(iso.view(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) {
            Glass.error("底栏:玻璃层挂不上窗口", t);
            iso.dispose();
            restoreBar(bar);
            return true;
        }

        Glass.log("Dock 已挂上 · 底栏 " + bar.getClass().getSimpleName()
                + " " + bar.getWidth() + "x" + bar.getHeight()
                + " · 格子 " + targets[0].size() + " 个");

        synchronized (OVERLAYS) { OVERLAYS.put(act, iso); }
        watchChatLayout(act, decor);
        synchronized (BACKDROPS) { BACKDROPS.put(act, backdrop); }
        synchronized (BARS) { BARS.put(act, bar); }
        ensureGuard(act);
        synchronized (ITEMS) { ITEMS.put(act, targets[0]); }

        final boolean[] live = new boolean[]{true};
        synchronized (LIVE) { LIVE.put(act, Boolean.TRUE); }
        final int[] lastWindowW = new int[]{decor.getWidth()};
        final int[] lastWindowH = new int[]{decor.getHeight()};
        final Rect[] band = new Rect[]{null};
        /** 这一次量到的位置是不是来自原生底栏本身（false = 首屏还没布局好时用的兜底）。 */
        final boolean[] bandFromBar = new boolean[]{false};
        final boolean[] shown = new boolean[]{false};
        final int[] pollTick = new int[]{0};
        final int[] warmStreak = new int[]{0};

        backdrop.setOnFrame(new Runnable() {
            @Override
            public void run() {
                if (!live[0]) return;
                pushBackdrop(iso, backdrop);
            }
        });

        final Runnable poll = new Runnable() {
            @Override
            public void run() {
                if (!live[0]) return;
                // 文章页在前台：不扫首页树、不刷新 tab、不泵采样，
                // 只续排等它退场（退场后 TOP 更新，下一轮自动恢复）。
                if (articleOnTop()) {
                    try { backdrop.setActive(false); } catch (Throwable ignored) { }
                    if (pulseAlive(act)) MAIN.postDelayed(this, POLL_MS);
                    return;
                }
                try {
                    if (act.isFinishing() || act.isDestroyed()) {
                        live[0] = false;
                        MAIN.removeCallbacks(this);
                        return;
                    }
                    // decor 窗口不可见（切后台/被整页盖住）只续排：
                    // 不 hideNow 不重置 HIDDEN_AT/锁不自愈。旧写法
                    // 后台也照常判显隐，hideNow 重置计时+自愈摆回
                    // 振荡，回来时 hiddenMs 又从头算（2026-12-19 审计）。
                    if (!decor.isAttachedToWindow()
                            || decor.getWindowVisibility() != View.VISIBLE) {
                        try { backdrop.setActive(false); } catch (Throwable ignored) { }
                        if (pulseAlive(act)) MAIN.postDelayed(this, POLL_MS);
                        return;
                    }
                    if (Boolean.TRUE.equals(FORCE_FALLBACK.get(act))
                            && !isContactsPage(decor)) {
                        // 离开通讯录：撤掉 Canvas 兜底，恢复 Compose 玻璃。
                        live[0] = false;
                        MAIN.removeCallbacks(this);
                        synchronized (FORCE_FALLBACK) { FORCE_FALLBACK.remove(act); }
                        teardown(act, "离开通讯录，恢复 Compose");
                        MAIN.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                attempt(act, 0);
                            }
                        }, 250L);
                        return;
                    }
                    if (iso.isBroken()) {
                        live[0] = false;
                        MAIN.removeCallbacks(this);
                        // 通讯录等页面会强制软件渲染，Compose 的 RuntimeShader 直接不可用。
                        // 这种情况下不要退回原生底栏，换 Canvas 兜底继续显示玻璃。
                        synchronized (FORCE_FALLBACK) { FORCE_FALLBACK.put(act, Boolean.TRUE); }
                        teardown(act, "玻璃渲染出错，切换兜底");
                        Glass.warn("底栏:Compose 渲染失败，切换 Canvas 兜底");
                        MAIN.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                attempt(act, 0);
                            }
                        }, 300L);
                        return;
                    }

                    // 玻璃层被转场摘掉、或者微信退后台时把整棵视图树换掉了：只要它不在
                    // 当前 decor 上就挂回去。上一版只判 isAttachedToWindow —— 旧的那棵树
                    // 还挂在 window 上的话条件不成立，于是一回来玻璃层就没了，
                    // 用户看到的就是「微信退个后台 Dock 就消失」。
                    if (decor.isAttachedToWindow() && iso.view().getParent() != decor) {
                        ViewParent parent = iso.view().getParent();
                        if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(iso.view());
                        ((ViewGroup) decor).addView(iso.view(), new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT));
                        Glass.log("底栏:玻璃层不在当前窗口上，已重新挂回");
                    }
                    View nowShield;
                    synchronized (SHIELDS) { nowShield = SHIELDS.get(act); }
                    if (nowShield != null && decor.isAttachedToWindow()
                            && nowShield.getParent() != decor) {
                        ViewParent parent = nowShield.getParent();
                        if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(nowShield);
                        ((ViewGroup) decor).addView(nowShield, new FrameLayout.LayoutParams(0, 0));
                        Glass.log("底栏:挡板不在当前窗口上，已重新挂回");
                    }

                    ViewGroup currentBar = barRef[0];
                    if ((targets[0] == null || targets[0].size() < 3)
                            && currentBar != null && currentBar.isAttachedToWindow()) {
                        List<View> late = com.hoverbar.app.apps.wechat.WxTabBar.items(currentBar);
                        if (late.size() >= 3) {
                            targets[0] = new ArrayList<View>(late);
                            synchronized (ITEMS) { ITEMS.put(act, targets[0]); }
                            Glass.log("底栏:格子认到了 " + late.size() + " 个，切换为真实格子");
                            band[0] = measureBand(act, currentBar, iso.view(), tabCount(targets[0]));
                            if (band[0] != null) {
                                applyGeometry(act, iso, backdrop, band[0], tabCount(targets[0]));
                            }
                        }
                    }
                    if (currentBar == null || !currentBar.isAttachedToWindow()) {
                        // 微信重建了底栏：重新认一次，认到就换目标。
                        ViewGroup fresh = com.hoverbar.app.apps.wechat.WxTabBar.find(decor, act);
                        if (fresh != null) {
                            List<View> freshItems = com.hoverbar.app.apps.wechat.WxTabBar.items(fresh);
                            if (freshItems.size() >= 3) {
                                barRef[0] = fresh;
                                targets[0] = new ArrayList<View>(freshItems);
                                synchronized (BARS) { BARS.put(act, fresh); }
                                synchronized (ITEMS) { ITEMS.put(act, targets[0]); }
                                restoreBar(currentBar);
                                maskBar(fresh, act);
                                currentBar = fresh;
                                Glass.log("底栏:微信重建了底栏节点，已重新接管");
                            }
                        }
                    }

                    // 窗口尺寸变了（转屏 / 分屏）才重新量位置。
                    int w = decor.getWidth();
                    int h = decor.getHeight();
                    boolean windowChanged = lastWindowW[0] != w || lastWindowH[0] != h;
                    lastWindowW[0] = w;
                    lastWindowH[0] = h;
                    // 首屏布局还没完成时会先用窗口底部兜一个位置（bandFromBar=false）；
                    // 等原生底栏真正完成布局，必须再量一次，否则 Dock 会一直停在兜底位置。
                    boolean barReady = currentBar != null
                            && currentBar.isAttachedToWindow() && currentBar.getWidth() > 0;
                    if (barReady) {
                        // 每次都用原生底栏重新量；只有在矩形真的变了才重设几何。
                        // 这样冷启动先量错、后续布局完成时能自动纠正，不会把 Dock 钉在错位置。
                        Rect fresh = measureBand(act, currentBar, iso.view(), tabCount(targets[0]));
                        if (fresh != null && (band[0] == null || windowChanged || !band[0].equals(fresh))) {
                            band[0] = fresh;
                            bandFromBar[0] = true;
                            synchronized (BANDS) { BANDS.put(act, band[0]); }
                            applyGeometry(act, iso, backdrop, band[0], tabCount(targets[0]));
                        }
                    } else if (band[0] == null || windowChanged) {
                        band[0] = measureBand(act, currentBar, iso.view(), tabCount(targets[0]));
                        bandFromBar[0] = false;
                        synchronized (BANDS) { BANDS.put(act, band[0]); }
                        if (band[0] != null) applyGeometry(act, iso, backdrop, band[0], tabCount(targets[0]));
                    }

                    // 广播丢了也能兜住：设置页在模块进程，这边用远程配置比版本号。
                    // 性能优化：设置同步每拍→25 拍（5s），沉降期不跑。
                    if (++pollTick[0] % 25 == 0 && !perfSettling(act)
                            && DockPrefs.syncFromModule(act)) {
                        Glass.log("设置:检测到新配置，重新应用");
                        band[0] = measureBand(act, currentBar, iso.view(), tabCount(targets[0]));
                        if (band[0] != null) {
                            applyGeometry(act, iso, backdrop, band[0], tabCount(targets[0]));
                        }
                    }

                    // refreshTabs 移到显隐之后：先显隐后刷新，
                    // 角标/tab 全扫不许挡在返回摆回前面。
                    // 常驻模式：这一轮显不显示玻璃，原生底栏都保持压掉。
                    // 从聊天页 / 别的 tab 回来时它不会再闪一下，观感才像"原生本来就不存在"。
                    if (currentBar != null && currentBar.getVisibility() == View.VISIBLE
                            && !WechatSelfMask.masked(currentBar)) {
                        maskBar(currentBar, act);
                    }
                    // 底栏正常改尺寸（转屏/主题）后刷新防塌陷登记值。
                    if (currentBar != null) WxLayoutGuard.refreshBarPlaceholder(currentBar);

                    // 原生底栏还在、还有实体，就显示；不然收起来。
                    // 前台必须是首页：聊天页 / 添加朋友页 / 扫一扫压上来时一律收起。
                    //
                    // 两路判断叠一起，谁先拿到算谁：
                    //   1) 系统记的 mResumedActivity（最准，和微信怎么写生命周期无关）；
                    //   2) 我们自己记的 TOP（读不到上面那个字段时兜底）。
                    Activity resumed = resumedActivity();
                    Activity top = resumed != null ? resumed : TOP;
                    boolean otherOnTop = top != null && top != act
                            && !top.isFinishing() && !top.isDestroyed();
                    boolean mainTitleNow = hasMainTitle(decor);
                    // 钩子全挂上（5/5）：聊天页由信号层管（进入当帧收 + CHAT_HIDDEN 记账），
                    // 这里不再每轮扫全树按「聊天输入框」推测聊天页 —— 那正是「点进聊天慢一拍」的来源，
                    // 也是用户点名要删的并行判据。isBlockedPage(top) 的类名快判仍在（添加朋友 /
                    // 选联系人等没有钩子的页面还要靠它），它不是扫树。
                    boolean hookSignals = WxNativePages.signalsActive();
                    boolean chatHiddenFlag;
                    synchronized (CHAT_HIDDEN) { chatHiddenFlag = CHAT_HIDDEN.containsKey(act); }
                    boolean chatInputOnScreen = !hookSignals && hasChatInput(decor);
                    boolean chatOpen = !hookSignals && !isContactsPage(decor)
                            && !mainTitleNow && chatInputOnScreen;
                    boolean nonMain = hasNonMainPageTitle(decor);
                    boolean mainTitle = hasMainTitle(decor);
                    boolean explicitSub = hasExplicitNonMainTitle(decor);
                    if (chatOpen || (explicitSub && !mainTitleNow)) {
                        SUB_PAGE = true;
                    } else if (mainTitle) {
                        // 主 tab 标题优先：列表里“微信运动”这种文字不能被当成二级页标题。
                        SUB_PAGE = false;
                    } else if (nonMain) {
                        SUB_PAGE = true;
                    }
                    // 主标题还在时，顶部同名文字更可能是首页列表行/＋菜单，
                    // 不能当二级页硬拦；真二级页整页替换后主标题已换掉。
                    // 添加朋友页判据本身已与＋菜单区分（页独有入口/标题带），
                    // 不能再被可能残留的主标题一票否决——ae9033e 后真机
                    // 添加朋友页 Dock 不收，就是主标题排除+居中标题+独有入口
                    // 三道闸叠太严。已知二级页标题仍要主标题不在才硬拦，
                    // 防首页列表行同名文字误收。
                    boolean knownSubNow = isAddFriendPage(decor)
                            || (!mainTitleNow && isKnownSubPage(decor));
                    boolean mainTab = isOnMainTab(act, decor);
                    if (knownSubNow) {
                        chatOpen = false;
                        explicitSub = true;
                        SUB_PAGE = true;
                    } else if (isContactsPage(decor) || (mainTab && !chatOpen)) {
                        chatOpen = false;
                        SUB_PAGE = false;
                        NON_HOST = false;
                    }
                    // 主标题降级：主标题认不到但负判据全无+底栏可见，
                    // 确认首页，清软判据与 NON_HOST（旧写法主标题恒
                    // 认不到时 SUB_PAGE/NON_HOST 卡死、warm 恒假）。
                    // 别的页面真在前台（otherOnTop）时不确认。
                    boolean negativeHome = !mainTitleNow && !otherOnTop
                            && !knownSubNow
                            && negativeHomeConfirmed(act, decor, currentBar);
                    if (negativeHome) {
                        SUB_PAGE = false;
                        SUB_HITS = 0;
                        NON_HOST = false;
                    }
                    // 添加朋友 / 扫一扫 / 手机联系人这些页：只要认出来就当轮拦，
                    // 不再走「连续两轮（400ms）才认」的软判据 —— 那 400ms 就是用户看到的
                    // 「添加朋友页上 Dock 先冒出来、再收下去」。
                    boolean hardSub = knownSubNow;
                    boolean strongBlocked = chatOpen || otherOnTop || hardSub
                            || (top != null && isBlockedPage(top));
                    // SUB_PAGE 是「按标题 / 树形状推断出来的二级页」，判错一帧就会把 Dock
                    // 打掉再长回来 —— 用户看到的就是「从某些界面返回时闪一下」。
                    // 所以这条软判据要连续两轮成立才生效，强判据（聊天页 / 换页面 / 被盖住）照旧立刻收。
                    if (SUB_PAGE) SUB_HITS++;
                    else SUB_HITS = 0;
                    boolean blocked = strongBlocked || (SUB_PAGE && SUB_HITS >= 2);
                    boolean active = !otherOnTop && !blocked && !NON_HOST;

                    boolean covered;
                    synchronized (COVERED) {
                        Boolean flag = COVERED.get(act);
                        covered = flag != null && flag;
                    }
                    Boolean focusFlag;
                    synchronized (FOCUSED) { focusFlag = FOCUSED.get(act); }
                    long resumedAt;
                    synchronized (RESUMED_AT) {
                        Long value = RESUMED_AT.get(act);
                        resumedAt = value == null ? 0L : value;
                    }
                    boolean justResumed = SystemClock.uptimeMillis() - resumedAt < 1500L;
                    // 焦点只看真实状态：以前 focusFlag 为空就当"有焦点"，导致页面被盖住
                    // 之后仍然算前台，Dock 死活不收。现在没焦点就是没焦点。
                    boolean focused = act.hasWindowFocus()
                            || Boolean.TRUE.equals(focusFlag);
                    // 窗口本身可见（不是切到后台、不是被整页盖住）。
                    // 用 decor 判而不是用玻璃层自己判：玻璃层可能还挂在旧树上。
                    boolean windowVisible = decor.isAttachedToWindow()
                            && decor.getWindowVisibility() == View.VISIBLE;
                    // 前台判定：焦点最准，但微信从后台回来时焦点比窗口可见晚一拍，
                    // 以前只认焦点 → 回来那几秒 Dock 不出现，看着就像"退后台就没了"。
                    // 现在补一条兜底：窗口自己可见 + 系统记的前台就是首页 + 没被大弹层盖住。
                    boolean front = !covered
                            && (focused || justResumed || (windowVisible && top == act));
                    boolean strictShow = active && front && windowVisible
                            && currentBar != null
                            && currentBar.isAttachedToWindow()
                            && currentBar.getVisibility() == View.VISIBLE
                            // 主动接管后原生底栏本来就被压成 alpha=0；
                            // 不能用“原生 alpha”来判断要不要显示 Dock，
                            // 否则切到通讯录时新底栏原始 alpha=0，Dock 会直接消失。
                            && (WechatSelfMask.masked(currentBar)
                            || WechatSelfMask.effectiveAlpha(currentBar) > 0.01f)
                            && currentBar.getWidth() > 0;
                    boolean returning = justReturned(act);
                    // 刚回到首页：不等底栏量尺寸 / 等焦点，直接摆出来。
                    // 这里只让"强判据"拦（聊天页真的在前台 / 被大弹层盖住），
                    // 按标题推出来的软判据（SUB_PAGE）不拦 —— 它就是频繁进出时
                    // "收一下又摆出来"的那一下闪。
                    boolean homeConfirmed = (mainTitleNow || negativeHome) && !chatOpen
                            && !chatInputOnScreen && !chatHiddenFlag
                            && !strongBlocked && !otherOnTop;
                    // 已确认回到首页时，上一页留下的显示锁当场作废：
                    // 锁是防转场闪的，不是让已回首页的 Dock 再等 700ms。
                    boolean lockBlocks = showLocked(act)
                            && !(returning && homeConfirmed);
                    boolean warmShow = returning && !otherOnTop && !NON_HOST
                            && !strongBlocked && !covered && !lockBlocks && !chatHiddenFlag;
                    // 回首页的"放宽判据"也要连续两轮成立才真的摆出来：
                    // 频繁进出聊天页时，返回动画里那一帧判据还没稳住，
                    // 这时候摆出来、下一轮又收掉，就是用户看到的那一下闪。
                    //
                    // 但用户报的「返回聊天列表 Dock 出来慢一拍」也是这两轮造成的
                    // （两轮 = 400ms）。首页标题已经回来、聊天输入框也不在屏上，
                    // 就是真的回到列表了 —— 这种明确的情况当轮直接摆，不再等第二轮。
                    if (warmShow) {
                        warmStreak[0]++;
                        boolean homeReady = (mainTitleNow || negativeHome)
                                && !chatOpen && !chatInputOnScreen;
                        if (!homeReady && warmStreak[0] < 2) warmShow = false;
                    } else {
                        warmStreak[0] = 0;
                    }
                    boolean wantShow = (strictShow || warmShow) && !lockBlocks;
                    // 返回键/返回箭头已同帧摆回：退场动画里聊天输入框
                    // 还在屏上、主标题还没回来，900ms 内轮询不许再收，
                    // 否则摆回一下又被打掉（返回闪/不出现）。大弹层和
                    // 别的页面压上来仍照常收。
                    long backAt;
                    synchronized (BACK_RETURN_AT) {
                        Long v = BACK_RETURN_AT.get(act);
                        backAt = v == null ? 0L : v;
                    }
                    boolean backGrace = backAt > 0L
                            && SystemClock.uptimeMillis() - backAt < BACK_GRACE_MS;
                    boolean topExiting = top != null && top != act
                            && (top.isFinishing() || top.isDestroyed());
                    // 聊天页真还在前台（没退场）仍保护：宽限不强摆、
                    // 不拦 hideNow，返回信号误发（关面板等）能收回。
                    boolean chatStillOnTop = otherOnTop && isBlockedPage(top);
                    if (!wantShow && backGrace
                            && !covered && !knownSubNow && !explicitSub
                            && !chatOpen && !chatInputOnScreen
                            && (!otherOnTop || topExiting)) {
                        // 退场期 top 还是聊天页但已 finishing：旧宽限
                        // 要求 !otherOnTop 在退场期失效，已摆回的 Dock
                        // 被 poll hideNow 打掉重置 HIDDEN_AT+150ms 锁，
                        // 只剩 900ms 自愈+200ms 轮询≈1050ms。
                        wantShow = true;
                    }
                    // 小程序 / 小程序列表在前台：整条让开、采样全停。
                    // 这一页不在微信首页的视图树里，继续判据只会认错、继续采样只会拍到别人的窗口。
                    if (THIRD_PARTY) {
                        if (iso.view().getVisibility() == View.VISIBLE) {
                            hideNow(act);
                            setShield(act, false);
                        }
                        backdrop.setActive(false);
                        if (pulseAlive(act)) MAIN.postDelayed(this, POLL_MS);
                        return;
                    }
                    // 宽限期 poll 不许 hideNow：判据没稳住时保持现状，
                    // 不重置 HIDDEN_AT/显示锁。聊天页真在前台/大弹层除外。
                    boolean graceHold = backGrace && !covered && !chatStillOnTop;
                    // 返回不出现自愈：首页前台+主标题在+原生底栏可见+
                    // 无聊天输入框，Dock 却藏着超过 600ms——任何锁/软判据/
                    // 焦点判据卡住都不许再拦，强制摆回并打诊断原因。
                    // 主标题认不到不许成为不出现的理由（0.2.49 日志
                    // 返回被拦 mainTitle=false 卡了 79s）：无聊天输入框/
                    // 聊天节点/添加朋友/明确二级标题、首页在前台、藏了
                    // 超过 900ms 就强制摆回；主标题在时仍是 600ms。
                    if (!wantShow && !chatInputOnScreen && !explicitSub
                            && !knownSubNow && !otherOnTop && !covered
                            && currentBar != null
                            && currentBar.getVisibility() == View.VISIBLE
                            && iso.view().getVisibility() != View.VISIBLE
                            // 钩子上线时用信号层的「聊天中」记账当闸，不再扫树找聊天节点。
                            && !(hookSignals ? chatHiddenFlag : chatProbePresent(decor))) {
                        long hiddenAt;
                        synchronized (HIDDEN_AT) {
                            Long v = HIDDEN_AT.get(act);
                            hiddenAt = v == null ? 0L : v;
                        }
                        long healAfterMs = (mainTitleNow || negativeHome) ? 600L : 900L;
                        if (hiddenAt > 0L
                                && SystemClock.uptimeMillis() - hiddenAt > healAfterMs) {
                            Glass.log("底栏:返回不出现自愈强制摆回 hiddenMs="
                                    + (SystemClock.uptimeMillis() - hiddenAt)
                                    + " lockBlocks=" + lockBlocks
                                    + " strict=" + strictShow + " warm=" + warmShow
                                    + " active=" + active + " front=" + front
                                    + " blocked=" + blocked + " NON_HOST=" + NON_HOST
                                    + " SUB_PAGE=" + SUB_PAGE + " SUB_HITS=" + SUB_HITS);
                            NON_HOST = false; SUB_PAGE = false; SUB_HITS = 0;
                            synchronized (SHOW_LOCK) { SHOW_LOCK.remove(act); }
                            // 自愈写 RETURN_AT+宽限锁存防振荡：不写
                            // 下一轮判据没稳住又 hideNow、自愈再摆回。
                            latchBackReturn(act);
                            wantShow = true;
                        }
                    }
                    if (returning && !wantShow) {
                        diagReturnBlocked(act, "poll strict=" + strictShow
                                + " warm=" + warmShow + " active=" + active
                                + " front=" + front + " covered=" + covered
                                + " lockBlocks=" + lockBlocks
                                + " strongBlocked=" + strongBlocked
                                + " otherOnTop=" + otherOnTop + " NON_HOST=" + NON_HOST
                                + " mainTitle=" + mainTitleNow
                                + " chatInput=" + chatInputOnScreen);
                    }

                    // 显隐跟实际画面对齐，而不是跟一个一次性的布尔位：
                    // 从聊天页回来时玻璃层可能已经被上一步设成 GONE，只看布尔位就不会再显示。
                    boolean visible = iso.view().getVisibility() == View.VISIBLE
                            && iso.view().getAlpha() > 0.5f;
                    if (wantShow) {
                        synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(act); }
                        if (!visible) {
                            shown[0] = true;
                            // 从聊天页 / 二级页刚回来：直接瞬间显示。
                            // 这里再放一次淡入，用户看到的就是"dock 闪一下"。
                            animate(iso.view(), true, returning || returningSoon(act));
                        }
                        // 每一轮都确认一次原生底栏是藏着的：微信自己会时不时把 alpha 还原。
                        if (!WechatSelfMask.masked(currentBar)) maskBar(currentBar, act);
                        setShield(act, true);
                    } else if (graceHold) {
                        // 返回宽限期内判据还没稳住：不 hideNow、不重置
                        // HIDDEN_AT/锁，保持现状等退场走完。
                        diagSignalReject(act, "poll", "back-grace-hold"
                                + " otherOnTop=" + otherOnTop
                                + " strongBlocked=" + strongBlocked
                                + " knownSub=" + knownSubNow
                                + " chatOpen=" + chatOpen);
                    } else if (returning && !strongBlocked && !otherOnTop && !NON_HOST) {
                        // 回首页的这一瞬判据还没稳住：既不解散也不补，保持当前的样子，
                        // 省掉一次"收起来再摆出来"的多余动作。
                    } else if (visible || iso.view().getVisibility() == View.VISIBLE) {
                        shown[0] = false;
                        hideNow(act);
                        setShield(act, false);
                        if (blocked) {
                            Glass.warnOnce("dock-hide-blocked-" + top.getClass().getName(),
                                    "底栏:聊天/添加朋友页在前台（"
                                            + top.getClass().getSimpleName() + "），已收起");
                        } else if (top != null && top != act) {
                            // 让日志说清楚是谁把 Dock 顶掉的，下次看日志就知道判断链对不对。
                            Glass.warnOnce("dock-hide-" + top.getClass().getName(),
                                    "底栏:前台是 " + top.getClass().getSimpleName() + "，已收起");
                        } else if (covered) {
                            Glass.warnOnce("dock-hide-covered",
                                    "底栏:大弹层打开中，已收起");
                        }
                    }
                    backdrop.setActive(wantShow);
                    refreshTabs(act, iso, targets[0]);

                    if (band[0] != null) {
                        backdrop.setRegion(inWindow(iso.view(), band[0]));
                        // 性能优化：采样泵隔拍且沉降期延后。
                        if (pollTick[0] % 2 == 0) backdrop.pump(); // 采样泵不沉降延后：玻璃模糊跟画面（审计恢复）
                    }
                    if (pulseAlive(act)) MAIN.postDelayed(this, POLL_MS);
                } catch (Throwable t) {
                    Glass.warnOnce("poll-fail", "Dock 轮询出错: " + t);
                    if (pulseAlive(act)) MAIN.postDelayed(this, POLL_MS);
                }
            }
        };

        synchronized (POLLERS) { POLLERS.put(act, poll); }
        pulse(act);
        MAIN.post(poll);

        // 看门狗：玻璃两秒多还没画出来，就把微信原生底栏原样还回去，绝不留下"两条栏都没了"。
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!live[0]) return;
                // 这个看门狗只负责自己安装的那一层。旧安装留下的看门狗
                // 不能把后来新挂上的 Dock 拆掉，否则会原生/玻璃来回闪。
                DockLayer current;
                synchronized (OVERLAYS) { current = OVERLAYS.get(act); }
                if (current != iso) return;
                if (iso.hasDrawn()) return;
                live[0] = false;
                MAIN.removeCallbacks(poll);
                boolean wasFallback;
                synchronized (FORCE_FALLBACK) {
                    wasFallback = Boolean.TRUE.equals(FORCE_FALLBACK.get(act));
                }
                if (wasFallback) {
                    teardown(act, "兜底玻璃超时没画出来");
                    Glass.warn("底栏:兜底玻璃也没画出来，已恢复微信原生底栏");
                    return;
                }
                // Compose 层静默没画出来（isBroken 也没置位）时，此前只拆掉
                // 还原原生栏、再也不重装，用户看到的就是「打开微信没有 Dock」。
                // 现在同 isBroken 路径：切 Canvas 兜底重装一次。
                synchronized (FORCE_FALLBACK) { FORCE_FALLBACK.put(act, Boolean.TRUE); }
                teardown(act, "玻璃超时没画出来，切换兜底");
                Glass.warn("底栏:玻璃超时没画出来，切换 Canvas 兜底重装");
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        attempt(act, 0);
                    }
                }, 300L);
            }
        }, WATCHDOG_MS);

        return true;
    }

    /** 去掉标题末尾的未读角标，例如 微信(2) / 微信(99) / 微信 3。 */
    private static String cleanTitle(String text) {
        if (text == null) return "";
        String s = text.trim();
        s = s.replaceAll("\\s*\\(\\d+\\)\\s*$", "");
        s = s.replaceAll("\\s+\\d+$", "");
        return s.trim();
    }

    /**
     * 文字是否落在顶部标题栏的居中标题位。二级页标题居中；首页列表行
     * （微信支付/微信团队/群聊等）左对齐贴头像，＋菜单条目在标题栏下方，
     * 都不该被当成二级页标题拦 Dock（返回有时不出现的一道闸）。
     */
    private static boolean isCenteredTitle(Scan s, int i, View root) {
        int limit = s.statusH + (int) (64 * root.getResources().getDisplayMetrics().density);
        int x = s.xs.get(i);
        int y = s.ys.get(i);
        return y >= s.statusH && y < limit && x > s.w * 0.25f && x < s.w * 0.75f;
    }

    /** 明确知道是二级页的居中标题。 */
        private static boolean hasExplicitNonMainTitle(View root) {
        // 通讯录列表里本身就有「群聊」「新的朋友」这些词，不能当二级页标题。
        if (isContactsPage(root)) return false;
        Scan s = scan(root);
        for (int i = 0; i < s.texts.size(); i++) {
            if (!isCenteredTitle(s, i, root)) continue;
            if (inSet(s.texts.get(i), SUB_TITLES)) return true;
        }
        return false;
    }

    /** 顶部是否还是「微信 / 通讯录 / 发现 / 我」主 tab 标题。 */
        private static boolean hasMainTitle(View root) {
        Scan s = scan(root);
        int limit = (int) (s.h * 0.18f);
        for (int i = 0; i < s.texts.size(); i++) {
            if (s.ys.get(i) >= limit) continue;
            String base = cleanTitle(s.texts.get(i));
            if (base == null) continue;
            if (inSet(base, MAIN_TITLES)
                    || inSet(base.toLowerCase(java.util.Locale.ROOT), MAIN_TITLES)) {
                return true;
            }
        }
        return false;
    }

    /** 添加朋友 / 发起群聊这类二级页没有底部输入框，但顶部标题不是主 tab。 */
        private static boolean hasNonMainPageTitle(View root) {
        Scan s = scan(root);
        int limit = (int) (s.h * 0.22f);
        int centerLimit = s.statusH + (int) (80 * root.getResources().getDisplayMetrics().density);
        for (int i = 0; i < s.texts.size(); i++) {
            if (s.ys.get(i) >= limit) continue;
            String t = s.texts.get(i);
            String base = cleanTitle(t);
            if (base != null && (inSet(base, MAIN_TITLES)
                    || inSet(base.toLowerCase(java.util.Locale.ROOT), MAIN_TITLES))) {
                continue;
            }
            if (inSet(t, SUB_TITLES) && isCenteredTitle(s, i, root)) return true;
            // 顶部居中的二级页标题：微信支付 / 服务号 / 公众号文章…
            int x = s.xs.get(i);
            if (x > s.w * 0.25f && x < s.w * 0.75f
                    && s.ys.get(i) < centerLimit && t.length() > 0 && t.length() <= 16) {
                return true;
            }
        }
        return false;
    }

    /** 聊天页底部一定有输入框；首页没有。用它判断当前是不是聊天 Fragment。 */

        private static boolean hasChatInput(View root) {
        if (!(root instanceof ViewGroup)) return false;
        Scan s = scan(root);
        return s.chatRoot || s.chatInput;
    }

    // ------------------------------------------------------------ 几何

    /** 原生底栏在窗口里的矩形；量不到就用窗口底部兜一个。 */
    private static Rect measureBand(Activity act, View bar, View overlay, int count) {
        Rect rect = null;
        if (bar != null && bar.isAttachedToWindow() && bar.getWidth() > 0) {
            rect = inWindow(bar, new Rect(0, 0, bar.getWidth(), bar.getHeight()));
        }
        if (rect != null && rect.width() > 0 && rect.height() > 0) return rect;

        int[] loc = new int[2];
        overlay.getLocationInWindow(loc);
        int w = overlay.getWidth() > 0 ? overlay.getWidth()
                : act.getResources().getDisplayMetrics().widthPixels;
        int h = overlay.getHeight() > 0 ? overlay.getHeight()
                : act.getResources().getDisplayMetrics().heightPixels;
        return new Rect(loc[0], loc[1] + h - dp(act, 56), loc[0] + w, loc[1] + h);
    }

    private static Rect inWindow(View v, Rect local) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        Rect out = new Rect(local);
        out.offset(loc[0], loc[1]);
        return out;
    }

    /** Dock 画几格：认出几个算几个，认不出来按微信默认的 4 格。 */
    private static int tabCount(List<View> items) {
        return items == null || items.size() < 3 ? com.hoverbar.app.apps.wechat.WxTabBar.defaultCount() : items.size();
    }

    private static int dp(Activity act, float value) {
        return (int) (value * act.getResources().getDisplayMetrics().density);
    }

    /**
     * 位置算法和 dydock 完全一致：
     * 胶囊按设置的高度 / 单格宽度算，整组按屏幕宽度居中，底部离手势条留间距。
     * 微信没有「＋」，所以 plusRect 给空矩形，渲染层自然不画那个圆球。
     */

    // ---------------------------------------------------- 轮询扫描：一轮只走一遍树

    /**
     * 一轮里要用到的所有「页面事实」的快照。
     *
     * 背景：微信首页的视图树有几万个节点。以前每 200ms 一轮的轮询里，标题判据、聊天判据、
     * 通讯录判据等各自把整棵树走一遍（预算 6000~12000），有的还一轮调两次，
     * 一秒就是十几万次视图访问 —— 用户看到的就是「微信怎么这么卡」。
     * 现在一轮只走一遍，事实收进这里，所有判据都从快照里读。
     */
    public static final class Scan {
        long at;
        int w;
        int h;
        int statusH;
        final java.util.ArrayList<String> texts = new java.util.ArrayList<String>();
        final java.util.ArrayList<Integer> xs = new java.util.ArrayList<Integer>();
        final java.util.ArrayList<Integer> ys = new java.util.ArrayList<Integer>();
        boolean chatInput;
        /** 树里有聊天页独有的节点（聊天列表 / 头像 / 输入栏容器）。 */
        boolean chatRoot;
    }

    private static final java.util.WeakHashMap<View, Scan> SCANS =
            new java.util.WeakHashMap<View, Scan>();
    /** 同一个窗口最多 200ms 扫一次：一轮轮询里的七八条判据共用这一份。 */
    private static final long SCAN_TTL_MS = 200L;

    public static Scan scan(View decor) {
        Scan s = new Scan();
        if (!(decor instanceof ViewGroup)) return s;
        long now = SystemClock.uptimeMillis();
        Scan cached;
        synchronized (SCANS) { cached = SCANS.get(decor); }
        int dw = decor.getWidth();
        int dh = decor.getHeight();
        if (cached != null && now - cached.at < SCAN_TTL_MS
                && cached.w == dw && cached.h == dh) {
            return cached;
        }
        s.at = now;
        s.w = dw;
        s.h = dh;
        try {
            if (decor.getContext() instanceof Activity) {
                Activity a = (Activity) decor.getContext();
                if (a.getWindow() != null && a.getWindow().getDecorView().getRootWindowInsets() != null) {
                    s.statusH = a.getWindow().getDecorView().getRootWindowInsets()
                            .getInsets(android.view.WindowInsets.Type.statusBars()).top;
                }
            }
        } catch (Throwable ignored) {
        }
        if (s.h <= 0) s.h = decor.getResources().getDisplayMetrics().heightPixels;
        if (s.w <= 0) s.w = decor.getResources().getDisplayMetrics().widthPixels;
        int bottomLimit = (int) (s.h * 0.78f);
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            java.util.IdentityHashMap<View, Boolean> seen = new java.util.IdentityHashMap<View, Boolean>();
            q.add(decor);
            int budget = 16000;
            int[] loc = new int[2];
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || seen.put(v, Boolean.TRUE) != null) continue;
                if (v.getClass().getName().startsWith(Glass.PKG)) continue;
                if (v instanceof android.widget.TextView && v.isShown()) {
                    CharSequence cs = ((android.widget.TextView) v).getText();
                    String t = cs == null ? "" : cs.toString().trim();
                    if (!t.isEmpty()) {
                        v.getLocationInWindow(loc);
                        if (loc[1] < bottomLimit) {
                            s.texts.add(t);
                            s.xs.add(loc[0]);
                            s.ys.add(loc[1]);
                        }
                    }
                }
                // 聊天输入框：真正的判据是「它属于聊天输入栏」（父容器类名带 chat/footer），
                // 或者下半屏、提示语是「按住 说话」这类。
                // 聊天页独有的节点：以前这是另一次 12000 预算的全树遍历，现在同一次走完。
                if (!s.chatRoot) {
                    String cn0 = v.getClass().getName();
                    if (cn0.contains("ChattingAvatar") || cn0.contains("MMChattingListView")
                            || cn0.contains("ChattingFooter") || cn0.contains("chatting.viewitems")) {
                        if (v.isShown() && v.getWidth() > 0 && v.getHeight() > 0) s.chatRoot = true;
                    }
                }
                if (!s.chatInput && v instanceof android.widget.EditText && v.isShown()
                        && v.getWidth() > 0 && v.getHeight() > 0) {
                    View p = v;
                    int guard = 0;
                    boolean hit = false;
                    while (p != null && guard++ < 7) {
                        String cn = p.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                        if (cn.contains("chat") || cn.contains("footer")) {
                            hit = true;
                            break;
                        }
                        Object parent = p.getParent();
                        p = parent instanceof View ? (View) parent : null;
                    }
                    if (!hit) {
                        v.getLocationInWindow(loc);
                        if (loc[1] > s.h * 0.55f) {
                            CharSequence hint = ((android.widget.EditText) v).getHint();
                            String h = hint == null ? "" : hint.toString();
                            if (h.contains("按住") || h.contains("说话") || h.contains("转文字")) {
                                hit = true;
                            }
                        }
                    }
                    if (hit) s.chatInput = true;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        View c = g.getChildAt(i);
                        if (c != null && !c.getClass().getName().startsWith(Glass.PKG)) q.add(c);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        synchronized (SCANS) { SCANS.put(decor, s); }
        return s;
    }

    private static final String[] MAIN_TITLES = {
            "微信", "通讯录", "发现", "我",
            "wechat", "chats", "contacts", "discover", "me"
    };
    private static final String[] SUB_TITLES = {
            "添加朋友", "发起群聊", "选择联系人", "新的朋友",
            "群聊", "微信支付", "微信团队", "微信运动"
    };

    private static boolean inSet(String t, String[] set) {
        if (t == null) return false;
        for (int i = 0; i < set.length; i++) {
            if (set[i].equals(t)) return true;
        }
        return false;
    }

    /** 顶部标题明确是二级页：微信运动/团队/支付/添加朋友等。 */
        /** 顶部标题明确是二级页：微信运动/团队/支付/添加朋友等。 */
    private static boolean isKnownSubPage(View decor) {
        Scan s = scan(decor);
        for (int i = 0; i < s.texts.size(); i++) {
            if (!isCenteredTitle(s, i, decor)) continue;
            String t = s.texts.get(i);
            if (t.equals("微信运动") || t.equals("微信团队")
                    || t.equals("微信支付") || t.equals("添加朋友")
                    || t.equals("发起群聊") || t.equals("选择联系人")) {
                return true;
            }
        }
        return false;
    }

    /** 添加朋友页是 LauncherUI 里的 Fragment，底栏选中项仍是微信，不能只看 tab。 */
        /** 添加朋友页是 LauncherUI 里的 Fragment，底栏选中项仍是微信，不能只看 tab。 */
    private static boolean isAddFriendPage(View decor) {
        // 与右上角「＋」菜单的区分靠形态，不靠主标题否决：
        // 菜单条目是发起群聊/添加朋友/扫一扫/收付款/帮助与反馈，
        // 没有添加朋友页独有入口（手机联系人/面对面建群/雷达），
        // 菜单里的「添加朋友」也在标题栏下方（菜单从标题栏下沿展开、
        // 它是第二条）。所以任一成立即整页：
        //   1) 标题带（状态栏下 64dp 内）出现「添加朋友」——整页标题，
        //      不要求居中（新版标题可能左对齐，4448fef 居中闸会漏）；
        //   2) 页独有入口出现一条——菜单和四个主 tab 都没有这些词，
        //      用 contains 容忍「雷达加朋友」这类改名。
        // ae9033e 的主标题排除+hits>=2 在真机把整页也排除了
        // （主标题残留/入口改名任一成立就漏），2026-12-19 用户报
        // 点添加朋友后 Dock 不收，故放宽到上面两路。
        Scan s = scan(decor);
        // ＋菜单组合在场就是菜单开着（叠在首页上），整页判据一律不成立，
        // 保住「＋菜单不隐藏 Dock」：菜单独有条目凑齐两条即认菜单。
        int menuHits = 0;
        for (int i = 0; i < s.texts.size(); i++) {
            String t = s.texts.get(i);
            if (t.equals("发起群聊") || t.equals("收付款")
                    || t.equals("帮助与反馈")) menuHits++;
        }
        if (menuHits >= 2) return false;
        int titleLimit = s.statusH
                + (int) (64 * decor.getResources().getDisplayMetrics().density);
        for (int i = 0; i < s.texts.size(); i++) {
            String t = s.texts.get(i);
            int y = s.ys.get(i);
            if (y >= s.statusH && y < titleLimit
                    && (t.equals("添加朋友") || t.equals("Add Friends")
                    || t.equals("Add Contacts"))) {
                Glass.warnOnce("add-friend-title",
                        "底栏:添加朋友页标题命中，Dock 收起");
                return true;
            }
            if (t.contains("手机联系人") || t.contains("面对面")
                    || t.contains("雷达")) {
                Glass.warnOnce("add-friend-entry",
                        "底栏:添加朋友页独有入口命中（" + t + "），Dock 收起");
                return true;
            }
        }
        return false;
    }

    /** 通讯录页会强制软件渲染，Compose 的 RuntimeShader 不能用。 */
        /** 通讯录页会强制软件渲染，Compose 的 RuntimeShader 不能用。 */
    private static boolean isContactsPage(View decor) {
        Scan s = scan(decor);
        int limit = (int) (s.h * 0.18f);
        for (int i = 0; i < s.texts.size(); i++) {
            if (s.ys.get(i) >= limit) continue;
            String base = s.texts.get(i).replaceAll("\\s*\\(\\d+\\)\\s*$", "").trim();
            if (base.equals("通讯录") || base.equals("Contacts")) return true;
        }
        return false;
    }

    /** 当前是不是四个主 tab（微信/通讯录/发现/我）之一；底栏选中项最可靠。 */
    private static boolean isOnMainTab(Activity act, View decor) {
        try {
            if (!(decor instanceof ViewGroup)) return false;
            // 底栏节点是缓存的：以前这里每 200ms 全树找一遍（预算 20 万节点），
            // 光这一条就够把微信拖卡。只有缓存失效 / 节点掉出窗口才重新找。
            ViewGroup bar;
            synchronized (BARS) { bar = BARS.get(act); }
            if (bar == null || !bar.isAttachedToWindow() || bar.getWidth() <= 0) {
                ViewGroup found = com.hoverbar.app.apps.wechat.WxTabBar.find((ViewGroup) decor, act);
                if (found == null) return false;
                bar = found;
                synchronized (BARS) { BARS.put(act, bar); }
            }
            List<View> items = com.hoverbar.app.apps.wechat.WxTabBar.items(bar);
            if (items == null || items.size() < 3) return false;
            int idx = com.hoverbar.app.apps.wechat.WxTabBar.selectedIndex(items);
            return idx >= 0 && idx < items.size();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 深浅判定缓存：[判定时刻, 1=深/0=浅]，700ms 内不重判（同其它 19 家）。 */
    private static final WeakHashMap<Activity, long[]> DARK_CACHE = new WeakHashMap<>();

    /**
     * 宿主此刻是不是深色（2026-12-19 补齐：微信以前只看系统夜间模式，
     * 微信内单独切深色、系统浅色时 Dock 深浅和微信对不上；其它 19 家
     * 早已是这套）。顺序：原生底栏文字色优先（文字浅=深色主题，不受
     * 聊天背景图/朋友圈照片影响）→ 采样帧明暗（灰区不表态防抖）→
     * 底栏纯色底 → 系统栏标志 → 系统夜间模式最后兜底。只在微信分类内补。
     */
    private static boolean hostDark(Activity act, WechatBackdrop backdrop) {
        long now = SystemClock.uptimeMillis();
        synchronized (DARK_CACHE) {
            long[] cached = DARK_CACHE.get(act);
            if (cached != null && now - cached[0] < 700L) return cached[1] == 1L;
        }
        boolean dark;
        try {
            ViewGroup bar;
            synchronized (BARS) { bar = BARS.get(act); }
            Boolean byInk = darkByBarInk(bar);
            if (byInk != null) {
                dark = byInk;
            } else {
                Boolean fromFrame = frameDark(backdrop);
                Integer solid = solidBg(bar);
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
        synchronized (DARK_CACHE) {
            DARK_CACHE.put(act, new long[]{now, dark ? 1L : 0L});
        }
        return dark;
    }

    private static Boolean darkByBarInk(ViewGroup bar) {
        if (bar == null) return null;
        List<View> items = WxTabBar.items(bar);
        if (items == null || items.isEmpty()) return null;
        float sum = 0f;
        int n = 0;
        for (int i = 0; i < items.size() && n < 6; i++) {
            int c = anyTextColor(items.get(i));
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

    private static Boolean frameDark(WechatBackdrop backdrop) {
        if (backdrop == null) return null;
        try {
            Bitmap b = backdrop.bitmap();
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

    private static void applyGeometry(Activity act, DockLayer iso, WechatBackdrop backdrop,
                                      Rect bandRect, int count) {
        if (iso == null || bandRect == null) return;
        try {
            // 隐藏玻璃已从设置里去掉：材质固定成默认那一档。
            boolean wechatDark = hostDark(act, backdrop);
            iso.setAppearance(false, wechatDark ? 2 : 1);
            iso.setSelectedLabelColor(WechatAssets.selectedLabelColor());

            int[] overlayLoc = new int[2];
            iso.view().getLocationInWindow(overlayLoc);

            float density = act.getResources().getDisplayMetrics().density;
            int tabs = Math.max(1, count);
            int bandTop = bandRect.top - overlayLoc[1];
            int edge = (int) (DockPrefs.sideMarginDp(tabs) * density);
            int pill = (int) (DockPrefs.HEIGHT_DP * density);

            int baseWidth = iso.view().getWidth() > 0 ? iso.view().getWidth() : bandRect.width();
            if (baseWidth <= 0) baseWidth = bandRect.width();
            int available = baseWidth - edge * 2;
            if (available <= 0) return;
            // 和 Kyant 一致：Dock 占「屏幕宽 - 左右留白」，tab 在这个宽度里均分。
            // 格子在留白后的宽度里均分。
            int tabsWidth = available;
            if (tabsWidth <= 0) return;
            int left = edge + Math.max(0, (available - tabsWidth) / 2);
            int gapPx = (int) (DockPrefs.BOTTOM_GAP_DP * density);
            int top = bandTop + bandRect.height() - gapPx - pill;

            // 以窗口可见区域底边为基准算位置，离底固定 8dp。
            // 之前用原生底栏底边再让导航栏 clamp 覆盖，离底距离对不上。
            try {
                Rect visible = new Rect();
                View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
                if (decor != null) {
                    decor.getWindowVisibleDisplayFrame(visible);
                    int visibleBottom = visible.bottom - overlayLoc[1];
                    if (visibleBottom > 0) {
                        top = visibleBottom - gapPx - pill;
                    }
                }
            } catch (Throwable ignored) {
            }

            int overlayHeight = iso.view().getHeight();
            int navBottom = navigationBarInsetBottom(act);
            if (overlayHeight > 0 && navBottom > 0) {
                int limit = overlayHeight - navBottom - pill;
                if (top > limit) top = limit;
            }

            Rect tabsRect = new Rect(left, top, left + tabsWidth, top + pill);
            Rect plusRect = new Rect(); // 微信没有「＋」
            int pad = (int) (40f * density);
            Rect region = new Rect(tabsRect.left - pad, top - pad,
                    tabsRect.right + pad, top + pill + pad);
            Rect regionInWindow = new Rect(region);
            regionInWindow.offset(overlayLoc[0], overlayLoc[1]);

            if (backdrop != null) backdrop.setRegion(regionInWindow);
            iso.setGeometry(region, tabsRect, plusRect);

            // 挡板跟着原生底栏那一条走：位置/尺寸变了才改，不要每帧写 LayoutParams。
            View shield;
            synchronized (SHIELDS) { shield = SHIELDS.get(act); }
            if (shield != null && bandRect.height() > 0 && bandRect.width() > 0) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) shield.getLayoutParams();
                int shTop = bandRect.top - overlayLoc[1];
                int shHeight = bandRect.height();
                if (lp.width != bandRect.width() || lp.height != shHeight
                        || lp.topMargin != shTop || lp.leftMargin != 0) {
                    lp.width = bandRect.width();
                    lp.height = shHeight;
                    lp.topMargin = shTop;
                    lp.leftMargin = 0;
                    WxLayoutGuard.applyLayoutParams(shield, lp);
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("iso-geometry", "玻璃定位失败: " + t);
        }
    }

    private static int navigationBarInsetBottom(Activity act) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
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

    // ------------------------------------------------------------ 图标 / 选中态

        /**
     * 图标缓存：微信一格两套（线性 / 实心），只在「格子换人 / 选了别的 tab / 深浅色变了 /
     * 标签开关变了」时才重取。
     *
     * 以前这里每 200ms 就把四个格子各画一遍、再逐像素扫一遍（每格几万次 getPixel），
     * 一秒钟几十兆的临时位图 —— 用户那边就是「微信怎么这么卡」。现在签名不变直接返回，
     * 连 setTabs 都不调（调了会让 Compose 重组一次）。
     */
    private static final class IconCache {
        DockLayer layer;
        int sig;
        int count;
        long at;
        /** 性能优化：角标/图标缓存，沉降期沿用不重扫不重建。 */
        int[] badges;
        String[] badgeTexts;
        Bitmap[] badgeImages;
        Bitmap[] icons;
        Bitmap[] fills;
        boolean[] keep;
        /** 刚切完 tab 的 0.7 秒内宿主还在换图标：这段时间多抓两轮，别把线框当实心存下来。 */
        long settleAt;
    }

    private static final java.util.WeakHashMap<Activity, IconCache> ICONS =
            new java.util.WeakHashMap<Activity, IconCache>();
    /** 性能优化沉降期：冷启动挂载后 1.8s/切格后 450ms 延后重活。 */
    private static final java.util.WeakHashMap<Activity, Long> PERF_SETTLE =
            new java.util.WeakHashMap<Activity, Long>();
    private static boolean perfSettling(Activity act) {
        synchronized (PERF_SETTLE) {
            Long until = PERF_SETTLE.get(act);
            return until != null && SystemClock.uptimeMillis() < until;
        }
    }
    private static void perfSettle(Activity act, long ms) {
        synchronized (PERF_SETTLE) {
            long until = SystemClock.uptimeMillis() + ms;
            Long old = PERF_SETTLE.get(act);
            if (old == null || old < until) PERF_SETTLE.put(act, until);
        }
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
                        || WechatSelfMask.effectiveAlpha(v) <= 0.02f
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
                Glass.log("微信:角标识别 " + key);
            }
            return result;
        } catch (Throwable t) {
            Glass.warnOnce("badge-scan-微信",
                    "微信角标扫描失败 label=" + label + ": " + t);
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

/** 落点门（2026-12-19 用户清单）：微信接微信/通讯录/发现三格，我格不接。没念到的格一律不接。 */
    private static boolean badgeIsMessageTab(String label) {
        if (label == null) return false;
        String s = label.trim();
        if (s.equals("微信") || s.equals("通讯录") || s.equals("发现")) return true;
        String low = s.toLowerCase(java.util.Locale.ROOT);
        return low.equals("wechat") || low.equals("chats")
                || low.equals("contacts") || low.equals("discover");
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
            List<Activity> acts;
            synchronized (OVERLAYS) { acts = new ArrayList<Activity>(OVERLAYS.keySet()); }
            for (int i = 0; i < acts.size(); i++) {
                Activity a = acts.get(i);
                DockLayer iso = OVERLAYS.get(a);
                if (iso == null) continue;
                try {
                    refreshTabs(a, iso, ITEMS.get(a));
                } catch (Throwable ignored) {
                }
            }
        }
    };

    /** 0.2.97：宿主底栏类写入角标（LauncherUIBottomTabView.k/j/i/l 数字、f/h 红点）回调。 */
    static void onNativeBadgePulse(String source) {
        if (badgeSignalPending) return;
        badgeSignalPending = true;
        MAIN.post(BADGE_SIGNAL_RUN);
    }

    /** 由 WxBadgeSignal 的宿主写入钩子回调（主线程）。只认底栏格子子树里的改动。 */
    static void onNativeBadgeChanged(View v) {
        if (v == null) return;
        try {
            boolean hit = false;
            synchronized (ITEMS) {
                for (java.util.Map.Entry<Activity, List<View>> e : ITEMS.entrySet()) {
                    List<View> items = e.getValue();
                    if (items == null) continue;
                    ViewGroup bar = BARS.get(e.getKey());
                    if (inTabsTree(items, bar, v)) { hit = true; break; }
                }
            }
            if (!hit) return;
            if (badgeSignalPending) return;
            badgeSignalPending = true;
            MAIN.post(BADGE_SIGNAL_RUN);
        } catch (Throwable ignored) {
        }
    }

    private static boolean inTabsTree(List<View> items, ViewGroup bar, View v) {
        View p = v;
        for (int i = 0; p != null && i < 16; i++) {
            for (int k = 0, n = items.size(); k < n; k++) {
                if (items.get(k) == p) return true;
            }
            if (p == bar) return false;
            ViewParent par = p.getParent();
            p = par instanceof View ? (View) par : null;
        }
        return false;
    }

    private static void refreshTabs(Activity act, DockLayer iso, List<View> items) {
        if (iso == null) return;
        try {
            int count = tabCount(items);
            if (items == null || items.size() < 3) {
                // 格子还没认出来：用微信那四个默认标签兜着，别让 Dock 空着。
                String[] labels = new String[count];
                Bitmap[] icons = new Bitmap[count];
                Bitmap[] fills = new Bitmap[count];
                boolean[] keep = new boolean[count];
                float density = act.getResources().getDisplayMetrics().density;
                for (int i = 0; i < count; i++) {
                    labels[i] = com.hoverbar.app.apps.wechat.WxTabBar.defaultLabel(i);
                    // 格子还没认出来也照画：形状按微信原生那四颗的顺序兜底。
                    icons[i] = WechatHostIcons.line(Hosts.WX, com.hoverbar.app.apps.wechat.WxTabBar.defaultLabel(i), i, count, density);
                    fills[i] = WechatHostIcons.fill(Hosts.WX, com.hoverbar.app.apps.wechat.WxTabBar.defaultLabel(i), i, count, density);
                    keep[i] = false;
                }
                iso.setTabs(labels, icons, 0);
                iso.setTabFills(fills, keep);
                iso.setBadges(new int[count]);
                iso.setBadgeTexts(new String[count]);
                iso.setBadgeImages(new android.graphics.Bitmap[count]);
                return;
            }
            String[] labels = new String[count];
            int sig = 17;
            for (int i = 0; i < count; i++) {
                View item = items.get(i);
                String label = com.hoverbar.app.apps.wechat.WxTabBar.label(item);
                labels[i] = label.length() == 0
                        ? com.hoverbar.app.apps.wechat.WxTabBar.defaultLabel(i) : label;
                sig = sig * 31 + System.identityHashCode(item) + labels[i].hashCode();
            }
            int selected = com.hoverbar.app.apps.wechat.WxTabBar.selectedIndex(items);
            if (selected < 0) selected = 0;
            // 角标：逐格扫原生格（微信格数字/发现格红点等），变了要重推，
            // 所以进签名——不然图标缓存命中直接返回，角标永远不更新。
            int[] badges = new int[count];
            String[] badgeTexts = new String[count];
            android.graphics.Bitmap[] badgeImages = new android.graphics.Bitmap[count];
            IconCache badgeCache;
            synchronized (ICONS) { badgeCache = ICONS.get(act); }
            boolean perfSettlingR = perfSettling(act);
            for (int i = 0; i < count; i++) {
                if (perfSettlingR && badgeCache != null && badgeCache.badges != null
                        && badgeCache.badges.length == count) {
                    badges[i] = badgeCache.badges[i];
                    badgeTexts[i] = badgeCache.badgeTexts == null ? null : badgeCache.badgeTexts[i];
                    badgeImages[i] = badgeCache.badgeImages == null ? null : badgeCache.badgeImages[i];
                } else {
                    badges[i] = badgeOf(items.get(i), labels[i], badgeTexts, badgeImages, i);
                }
                sig = sig * 31 + badges[i];
                sig = sig * 31 + (badgeTexts[i] == null ? 0 : badgeTexts[i].hashCode());
                sig = sig * 31 + System.identityHashCode(badgeImages[i]);
            }
            int night = act.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            sig = sig * 31 + selected;
            sig = sig * 31 + night;

            IconCache cache;
            synchronized (ICONS) { cache = ICONS.get(act); }
            boolean settling = cache != null && SystemClock.uptimeMillis() < cache.settleAt;
            try {
                boolean badgeChanged = cache == null || cache.badges == null
                        || !java.util.Arrays.equals(cache.badges, badges)
                        || !java.util.Arrays.equals(cache.badgeTexts, badgeTexts)
                        || !java.util.Arrays.equals(cache.badgeImages, badgeImages);
                if (badgeChanged) {
                    com.hoverbar.app.Evidence.ok("角标", 0L, "hook:badge",
                            "Dock " + java.util.Arrays.toString(badges));
                }
            } catch (Throwable ignored) {
            }
            if (cache != null && cache.layer == iso && cache.count == count
                    && cache.icons != null && perfSettlingR) {
                // 性能优化：沉降期只同步选中格，图标重建延后到沉降后。
                iso.setTabs(labels, cache.icons, selected);
                if (cache.fills != null && cache.keep != null) {
                    iso.setTabFills(cache.fills, cache.keep);
                }
                iso.setBadges(badges);
                iso.setBadgeTexts(badgeTexts);
                iso.setBadgeImages(badgeImages);
                return;
            }
            if (cache != null && cache.layer == iso && cache.sig == sig
                    && cache.count == count && !settling) {
                return; // 一点没变：不重画、也不惊动渲染层
            }
            Bitmap[] icons = new Bitmap[count];
            Bitmap[] fills = new Bitmap[count];
            boolean[] keep = new boolean[count];
            // 0.1.27：图标全部自绘，不再从微信底栏上截图。
            // 形状按微信原生那四颗（双气泡 / 通讯录 / 指南针 / 单人）画，
            // 未点击是线性（跟玻璃内容色）、点击是实心（跟微信绿 / 拖动高亮）。
            float density = act.getResources().getDisplayMetrics().density;
            for (int i = 0; i < count; i++) {
                View item = items.get(i);
                String name = com.hoverbar.app.apps.wechat.WxTabBar.label(item);
                if (name == null || name.length() == 0) name = com.hoverbar.app.apps.wechat.WxTabBar.defaultLabel(i);
                // 形状：微信官方包里的原始矢量（内建），取不到才读它当前这一格的 drawable。
                WechatIconPick.put(Hosts.WX, name, i, count, density, item, i == selected, null,
                        icons, fills, keep, null);
            }
            iso.setTabs(labels, icons, selected);
            iso.setTabFills(fills, keep);
            iso.setBadges(badges);
            iso.setBadgeTexts(badgeTexts);
            iso.setBadgeImages(badgeImages);
            IconCache fresh = new IconCache();
            fresh.layer = iso;
            fresh.sig = sig;
            fresh.count = count;
            fresh.at = SystemClock.uptimeMillis();
            fresh.badges = badges.clone();
            fresh.badgeTexts = badgeTexts.clone();
            fresh.badgeImages = badgeImages.clone();
            fresh.icons = icons;
            fresh.fills = fills;
            fresh.keep = keep;
            fresh.settleAt = (cache == null || cache.layer != iso || cache.sig != sig)
                    ? fresh.at + 700L : 0L;
            synchronized (ICONS) { ICONS.put(act, fresh); }
            int haveLine = 0, haveFill = 0;
            for (int i = 0; i < count; i++) {
                if (icons[i] != null) haveLine++;
                if (fills[i] != null) haveFill++;
            }
            Glass.log("底栏:图标 " + count + " 格（线性 " + haveLine + " · 实心 " + haveFill + "）");
        } catch (Throwable t) {
            Glass.warnOnce("iso-tabs", "同步导航状态失败: " + t);
        }
    }

    // ------------------------------------------------------------ 背景与显隐

    private static void pushBackdrop(DockLayer iso, WechatBackdrop backdrop) {
        Bitmap sampled = backdrop.bitmap();
        if (sampled == null || sampled.isRecycled() || backdrop.looksBlack()) {
            iso.clearBackdrop();
            return;
        }
        // 所有权交给玻璃层：它每一帧都会自己复制一份，宿主这边继续用同一块缓冲。
        iso.setBackdrop(sampled);
    }

    private static long inMs(View view) {
        try {
            android.content.Context ctx = view.getContext();
            while (ctx instanceof android.content.ContextWrapper) {
                if (ctx instanceof Activity) {
                    synchronized (QUICK_RETURN) {
                        if (Boolean.TRUE.equals(QUICK_RETURN.get((Activity) ctx))) return 80L;
                    }
                    break;
                }
                ctx = ((android.content.ContextWrapper) ctx).getBaseContext();
            }
        } catch (Throwable ignored) {
        }
        return IN_MS;
    }

    /**
     * 现在这一刻是不是「首页真的在前台」：系统记的前台就是本页（或读不到）、
     * 没有聊天输入框、也不是添加朋友页。
     */
    private static boolean homeReadyNow(Activity act) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return false;
        try {
            Activity resumed = resumedActivity();
            if (resumed != null && resumed != act && !resumed.isFinishing()) return false;
            View decor = safeDecor(act);
            if (decor == null) return false;
            if (hasChatInput(decor)) return false;
            if (isAddFriendPage(decor)) return false;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 立刻把 Dock 摆出来（不做淡入）。
     *
     * 从聊天页 / 二级页返回时用这条：轮询那套判据还在等底栏量尺寸、等焦点，
     * 等它稳下来就是用户说的「慢一拍」。这里直接按「玻璃层 + 底栏都还在」显示，
     * 下一轮轮询再接管（判据不一致的话它会自己收回去，不会长期错着）。
     */
    public static void showNow(Activity act) {
        if (act == null) return;
        if (!homeReadyNow(act)) return;
        showNowSoft(act);
    }

    /**
     * 「先把玻璃摆回去」的软版本：不看系统记的前台是谁。
     *
     * 用在「聊天页已经在退场」这一刻 —— 此时 resumedActivity() 还是聊天页，
     * 严格判据必然不过，白等一下轮轮询。真正的拦人判据（添加朋友页、大弹层）
     * 照样生效。
     */
    private static boolean showNowSoft(Activity act) {
        DockLayer iso;
        synchronized (OVERLAYS) { iso = OVERLAYS.get(act); }
        if (iso == null) return false;
        boolean covered;
        synchronized (COVERED) {
            Boolean flag = COVERED.get(act);
            covered = flag != null && flag;
        }
        if (covered) return false;
        try {
            View v = iso.view();
            v.animate().cancel();
            v.setVisibility(View.VISIBLE);
            v.setAlpha(1f);
            v.setTranslationY(0f);
            setShield(act, true);
            ViewGroup bar;
            synchronized (BARS) { bar = BARS.get(act); }
            if (bar != null) maskBar(bar, act);
            WechatBackdrop bd = BACKDROPS.get(act);
            if (bd != null) bd.setActive(true);
            // 上一页留下的「刚收起，先别显示」静默期，回首页当场作废。
            synchronized (SHOW_LOCK) { SHOW_LOCK.remove(act); }
            synchronized (HIDDEN_AT) { HIDDEN_AT.remove(act); }
            // 已摆回清 CHAT_HIDDEN：preDraw 守卫见 chatHidden+可见
            // 会当帧 hideNow，摆回路径漏清就是返回闪一下又没。
            synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(act); }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 宿主的一个页面正在退场（聊天 / 二级页）：把还活着的首页玻璃先摆回去。 */
    private static boolean showHostAfterLeave(Activity leaving) {
        List<Activity> hosts;
        synchronized (OVERLAYS) {
            hosts = new ArrayList<Activity>(OVERLAYS.keySet());
        }
        for (int i = 0; i < hosts.size(); i++) {
            final Activity host = hosts.get(i);
            if (host == null || host == leaving) continue;
            if (!isHost(host) || host.isFinishing() || host.isDestroyed()) continue;
            View decor = safeDecor(host);
            if (decor == null) continue;
            // 添加朋友页还在屏上：这时候不能摆。
            if (isAddFriendPage(decor)) continue;
            boolean covered;
            synchronized (COVERED) {
                Boolean flag = COVERED.get(host);
                covered = flag != null && flag;
            }
            if (covered) continue;
            NON_HOST = false;
            stopSuppressGuard();
            SUB_PAGE = false;
            SUB_HITS = 0;
            latchBackReturn(host);
            // 已摆回就清 CHAT_HIDDEN：不清的话 preDraw 守卫见
            // chatHidden+可见会当帧 hideNow 把刚摆回的打掉。
            synchronized (CHAT_HIDDEN) { CHAT_HIDDEN.remove(host); }
            synchronized (CHAT_LEAVE_AT) {
                if (!CHAT_LEAVE_AT.containsKey(host)) {
                    CHAT_LEAVE_AT.put(host, SystemClock.uptimeMillis());
                }
            }
            if (isVisibleNow(host)) return true;
            if (showNowSoft(host)) {
                Glass.log("底栏:上一页退场，Dock 提前摆回（不等轮询）");
                return true;
            }
        }
        return false;
    }

    private static boolean isVisibleNow(Activity act) {
        DockLayer iso;
        synchronized (OVERLAYS) { iso = OVERLAYS.get(act); }
        if (iso == null) return false;
        try {
            return iso.view().getVisibility() == View.VISIBLE && iso.view().getAlpha() > 0.5f;
        } catch (Throwable t) {
            return false;
        }
    }

    /** delay 毫秒后再确认一次首页在前台就显示；用来兜转场里那一两帧。 */
    private static void kickShow(final Activity act, long delay) {
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!homeReadyNow(act)) {
                        diagReturnBlocked(act, "kickShow-home-not-ready");
                        return;
                    }
                    // homeReady 已确认首页在前台、无聊天/添加朋友：
                    // 显示锁不再拦，showNowSoft 会清锁当帧摆回。
                    if (showLocked(act)) {
                        Glass.log("底栏:kickShow 已确认首页，绕过显示锁摆回");
                    }
                    showNow(act);
                } catch (Throwable ignored) {
                }
            }
        }, Math.max(0L, delay));
    }

    private static void animate(final View view, final boolean show) {
        animate(view, show, false);
    }

    private static void animate(final View view, final boolean show, final boolean instant) {
        if (view == null) return;
        try {
            view.animate().cancel();
            if (show) {
                view.setVisibility(View.VISIBLE);
                if (instant) {
                    // 返回场景：不做淡入也不做上浮，直接到位。
                    view.setTranslationY(0f);
                    view.setAlpha(1f);
                    return;
                }
                view.setAlpha(0f);
                view.setTranslationY(6f * view.getResources().getDisplayMetrics().density);
                view.animate().alpha(1f).translationY(0f)
                        .setDuration(inMs(view)).start();
            } else {
                view.animate().alpha(0f)
                        .translationY(6f * view.getResources().getDisplayMetrics().density)
                        .setDuration(OUT_MS)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                // alpha=0 的 View 照样吃触摸，收起来就彻底让开，
                                // 免得在某些机型上挡住微信自己的误触区域。
                                if (view.getAlpha() < 0.05f) view.setVisibility(View.INVISIBLE);
                            }
                        }).start();
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 设置同步 / 卸载

    public static void applySettingsToAll() {
        List<Activity> acts;
        synchronized (OVERLAYS) {
            acts = new ArrayList<Activity>(OVERLAYS.keySet());
        }
        for (final Activity act : acts) {
            try {
                final DockLayer iso = OVERLAYS.get(act);
                if (iso == null) continue;
                if (!DockPrefs.wxEnabled(act)) {
                    teardown(act, "设置里关掉了");
                    continue;
                }
                final WechatBackdrop backdrop = BACKDROPS.get(act);
                List<View> items = ITEMS.get(act);
                int count = tabCount(items);
                final Rect band = measureBand(act, BARS.get(act), iso.view(), count);
                synchronized (BANDS) { BANDS.put(act, band); }
                applyGeometry(act, iso, backdrop, band, count);
                refreshTabs(act, iso, items);
            } catch (Throwable t) {
                Glass.warnOnce("settings-apply", "应用设置失败: " + t);
            }
        }
        // 关掉再打开：已经卸载过的页面要重新接管。
        requestReinstall();
    }

    /** 设置里重新打开开关：把见过的页面重新接管一遍。 */
    public static void requestReinstall() {
        if (DISABLED) return;
        List<Activity> acts;
        synchronized (KNOWN) {
            acts = new ArrayList<Activity>(KNOWN.keySet());
        }
        for (Activity act : acts) {
            if (!act.isFinishing() && !act.isDestroyed() && !OVERLAYS.containsKey(act)) {
                attempt(act, 0);
            }
        }
    }

    /**
     * 每次绘制前把微信公众号原生底栏按回 alpha 0。
     *
     * 频繁进出聊天页时，微信会把自己的底栏 alpha 刷回 1（窗口重新可见、重新 layout 都会），
     * 而我们只在 200ms 一轮的轮询里压一次 —— 中间那 1~3 帧就是用户看到的"闪一下"。
     * 挂在 preDraw 上，这几帧根本画不出来。
     */
    private static void ensureGuard(final Activity act) {
        View current = safeDecor(act);
        synchronized (GUARDS) {
            if (GUARDS.containsKey(act)) {
                // decor 换过（窗口重建）之后老的监听会失效，这里补挂。
                if (current != null) {
                    View old = GUARD_DECOR.get(act);
                    if (old != null && old.isAttachedToWindow()) return;
                }
                GUARDS.remove(act);
                GUARD_DECOR.remove(act);
            }
        }
        final View decor = safeDecor(act);
        if (decor == null) return;
        try {
            android.view.ViewTreeObserver.OnPreDrawListener l =
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            try {
                                ViewGroup bar;
                                synchronized (BARS) { bar = BARS.get(act); }
                                if (bar != null && bar.getAlpha() > 0.01f) maskBar(bar, act);
                                // 进聊天信号若落在绘制中途，hideNow 可能赶不上这一帧；
                                // 绘制前再验一次：聊天已进入而玻璃还露着，这一帧就不许画出来。
                                boolean chatHidden;
                                synchronized (CHAT_HIDDEN) {
                                    chatHidden = CHAT_HIDDEN.containsKey(act);
                                }
                                // 返回宽限期内不许打掉刚摆回的 Dock。
                                if (chatHidden && isVisibleNow(act)
                                        && !backGraceActive(act)) {
                                    hideNow(act);
                                    setShield(act, false);
                                }
                            } catch (Throwable ignored) {
                            }
                            return true;
                        }
                    };
            decor.getViewTreeObserver().addOnPreDrawListener(l);
            synchronized (GUARDS) {
                GUARDS.put(act, l);
                GUARD_DECOR.put(act, decor);
            }
        } catch (Throwable t) {
            Glass.warnOnce("wx-guard", "底栏:绘制前压底栏的钩子没挂上 " + t);
        }
    }

    private static void removeGuard(Activity act) {
        android.view.ViewTreeObserver.OnPreDrawListener l;
        synchronized (GUARDS) {
            l = GUARDS.remove(act);
            GUARD_DECOR.remove(act);
        }
        if (l == null) return;
        try {
            View decor = safeDecor(act);
            if (decor != null) decor.getViewTreeObserver().removeOnPreDrawListener(l);
        } catch (Throwable ignored) {
        }
    }

    public static void teardown(Activity act, String reason) {
        if (act == null) return;
        removeGuard(act);
        removeDecorWatcher(act);
        Runnable pendingAttempt;
        synchronized (ATTEMPT_PENDING) { pendingAttempt = ATTEMPT_PENDING.remove(act); }
        if (pendingAttempt != null) MAIN.removeCallbacks(pendingAttempt);
        DockLayer iso;
        WechatBackdrop backdrop;
        ViewGroup bar;
        Runnable poll;
        synchronized (OVERLAYS) { iso = OVERLAYS.remove(act); }
        synchronized (BACKDROPS) { backdrop = BACKDROPS.remove(act); }
        synchronized (BARS) { bar = BARS.remove(act); }
        synchronized (ITEMS) { ITEMS.remove(act); }
        synchronized (POLLERS) { poll = POLLERS.remove(act); }
        synchronized (LIVE) { LIVE.remove(act); }
        synchronized (BANDS) { BANDS.remove(act); }

        View shield;
        synchronized (SHIELDS) { shield = SHIELDS.remove(act); }
        if (shield != null) {
            try {
                ViewParent parent = shield.getParent();
                if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(shield);
            } catch (Throwable ignored) {
            }
        }

        if (poll != null) MAIN.removeCallbacks(poll);
        if (iso != null) {
            try {
                ViewParent parent = iso.view().getParent();
                if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(iso.view());
            } catch (Throwable ignored) {
            }
            try {
                iso.dispose();
            } catch (Throwable ignored) {
            }
        }
        if (backdrop != null) {
            try {
                backdrop.release();
            } catch (Throwable ignored) {
            }
        }
        // 这个页面名下的守卫登记全部还原解除（底栏/挡板/先行登记层），
        // 再 SelfMask 还原底栏，值相同幂等。
        WxLayoutGuard.releaseOwner(act);
        if (bar != null) {
            restoreBar(bar);
        }
        if (iso != null || bar != null) {
            Glass.log("底栏:已卸载（" + reason + "），微信原生底栏恢复");
        }
    }

    /**
     * 热重载：把本家所有已挂在本进程页面上的 Dock 拆干净。
     *
     * <p>走的是各家用了几百次的 {@code release} —— 视图 dispose、轮询 removeCallbacks、
     * 遮罩/导航栏/内边距还原全部覆盖，拆完就是「从没挂过」的状态。新代随后重新挂载，
     * 页面上下不会出现两份 Dock。
     */
    static void detachAllForReload() {
        java.util.List<Activity> activities;
        synchronized (KNOWN) {
            activities = new java.util.ArrayList<Activity>(KNOWN.keySet());
        }
        for (Activity a : activities) {
            try {
                release(a);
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
