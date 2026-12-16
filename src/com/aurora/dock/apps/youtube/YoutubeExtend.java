package com.aurora.dock.apps.youtube;

import android.app.Activity;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import com.aurora.dock.Glass;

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
 * 整页下沉到 Dock 背后，用户否掉，0.1.71 整段停用。那次移植漏了
 * LiquidTab 后半段的控件补偿（scanControls：按 id 认控件层，
 * bottomMargin / translationY 抬回）。这次把两半都做齐：
 *
 * 延伸（照 LiquidTab）：① 祖先 pane_fragment_container 的 paddingBottom
 * 归零（记原值）；② Shorts 根 bottomMargin 按「内容区底 − 页面底」的
 * 差往下延（上限内容区 1/4，且不超过底栏高 + 64dp）；③ 放开页面到
 * android.R.id.content 之间祖先的裁剪。只在 Shorts 根可见且占满整页
 * 时做，离开（连续两轮不见）全部还原；feed 等其他页根不可见，不碰。
 *
 * 补偿（与 Instagram 的区别）：IG 是 tick（400ms）里 translationY 上移，
 * 新 item 绑出来先沉一截、下一轮 tick 才抬回，肉眼是跳。YouTube 这边
 * 把补偿挂在 OnGlobalLayoutListener 上：新页面 / 新控件在同一帧布局
 * 完成、绘制之前就被抬回原生位，不出现下沉帧。tick 只做兜底全扫。
 * 补偿量恒等于延伸量 ext，控件回到延伸前的原生锚点，顶部控件不锚底、
 * 不在补偿名单里，一个像素不动。
 *
 * 控件认法：LiquidTab 用过的真实资源名（reel_player_page_content /
 * reel_player_footer_container / reel_video_interactions /
 * reel_progress_bar / time_bar_reference_view /
 * reel_speedmaster_edu_container / reel_clear_mode_exit_button），
 * 先解析成 id 整数比对，解析不到才退到 entry 名比对。嵌套命中的只
 * 补偿最外层，防文案被抬两次。补偿优先走 bottomMargin（宿主自己的
 * translation 动画能叠加、不打架），下一轮 tick 按几何验：底边还沉着
 * 就切 translationY 兜底。延伸后若连续多轮一个控件都认不到（id 变了
 * 或结构变了），回滚延伸并对这个根实例停用 —— 宁可留黑带，也不让
 * 控件下沉（那是用户明确否掉的效果）。
 */
public final class YoutubeExtend {

    private YoutubeExtend() {}

    // ------------------------------------------------------------------ id

    private static final String[] CONTROL_NAMES = {
            "reel_player_page_content",
            "reel_player_footer_container",
            "reel_video_interactions",
            "reel_progress_bar",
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

    // ------------------------------------------------------------------ 状态

    private static final int MODE_MARGIN = 0;
    private static final int MODE_TRANSLATION = 1;

    private static final class Control {
        int mode = MODE_MARGIN;
        int baseMargin;
        float baseTranslation;
        /** 延伸前控件底边的窗口坐标（原生锚点），几何验沉用。 */
        int nativeBottom;
        int appliedExt = -1;
        int failStrikes;
        int reapplies;
        long lastReapplyAt;
        boolean givenUp;
    }

    private static final class State {
        ViewGroup root;
        ViewGroup pager;
        boolean structureOk;
        int baseMargin;
        int ext;
        int rootW;
        boolean paddingDone;
        boolean pendingMargin;
        boolean hadHits;
        boolean loggedFull;
        int notShownStrikes;
        int gateStrikes;
        int zeroHitStrikes;
        long lastSignature = Long.MIN_VALUE;
        WeakReference<View> unsupportedRoot;
        WeakReference<ViewGroup> barRef;
        WeakReference<View> contentRef;
        int origBarH;
        final HashMap<View, Integer> paddings = new HashMap<View, Integer>();
        final HashMap<ViewGroup, boolean[]> clips = new HashMap<ViewGroup, boolean[]>();
        final HashMap<View, Control> controls = new HashMap<View, Control>();
        ViewTreeObserver.OnGlobalLayoutListener listener;
        View listenerRoot;
        boolean inListener;
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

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
                bind(st, root);
            } else if (st.ext > 0 && root.getWidth() != st.rootW) {
                // 旋转 / 分屏：几何全变，还原后下一轮按新尺寸重新延伸。
                restore(st, "尺寸变化");
                return;
            }
            st.rootW = root.getWidth();

            if (!st.structureOk && !st.hadHits) {
                // 结构对不上、控件也认不到：先不延伸（盲延会让未知控件下沉），
                // 等控件出现；等太久就对这个根实例停用并留日志。
                ArrayList<View> hits = scanControls(root);
                if (!hits.isEmpty()) {
                    st.hadHits = true;
                    Glass.log("Dock:YouTube Shorts 结构兜底命中控件 " + hits.size()
                            + " 个，按控件 id 延伸");
                } else if (++st.gateStrikes >= 10) {
                    st.unsupportedRoot = new WeakReference<View>(root);
                    Glass.log("Dock:YouTube Shorts 结构与控件 id 都认不到，不延伸"
                            + "（root=" + root.getWidth() + "x" + root.getHeight() + "）");
                    restore(st, "认不到结构");
                    return;
                } else {
                    return;
                }
            }

            extendStep(st);
            compensate(st, true);
        } catch (Throwable ignored) {
        }
    }

    private static void bind(State st, ViewGroup root) {
        st.root = root;
        st.rootW = root.getWidth();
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
                + " 结构=" + (st.structureOk ? "refresher/recycler/player 齐" : "不全，走控件兜底"));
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

    // ------------------------------------------------------------------ 延伸

    private static void extendStep(State st) {
        ViewGroup root = st.root;
        if (root == null) return;
        View content = st.contentRef != null ? st.contentRef.get() : null;

        if (!st.paddingDone) {
            st.paddingDone = true;
            boolean changed = false;
            View cur = root;
            for (int depth = 0; depth < 40; depth++) {
                ViewParent p = cur.getParent();
                if (!(p instanceof ViewGroup)) break;
                ViewGroup parent = (ViewGroup) p;
                if (parent == content) break;
                if (paneId != 0 && parent.getId() == paneId
                        && parent.getPaddingBottom() > 0
                        && !st.paddings.containsKey(parent)) {
                    st.paddings.put(parent, parent.getPaddingBottom());
                    parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(),
                            parent.getPaddingRight(), 0);
                    changed = true;
                }
                cur = parent;
            }
            if (changed) {
                // 内边距刚归零，页面底边还没重排：等布局回调（同帧）或下一轮
                // tick 再量差额，避免把 padding 那截重复算进负边距过延。
                st.pendingMargin = true;
                return;
            }
        }
        st.pendingMargin = false;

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

        if (content == null || content.getHeight() <= 0) return;
        int[] rootLoc = new int[2];
        int[] contentLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        content.getLocationInWindow(contentLoc);
        int contentBottom = contentLoc[1] + content.getHeight();
        int pageBottomNative = rootLoc[1] + root.getHeight() - st.ext;
        int desired = contentBottom - pageBottomNative;
        int cap = root.getHeight() / 4;
        ViewGroup bar = st.barRef != null ? st.barRef.get() : null;
        int barH = bar != null && bar.getHeight() > 0 ? bar.getHeight() : st.origBarH;
        if (barH > 0) {
            int dp64 = (int) (root.getResources().getDisplayMetrics().density * 64f);
            cap = Math.min(cap, barH + dp64);
        }
        if (desired < 4) desired = 0;
        if (desired > cap) desired = cap;

        ViewGroup.LayoutParams lp = root.getLayoutParams();
        if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
        if (desired != st.ext || mlp.bottomMargin != st.baseMargin - desired) {
            boolean first = st.ext == 0 && desired > 0;
            st.ext = desired;
            mlp.bottomMargin = st.baseMargin - desired;
            root.setLayoutParams(mlp);
            if (first) {
                Glass.log("Dock:YouTube Shorts 已延伸到屏底 ext=" + desired + "px");
            }
        }
        if (st.ext == 0 && !st.loggedFull) {
            st.loggedFull = true;
            Glass.log("Dock:YouTube Shorts 本已铺满屏底，不延伸");
        }
    }

    // ------------------------------------------------------------------ 控件补偿

    /** 扫 Shorts 根子树，返回最外层控件命中（嵌套命中只留外层，防双重抬）。 */
    private static ArrayList<View> scanControls(ViewGroup root) {
        ArrayList<View> hits = new ArrayList<View>();
        boolean anyUnresolved = false;
        for (int id : controlIds) if (id == 0) anyUnresolved = true;
        ArrayDeque<View> stack = new ArrayDeque<View>();
        stack.push(root);
        int budget = 2500;
        while (!stack.isEmpty() && budget-- > 0) {
            View v = stack.pop();
            if (v.getVisibility() == View.GONE) continue;
            if (v != root && isControl(v, anyUnresolved)) hits.add(v);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) stack.push(g.getChildAt(i));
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
     * 把控件抬回原生锚点。tick 调用时 forceScan=true（全扫 + 几何验沉 +
     * 零命中回滚计数）；布局回调里只在签名变化时扫（新页面绑出来那一帧）。
     */
    private static void compensate(State st, boolean fromTick) {
        ViewGroup root = st.root;
        if (root == null || st.ext <= 0) return;
        ArrayList<View> hits = scanControls(root);
        if (hits.isEmpty()) {
            if (fromTick && !st.hadHits && ++st.zeroHitStrikes >= 5) {
                Glass.log("Dock:YouTube Shorts 延伸后认不到控件，回滚延伸"
                        + "（控件 id 可能已变，宁留黑带不下沉）");
                st.unsupportedRoot = new WeakReference<View>(root);
                restore(st, "认不到控件回滚");
            }
            return;
        }
        st.hadHits = true;
        st.zeroHitStrikes = 0;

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
                // 首次见到时还没补偿：当前底边是下沉位，减 ext 才是原生锚点。
                v.getLocationInWindow(loc);
                c.nativeBottom = loc[1] + v.getHeight() - st.ext;
                st.controls.put(v, c);
            }
            if (c.givenUp) continue;

            if (fromTick && c.appliedExt == st.ext) {
                // 几何验沉：底边仍比原生锚点低约 ext，说明当前模式没生效
                // （如控件靠 topMargin 定位，bottomMargin 抬不动），切模式。
                // 滑动中底边会偏离更多，用窗口排除；连续两轮才切，避开动画。
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                int sunk = bottom - c.nativeBottom;
                if (sunk > Math.max(4, st.ext / 3) && sunk < st.ext + st.ext / 2) {
                    if (++c.failStrikes >= 2) {
                        switchMode(st, v, c);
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
    }

    /** 宿主反复改写计数：只数短时间内的连续改写，刷页面时的正常重绑不算。 */
    private static boolean fightingHost(Control c) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - c.lastReapplyAt > 2000L) c.reapplies = 0;
        c.lastReapplyAt = now;
        return ++c.reapplies > 60;
    }

    private static void applyControl(State st, View v, Control c) {
        if (c.mode == MODE_MARGIN) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) {
                c.mode = MODE_TRANSLATION;
            } else {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                int target = c.baseMargin + st.ext;
                if (mlp.bottomMargin != target) {
                    if (mlp.bottomMargin != c.baseMargin && c.appliedExt == st.ext) {
                        // 宿主改了原生边距（不是我们写的值，也不是原值）：
                        // 以宿主新值为基准再叠 ext，不跟宿主打架。
                        c.baseMargin = mlp.bottomMargin;
                        target = c.baseMargin + st.ext;
                    }
                    if (fightingHost(c)) {
                        c.givenUp = true;
                        Glass.log("Dock:YouTube Shorts 控件边距被宿主反复改写，放弃该控件");
                        return;
                    }
                    mlp.bottomMargin = target;
                    v.setLayoutParams(mlp);
                }
                c.appliedExt = st.ext;
                return;
            }
        }
        float target = c.baseTranslation - st.ext;
        if (Math.abs(v.getTranslationY() - target) > 1f) {
            if (fightingHost(c)) {
                c.givenUp = true;
                Glass.log("Dock:YouTube Shorts 控件位移被宿主反复改写，放弃该控件");
                return;
            }
            v.setTranslationY(target);
        }
        c.appliedExt = st.ext;
    }

    private static void switchMode(State st, View v, Control c) {
        c.failStrikes = 0;
        c.appliedExt = -1;
        if (c.mode == MODE_MARGIN) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) lp).bottomMargin = c.baseMargin;
                v.setLayoutParams(lp);
            }
            c.baseTranslation = v.getTranslationY();
            c.mode = MODE_TRANSLATION;
        } else {
            v.setTranslationY(c.baseTranslation);
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            c.baseMargin = lp instanceof ViewGroup.MarginLayoutParams
                    ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
            c.mode = MODE_MARGIN;
        }
        Glass.log("Dock:YouTube Shorts 控件补偿切换模式 -> "
                + (c.mode == MODE_MARGIN ? "bottomMargin" : "translationY"));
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
                    if (st.pendingMargin) extendStep(st);
                    if (st.ext > 0) {
                        long sig = signature(st);
                        if (sig != st.lastSignature) {
                            st.lastSignature = sig;
                            compensate(st, false);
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
        long sig = st.ext * 1000003L + st.root.getHeight();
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

    // ------------------------------------------------------------------ 还原

    private static void restore(State st, String reason) {
        boolean wasExtended = st.ext > 0 || !st.paddings.isEmpty();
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
                } else if (Math.abs(v.getTranslationY()
                        - (c.baseTranslation - Math.max(0, c.appliedExt))) <= 1f) {
                    v.setTranslationY(c.baseTranslation);
                }
            }
            if (st.root != null) {
                ViewGroup.LayoutParams lp = st.root.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (mlp.bottomMargin == st.baseMargin - st.ext) {
                        mlp.bottomMargin = st.baseMargin;
                        st.root.setLayoutParams(mlp);
                    }
                }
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
        st.paddingDone = false;
        st.pendingMargin = false;
        st.hadHits = false;
        st.loggedFull = false;
        st.notShownStrikes = 0;
        st.gateStrikes = 0;
        st.zeroHitStrikes = 0;
        st.lastSignature = Long.MIN_VALUE;
        st.paddings.clear();
        st.clips.clear();
        st.controls.clear();
        if (wasExtended) {
            Glass.log("Dock:YouTube Shorts 延伸已还原（" + reason + "）");
        }
    }
}
