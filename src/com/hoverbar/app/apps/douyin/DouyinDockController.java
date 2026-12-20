package com.hoverbar.app.apps.douyin;

import com.hoverbar.app.DockLayer;
import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.FallbackDock;
import com.hoverbar.app.Glass;
import com.hoverbar.app.IsoDock;
import com.hoverbar.app.LogBus;
import io.github.offlineglass.hook.adapters.douyin.DouyinBridge;

import android.app.Activity;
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
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * 抖音 Dock 接线（2026-12-18 用户定最终形态）：
 * 上游公开版抖音基础代码（io.github.offlineglass 移植层：认栏/压栏/
 * 页面几何/控件避让/视频采样/纹理钩子）+ HoverBar Kyant Dock（图标/
 * 中间加号）+ 右侧竖条。多一个都不要：无收起圆圈、无显隐排除判据、
 * 无频道绑定、无显隐动画（公开版抖音直接显隐）。
 * 本文件只做把上游状态接到 HoverBar 与竖条的最小接线。
 */
public final class DouyinDockController {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long POLL_MS = 200L;
    private static final int MAX_TRIES = 40;
    private static final long RETRY_MS = 300L;
    private static final String[] LABELS = {"首页", "朋友", "", "消息", "我"};
    private static final WeakHashMap<Activity, Holder> ALL = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Integer> TRYING = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Long> TRYING_SINCE = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> DISCOVER = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> BAR_WATCHED = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> FORCE_FALLBACK = new WeakHashMap<>();
    private static long orphanWarnAt;
    /** 最近一次认栏失败原因/近失候选，诊断行用（2026-12-20 仍不识别且无行）。 */
    private static String lastFail = "";
    private static long lastAttemptLogAt;
    /** 版本标记节流：重试链开始打一行模块版本，证明进程里跑的是哪版代码。 */
    private static long lastVersionMarkAt;
    /** 诊断转储记账：每个活动实例只打一次，防页面信号反复耗尽刷爆日志。 */
    private static final WeakHashMap<Activity, Boolean> TREE_DUMPED = new WeakHashMap<>();
    private static final int DUMP_MAX_PRINT = 260;
    private static final int DUMP_MAX_DEPTH = 40;
    private static final int DUMP_BATCH_LINES = 40;

    private DouyinDockController() {
    }

    private static final class Holder {
        View bar;
        View content;
        View shield;
        DockLayer layer;
        DouyinBackdrop backdrop;
        DouyinBackdrop railBackdrop;
        Rect railRegion;
        final int[] railOverlayLoc = new int[2];
        int railTop;
        float railDensity;
        int railOverlayWidth;
        int railPad;
        boolean railFastRunning;
        final List<View> tabs = new ArrayList<>();
        boolean live = true;
        boolean paused;
        Runnable poll;
        int tick;
        /** 性能优化：冷启动 1.8s/切格 450ms 沉降期延后采样泵与角标扫（上游移植文件不动）。 */
        long perfSettleUntil;
        int[] perfBadgeCache;
        String[] perfBadgeTextCache;
        android.graphics.Bitmap[] perfBadgeImageCache;
        boolean barCheckDue;
        int lastW;
        int lastH;
        String lastSig = "";
        String sideRailSig = "";
        String railBackdropSig = "";
        String dockBackdropSig = "";
        int shownSelected;
        boolean videoPage = true;
        boolean lastBackdropEmpty;
        boolean dark;
        long darkAt;
        ViewTreeObserver.OnPreDrawListener guard;
        View guardDecor;
        boolean navSaved;
        boolean navLight;
        int navColor;
        boolean navContrast;
        boolean navWinSaved;
        int navWinFlags;
        int navFlags;
        boolean navFlagsSaved;
        int glassPillPx;
    }

    // ------------------------------------------------------------ 开关/挂载

    private static boolean enabled(Activity act) {
        try {
            return DockPrefs.enabled(act)
                    && DockPrefs.hostEnabled(act, DouyinAssets.PKG);
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * 主页活动判据：Splash/Main 简单名（包名不限）。
     * 2026-12-20 日志：入口心跳+钩子已装，但无认栏/挂载/诊断行，
     * 旧判据全限定名写死，活动类改名/换包就静默不挂。改简单名，
     * 非主页活动打一条诊断日志（每类一次），下次日志能直接判。
     */
    private static final java.util.Set<String> LOGGED_ACTIVITIES =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    private static boolean isHomeActivity(Activity act) {
        if (act == null) return false;
        String simple = act.getClass().getSimpleName();
        return "SplashActivity".equals(simple) || "MainActivity".equals(simple);
    }

    public static void attach(final Activity act) {
        if (act == null) return;
        if (!enabled(act)) {
            if (ALL.containsKey(act)) detach(act, true);
            return;
        }
        if (!isHomeActivity(act)) {
            if (LOGGED_ACTIVITIES.add(act.getClass().getName())) {
                Glass.log("抖音:非主页活动不挂 Dock " + act.getClass().getName());
            }
            if (ALL.containsKey(act)) detach(act, false);
            return;
        }
        if (LOGGED_ACTIVITIES.add("home:" + act.getClass().getName())) {
            // writeAlways：verbose 同步失败时 Glass.log 全吞，
            // 主页到底 attach 没 attach 必须在日志里看得见（接收端仍按开关落盘）。
            LogBus.writeAlways("[抖音] 抖音:主页活动 attach "
                    + act.getClass().getName());
        }
        Holder h = ALL.get(act);
        if (h != null) {
            h.paused = false;
            if (h.layer != null && h.layer.view() != null
                    && h.layer.view().getParent() == null
                    && !act.isFinishing() && !act.isDestroyed()) {
                detach(act, false);
                attempt(act, 0);
                return;
            }
            tick(act, h);
            return;
        }
        attempt(act, 0);
    }

    public static void onPause(Activity act) {
        Holder h = act == null ? null : ALL.get(act);
        if (h != null) {
            h.paused = true;
            hide(act, h);
        }
    }

    public static void onDestroy(Activity act) {
        if (act != null && ALL.containsKey(act)) detach(act, false);
        if (act != null) TRYING.remove(act);
    }

    /** 设置开关变化：关掉摘 Dock 并还原原生栏，开了重新挂。 */
    public static void applySettings() {
        for (Activity act : new ArrayList<>(ALL.keySet())) {
            if (act == null) continue;
            if (enabled(act)) attach(act);
            else detach(act, true);
        }
        // 还没挂上时 ALL 为空，开关打开也得有人触发认栏（旧版空转）。
        if (ALL.isEmpty()) {
            Activity top = DouyinEntry.topActivity();
            if (top != null && enabled(top)) attach(top);
        }
    }

    private static void attempt(final Activity act, final int tries) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        if (!enabled(act) || !isHomeActivity(act)) {
            // 旧版静默死链：开关被设置广播翻掉时重试链无声消失、TRYING
            // 还留着挡新链。打一行并清记账，下次 attach 能立刻重开。
            if (TRYING.remove(act) != null) {
                TRYING_SINCE.remove(act);
                Glass.log("抖音:认栏重试中断 enabled=" + enabled(act)
                        + " home=" + isHomeActivity(act) + " tries=" + tries);
            }
            return;
        }
        if (ALL.containsKey(act)) return;
        Integer cur = TRYING.get(act);
        if (tries == 0 && cur != null) {
            Long since = TRYING_SINCE.get(act);
            if (since != null && SystemClock.uptimeMillis() - since < 15000L) return;
            TRYING.remove(act); // 重试链卡死自愈：15 秒后允许重开
        }
        if (tries == 0) TRYING_SINCE.put(act, SystemClock.uptimeMillis());
        TRYING.put(act, tries);
        // 2026-12-21 03:59 日志：装 0.2.57 后打开抖音只有认栏重试、
        // 无入口心跳/主页 attach/先挂载/兜底行——抖音进程没重启，
        // 跑的还是旧版代码，先挂载兜底根本不在进程里。重试链开始
        // 打版本标记（60 秒节流），下份日志先看版本对不对再判挂载。
        if (tries == 0) {
            long nowMark = SystemClock.uptimeMillis();
            if (nowMark - lastVersionMarkAt > 60000L) {
                lastVersionMarkAt = nowMark;
                LogBus.writeAlways("[抖音] 抖音:认栏开始 模块版本="
                        + Glass.ver() + " 活动=" + act.getClass().getSimpleName());
            }
        }
        long t0 = SystemClock.uptimeMillis();
        if (install(act, tries)) {
            TRYING.remove(act);
            TRYING_SINCE.remove(act);
            return;
        }
        ensureDiscover(act);
        // 先挂载门槛 tries=3 已过还挂不上：把真因打出来，别只剩
        // 认栏失败文案（旧进程/旧代码时这行不会出现，本身就是证据）。
        if (tries == 3) {
            LogBus.writeAlways("[抖音] 抖音:先挂载未成 tries=3 失败="
                    + lastFail);
        }
        long cost = SystemClock.uptimeMillis() - t0;
        // 2026-12-20 真机：attach 后 43 秒无挂载/无耗尽/无失败行，
        // 分不清链在跑还是死了。每 10 次打一行进度+近失候选。
        if (tries == 0 || tries % 10 == 9 || cost > 800L) {
            long now = SystemClock.uptimeMillis();
            if (now - lastAttemptLogAt > 2000L || tries == 0) {
                lastAttemptLogAt = now;
                Glass.log("抖音:认栏重试 tries=" + tries + " 单轮耗时=" + cost
                        + "ms 失败=" + lastFail);
            }
        }
        if (tries + 1 >= MAX_TRIES) {
            TRYING.remove(act);
            TRYING_SINCE.remove(act);
            LogBus.writeAlways("[抖音] 抖音:重试 " + MAX_TRIES
                    + " 次仍没认到原生底栏，等页面信号再试 失败=" + lastFail);
            // 2026-12-20 诊断版（用户批准，只加诊断不改判据）：抖音
            // 41.6.0 两轮重试遍历恒 125、无 root_view、无底部候选行，
            // 底栏不在可见树整宽行形态。耗尽时把下四分之一视图树
            // 整棵打进日志，一次看清底栏在哪层/什么 id/什么几何。
            dumpBottomTree(act);
            // 看门狗：耗尽后 5 秒强挂一次（tries=MAX_TRIES 绕过
            // Splash/活动名门槛），不靠布局信号——信号不来旧版就
            // 永远等下去。强挂成功 ALL 有记账自然停；失败再排。
            MAIN.postDelayed(() -> {
                if (!ALL.containsKey(act) && !act.isFinishing()
                        && !act.isDestroyed() && enabled(act)
                        && isHomeActivity(act)) {
                    if (install(act, MAX_TRIES)) {
                        TRYING.remove(act);
                        TRYING_SINCE.remove(act);
                    } else {
                        attempt(act, 0);
                    }
                }
            }, 5000L);
            return;
        }
        MAIN.postDelayed(() -> attempt(act, tries + 1), RETRY_MS);
    }

    /** 底栏晚到信号：decor 挂载/布局/尺寸变化时再试挂。 */
    private static void ensureDiscover(final Activity act) {
        if (DISCOVER.containsKey(act)) return;
        DISCOVER.put(act, Boolean.TRUE);
        try {
            final View decor = act.getWindow().getDecorView();
            decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {
                    if (!ALL.containsKey(act)) attempt(act, 0);
                }
                @Override public void onViewDetachedFromWindow(View v) {
                }
            });
            decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (!ALL.containsKey(act) && !TRYING.containsKey(act)) attempt(act, 0);
            });
            decor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> {
                if ((r - l) != (orr - ol) || (b - t) != (ob - ot)) {
                    if (!ALL.containsKey(act) && !TRYING.containsKey(act)) attempt(act, 0);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void watchBar(final Activity act, View bar) {
        if (bar == null || BAR_WATCHED.containsKey(bar)) return;
        BAR_WATCHED.put(bar, Boolean.TRUE);
        bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                Holder h = ALL.get(act);
                if (h != null) h.barCheckDue = true;
            }
            @Override public void onViewDetachedFromWindow(View v) {
                Holder h = ALL.get(act);
                if (h != null) h.barCheckDue = true;
            }
        });
    }

    // ------------------------------------------------------------ 安装

    /**
     * 挂载不等 root_view（2026-12-21 用户定关键点：换上游前先几何
     * 挂载、root_view 只压原生栏；换上游后 root_view 认到才挂，
     * 41.6.0 的 root_view 不在搜的树里、遍历恒 125 无底部候选行，
     * Dock 永远挂不上）。恢复旧口径：上游判据/标签/结构任一认到
     * 原生栏就照常挂+压栏；MainActivity 重试 3 次（约 0.9 秒，
     * 给原生栏晚到留机会）仍认不到，先按几何挂 Dock（bar=null，
     * 选中态/点击走坐标转发），tick 里继续找栏、后认到再压原生。
     * Splash 不先挂，免得 Dock 盖启动页。
     */
    private static boolean install(final Activity act, int tries) {
        View addedShield = null;
        View addedLayer = null;
        ViewGroup addedParent = null;
        try {
            Window window = act.getWindow();
            if (window == null) {
                lastFail = "无窗口";
                return false;
            }
            View decor = window.getDecorView();
            View content = decor.findViewById(android.R.id.content);
            if (content == null || decor.getWidth() <= 0) {
                lastFail = "decor未就绪 content=" + (content != null)
                        + " decor=" + decor.getWidth() + "x" + decor.getHeight();
                return false;
            }
            View bar = findBar(decor);
            boolean barless = bar == null;
            // Splash 不先挂免盖启动页；但重试耗尽（tries>=MAX_TRIES，
            // 看门狗强挂）时任何主页活动都先挂——活动改名/链卡在
            // Splash 上时旧门槛会让 Dock 永远不出现（2026-12-21
            // 用户「必须给我修好」：强停后仍不识别）。
            if (barless && tries < MAX_TRIES && (tries < 3
                    || !"MainActivity".equals(act.getClass().getSimpleName()))) {
                return false; // lastFail 已由 findBar 写近失候选
            }

            // 同一时刻只挂一个页面：Splash 的先摘掉，Main 接手。
            for (Activity other : new ArrayList<>(ALL.keySet())) {
                if (other != null && other != act) detach(other, false);
            }

            final Holder h = new Holder();
            h.perfSettleUntil = SystemClock.uptimeMillis() + 1800L;
            h.bar = bar;
            h.content = content;
            collectTabs(h);
            if (bar != null) DouyinSelfMask.mask(bar);

            DouyinBackdrop backdrop = new DouyinBackdrop();
            backdrop.setTextureLive(true);
            backdrop.setFastPump(true, () -> true);
            backdrop.setContent(content);
            backdrop.setSampleScale();
            wireSampler(act, backdrop);
            h.backdrop = backdrop;

            Consumer<Canvas> painter = null;
            if (Build.VERSION.SDK_INT >= 31) {
                painter = canvas -> {
                    try {
                        if (h.live && h.content != null) h.content.draw(canvas);
                    } catch (Throwable ignored) {
                    }
                };
            }
            // 与其余 20 家同口径：IsoDock 建不起来立刻切 Canvas 兜底。
            // 旧抖音版 layer==null 直接 return false 静默重试 40 次，
            // FORCE_FALLBACK 只在 tick isBroken 时才置位、永远走不到，
            // 先挂载条件满足了 Dock 也永远不出现（2026-12-21 真机
            // tries=9 无先挂载行）。失败原因写进 lastFail，认栏重试行
            // 不再被 findBar 的旧文案盖住。
            // create 抛异常也要切兜底：旧版只处理返回 null，抛错
            // 直接进 install catch 重试 40 次，Dock 永远不出现。
            DockLayer layer = null;
            if (!FORCE_FALLBACK.containsKey(act)) {
                try {
                    layer = IsoDock.create(act, Glass::log, i -> onTab(act, h, i),
                            () -> { }, () -> { }, () -> { }, () -> { }, painter);
                } catch (Throwable t) {
                    LogBus.writeAlways("[抖音] 抖音:Compose 玻璃层创建异常 "
                            + t + "，改用 Canvas 兜底先挂 Dock");
                }
            }
            // 根因（2026-12-21 05:33 日志 layer=IsoDock@... 非空却报
            // 「两套渲染器都没起来」）：IsoDock/FallbackDock 都是
            // DockLayer 外壳、本身不是 View，真正的视图在 layer.view()。
            // 旧判据 !(layer instanceof View) 把建好的玻璃层当失败判死，
            // layer 非空又轮不到兜底，看门狗强挂走同一条路也死——
            // 上游移植前双系统走通用控制器用 layer.view() 能挂，
            // 移植后的抖音控制器把 layer 当 View 用，从此永远挂不上。
            if (layer != null && layer.view() == null) layer = null;
            if (layer == null) {
                if (!FORCE_FALLBACK.containsKey(act)) {
                    LogBus.writeAlways("[抖音] 抖音:Compose 玻璃层没起来，"
                            + "改用 Canvas 兜底先挂 Dock");
                }
                try {
                    layer = FallbackDock.create(act, Glass::log,
                            i -> onTab(act, h, i));
                } catch (Throwable t) {
                    lastFail = "兜底创建异常 " + t;
                    LogBus.writeAlways("[抖音] 抖音:Dock 挂载失败 " + lastFail);
                    if (bar != null) DouyinSelfMask.restore(bar);
                    return false;
                }
            }
            if (layer == null || layer.view() == null) {
                lastFail = "两套渲染器都没起来 layer=" + layer;
                LogBus.writeAlways("[抖音] 抖音:Dock 挂载失败 " + lastFail);
                if (bar != null) DouyinSelfMask.restore(bar);
                return false;
            }
            h.layer = layer;
            View layerView = layer.view();
            backdrop.setExcluded(layerView);

            View shield = new View(act);
            shield.setClickable(true);
            shield.setFocusable(false);
            h.shield = shield;

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT);
            ((ViewGroup) decor).addView(shield, lp);
            addedShield = shield;
            addedParent = (ViewGroup) decor;
            ((ViewGroup) decor).addView(layerView, lp);
            addedLayer = layerView;
            backdrop.setOnFrame(() -> {
                if (h.live) pushBackdrop(h);
            });
            backdrop.setActive(true);
            layerView.setVisibility(View.VISIBLE);
            layerView.setAlpha(1f);
            shield.setVisibility(View.VISIBLE);
            layerView.bringToFront();
            ALL.put(act, h);
            // 挂载后步骤逐个隔离：任一步抛错不许 detach 把已挂的
            // Dock 摘掉重试（旧版 ALL.put 后抛错走 catch detach，
            // 表现为 Dock 闪一下/永远不出现）。tick 里会再补。
            try { watchBar(act, bar); } catch (Throwable ignored) { }
            try { ensureGuard(act, h); } catch (Throwable ignored) { }
            try { refreshTabs(act, h); } catch (Throwable ignored) { }
            try { applyGeometry(act, h); } catch (Throwable ignored) { }
            try { pushBackdrop(h); } catch (Throwable ignored) { }
            try { backdrop.pump(); } catch (Throwable ignored) { }
            try { applyNavBar(act, h); } catch (Throwable ignored) { }
            h.poll = () -> {
                if (!h.live) return;
                tick(act, h);
                if (h.live) MAIN.postDelayed(h.poll, POLL_MS);
            };
            MAIN.postDelayed(h.poll, POLL_MS);
            if (barless) {
                LogBus.writeAlways("[抖音] 抖音:Dock 先挂载（原生栏未认到，"
                        + "几何先挂继续找栏）模块版本=" + Glass.ver()
                        + " 失败=" + lastFail);
            } else {
                Glass.log("抖音:Dock 已挂载，原生底栏 " + describe(bar));
            }
            return true;
        } catch (Throwable t) {
            // 异常别被 warnOnce 吞一次就没下文、也别让 lastFail 还停在
            // findBar 旧文案上误导判读（2026-12-21 tries=9 只见认栏
            // 失败、不见挂载失败）。半挂的 shield/layer 必须摘掉，
            // 否则全屏可点 shield 留在 decor 上挡宿主触摸、重试还叠加。
            if (ALL.containsKey(act)) {
                // 已 ALL.put 后抛错：走 detach 停 poll/摘层，
                // 手摘视图 poll 会把 layer 当孤儿挂回去。
                try {
                    detach(act, false);
                } catch (Throwable ignored) {
                }
            } else if (addedParent != null) {
                try {
                    if (addedLayer != null) addedParent.removeView(addedLayer);
                    if (addedShield != null) addedParent.removeView(addedShield);
                } catch (Throwable ignored) {
                }
            }
            lastFail = "挂载异常 " + t;
            LogBus.writeAlways("[抖音] 抖音:Dock 挂载异常 tries=" + tries
                    + " " + t);
            return false;
        }
    }

    /**
     * 认栏：先上游判据（Bridge），认不到走标签兜底——底部整宽行、
     * 4~6 格、后代文字含首页/朋友/消息/我至少三格。root_view 改名、
     * 格子 clickable 形态变化时上游判据会全灭（2026-12-20 仍不识别），
     * 标签是原生底栏最稳的证据。兜底认到打日志标明。
     */
    private static long lastOtherWindowSearchAt;

    /**
     * 认栏入口：先搜本窗口 decor，认不到再搜其它窗口根（41.6.0
     * decor 遍历恒 125 无底部候选行，原生栏可能不在这棵树里；
     * 其它窗口搜索限频 2 秒，防重试链每 300ms 全窗口遍历）。
     */
    private static View findBar(View decor) {
        View bar = findBarInTree(decor);
        if (bar != null) return bar;
        long now = SystemClock.uptimeMillis();
        if (now - lastOtherWindowSearchAt < 2000L) return null;
        lastOtherWindowSearchAt = now;
        String decorFail = lastFail;
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object instance = wmg.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field viewsField = wmg.getDeclaredField("mViews");
            viewsField.setAccessible(true);
            Object views = viewsField.get(instance);
            if (views instanceof java.util.List) {
                for (Object root : (java.util.List<?>) views) {
                    if (!(root instanceof View) || root == decor) continue;
                    View found = findBarInTree((View) root);
                    if (found != null) {
                        Glass.log("抖音:原生底栏在其它窗口认到 "
                                + describe(found));
                        return found;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        lastFail = decorFail;
        return null;
    }

    private static View findBarInTree(View decor) {
        View bar = DouyinBridge.findNavigation(decor);
        if (bar != null) return bar;
        if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) {
            lastFail = "decor尺寸0";
            return null;
        }
        float density = decor.getResources().getDisplayMetrics().density;
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<>();
        stack.push(decor);
        int visited = 0;
        int[] loc = new int[2];
        String bestNear = "";
        int bestHits = -1;
        String rootViewNear = "";
        while (!stack.isEmpty() && visited++ < 20000) {
            View v = stack.pop();
            if (v != decor && (v.getVisibility() != View.VISIBLE
                    || v.getAlpha() <= 0.01f)) {
                continue; // 不可见子树整棵剪掉，旧版照样全遍历拖慢重试链
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.push(g.getChildAt(i));
                if (v == decor || !v.isAttachedToWindow()) continue;
                // root_view 近失记录：上游判据卡在哪一项下轮日志直接看。
                if (rootViewNear.isEmpty() && v.getWidth() >= decor.getWidth() * 0.8f) {
                    String entry = null;
                    try {
                        if (v.getId() != View.NO_ID) {
                            entry = v.getResources().getResourceEntryName(v.getId());
                        }
                    } catch (Throwable ignored) {
                    }
                    if ("root_view".equals(entry)) {
                        int clickable = 0;
                        for (int i = 0; i < g.getChildCount(); i++) {
                            if (g.getChildAt(i).isClickable()) clickable++;
                        }
                        rootViewNear = "root_view " + describe(v) + " 格="
                                + g.getChildCount() + " 可点=" + clickable;
                    }
                }
                int childCount = g.getChildCount();
                // 2026-12-20 真机仍不识别：旧判据子层 4~6 太窄，底栏行
                // 带背景层/角标层就超。几何（整宽+贴底+矮）+标签≥3
                // 已足够防误认，子层放宽到 12。
                if (childCount < 4 || childCount > 12) continue;
                if (v.getWidth() < decor.getWidth() * 0.8f) continue;
                if (v.getHeight() < 30f * density || v.getHeight() > 140f * density) continue;
                v.getLocationInWindow(loc);
                if (loc[1] + v.getHeight() < decor.getHeight() - 170f * density) continue;
                int hits = labelHits(g);
                if (hits > bestHits) {
                    bestHits = hits;
                    bestNear = describe(v) + " 格=" + childCount + " 标签=" + hits;
                }
                if (hits >= 3) {
                    Glass.log("抖音:标签兜底认到原生底栏 " + describe(v)
                            + " 格=" + childCount + " 标签=" + hits);
                    return v;
                }
                // 旧口径纯结构兜底（换上游前 DouyinBridge 的判据）：
                // 整宽贴底行、恰 5 格、至少 4 格可点、每格宽约五分之一。
                // 等宽+贴底+5 格三重约束防误认视频控件行/评论栏。
                if (childCount == 5
                        && v.getWidth() >= decor.getWidth() * 0.9f
                        && v.getHeight() >= 40f * density
                        && v.getHeight() <= 90f * density
                        && loc[1] + v.getHeight()
                                >= decor.getHeight() - 130f * density) {
                    int clickable = 0;
                    boolean equalCells = true;
                    for (int i = 0; i < childCount; i++) {
                        View cell = g.getChildAt(i);
                        if (cell.isClickable()) clickable++;
                        float ratio = decor.getWidth() <= 0 ? 0f
                                : (float) cell.getWidth() / decor.getWidth();
                        if (cell.getVisibility() != View.VISIBLE
                                || ratio < 0.12f || ratio > 0.28f) {
                            equalCells = false;
                            break;
                        }
                    }
                    if (clickable >= 4 && equalCells) {
                        Glass.log("抖音:结构兜底认到原生底栏 " + describe(v)
                                + " 可点=" + clickable + " 标签=" + hits);
                        return v;
                    }
                }
            }
        }
        lastFail = "上游+标签都没认到 decor=" + decor.getWidth() + "x"
                + decor.getHeight() + " 遍历=" + visited
                + (rootViewNear.isEmpty() ? " 无root_view" : " " + rootViewNear)
                + (bestNear.isEmpty() ? " 无底部候选行" : " 最佳候选 " + bestNear);
        return null;
    }

    private static final String[] TAB_LABELS = {
            "首页", "朋友", "消息", "我", "Home", "Friends", "Messages", "Profile"};

    private static int labelHits(ViewGroup row) {
        java.util.Set<String> hits = new java.util.HashSet<>();
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<>();
        stack.push(row);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 600) {
            View v = stack.pop();
            // 标签不一定是 TextView 精确文本：格子 contentDescription、
            // 带角标后缀的文本也算（旧版只认 TextView 全等）。
            CharSequence cd = v.getContentDescription();
            if (cd != null) matchLabel(cd.toString().trim(), hits);
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null) matchLabel(t.toString().trim(), hits);
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.push(g.getChildAt(i));
            }
        }
        return hits.size();
    }

    private static void matchLabel(String text, java.util.Set<String> hits) {
        if (text.isEmpty() || text.length() > 12) return;
        for (String label : TAB_LABELS) {
            if (text.equalsIgnoreCase(label) || text.startsWith(label)) {
                hits.add(label);
                return;
            }
        }
    }

    private static void collectTabs(Holder h) {
        h.tabs.clear();
        if (h.bar instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) h.bar;
            for (int i = 0; i < g.getChildCount(); i++) h.tabs.add(g.getChildAt(i));
        }
    }

    private static String describe(View bar) {
        if (bar == null) return "无";
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        return bar.getClass().getSimpleName() + " " + bar.getWidth() + "x"
                + bar.getHeight() + "@" + loc[0] + "," + loc[1];
    }

    // ------------------------------------------------------------ 诊断转储
    // 只打日志，不改任何判据行为（2026-12-20 用户批准的诊断版）。
    // 认栏耗尽时打：主窗口 + 其它窗口根，下四分之一相交节点在前
    // （DFS 序、含全屏祖先链），其它位置的不可见节点在后——底栏若
    // 被藏在不可见祖先下或挂在别的窗口，这两段里必有一段能看到它。
    // 不剪枝：不可见子树照样往下走。打印/深度/遍历三上限防爆日志，
    // 分批 40 行、间隔 1.3 秒发，避开 LogBus 待发队列 300 行上限。

    private static void dumpBottomTree(final Activity act) {
        try {
            if (act == null || TREE_DUMPED.containsKey(act)) return;
            View decor = act.getWindow() == null ? null
                    : act.getWindow().getDecorView();
            if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) {
                // decor 没就绪打出来也是空树，且会烧掉每活动一次的名额。
                Glass.log("抖音树:decor未就绪，跳过转储（不记账，下轮耗尽再打）");
                return;
            }
            TREE_DUMPED.put(act, Boolean.TRUE);
            List<String> bottom = new ArrayList<>();
            List<String> hidden = new ArrayList<>();
            int[] stats = new int[3]; // 遍历 / 深度截断 / 收集溢出
            bottom.add("抖音树:开始 decor=" + decor.getWidth() + "x"
                    + decor.getHeight() + " 活动=" + act.getClass().getName()
                    + " 失败=" + lastFail);
            collectRoot(decor, "主窗口", bottom, hidden, stats);
            for (View root : otherWindowRoots(decor, bottom)) {
                collectRoot(root, "其它窗口", bottom, hidden, stats);
            }
            List<String> lines = new ArrayList<>();
            int takeBottom = Math.min(bottom.size(), DUMP_MAX_PRINT);
            lines.addAll(bottom.subList(0, takeBottom));
            int dropped = bottom.size() - takeBottom;
            int takeHidden = Math.min(hidden.size(), DUMP_MAX_PRINT - takeBottom);
            if (takeHidden > 0) {
                lines.add("抖音树:--- 其它位置不可见节点（下四分之一之外）---");
                lines.addAll(hidden.subList(0, takeHidden));
            }
            dropped += hidden.size() - takeHidden;
            lines.add("抖音树:结束 遍历=" + stats[0] + " 打印=" + (lines.size() - 1)
                    + (dropped > 0 ? " 截断未打=" + dropped : "")
                    + (stats[1] > 0 ? " 深度截断=" + stats[1] : "")
                    + (stats[2] > 0 ? " 收集溢出=" + stats[2] : ""));
            // 转储标记走 writeAlways：树行本身走 Glass.log 分批，
            // verbose 没同步上时至少能证明转储触发过、卡在哪。
            LogBus.writeAlways("[抖音] 抖音树:开始转储 失败=" + lastFail);
            emitDumpLines(lines, 0);
        } catch (Throwable t) {
            Glass.log("抖音树:转储失败 " + t);
        }
    }

    private static void emitDumpLines(final List<String> lines, final int from) {
        int to = Math.min(lines.size(), from + DUMP_BATCH_LINES);
        for (int i = from; i < to; i++) Glass.log(lines.get(i));
        if (to < lines.size()) {
            MAIN.postDelayed(() -> emitDumpLines(lines, to), 1300L);
        }
    }

    /** 底栏可能挂在别的窗口（弹窗/悬浮窗）：枚举全部窗口根，失败只打一行。 */
    private static List<View> otherWindowRoots(View decor, List<String> note) {
        List<View> out = new ArrayList<>();
        try {
            Class<?> g = Class.forName("android.view.WindowManagerGlobal");
            Object inst = g.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field f = g.getDeclaredField("mViews");
            f.setAccessible(true);
            Object views = f.get(inst);
            if (views instanceof List) {
                for (Object o : (List<?>) views) {
                    if (o instanceof View && o != decor) out.add((View) o);
                }
            }
            note.add("抖音树:窗口根总数=" + (out.size() + 1)
                    + " 其它窗口=" + out.size());
        } catch (Throwable t) {
            note.add("抖音树:其它窗口枚举失败 " + t.getClass().getSimpleName());
        }
        return out;
    }

    private static void collectRoot(View root, String tag, List<String> bottom,
            List<String> hidden, int[] stats) {
        int quarterTop = root.getHeight() * 3 / 4;
        bottom.add("抖音树:[" + tag + "] 根=" + root.getClass().getName()
                + " " + root.getWidth() + "x" + root.getHeight()
                + " 下四分之一y>=" + quarterTop);
        collectNode(root, 0, quarterTop, root.getHeight(), bottom, hidden, stats);
    }

    private static void collectNode(View v, int depth, int quarterTop, int rootH,
            List<String> bottom, List<String> hidden, int[] stats) {
        if (v == null || stats[0]++ > 20000) return;
        int[] loc = new int[2];
        try {
            v.getLocationInWindow(loc);
        } catch (Throwable ignored) {
        }
        boolean intersects = loc[1] + Math.max(v.getHeight(), 1) > quarterTop
                && loc[1] <= rootH;
        boolean invisible = v.getVisibility() != View.VISIBLE
                || v.getAlpha() <= 0.01f;
        boolean label = hasTabLabel(v);
        if (intersects || label) {
            if (bottom.size() < 400) {
                bottom.add(describeNode(v, depth, loc, invisible, label));
            } else {
                stats[2]++;
            }
        } else if (invisible) {
            if (hidden.size() < 400) {
                hidden.add(describeNode(v, depth, loc, true, false));
            } else {
                stats[2]++;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (depth >= DUMP_MAX_DEPTH) {
                if (g.getChildCount() > 0) stats[1]++;
                return;
            }
            for (int i = 0; i < g.getChildCount(); i++) {
                collectNode(g.getChildAt(i), depth + 1, quarterTop, rootH,
                        bottom, hidden, stats);
            }
        }
    }

    private static boolean hasTabLabel(View v) {
        try {
            CharSequence cd = v.getContentDescription();
            if (cd != null && isTabLabel(cd.toString().trim())) return true;
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null && isTabLabel(t.toString().trim())) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isTabLabel(String text) {
        if (text.isEmpty() || text.length() > 12) return false;
        for (String label : TAB_LABELS) {
            if (text.equalsIgnoreCase(label) || text.startsWith(label)) return true;
        }
        return false;
    }

    private static String describeNode(View v, int depth, int[] loc,
            boolean invisible, boolean label) {
        StringBuilder sb = new StringBuilder("抖音树 ");
        for (int i = 0; i < Math.min(depth, 24); i++) sb.append(' ');
        sb.append('d').append(depth).append(' ');
        String cls = v.getClass().getName();
        if (cls.length() > 90) cls = "…" + cls.substring(cls.length() - 89);
        sb.append(cls);
        String idName = "-";
        try {
            if (v.getId() != View.NO_ID) {
                idName = v.getResources().getResourceEntryName(v.getId());
            }
        } catch (Throwable t) {
            idName = "0x" + Integer.toHexString(v.getId());
        }
        sb.append(" id=").append(idName);
        sb.append(" @").append(loc[0]).append(',').append(loc[1])
                .append(' ').append(v.getWidth()).append('x').append(v.getHeight());
        sb.append(" 子=").append(v instanceof ViewGroup
                ? ((ViewGroup) v).getChildCount() : 0);
        sb.append(' ').append(v.getVisibility() == View.VISIBLE ? "V"
                : v.getVisibility() == View.INVISIBLE ? "I" : "G");
        sb.append(" a=").append(Math.round(v.getAlpha() * 100f)).append('%');
        sb.append(" 点=").append(v.isClickable() ? 1 : 0);
        sb.append(" 附=").append(v.isAttachedToWindow() ? 1 : 0);
        if (invisible) sb.append(" 【隐】");
        if (label) sb.append(" 【签】");
        try {
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null && t.length() > 0) {
                    sb.append(" 文=\"").append(shortText(t)).append('"');
                }
            }
            CharSequence cd = v.getContentDescription();
            if (cd != null && cd.length() > 0) {
                sb.append(" 述=\"").append(shortText(cd)).append('"');
            }
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    private static String shortText(CharSequence s) {
        String t = s.toString().replace('\n', ' ').replace('\r', ' ').trim();
        return t.length() > 24 ? t.substring(0, 24) + "…" : t;
    }

    private static void wireSampler(Activity act, DouyinBackdrop backdrop) {
        try {
            DouyinVideoSampler s = new DouyinAdapter().videoSampler();
            if (s != null) {
                backdrop.setWindow(null);
                backdrop.setVideoSampler(s, act);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 点击

    /** 公开版主路：原生格 performClick，失败才在格内找可点后代。 */
    private static void onTab(Activity act, Holder h, int index) {
        if (!h.live || index < 0 || index >= 5) return;
        h.perfSettleUntil = Math.max(h.perfSettleUntil,
                SystemClock.uptimeMillis() + 450L);
        try {
            View row = findBar(act.getWindow().getDecorView());
            View item = null;
            if (row instanceof ViewGroup && ((ViewGroup) row).getChildCount() == 5) {
                item = ((ViewGroup) row).getChildAt(index);
            } else if (index < h.tabs.size()) {
                item = h.tabs.get(index);
            }
            if (item == null) {
                coordinateTap(act, h, index);
                return;
            }
            if (item.performClick()) return;
            clickDescendant(item, 0);
        } catch (Throwable t) {
            Glass.warnOnce("douyin-click", "抖音:点击转发失败 " + t);
        }
    }

    /**
     * 先挂状态点击转发：原生格子还没认到，按五格坐标把触摸派发给
     * decor 下层子 View（跳过自己的 shield/玻璃层），原生栏在
     * 哪棵子树里就由谁消费。选中态先跟手指走，后认到原生栏后
     * refreshTabs 按原生选中态纠正。
     */
    private static void coordinateTap(Activity act, Holder h, int index) {
        try {
            View decor = act.getWindow().getDecorView();
            int width = decor.getWidth();
            int height = decor.getHeight();
            if (width <= 0 || height <= 0 || !(decor instanceof ViewGroup)) return;
            Rect visible = new Rect();
            decor.getWindowVisibleDisplayFrame(visible);
            int bottom = Math.min(height, visible.bottom > 0 ? visible.bottom : height);
            float x = (index + 0.5f) * width / 5f;
            float y = bottom - dp(decor, 25f);
            long now = SystemClock.uptimeMillis();
            ViewGroup group = (ViewGroup) decor;
            View ownLayer = h.layer == null ? null : h.layer.view();
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                if (child == null || child == h.shield || child == ownLayer
                        || child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                float cx = x - child.getLeft();
                float cy = y - child.getTop();
                android.view.MotionEvent down = android.view.MotionEvent.obtain(
                        now, now, android.view.MotionEvent.ACTION_DOWN, cx, cy, 0);
                boolean consumed = child.dispatchTouchEvent(down);
                down.recycle();
                if (!consumed) continue;
                android.view.MotionEvent up = android.view.MotionEvent.obtain(
                        now, now + 50L, android.view.MotionEvent.ACTION_UP, cx, cy, 0);
                child.dispatchTouchEvent(up);
                up.recycle();
                if (index != 2) h.shownSelected = index;
                Glass.log("抖音:坐标转发点击格=" + index + " 消费="
                        + child.getClass().getSimpleName());
                return;
            }
            Glass.log("抖音:坐标转发点击格=" + index + " 无人消费");
        } catch (Throwable t) {
            Glass.warnOnce("douyin-coordinate-tap", "抖音:坐标转发失败 " + t);
        }
    }

    private static boolean clickDescendant(View v, int depth) {
        if (depth >= 5 || !(v instanceof ViewGroup)) return false;
        ViewGroup g = (ViewGroup) v;
        for (int i = g.getChildCount() - 1; i >= 0; i--) {
            View child = g.getChildAt(i);
            if (child == null) continue;
            if (child.isShown() && child.isClickable() && child.performClick()) {
                return true;
            }
            if (clickDescendant(child, depth + 1)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 每拍

    private static void tick(Activity act, Holder h) {
        if (!h.live) return;
        try {
            if (act.isFinishing() || act.isDestroyed()) {
                detach(act, false);
                return;
            }
            if (h.bar != null && !h.bar.isAttachedToWindow()) {
                // 原生栏被宿主摘掉：回先挂状态继续找，不摘 Dock。
                h.bar = null;
                h.tabs.clear();
                h.barCheckDue = true;
            }
            if (h.bar == null && (h.barCheckDue || h.tick % 25 == 0)) {
                h.barCheckDue = false;
                View row = findBar(act.getWindow().getDecorView());
                if (row != null) retarget(act, h, row);
            }
            if (h.bar != null && (h.barCheckDue || (h.tick % 25 == 0
                    && SystemClock.uptimeMillis() >= h.perfSettleUntil))) {
                h.barCheckDue = false;
                View row = findBar(act.getWindow().getDecorView());
                if (row != null && row != h.bar) {
                    retarget(act, h, row);
                }
            }
            if (h.layer != null && h.layer.view() != null) {
                View layerView = h.layer.view();
                if (layerView.getParent() == null) {
                    long now = SystemClock.uptimeMillis();
                    View decor = act.getWindow().getDecorView();
                    if (decor instanceof ViewGroup) {
                        ((ViewGroup) decor).addView(layerView,
                                new FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT));
                        if (now - orphanWarnAt > 60000L) {
                            orphanWarnAt = now;
                            Glass.log("抖音:玻璃层被摘出，已挂回");
                        }
                    } else {
                        detach(act, false);
                        attempt(act, 0);
                        return;
                    }
                }
            }
            if (h.layer != null && h.layer.isBroken()) {
                if (!FORCE_FALLBACK.containsKey(act)) {
                    FORCE_FALLBACK.put(act, Boolean.TRUE);
                    Glass.log("抖音:玻璃层损坏，切 Canvas 兜底重装");
                    detach(act, false);
                    attempt(act, 0);
                } else {
                    Glass.log("抖音:兜底也损坏，摘掉 Dock 还原原生底栏");
                    detach(act, true);
                }
                return;
            }
            if (h.tick % 25 == 0) {
                try {
                    DockPrefs.syncFromModule(act);
                } catch (Throwable ignored) {
                }
                if (!enabled(act)) {
                    detach(act, true);
                    return;
                }
            }
            ensureGuard(act, h);
            DouyinSelfMask.mask(h.bar);
            DouyinBridge.setGlassHeight(act, h.glassPillPx);
            DouyinBridge.apply(act, h.bar);
            h.tick++;
            Activity top = DouyinEntry.topActivity();
            if (h.paused) {
                // 焦点读不到但顶层活动就是自己：别被 paused 卡死
                // 永远 hide（挂上了也看不见）。
                if (act.hasWindowFocus() || top == act) h.paused = false;
                else {
                    hide(act, h);
                    return;
                }
            }
            boolean otherOnTop = top != null && top != act
                    && !top.isFinishing() && !top.isDestroyed();
            boolean show = !otherOnTop && (h.bar == null
                    || (h.bar.isAttachedToWindow()
                    && h.bar.getVisibility() == View.VISIBLE
                    && h.bar.getWidth() > 0));
            if (!show) {
                hide(act, h);
                return;
            }
            if (!isVisible(h)) show(act, h);
            // 宿主后加全屏内容层会把 Dock 埋到下面（原生栏不在
            // decor 树里，内容层晚到是常态）：每 25 拍把 shield+
            // 玻璃层提回最上层，alpha 被刷掉也补回。
            if (h.tick % 25 == 0 && h.layer != null && h.layer.view() != null) {
                View lv = h.layer.view();
                if (lv.getAlpha() < 1f) lv.setAlpha(1f);
                ViewGroup parent = lv.getParent() instanceof ViewGroup
                        ? (ViewGroup) lv.getParent() : null;
                if (parent != null
                        && parent.getChildAt(parent.getChildCount() - 1) != lv) {
                    if (h.shield != null) h.shield.bringToFront();
                    lv.bringToFront();
                }
            }
            if (h.tabs.isEmpty() || h.bar == null
                    || !(h.bar instanceof ViewGroup)
                    || ((ViewGroup) h.bar).getChildCount() != h.tabs.size()
                    || h.tick % 5 == 0) collectTabs(h);
            View decor = act.getWindow().getDecorView();
            h.lastW = decor.getWidth();
            h.lastH = decor.getHeight();
            applyGeometry(act, h);
            refreshTabs(act, h);
            if (h.tick % 2 == 0) h.backdrop.pump(); // 采样泵不沉降延后（审计恢复，只动接线）
            pushBackdrop(h);
            h.backdrop.setActive(true);
            h.backdrop.setVideoSamplingBlocked(DouyinBridge.shopActive(act));
            applyNavBar(act, h);
        } catch (Throwable t) {
            Glass.warnOnce("douyin-tick", "抖音:每拍处理失败 " + t);
        }
    }

    private static void retarget(Activity act, Holder h, View row) {
        if (h.bar == null) {
            LogBus.writeAlways("[抖音] 抖音:原生栏后认到，压原生栏 "
                    + describe(row));
        }
        DouyinSelfMask.restore(h.bar);
        h.bar = row;
        collectTabs(h);
        DouyinSelfMask.mask(row);
        watchBar(act, row);
        h.lastSig = "";
        refreshTabs(act, h);
        applyGeometry(act, h);
        pushBackdrop(h);
        applyNavBar(act, h);
    }

    private static boolean isVisible(Holder h) {
        return h.layer != null && h.layer.view() != null
                && h.layer.view().getVisibility() == View.VISIBLE;
    }

    private static void show(Activity act, Holder h) {
        if (h.layer != null && h.layer.view() != null)
            h.layer.view().setVisibility(View.VISIBLE);
        if (h.shield != null) h.shield.setVisibility(View.VISIBLE);
        if (h.backdrop != null) h.backdrop.setActive(true);
        DouyinSelfMask.mask(h.bar);
        applyNavBar(act, h);
    }

    private static void hide(Activity act, Holder h) {
        if (h.layer != null && h.layer.view() != null)
            h.layer.view().setVisibility(View.GONE);
        if (h.shield != null) h.shield.setVisibility(View.GONE);
        if (h.backdrop != null) h.backdrop.setActive(false);
        if (h.layer != null && !h.sideRailSig.isEmpty()) {
            h.sideRailSig = "";
            h.railRegion = null;
            h.layer.setSideRail(new Rect(), new Rect[0], new Bitmap[0]);
            h.layer.setSideRailBackdrop(null, new Rect(), false);
        }
    }

    /**
     * 摘 Dock。普通摘除只摘不还原（与公开版一致）；
     * 设置开关关掉、兜底也坏时 restoreNative=true，还原原生栏
     * alpha 与导航栏，原生底栏能回来用。
     */
    private static void detach(Activity act, boolean restoreNative) {
        Holder h = ALL.remove(act);
        if (h == null) return;
        h.live = false;
        try {
            DouyinBridge.dispose(act);
        } catch (Throwable ignored) {
        }
        if (h.poll != null) MAIN.removeCallbacks(h.poll);
        removeGuard(h);
        if (h.layer != null) {
            try {
                h.layer.dispose();
            } catch (Throwable ignored) {
            }
            if (h.layer.view() != null) {
                ViewParent p = h.layer.view().getParent();
                if (p instanceof ViewGroup)
                    ((ViewGroup) p).removeView(h.layer.view());
            }
        }
        if (h.backdrop != null) h.backdrop.setActive(false);
        if (h.railBackdrop != null) h.railBackdrop.setActive(false);
        if (h.shield != null) {
            ViewParent p = h.shield.getParent();
            if (p instanceof ViewGroup) ((ViewGroup) p).removeView(h.shield);
        }
        if (restoreNative) {
            DouyinSelfMask.restore(h.bar);
            restoreNavBar(act, h);
        }
    }

    /** 每帧复压原生行 alpha，防宿主刷回。 */
    private static void ensureGuard(final Activity act, final Holder h) {
        try {
            View decor = act.getWindow().getDecorView();
            if (h.guard != null && h.guardDecor == decor) return;
            removeGuard(h);
            h.guardDecor = decor;
            h.guard = () -> {
                if (h.live) DouyinSelfMask.mask(h.bar);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(h.guard);
        } catch (Throwable ignored) {
        }
    }

    private static void removeGuard(Holder h) {
        try {
            if (h.guard != null && h.guardDecor != null) {
                ViewTreeObserver o = h.guardDecor.getViewTreeObserver();
                if (o.isAlive()) o.removeOnPreDrawListener(h.guard);
            }
        } catch (Throwable ignored) {
        }
        h.guard = null;
        h.guardDecor = null;
    }

    // ------------------------------------------------------------ 几何/格子

    private static int dp(View v, float value) {
        try {
            return (int) (value * v.getResources().getDisplayMetrics().density);
        } catch (Throwable t) {
            return (int) value;
        }
    }

    private static void applyGeometry(Activity act, Holder h) {
        if (h.layer == null) return;
        try {
            View decor = act.getWindow().getDecorView();
            float density = decor.getResources().getDisplayMetrics().density;
            int width = decor.getWidth();
            int height = decor.getHeight();
            if (width <= 0 || height <= 0) return;
            Rect visible = new Rect();
            decor.getWindowVisibleDisplayFrame(visible);
            int bottom = Math.min(height, visible.bottom > 0 ? visible.bottom : height);
            int pillH = dp(decor, DockPrefs.HEIGHT_DP);
            int gap = dp(decor, DockPrefs.BOTTOM_GAP_DP);
            int edge = dp(decor, DockPrefs.sideMarginDp(5));
            int pad = dp(decor, 40f);
            int top = bottom - gap - pillH;
            Rect tabs = new Rect(edge, top, width - edge, top + pillH);
            Rect region = new Rect(0, Math.max(0, top - pad), width,
                    Math.min(height, bottom + pad));
            h.glassPillPx = pillH;
            h.layer.setGeometry(region, tabs, new Rect());
            if (h.shield != null) {
                FrameLayout.LayoutParams lp;
                if (h.bar != null) {
                    int[] loc = new int[2];
                    h.bar.getLocationInWindow(loc);
                    lp = new FrameLayout.LayoutParams(
                            Math.max(1, h.bar.getWidth()),
                            Math.max(1, h.bar.getHeight()));
                    lp.leftMargin = loc[0];
                    lp.topMargin = loc[1];
                } else {
                    // 先挂状态：shield 盖底部原生栏区域（Dock 胶囊+边距），
                    // 原生栏触摸不漏，格子点击走坐标转发。
                    int shieldH = gap + pillH + dp(decor, 8f);
                    lp = new FrameLayout.LayoutParams(width, shieldH);
                    lp.leftMargin = 0;
                    lp.topMargin = Math.max(0, bottom - shieldH);
                }
                h.shield.setLayoutParams(lp);
            }
            Rect backdropRegion = new Rect(region);
            backdropRegion.left = Math.max(0, backdropRegion.left);
            backdropRegion.top = Math.max(0, backdropRegion.top);
            h.backdrop.setRegion(backdropRegion);
            int[] overlayLoc = new int[2];
            decor.getLocationInWindow(overlayLoc);
            if (updateSideRail(act, h, overlayLoc, top, density, width, pad)) {
                ensureRailFastFollow(act, h);
            }
        } catch (Throwable t) {
            Glass.warnOnce("douyin-geometry", "抖音:几何计算失败 " + t);
        }
    }

    private static void refreshTabs(Activity act, Holder h) {
        if (h.layer == null) return;
        try {
            float density = act.getResources().getDisplayMetrics().density;
            int selected = selectedIndex(h);
            if (selected >= 0 && selected != 2) h.shownSelected = selected;
            h.videoPage = h.shownSelected == 0 || h.shownSelected == 1;
            Bitmap[] icons = new Bitmap[5];
            Bitmap[] fills = new Bitmap[5];
            boolean[] keep = new boolean[5];
            boolean[] keepLine = new boolean[5];
            float[] sizes = new float[5];
            int[] badges = new int[5];
            String[] badgeTexts = new String[5];
            android.graphics.Bitmap[] badgeImages = new android.graphics.Bitmap[5];
            for (int i = 0; i < 5; i++) {
                icons[i] = DouyinIcons.line(i, density);
                fills[i] = DouyinIcons.fill(i, density);
                keep[i] = i == 2;
                keepLine[i] = i == 2;
                sizes[i] = i == 2 ? 40f : 24f;
                if (SystemClock.uptimeMillis() < h.perfSettleUntil
                        && h.perfBadgeCache != null && h.perfBadgeCache.length == 5) {
                    badges[i] = h.perfBadgeCache[i];
                    badgeTexts[i] = h.perfBadgeTextCache == null ? null : h.perfBadgeTextCache[i];
                    badgeImages[i] = h.perfBadgeImageCache == null ? null : h.perfBadgeImageCache[i];
                } else {
                    badges[i] = i < h.tabs.size() ? badgeOf(h.tabs.get(i), LABELS[i], badgeTexts, badgeImages, i) : 0;
                }
            }
            if (SystemClock.uptimeMillis() >= h.perfSettleUntil) {
                h.perfBadgeCache = badges.clone();
                h.perfBadgeTextCache = badgeTexts.clone();
                h.perfBadgeImageCache = badgeImages.clone();
            }
            boolean dark = hostDark(act, h);
            String sig = h.shownSelected + "|" + dark + "|"
                    + badges[0] + "," + badges[1] + "," + badges[3] + "," + badges[4]
                    + "|" + java.util.Arrays.toString(badgeTexts)
                    + "|" + System.identityHashCode(badgeImages[0])
                    + "," + System.identityHashCode(badgeImages[1])
                    + "," + System.identityHashCode(badgeImages[3])
                    + "," + System.identityHashCode(badgeImages[4]);
            if (sig.equals(h.lastSig)) return;
            h.lastSig = sig;
            h.layer.setAppearance(false, dark ? 2 : 1);
            h.layer.setTabs(LABELS.clone(), icons, h.shownSelected);
            h.layer.setTabFills(fills, keep);
            h.layer.setTabKeepLineColors(keepLine);
            h.layer.setIconSizes(sizes);
            h.layer.setLabelTextSizeSp(12f);
            h.layer.setSelectedLabelColor(DouyinAssets.selectedLabelColor());
            h.layer.setPlus(DouyinAssets.ACCENT, 2);
            h.layer.setPlusWide(true);
            h.layer.setBadges(badges);
            h.layer.setBadgeTexts(badgeTexts);
            h.layer.setBadgeImages(badgeImages);
        } catch (Throwable t) {
            Glass.warnOnce("douyin-tabs", "抖音:格子刷新失败 " + t);
        }
    }

    private static int selectedIndex(Holder h) {
        for (int i = 0; i < h.tabs.size() && i < 5; i++) {
            View tab = h.tabs.get(i);
            if (tab != null && (tab.isSelected() || tab.isActivated())) return i;
        }
        return -1;
    }

    private static boolean hostDark(Activity act, Holder h) {
        long now = SystemClock.uptimeMillis();
        if (h.darkAt != 0L && now - h.darkAt < 700L) return h.dark;
        boolean dark;
        try {
            // ① 先看底栏自己的文字色：这一条最诚实。
            //    以前按「背景纯色」判，一路往上摸到窗口那层白底 —— 夜间就还是白玻璃黑字。
            Boolean byInk = darkByBarInk(h);
            if (byInk != null) {
                dark = byInk;
            } else {
                // 再看底栏纯色底。底栏背景透明时 solidBg 会往上摸到窗口白底，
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
            if (h.dark != dark) h.lastSig = "";
            h.dark = dark;
            h.darkAt = now;
        }
        return dark;
    }

    /**
     * 按底栏文字颜色判深浅：文字是浅色 = 宿主在用深色主题。
     *
     * 往上找纯色底会摸到窗口那一层，而那一层经常和当前主题不是一回事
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

    private static void applyNavBar(Activity act, Holder h) {
        try {
            Window w = act == null ? null : act.getWindow();
            if (w != null) applyNavBarLight(w, h);
        } catch (Throwable ignored) {
        }
    }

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
            Glass.warnOnce("douyin-nav", "抖音:导航栏透明失败 " + t);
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
            // 以前 light 分支一个位都不改，这里就跳过了；现在改成「改过就还」。
            if ((!light || h.navFlagsSaved) && decor.getSystemUiVisibility() != h.navFlags) {
                decor.setSystemUiVisibility(h.navFlags);
            }
            h.navFlagsSaved = false;
        } catch (Throwable ignored) {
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
                        || DouyinSelfMask.effectiveAlpha(v) <= 0.02f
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
                Glass.log("抖音:角标识别 " + key);
            }
            return result;
        } catch (Throwable t) {
            Glass.warnOnce("badge-scan-抖音",
                    "抖音角标扫描失败 label=" + label + ": " + t);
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

/** 落点门（2026-12-19 用户清单）：只接消息格（消息/私信/聊天/Messages/Chats/Direct/Inbox）。没念到的格一律不接。 */
    private static boolean badgeIsMessageTab(String label) {
        if (label == null) return false;
        String s = label.trim();
        if (s.contains("消息") || s.contains("私信") || s.contains("聊天")) return true;
        String low = s.toLowerCase(java.util.Locale.ROOT);
        return low.contains("message") || low.contains("chat")
                || low.contains("direct") || low.contains("inbox");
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
            DouyinSideRailData rail = new DouyinAdapter().sideRail(act, h.bar instanceof ViewGroup ? (ViewGroup) h.bar : null);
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
                    h.railBackdrop = new DouyinBackdrop();
                    h.railBackdrop.setContent(h.content);
                    h.railBackdrop.setSampleScale();
                    // 竖条抓画面共用上游采样器（与 Dock 同一份帧源，
                    // 不再单独抓一份，2026-12-18 用户定）。
                    h.railBackdrop.setVideoSampler(
                            new DouyinAdapter().videoSampler(), act);
                    final String railPkg = act.getPackageName();
                    h.railBackdrop.setTextureLive(
                            true);
                    h.railBackdrop.setFastPump(
                            true, () -> true);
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
        DouyinBackdrop backdrop = h.railBackdrop;
        Rect region = h.railRegion;
        if (iso == null || backdrop == null || region == null) return;
        try {
            boolean videoFrame = backdrop.hasUsableVideoFrame();
            boolean textureCapable = backdrop.textureLive();
            boolean textureLive = textureCapable
                    && backdrop.hasTextureVideoLayer();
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
            iso.setSideRailBackdrop(frame, region, videoFrame && !textureLive);
        } catch (Throwable ignored) {
        }
    }

    private static void pushBackdrop(Holder h) {
        DockLayer iso = h.layer;
        DouyinBackdrop backdrop = h.backdrop;
        if (iso == null || backdrop == null) return;
        try {
            // 合成，玻璃照常模糊，和其它页面一样（用户 2026-12-16 决定）。
            // 只有抓不到真帧时才透明兜底：连 painter 一起停，只留玻璃半透明
            // 材质透出真实视频，绝不拿黑块合成灰板分层。
            boolean videoFrame = backdrop.hasUsableVideoFrame();
            // TextureView 实时路：painter 画树实时带视频纹理（40fps 重录），
            // 抓帧位图只垫底。以前位图合成无条件优先，pump 又只在 200ms
            boolean textureLive = backdrop.textureLive()
                    && backdrop.hasTextureVideoLayer();
            // 只在真有 SurfaceView 视频面且抓不到帧时停采防黑块；视频格
            // 误判的非视频页（静态频道/格序读错）照常 painter+位图模糊，
            // 不整页没模糊。TextureView 路翻页瞬间层还没认到（日志
            // 12:53:23 视频层0）也不停采：painter 画树带纹理，停了
            boolean suppress = h.videoPage && !videoFrame && !textureLive
                    && backdrop.hasSurfaceVideoLayer();
            String sig = "帧=" + videoFrame + " 纹理层=" + textureLive
                    + " Surface层=" + backdrop.hasSurfaceVideoLayer()
                    + " 视频页=" + h.videoPage                    + " 停采=" + suppress;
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
            iso.setBackdrop(sampled, videoFrame && !textureLive);
            h.lastBackdropEmpty = false;
        } catch (Throwable t) {
            Glass.warnOnce("douyin-backdrop", "抖音:玻璃背景采样失败 " + t);
        }
    }

}
