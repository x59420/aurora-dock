package com.aurora.dock.apps.youtube;

import android.app.Activity;
import android.content.res.Resources;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import com.aurora.dock.Glass;
import com.aurora.dock.SelfMask;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.WeakHashMap;

/**
 * YouTube Shorts 视频铺到屏底（Dock 背后），控件锚点保持原生位置。
 *
 * 现象：原生底栏被遮罩后，Shorts 根（reel_watch_fragment_root）停在底栏
 * 上沿，pane_fragment_container 还把底栏高度当 paddingBottom 留着，
 * 视频下方一条黑带，Dock 浮在黑带上。
 *
 * 历史：0.1.70 照 LiquidTab 的 YouTubeShortsLayout 把 pane 内边距归零、
 * Shorts 根下边距往下延，黑带没了，但右侧操作栏 / 文案 / 进度条跟着
 * 整页下沉到 Dock 背后，用户否掉，0.1.71 整段停用。0.2.24 把延伸和
 * 控件补偿都做上，真机反馈仍是「视频延伸后控件没有回到原位」。
 *
 * 0.2.24 的根因（代码排查，三条叠加）：
 * ① 补偿量漏算 pane 内边距那截。pane 的 paddingBottom 就是底栏高，
 *    归零本身已把根底边往下推一截（根填满 pane 内容区时推满底栏高），
 *    之后再量「内容区底 − 页面底」的差额 ext 往往≈0，于是补偿量≈0、
 *    compensate() 还因 ext<=0 直接返回，控件被内边距那截整段压沉，
 *    且零命中回滚也永远不触发。延伸量必须按「根底边相对原生底边的
 *    总位移」算，内边距和负边距都算进去。
 * ② 控件原生锚点 capture 时机错。首次补偿在延伸布局生效之前（同一
 *    tick / 同一帧布局回调里）就 capture 底边再减 ext，把原生锚点
 *    记低了 ext；之后几何验沉恒判「还沉着 ext」，每两轮 tick 在
 *    bottomMargin / translationY 之间来回切换，切换帧控件不是上跳
 *    就是下沉，margin 抬不动的控件更是一半时间沉在下面。锚点必须
 *    按 capture 当刻布局里实际已生效的下沉量（geometrySink）折算。
 * ③ 回滚判据太弱：结构齐（refresher/recycler/player）就允许先延伸，
 *    只要曾经命中过任意一个控件 hadHits 就永不回滚；id 名单只命中
 *    一部分（比如只认到进度条）时，其余控件沉着也没人管。
 *
 * 现在的做法：
 * 延伸：绑定时先记原生根底边 nativeRootBottom（未动任何布局之前），
 * 总延伸量 ext = 内容区底 − 原生根底边（上限根高 1/4 且不超过底栏高
 * +64dp）。先归零 pane 内边距（记原值），负边距初始值按 ext−内边距
 * 预测，之后在布局回调里按实测根底边反馈修正 marginExt，直到实测
 * 下沉 geometrySink 与 ext 对齐；修正不动（margin 不生效等）就把
 * 补偿量降到实测下沉量，宁留黑带不让控件错位。
 *
 * 补偿：与延伸同一 tick 预先施加（布局生效那一帧控件就已在原生位），
 * 补偿量恒等于总延伸量 ext。挂 OnGlobalLayoutListener 同帧处理新
 * 页面，tick 兜底全扫。控件认法双保险：id 名单（LiquidTab 用过的
 * 真实资源名）+ 结构判据（Shorts 根子树内、非播放器子树、底边锚在
 * 原生根底边上方 38% 根高以内、高度不超过 62% 根高的可见 overlay；
 * 全宽的只收矮的，避开弹层/渐变罩）。嵌套命中只补偿最外层。
 * 补偿优先 bottomMargin，几何验沉不过切 translationY；近全高容器
 * （如 reel_player_page_content）不许 translation（会把顶部控件一起
 * 抬走），margin 抬不动就改为穿透、直接补偿它里面的底部控件。
 *
 * 回滚（宁留黑带不下沉）：延伸前必须先认到至少一个控件（id 或结构），
 * 认不到等 10 轮后对这个根实例停用；延伸后每个控件都按原生锚点
 * 验沉，两种模式都抬不回、或宿主反复改写补偿、或延伸本身不生效，
 * 全部还原并停用。离开 Shorts（连续两轮不见）同样全部还原。
 */
public final class YoutubeExtend {

    private YoutubeExtend() {}

    // ------------------------------------------------------------------ id

    private static final String[] CONTROL_NAMES = {
            "reel_player_page_content",
            "reel_player_footer_container",
            "reel_video_interactions",
            "reel_progress_bar",
            "reel_time_bar",
            "time_bar",
            "time_bar_reference_view",
            "reel_speedmaster_edu_container",
            "reel_clear_mode_exit_button",
    };

    private static String resolvedPkg;
    private static int rootId;
    private static int refresherId;
    private static int recyclerId;
    private static int playerId;
    private static int paneId;
    private static int[] controlIds;

    private static void resolveIds(Activity act) {
        String pkg = act.getPackageName();
        if (pkg.equals(resolvedPkg)) return;
        Resources res = act.getResources();
        rootId = res.getIdentifier("reel_watch_fragment_root", "id", pkg);
        refresherId = res.getIdentifier("reel_watch_refresher", "id", pkg);
        recyclerId = res.getIdentifier("reel_recycler", "id", pkg);
        playerId = res.getIdentifier("reel_watch_player", "id", pkg);
        paneId = res.getIdentifier("pane_fragment_container", "id", pkg);
        controlIds = new int[CONTROL_NAMES.length];
        for (int i = 0; i < CONTROL_NAMES.length; i++) {
            controlIds[i] = res.getIdentifier(CONTROL_NAMES[i], "id", pkg);
        }
        resolvedPkg = pkg;
    }

    private static String missingIdNames() {
        StringBuilder sb = new StringBuilder();
        if (rootId == 0) sb.append(" reel_watch_fragment_root");
        if (paneId == 0) sb.append(" pane_fragment_container");
        for (int i = 0; i < CONTROL_NAMES.length; i++) {
            if (controlIds[i] == 0) sb.append(' ').append(CONTROL_NAMES[i]);
        }
        return sb.length() == 0 ? "无" : sb.toString().trim();
    }

    // ------------------------------------------------------------------ 状态

    private static final int MODE_MARGIN = 0;
    private static final int MODE_TRANSLATION = 1;
    private static final int MODE_PASSTHROUGH = 2;

    private static final class Control {
        int mode = MODE_MARGIN;
        int baseMargin;
        float baseTranslation;
        /** 原生锚点：控件底边在未延伸布局里的窗口坐标（已按页高归一）。 */
        int nativeBottom;
        /** 本控件的额外上抬：只有底边压进 Dock 带的才抬，操作栏不跟着高。 */
        int extra;
        int appliedExt = -1;
        int failStrikes;
        int reapplies;
        long lastReapplyAt;
        boolean fullHeight;
        boolean triedMargin;
        boolean triedTranslation;
        boolean givenUp;
    }

    private static final class State {
        ViewGroup root;
        ViewGroup pager;
        boolean structureOk;
        int baseMargin;
        /** 总延伸量（内边距那截 + 负边距那截）。 */
        int ext;
        /** 额外上抬：原生锚点在 Dock 上沿之下时再抬一截，控件底边到 Dock 上方 4dp。 */
        int extraLift;
        int dockTop;
        boolean bandLogged;
        /** 负边距那截：根 bottomMargin = baseMargin - marginExt。 */
        int marginExt;
        int padRemoved;
        /** 实测下沉：当前根底边 − 原生根底边（布局里已生效的那部分）。 */
        int geometrySink;
        int nativeRootTop;
        int nativeRootBottom;
        int nativeRootH;
        int rootW;
        boolean started;
        boolean extCapped;
        boolean hadHits;
        boolean loggedFull;
        boolean loggedSettled;
        boolean rollbackPending;
        int notShownStrikes;
        int gateStrikes;
        int settledTicks;
        int feedbackAdjusts;
        int feedbackStrikes;
        long lastSignature = Long.MIN_VALUE;
        WeakReference<View> unsupportedRoot;
        WeakReference<ViewGroup> barRef;
        WeakReference<View> contentRef;
        int origBarH;
        final HashMap<View, Integer> paddings = new HashMap<View, Integer>();
        final HashMap<ViewGroup, boolean[]> clips = new HashMap<ViewGroup, boolean[]>();
        final HashMap<View, Control> controls = new HashMap<View, Control>();
        /** 进度条实测兜底：原 translationY，底边压进 Dock 时按差额上抬。 */
        final HashMap<View, Float> progressBase = new HashMap<View, Float>();
        ViewTreeObserver.OnGlobalLayoutListener listener;
        View listenerRoot;
        boolean inListener;
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

    private static int dp(View v, float d) {
        return (int) (v.getResources().getDisplayMetrics().density * d + 0.5f);
    }

    // ------------------------------------------------------------------ 入口（tick，400ms 一轮）

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        try {
            if (act.isFinishing() || act.isDestroyed()) {
                State dead = STATES.remove(act);
                if (dead != null) restore(dead, "Activity 结束");
                return;
            }
            resolveIds(act);
            View decor = bar.getRootView();
            if (!(decor instanceof ViewGroup)) return;
            State st = STATES.get(act);
            if (st == null) {
                st = new State();
                STATES.put(act, st);
            }
            st.barRef = new WeakReference<ViewGroup>(bar);
            st.origBarH = origBarH;
            // 底色守卫每轮都跑，不等 Shorts 根认全：切页那几轮根还没绑上，
            // 正是原生底栏底色露出来的窗口。
            guardBand(st);
            View content = act.findViewById(android.R.id.content);
            if (content != null) st.contentRef = new WeakReference<View>(content);

            View found = rootId != 0 ? decor.findViewById(rootId) : null;
            ViewGroup root = found instanceof ViewGroup ? (ViewGroup) found : null;
            boolean fullPage = root != null && root.isShown() && root.getHeight() > 0
                    && root.getWidth() >= decor.getWidth() * 0.9f
                    && root.getHeight() >= decor.getHeight() * 0.5f;
            if (!fullPage) {
                // 离开 Shorts：连续两轮不见才还原，避开转场那一两帧的闪烁；
                // 还原前延伸留在隐藏的根上，看不见，不影响当前页。
                if (st.root != null && ++st.notShownStrikes >= 2) {
                    restore(st, "离开 Shorts");
                }
                return;
            }
            st.notShownStrikes = 0;
            if (st.unsupportedRoot != null && st.unsupportedRoot.get() == root) return;

            if (st.root != root) {
                if (st.root != null) restore(st, "Shorts 根换实例");
                if (!bind(st, root, content)) return; // 转场中，下一轮再绑
            } else if (st.ext > 0 && root.getWidth() != st.rootW) {
                // 旋转 / 分屏：几何全变，还原后下一轮按新尺寸重新延伸。
                restore(st, "尺寸变化");
                return;
            }
            st.rootW = root.getWidth();
            measureSink(st);
            st.extraLift = computeExtraLift(st);
            guardBand(st);

            int desired = desiredTotal(st, content);
            if (desired <= 0 && !st.started && st.extraLift <= 0) {
                if (!st.loggedFull) {
                    st.loggedFull = true;
                    Glass.log("Dock:YouTube Shorts 本已铺满屏底，不延伸");
                }
                liftProgress(st);
                return;
            }
            if (!st.started && !st.hadHits) {
                // 延伸前先认控件：id 名单或结构判据至少命中一个才动手，
                // 盲延会让未知控件下沉。等太久就对这个根实例停用。
                ArrayList<View> hits = scanControls(st);
                if (!hits.isEmpty()) {
                    st.hadHits = true;
                    Glass.log("Dock:YouTube Shorts 延伸前命中控件 " + hits.size()
                            + " 个（结构=" + (st.structureOk ? "齐" : "不全") + "）");
                } else if (++st.gateStrikes >= 10) {
                    st.unsupportedRoot = new WeakReference<View>(root);
                    Glass.log("Dock:YouTube Shorts 控件 id 与结构都认不到，不延伸"
                            + "（root=" + root.getWidth() + "x" + root.getHeight()
                            + " 解析不到的 id：" + missingIdNames() + "）");
                    restore(st, "认不到控件");
                    return;
                } else {
                    liftProgress(st);
                    return;
                }
            }

            extendStep(st, desired);
            if (st.rollbackPending) {
                rollback(st, "延伸不生效");
                return;
            }
            compensate(st, true, 0);
            liftProgress(st);
            if (st.rollbackPending) rollback(st, "控件抬不回原生位");
        } catch (Throwable ignored) {
        }
    }

    /** 绑定新根：先记原生几何（任何布局改动之前）。转场中返回 false。 */
    private static boolean bind(State st, ViewGroup root, View content) {
        int[] loc = new int[2];
        root.getLocationInWindow(loc);
        int nativeBottom = loc[1] + root.getHeight();
        if (content != null && content.getHeight() > 0) {
            int[] cloc = new int[2];
            content.getLocationInWindow(cloc);
            int gap = cloc[1] + content.getHeight() - nativeBottom;
            // 原生间隙应约等于底栏高；差太多说明根还在转场滑动中，
            // 这时记的原生锚点是错的，等它停稳下一轮再绑。
            int cap = capOf(st, root);
            if (gap > cap + dp(root, 32) || gap < -dp(root, 32)) return false;
        }
        st.root = root;
        st.rootW = root.getWidth();
        st.nativeRootTop = loc[1];
        st.nativeRootBottom = nativeBottom;
        st.nativeRootH = root.getHeight();
        st.geometrySink = 0;
        ViewGroup.LayoutParams lp = root.getLayoutParams();
        st.baseMargin = lp instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
        View refresher = uniqueChild(root, refresherId);
        View recycler = refresher instanceof ViewGroup
                ? uniqueChild((ViewGroup) refresher, recyclerId) : null;
        View player = uniqueChild(root, playerId);
        st.pager = recycler instanceof ViewGroup ? (ViewGroup) recycler : null;
        st.structureOk = refresher != null && recycler != null && player != null
                && recycler.isShown();
        registerListener(st, root);
        Glass.log("Dock:YouTube Shorts 根已绑定 " + root.getWidth() + "x" + root.getHeight()
                + " 原生底边=" + nativeBottom
                + " 结构=" + (st.structureOk ? "refresher/recycler/player 齐" : "不全")
                + " 解析不到的 id：" + missingIdNames());
        return true;
    }

    private static View uniqueChild(ViewGroup parent, int id) {
        if (id == 0) return null;
        View hit = null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c.getId() == id) {
                if (hit != null) return null;
                hit = c;
            }
        }
        return hit;
    }

    private static int capOf(State st, ViewGroup root) {
        int cap = (st.nativeRootH > 0 ? st.nativeRootH : root.getHeight()) / 4;
        ViewGroup bar = st.barRef != null ? st.barRef.get() : null;
        int barH = bar != null && bar.getHeight() > 0 ? bar.getHeight() : st.origBarH;
        if (barH > 0) cap = Math.min(cap, barH + dp(root, 64));
        return cap;
    }

    /** 总延伸量：内容区底 − 原生根底边（内边距与负边距合计要推的距离）。 */
    private static int desiredTotal(State st, View content) {
        if (content == null || content.getHeight() <= 0 || st.root == null) return 0;
        int[] cloc = new int[2];
        content.getLocationInWindow(cloc);
        int desired = cloc[1] + content.getHeight() - st.nativeRootBottom;
        if (desired < 4) return 0;
        int cap = capOf(st, st.root);
        return Math.min(desired, cap);
    }

    /** 实测下沉量：当前根底边相对原生根底边推了多少（布局已生效部分）。 */
    private static void measureSink(State st) {
        ViewGroup root = st.root;
        if (root == null || root.getHeight() <= 0) return;
        int[] loc = new int[2];
        root.getLocationInWindow(loc);
        st.geometrySink = loc[1] + root.getHeight() - st.nativeRootBottom;
    }

    /** 补偿总量 = 延伸量 + 额外上抬。 */
    private static int lift(State st) { return st.ext + st.extraLift; }

    /** 单控件补偿 = 延伸量 + 它自己的额外上抬（底边离 Dock 越远越少）。 */
    private static int liftOf(State st, Control c) { return st.ext + c.extra; }

    /**
     * 额外上抬量：控件补偿回原生锚点还不够——Dock 64dp 与原生底栏同中心，
     * 上沿比原生栏上沿高，进度条（锚在原生根底边）正好被 Dock 上边缘压住，
     * 作者行也贴着 Dock。按用户定的间隙，控件底边要到 Dock 上沿上方 4dp：
     * extra = 原生根底边 − (Dock 上沿 − 4dp)，钳制 0..32dp。
     */
    private static int computeExtraLift(State st) {
        ViewGroup bar = st.barRef != null ? st.barRef.get() : null;
        if (bar == null || st.root == null) return st.extraLift;
        int barH = st.origBarH > 0 ? st.origBarH : bar.getHeight();
        if (barH <= 0) return st.extraLift;
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        // 底栏压成 0 高时 loc 是底边：按「底边 − 原栏高」还原上沿再算 Dock 上沿。
        int dockTop = Glass.dockTop(bar.getContext(), bar.getRootView(),
                bar.getRootView() == null ? 0 : bar.getRootView().getHeight(),
                bar.getResources().getDisplayMetrics().density,
                loc[1] + bar.getHeight() - barH + (barH - dp(bar, 64)) / 2);
        st.dockTop = dockTop;
        int extra = st.nativeRootBottom - (dockTop - dp(bar, 4));
        return Math.max(0, Math.min(dp(bar, 32), extra));
    }

    /**
     * 底色偶尔重现：切页 / 页面回收时宿主会把原生底栏 alpha 刷回 1、
     * 或换一个新底栏实例（不在 SelfMask 登记表里），轮询慢半拍就露一帧
     * 白带。每轮 tick + 布局回调都断言一遍：底栏压透明、底栏与贴身
     * 包装容器摘背景；登记后绘制前 enforceFrame 每帧压住，不闪。
     */
    private static void guardBand(State st) {
        ViewGroup bar = st.barRef != null ? st.barRef.get() : null;
        if (bar == null || !bar.isAttachedToWindow()) return;
        boolean reappeared = bar.getAlpha() > 0.01f
                || bar.getBackground() != null || bar.getForeground() != null;
        if (bar.getAlpha() > 0.01f) SelfMask.mask(bar);
        SelfMask.clearBackground(bar);
        int barH = st.origBarH > 0 ? st.origBarH : bar.getHeight();
        View cur = bar;
        for (int depth = 0; depth < 3; depth++) {
            ViewParent parent = cur.getParent();
            if (!(parent instanceof ViewGroup)) break;
            ViewGroup g = (ViewGroup) parent;
            if (barH > 0 && g.getHeight() > barH * 2.6f + dp(g, 8)) break;
            if (g.getBackground() != null || g.getForeground() != null) reappeared = true;
            SelfMask.clearBackground(g);
            cur = g;
        }
        if (reappeared && !st.bandLogged) {
            st.bandLogged = true;
            Glass.log("Dock:YouTube Shorts 原生底栏底色重现，已重新压住");
        }
    }

    // ------------------------------------------------------------------ 延伸

    private static void extendStep(State st, int desired) {
        ViewGroup root = st.root;
        if (root == null) return;
        if (desired <= 0) {
            // 视频本已铺满、不用延伸，但控件原生锚点仍在 Dock 上沿之下：
            // 只做额外上抬那截补偿。
            if (st.extraLift > 0) st.started = true;
            return;
        }
        View content = st.contentRef != null ? st.contentRef.get() : null;

        if (!st.started) {
            st.started = true;
            st.ext = desired;
            // 放开页面到 content 之间祖先的裁剪（延伸的那截要能画出来）。
            View cur = root;
            for (int depth = 0; depth < 40 && cur instanceof ViewGroup; depth++) {
                ViewGroup g = (ViewGroup) cur;
                if (!st.clips.containsKey(g)) {
                    st.clips.put(g, new boolean[]{g.getClipChildren(), g.getClipToPadding()});
                }
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
                if (g == content) break;
                ViewParent p = g.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            // ① pane 内边距归零：这截本身就会把根底边往下推，计入总延伸量，
            //    补偿量 ext 已包含它（0.2.24 漏算正是下沉根因）。
            st.padRemoved = 0;
            cur = root;
            for (int depth = 0; depth < 40; depth++) {
                ViewParent p = cur.getParent();
                if (!(p instanceof ViewGroup)) break;
                ViewGroup parent = (ViewGroup) p;
                if (parent == content) break;
                if (paneId != 0 && parent.getId() == paneId
                        && parent.getPaddingBottom() > 0
                        && !st.paddings.containsKey(parent)) {
                    st.paddings.put(parent, parent.getPaddingBottom());
                    st.padRemoved += parent.getPaddingBottom();
                    parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(),
                            parent.getPaddingRight(), 0);
                }
                cur = parent;
            }
            // ② 负边距初始预测：总延伸减去内边距那截，布局后反馈修正。
            st.marginExt = Math.max(0, st.ext - st.padRemoved);
            applyRootMargin(st);
            Glass.log("Dock:YouTube Shorts 已延伸 ext=" + st.ext + "px"
                    + "（内边距 " + st.padRemoved + " + 负边距 " + st.marginExt + "）");
            return;
        }

        if (!st.extCapped && desired != st.ext) {
            // 内容区高度变了（导航栏显隐等）：补偿量跟随，负边距反馈修正。
            st.ext = desired;
            st.feedbackAdjusts = 0;
            st.loggedSettled = false;
        }
        // tick 兜底反馈：布局回调正常时会先修正，这里只在连续多轮
        // 实测下沉与 ext 对不齐时补一刀（回调没触发的保险）。
        measureSink(st);
        int err = st.ext - st.geometrySink;
        if (Math.abs(err) >= Math.max(3, dp(root, 2))) {
            if (++st.feedbackStrikes >= 3) {
                st.feedbackStrikes = 0;
                feedbackAdjust(st);
            }
        } else {
            st.feedbackStrikes = 0;
            if (!st.loggedSettled) {
                st.loggedSettled = true;
                Glass.log("Dock:YouTube Shorts 延伸已对齐屏底 sink=" + st.geometrySink
                        + "px ext=" + st.ext + "px 额外上抬=" + st.extraLift
                        + "px 控件 " + st.controls.size() + " 个");
            }
        }
    }

    private static void applyRootMargin(State st) {
        ViewGroup.LayoutParams lp = st.root.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            int target = st.baseMargin - st.marginExt;
            if (mlp.bottomMargin != target) {
                mlp.bottomMargin = target;
                st.root.setLayoutParams(mlp);
            }
        }
    }

    /**
     * 反馈修正：实测下沉与 ext 差多少，负边距就补多少。修正不动
     * （根不吃负边距 / 没有 MarginLayoutParams）时把补偿量降到实测
     * 下沉量——视频少铺一点没关系，控件必须在原生位；实测为零则
     * 整个延伸不成立，回滚停用。
     */
    private static void feedbackAdjust(State st) {
        ViewGroup root = st.root;
        if (root == null || !st.started) return;
        measureSink(st);
        int err = st.ext - st.geometrySink;
        int tol = Math.max(3, dp(root, 2));
        if (Math.abs(err) < tol) return;
        ViewGroup.LayoutParams lp = root.getLayoutParams();
        boolean canMargin = lp instanceof ViewGroup.MarginLayoutParams;
        if (canMargin && st.feedbackAdjusts < 6) {
            int cap = capOf(st, root) + st.padRemoved + dp(root, 64);
            int next = Math.max(0, Math.min(cap, st.marginExt + err));
            if (next != st.marginExt) {
                st.marginExt = next;
                st.feedbackAdjusts++;
                applyRootMargin(st);
                return;
            }
        }
        // 修正到头还对不齐：补偿量以实测下沉为准。
        int measured = Math.max(0, st.geometrySink);
        if (measured < 4) {
            Glass.log("Dock:YouTube Shorts 延伸未生效（实测下沉 " + st.geometrySink
                    + "px），回滚");
            st.rollbackPending = true;
            return;
        }
        if (measured != st.ext) {
            Glass.log("Dock:YouTube Shorts 延伸量修正 ext " + st.ext + " -> " + measured
                    + "px（以实测下沉为准，控件保持原生位）");
            st.ext = measured;
            st.extCapped = true;
            st.loggedSettled = false;
        }
    }

    // ------------------------------------------------------------------ 控件识别

    /**
     * 扫 Shorts 根子树，返回最外层控件命中：id 名单 + 结构判据双保险。
     * 已补偿容器的子树不再下钻（已被外层抬回）；穿透容器的子树继续找
     * 里面的底部控件。播放器子树不进（视频面不能抬）。
     */
    private static ArrayList<View> scanControls(State st) {
        ViewGroup root = st.root;
        ArrayList<View> hits = new ArrayList<View>();
        if (root == null) return hits;
        boolean anyUnresolved = false;
        for (int id : controlIds) if (id == 0) anyUnresolved = true;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 20000;
        int[] loc = new int[2];
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v.getVisibility() == View.GONE) continue;
            if (v != root) {
                if (playerId != 0 && v.getId() == playerId) continue;
                String cls = v.getClass().getSimpleName();
                if (cls.contains("SurfaceView") || cls.contains("TextureView")) continue;
                Control known = st.controls.get(v);
                if (known != null && known.mode != MODE_PASSTHROUGH) {
                    hits.add(v);
                    continue; // 子树已被这个控件的补偿覆盖
                }
                if (known == null && v.isShown()
                        && (isControl(v, anyUnresolved) || isStructuralOverlay(st, v, loc))) {
                    hits.add(v);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        ArrayList<View> outer = new ArrayList<View>();
        for (View v : hits) {
            boolean nested = false;
            ViewParent p = v.getParent();
            while (p instanceof View) {
                if (hits.contains(p)) { nested = true; break; }
                p = ((View) p).getParent();
            }
            if (!nested) outer.add(v);
        }
        return outer;
    }

    private static boolean isControl(View v, boolean anyUnresolved) {
        int id = v.getId();
        if (id == View.NO_ID) return false;
        for (int cid : controlIds) {
            if (cid != 0 && id == cid) return true;
        }
        if (!anyUnresolved) return false;
        try {
            String name = v.getResources().getResourceEntryName(id);
            for (int i = 0; i < CONTROL_NAMES.length; i++) {
                if (controlIds[i] == 0 && CONTROL_NAMES[i].equals(name)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 结构判据：底边锚在原生根底边附近的 overlay。id 名单失效时靠它
     * 认右侧操作栏 / 底部文案 / 进度条。排除近全高层（页面容器、视频
     * 面）、全宽高层（弹层、渐变罩）和滚动容器本身。
     */
    private static boolean isStructuralOverlay(State st, View v, int[] loc) {
        ViewGroup root = st.root;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < dp(v, 24) || h < dp(v, 1)) return false;
        if (h > st.nativeRootH * 0.62f) return false;
        if (w >= root.getWidth() * 0.85f && h > st.nativeRootH * 0.38f) return false;
        String cls = v.getClass().getSimpleName();
        if (cls.contains("RecyclerView") || cls.contains("ViewPager")) return false;
        v.getLocationInWindow(loc);
        int bottom = normalizeBottom(st, loc[1] + h);
        // 底边须落在原生根底边上方 38% 根高以内（操作栏底边约在文案上方），
        // 且不低于延伸后的根底边（沉到底的控件 bottom≈原生底边+ext）。
        if (bottom < st.nativeRootBottom - st.nativeRootH * 0.38f) return false;
        if (bottom > st.nativeRootBottom + Math.max(st.ext, st.geometrySink) + dp(v, 8)) {
            return false;
        }
        // 顶边不能太靠上，避开顶部搜索/相机一排；操作栏一列很高，
        // 顶边可到页面 28% 处，靠底边锚点（下方 38% 内）区分中部浮层。
        if (bottom - h < st.nativeRootTop + st.nativeRootH * 0.28f) return false;
        return true;
    }

    /**
     * 把控件底边按页高归一到当前页的等效位置：pager 里上下相邻页的
     * 控件底边差一整页高，归一后才能和原生锚点比。归一保留下沉/补偿
     * 状态（沉着的仍比原生锚点低 ext）。
     */
    private static int normalizeBottom(State st, int bottom) {
        int pageH = st.pager != null && st.pager.getHeight() > 0
                ? st.pager.getHeight() : st.root.getHeight();
        if (pageH <= 0) return bottom;
        int guard = 0;
        while (bottom > st.nativeRootBottom + dp(st.root, 8) + Math.max(0, st.geometrySink)
                && guard++ < 4) {
            bottom -= pageH;
        }
        guard = 0;
        while (bottom <= st.nativeRootBottom - pageH && guard++ < 4) {
            bottom += pageH;
        }
        return bottom;
    }

    // ------------------------------------------------------------------ 控件补偿

    /**
     * 把控件抬回原生锚点。tick 调用时做几何验沉 + 回滚判定；布局回调
     * 里只在签名变化时扫（新页面绑出来那一帧同帧抬回，不出现下沉帧）。
     */
    private static void compensate(State st, boolean fromTick, int depth) {
        ViewGroup root = st.root;
        if (root == null || !st.started || lift(st) <= 0) return;
        measureSink(st);
        ArrayList<View> hits = scanControls(st);
        if (hits.isEmpty()) {
            // clear mode 等状态下控件整体隐藏，命中为空是正常的，
            // 不回滚；控件重新出现时 tick/布局回调会重新认到并补偿。
            return;
        }
        st.hadHits = true;

        boolean settled = st.geometrySink >= st.ext - Math.max(3, dp(root, 2));
        if (fromTick) st.settledTicks = settled ? st.settledTicks + 1 : 0;

        boolean rescan = false;
        int[] loc = new int[2];
        for (View v : hits) {
            Control c = st.controls.get(v);
            if (c == null) {
                c = new Control();
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                c.baseMargin = lp instanceof ViewGroup.MarginLayoutParams
                        ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
                c.baseTranslation = v.getTranslationY();
                c.mode = lp instanceof ViewGroup.MarginLayoutParams
                        ? MODE_MARGIN : MODE_TRANSLATION;
                c.triedMargin = c.mode == MODE_MARGIN;
                c.triedTranslation = c.mode == MODE_TRANSLATION;
                c.fullHeight = v.getHeight() >= st.nativeRootH * 0.8f;
                // 首次见到时还没补偿：当前底边含已生效的下沉 geometrySink，
                // 减掉它才是原生锚点。延伸发起同一 tick 里 geometrySink=0
                //（布局未生效），锚点就是当前底边——0.2.24 无条件减 ext
                // 把锚点记低 ext，是验沉误判、模式来回切换的根源。
                v.getLocationInWindow(loc);
                c.nativeBottom = normalizeBottom(st, loc[1] + v.getHeight())
                        - Math.max(0, st.geometrySink);
                // 额外上抬逐控件算：原生底边已在 Dock 上方 4dp 以上的
                // （右侧操作栏）一分不加，只补压进 Dock 带的那截。
                // 以前全局 extraLift 套所有控件，操作栏被抬得太高。
                c.extra = st.dockTop > 0
                        ? Math.max(0, Math.min(st.extraLift,
                                c.nativeBottom - (st.dockTop - dp(v, 4))))
                        : st.extraLift;
                st.controls.put(v, c);
            }
            if (c.givenUp) {
                if (fromTick) st.rollbackPending = true;
                continue;
            }
            if (c.mode == MODE_PASSTHROUGH) continue;

            if (fromTick && settled && st.settledTicks >= 2
                    && c.appliedExt == liftOf(st, c) && v.isShown()) {
                // 几何验沉：底边仍比原生锚点低一截 = 当前模式没抬动。
                // 滑动/动画中底边偏离更大，用窗口排除；连续两轮才处置。
                v.getLocationInWindow(loc);
                int bottom = normalizeBottom(st, loc[1] + v.getHeight());
                // 期望底边在原生锚点上方 extraLift 处，偏差按 sunk+extraLift 算。
                int sunk = bottom - c.nativeBottom + c.extra;
                int tol = Math.max(dp(root, 6), liftOf(st, c) / 4);
                if (sunk > tol && sunk < liftOf(st, c) + liftOf(st, c) / 2 + tol) {
                    if (++c.failStrikes >= 2) {
                        if (switchMode(st, v, c)) {
                            rescan = true; // 穿透后要找里面的底部控件
                        } else {
                            Glass.log("Dock:YouTube Shorts 控件两种补偿都抬不回"
                                    + "（sunk=" + sunk + "px lift=" + lift(st) + "px），回滚延伸");
                            st.rollbackPending = true;
                        }
                        continue;
                    }
                } else if (sunk < -tol && sunk > -(liftOf(st, c) + liftOf(st, c) / 2 + tol)) {
                    // 抬过头（双重补偿等）：同样不能留，回滚保原生位。
                    if (++c.failStrikes >= 2) {
                        Glass.log("Dock:YouTube Shorts 控件被抬过原生位"
                                + "（sunk=" + sunk + "px），回滚延伸");
                        st.rollbackPending = true;
                        continue;
                    }
                } else {
                    c.failStrikes = 0;
                }
            }
            applyControl(st, v, c);
        }
        // 已回收 / 已离树的控件清掉记录，防 map 无限涨。
        if (fromTick) {
            ArrayList<View> dead = new ArrayList<View>();
            for (View v : st.controls.keySet()) {
                if (!v.isAttachedToWindow()) dead.add(v);
            }
            for (View v : dead) st.controls.remove(v);
        }
        if (rescan && depth < 2 && !st.rollbackPending) {
            compensate(st, fromTick, depth + 1);
        }
    }

    /** 宿主反复改写计数：只数短时间内的连续改写，刷页面时的正常重绑不算。 */
    private static boolean fightingHost(Control c) {
        long now = SystemClock.uptimeMillis();
        if (now - c.lastReapplyAt > 2000L) c.reapplies = 0;
        c.lastReapplyAt = now;
        return ++c.reapplies > 60;
    }

    private static void applyControl(State st, View v, Control c) {
        if (c.mode == MODE_MARGIN) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) {
                c.mode = MODE_TRANSLATION;
                c.triedTranslation = true;
            } else {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                int target = c.baseMargin + liftOf(st, c);
                if (mlp.bottomMargin != target) {
                    if (mlp.bottomMargin != c.baseMargin && c.appliedExt == liftOf(st, c)) {
                        // 宿主改了原生边距（不是我们写的值，也不是原值）：
                        // 以宿主新值为基准再叠 ext，不跟宿主打架。
                        c.baseMargin = mlp.bottomMargin;
                        target = c.baseMargin + liftOf(st, c);
                    }
                    if (fightingHost(c)) {
                        c.givenUp = true;
                        st.rollbackPending = true;
                        Glass.log("Dock:YouTube Shorts 控件边距被宿主反复改写，回滚延伸");
                        return;
                    }
                    mlp.bottomMargin = target;
                    v.setLayoutParams(mlp);
                }
                c.appliedExt = liftOf(st, c);
                return;
            }
        }
        if (c.mode == MODE_TRANSLATION) {
            float target = c.baseTranslation - liftOf(st, c);
            if (Math.abs(v.getTranslationY() - target) > 1f) {
                if (fightingHost(c)) {
                    c.givenUp = true;
                    st.rollbackPending = true;
                    Glass.log("Dock:YouTube Shorts 控件位移被宿主反复改写，回滚延伸");
                    return;
                }
                v.setTranslationY(target);
            }
            c.appliedExt = liftOf(st, c);
        }
    }

    /** 切补偿模式。返回 true 表示已切（含穿透）；两种都试过返回 false。 */
    private static boolean switchMode(State st, View v, Control c) {
        c.failStrikes = 0;
        c.appliedExt = -1;
        if (c.mode == MODE_MARGIN) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) lp).bottomMargin = c.baseMargin;
                v.setLayoutParams(lp);
            }
            if (c.fullHeight) {
                // 近全高容器 translation 会把顶部控件一起抬走：改为穿透，
                // 直接补偿它里面的底部控件。
                c.mode = MODE_PASSTHROUGH;
                Glass.log("Dock:YouTube Shorts 全高控件容器 margin 抬不动，"
                        + "改补偿其内部底部控件");
                return true;
            }
            if (c.triedTranslation) return false;
            c.baseTranslation = v.getTranslationY();
            c.mode = MODE_TRANSLATION;
            c.triedTranslation = true;
        } else if (c.mode == MODE_TRANSLATION) {
            v.setTranslationY(c.baseTranslation);
            if (c.triedMargin) return false;
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) return false;
            c.baseMargin = ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
            c.mode = MODE_MARGIN;
            c.triedMargin = true;
        } else {
            return false;
        }
        Glass.log("Dock:YouTube Shorts 控件补偿切换模式 -> "
                + (c.mode == MODE_MARGIN ? "bottomMargin" : "translationY"));
        return true;
    }

    /**
     * 进度条实测兜底：id 名单/结构判据可能漏认（薄条、改名、嵌在已补偿
     * 容器里但锚点独立），补偿后直接量几何——根子树内全宽薄条（高
     * 1..8dp、宽 ≥80% 根宽）底边压到 Dock 上沿下方 4dp 以内，就按差额
     * translationY 上抬到 Dock 上方 4dp。已抬够的不动，不双重补偿。
     */
    private static void liftProgress(State st) {
        ViewGroup root = st.root;
        ViewGroup bar = st.barRef != null ? st.barRef.get() : null;
        if (root == null || bar == null) return;
        int barH = st.origBarH > 0 ? st.origBarH : bar.getHeight();
        if (barH <= 0) return;
        int[] bloc = new int[2];
        bar.getLocationInWindow(bloc);
        int dockTop = Glass.dockTop(bar.getContext(), bar.getRootView(),
                bar.getRootView() == null ? 0 : bar.getRootView().getHeight(),
                bar.getResources().getDisplayMetrics().density,
                bloc[1] + bar.getHeight() - barH + (barH - dp(bar, 64)) / 2);
        int targetBottom = dockTop - dp(bar, 4);
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 8000;
        int[] loc = new int[2];
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v != root && v.isShown()
                    && v.getWidth() >= root.getWidth() * 0.8f
                    && v.getHeight() >= dp(v, 1) && v.getHeight() <= dp(v, 24)) {
                v.getLocationInWindow(loc);
                int bottom = normalizeBottom(st, loc[1] + v.getHeight());
                if (bottom > targetBottom && bottom <= dockTop + Math.max(st.ext, st.geometrySink) + dp(v, 32)) {
                    Float base = st.progressBase.get(v);
                    if (base == null) {
                        base = v.getTranslationY();
                        st.progressBase.put(v, base);
                    }
                    float want = v.getTranslationY() - (bottom - targetBottom);
                    if (Math.abs(v.getTranslationY() - want) > 1f) {
                        v.setTranslationY(want);
                        Glass.log("Dock:YouTube Shorts 进度条实测上抬 "
                                + (bottom - targetBottom) + "px");
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
    }

    // ------------------------------------------------------------------ 布局回调（同步补偿，防跳）

    private static void registerListener(final State st, ViewGroup root) {
        unregisterListener(st);
        st.listenerRoot = root;
        st.listener = new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                if (st.inListener || st.root == null) return;
                ViewGroup r = st.root;
                if (!r.isShown() || !r.isAttachedToWindow()) return;
                st.inListener = true;
                try {
                    guardBand(st);
                    if (st.started && lift(st) > 0) {
                        // 延伸布局刚生效：先反馈对齐负边距，再同帧补偿新控件。
                        feedbackAdjust(st);
                        if (st.rollbackPending) {
                            rollback(st, "延伸不生效");
                            return;
                        }
                        long sig = signature(st);
                        if (sig != st.lastSignature) {
                            st.lastSignature = sig;
                            compensate(st, false, 0);
                            liftProgress(st);
                            if (st.rollbackPending) rollback(st, "控件抬不回原生位");
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    st.inListener = false;
                }
            }
        };
        try {
            root.getViewTreeObserver().addOnGlobalLayoutListener(st.listener);
        } catch (Throwable ignored) {
        }
    }

    private static void unregisterListener(State st) {
        if (st.listener != null && st.listenerRoot != null) {
            try {
                ViewTreeObserver o = st.listenerRoot.getViewTreeObserver();
                if (o.isAlive()) o.removeOnGlobalLayoutListener(st.listener);
            } catch (Throwable ignored) {
            }
        }
        st.listener = null;
        st.listenerRoot = null;
    }

    /** 签名：延伸量 + 根高 + pager 子节点身份。新页面绑出来签名必变。 */
    private static long signature(State st) {
        long sig = lift(st) * 1000003L + st.root.getHeight();
        ViewGroup pager = st.pager;
        if (pager != null) {
            sig = sig * 31 + pager.getChildCount();
            for (int i = 0; i < pager.getChildCount(); i++) {
                sig = sig * 31 + System.identityHashCode(pager.getChildAt(i));
            }
        } else {
            sig = sig * 31 + st.root.getChildCount();
        }
        return sig;
    }

    // ------------------------------------------------------------------ 还原 / 回滚

    /** 回滚：还原全部并对这个根实例停用（宁留黑带不下沉）。 */
    private static void rollback(State st, String reason) {
        if (st.root != null) {
            st.unsupportedRoot = new WeakReference<View>(st.root);
        }
        restore(st, reason + "，本页停用延伸");
    }

    private static void restore(State st, String reason) {
        boolean wasExtended = st.started || st.ext > 0 || !st.paddings.isEmpty();
        try {
            unregisterListener(st);
            for (HashMap.Entry<View, Control> e : st.controls.entrySet()) {
                View v = e.getKey();
                Control c = e.getValue();
                if (c.mode == MODE_MARGIN) {
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = c.baseMargin;
                        v.setLayoutParams(lp);
                    }
                } else if (c.mode == MODE_TRANSLATION
                        && Math.abs(v.getTranslationY()
                        - (c.baseTranslation - Math.max(0, c.appliedExt))) <= 1f) {
                    v.setTranslationY(c.baseTranslation);
                }
            }
            if (st.root != null) {
                ViewGroup.LayoutParams lp = st.root.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (mlp.bottomMargin == st.baseMargin - st.marginExt) {
                        mlp.bottomMargin = st.baseMargin;
                        st.root.setLayoutParams(mlp);
                    }
                }
            }
            for (HashMap.Entry<View, Float> e : st.progressBase.entrySet()) {
                e.getKey().setTranslationY(e.getValue());
            }
            for (HashMap.Entry<View, Integer> e : st.paddings.entrySet()) {
                View v = e.getKey();
                if (v.getPaddingBottom() == 0) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                            v.getPaddingRight(), e.getValue());
                }
            }
            for (HashMap.Entry<ViewGroup, boolean[]> e : st.clips.entrySet()) {
                e.getKey().setClipChildren(e.getValue()[0]);
                e.getKey().setClipToPadding(e.getValue()[1]);
            }
        } catch (Throwable ignored) {
        }
        st.root = null;
        st.pager = null;
        st.structureOk = false;
        st.ext = 0;
        st.extraLift = 0;
        st.bandLogged = false;
        st.marginExt = 0;
        st.padRemoved = 0;
        st.geometrySink = 0;
        st.started = false;
        st.extCapped = false;
        st.hadHits = false;
        st.loggedFull = false;
        st.loggedSettled = false;
        st.rollbackPending = false;
        st.notShownStrikes = 0;
        st.gateStrikes = 0;
        st.settledTicks = 0;
        st.feedbackAdjusts = 0;
        st.feedbackStrikes = 0;
        st.lastSignature = Long.MIN_VALUE;
        st.paddings.clear();
        st.clips.clear();
        st.controls.clear();
        st.progressBase.clear();
        if (wasExtended) {
            Glass.log("Dock:YouTube Shorts 延伸已还原（" + reason + "）");
        }
    }
}
