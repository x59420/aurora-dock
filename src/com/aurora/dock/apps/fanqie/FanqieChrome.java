package com.aurora.dock.apps.fanqie;

import android.app.Activity;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.aurora.dock.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.ChromeKit.selectedLabelText;

/**
 * 番茄小说的页面规则（0.2.7 重写）。
 *
 * 底色只有赚钱页能去掉、其它页去不掉的根因：
 * 赚钱页是混合渲染，底色画在 View 的 background drawable 上，清扫能摘；
 * 书城 / 书架 / 消息 / 我的 是 Compose 页面，底色由 Compose 在画布上画
 * （Surface 背景色），不是 drawable —— 所有清扫判据都要求带 drawable，
 * 对 Compose 结构性盲视。能救的只有「内容真像素铺过去」，
 * 而 Compose 内部按 WindowInsets.navigationBars 给内容留了底部 padding：
 * View 层把 AndroidComposeView 拉高，Compose 内部的 padding 还在，内容照样停在底栏上沿。
 *
 * 旧实现另外两个失效点：页根只认第一个、找到后永不重找（ViewPager 切页旧根仍在树上，
 * 新页一次都没扩过）；padding 归零被包在「高度需要补」的分支里，容器已被 grow 补满时连 padding 都不清。
 *
 * 新实现三招（全在本文件内）：
 * ① 给 content 装 insets 监听，把 navigationBars 下 inset 归零 —— Compose 读到的
 *    WindowInsets.navigationBars.bottom = 0，内部底部 padding 随之消失，内容自己铺到屏底。
 *    短剧页例外（整屏视频靠 insets 避开手势区）：监听器按当前页动态决定，切换时 requestApplyInsets。
 * ② 页根改多根管理：每轮扫描整宽高个子的页根（优先认 AndroidComposeView），
 *    逐个扩高到屏底 + bottomMargin 归零 + paddingBottom 无条件归零 + 放开祖先裁剪；
 *    切页后新根自动纳入，旧根离树自动剔除。
 * ③ 每轮复核已扩页根的几何，宿主写回去就再补（值不同才写）。
 */
public final class FanqieChrome {

    private FanqieChrome() {}

    private static final class Saved {
        int height;
        int bottomMargin;
        int paddingBottom;
    }

    private static final class FqState {
        final WeakHashMap<View, Saved> roots = new WeakHashMap<View, Saved>();
        boolean insetsHooked;
        boolean drama;
        long lastPass;
        boolean logged;
        long diagSig = Long.MIN_VALUE;
        int dramaExt;
        int dockTop;
        int dockBottom;
        int targetBottom;
        long dramaDiagSig = Long.MIN_VALUE;
        long fallbackDiagSig = Long.MIN_VALUE;
        boolean dramaLayoutHooked;
        android.view.ViewTreeObserver.OnGlobalLayoutListener dramaLayoutListener;
        java.lang.ref.WeakReference<ViewGroup> dramaLayoutRoot;
        java.lang.ref.WeakReference<View> insetsContent;
        View.OnApplyWindowInsetsListener ourInsetsListener;
        long lastLayoutPass;
        boolean layoutPassRunning;
        java.lang.ref.WeakReference<ViewGroup> barRef;
        /** 我们给每个控件设的绝对抬高量（px，正数）；translationY 恒为 -此值。 */
        final java.util.WeakHashMap<View, Integer> fallbackLift =
                new java.util.WeakHashMap<View, Integer>();
        /** 固定抬高量（px）：首趟算出后锁存，本轮短剧会话内不再重算，
         *  防候选集/分组变化让控件逐趟漂移。targetBottom 大变才重锁。 */
        int pinnedAmount;
        int pinnedTarget;
        android.view.ViewTreeObserver.OnPreDrawListener dramaPreDraw;
        /** 非短剧页右下悬浮元素 → 我们设的绝对抬高量（px，正数）。 */
        final java.util.WeakHashMap<View, Integer> fabLift =
                new java.util.WeakHashMap<View, Integer>();
        long fabDiagSig = Long.MIN_VALUE;
    }

    private static final WeakHashMap<Activity, FqState> FQ = new WeakHashMap<Activity, FqState>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        // 闪退守卫：本家任何异常都不许冒泡进宿主（调用方虽有兜底，这里再挡一层，
        // 保证状态字段不会在半路抛错后留下不一致的值）。
        try {
            applyInner(act, bar, origBarH);
        } catch (Throwable ignored) {
        }
    }

    private static void applyInner(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        FqState st = FQ.get(act);
        if (st == null) {
            st = new FqState();
            FQ.put(act, st);
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastPass < 800L) return;
        st.lastPass = now;

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return;

        // 短剧页判定：选中格文字含「短剧」；读不到文字就看整屏视频表面。
        boolean drama = isDramaPage(bar, root, rootW, rootH);
        if (drama != st.drama) {
            st.drama = drama;
            if (!drama) {
                restoreDramaCompensation(st);
                st.pinnedAmount = 0;
                st.pinnedTarget = 0;
            }
            View content = act.findViewById(android.R.id.content);
            if (content != null) content.requestApplyInsets();
        }
        hookInsets(act, st);

        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        if (barLoc[1] <= 0 || barH <= 0) return;
        // 底栏压成 0 高时 barLoc 是底边：按「底边 − 原栏高」还原上沿，
        // 否则延伸量/dockTop 全算低（同淘宝/贴吧/京东/拼多多）。
        int barTop = barLoc[1] + bar.getHeight() - barH;
        float d = act.getResources().getDisplayMetrics().density;
        if (!(d > 0f) || d > 10f) return;
        if (barTop < 0 || barTop > rootH) return;
        int tol = (int) (24f * d);

        // 0.2.8：先撑 pager 本体。页根住在 ViewPager/ViewPager2 里时，改页根高度
        // 会被 pager 的量测吃掉（pager 自己停在底栏上沿，子项再高也出不来）；
        // 把 pager 本体扩到屏底，页根才真能进底栏带。
        int pagers = growPagers(root, bar, barTop, barH, rootW, rootH, tol, st);

        // 扫描页根候选：整宽、高过四成屏、底边停在底栏上沿附近或已贴屏底但带 padding。
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int fixed = 0;
        int candidates = 0;
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            if (v == null) continue;
            // 0.2.10 修根跳过 bug：旧版先判 v==root 就 continue，root 的子节点
            // 永远没入栈，整趟扫描只看了 root 一个节点（番茄/联通/电信诊断全零、
            // 修复从没触发的真因）。先把子节点入栈，再跳过 root/bar 本身。
            if (v != bar && v instanceof ViewGroup) {
                addChildren(stack, (ViewGroup) v);
            }
            if (v == root || v == bar) continue;
            if (!v.isShown() || v.getWidth() < rootW * 0.9f) continue;
            if (v.getHeight() < rootH * 0.4f) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            boolean compose = isComposeView(v);
            boolean nearBar = bottom >= barTop - tol && bottom <= barTop + barH + tol;
            boolean atBottom = bottom >= rootH - tol;
            if (!nearBar && !(atBottom && (compose || v.getPaddingBottom() > 0))) continue;
            candidates++;
            if (expandRoot(v, rootH, st)) fixed++;
        }
        long sig = ((long) pagers * 131L + candidates) * 131L + fixed;
        if (sig != st.diagSig) {
            st.diagSig = sig;
            Glass.log("Dock:番茄诊断 pager已撑=" + pagers + " 页根候选=" + candidates
                    + " 已扩=" + fixed + " 短剧=" + drama + " barTop=" + barTop);
        }
        // Dock 上沿/目标底边全页都算：短剧控件与非短剧页右下悬浮元素
        // 共用同一条目标线（Dock 上方 4dp，用户定间隙）。
        int dockTop = Glass.dockTop(act, root, rootH, d, barTop + barH / 2 - (int) (32f * d));
        if (dockTop < 0) dockTop = 0;
        if (dockTop > rootH) dockTop = rootH;
        st.dockTop = dockTop;
        st.dockBottom = dockTop + (int) (com.aurora.dock.DockPrefs.heightDp(act) * d);
        st.targetBottom = dockTop - (int) (4f * d);
        st.barRef = new java.lang.ref.WeakReference<ViewGroup>(bar);
        hookDramaLayout(root, st);
        if (drama) {
            // 短剧铺满：页根/pager 已扩到屏底（铺满本来就好，不动），
            // 视频面进 Dock 背后无黑带；锚底控件被延伸带下去的，按延伸量抬回原生位。
            if (!st.fabLift.isEmpty()) restoreFabLifts(st);
            int ext = rootH - barTop;
            int maxExt = (int) (140f * d);
            if (ext > maxExt) ext = maxExt;
            st.dramaExt = Math.max(0, ext);
            int hits = compensateDramaOverlays(root, rootW, rootH, tol, st);
            long dsig = ((long) st.dramaExt << 8) + hits;
            if (dsig != st.dramaDiagSig) {
                st.dramaDiagSig = dsig;
                Glass.log("Dock:番茄短剧铺满 延伸=" + st.dramaExt
                        + " 控件统一目标底边=" + st.targetBottom + " 控件补偿=" + hits);
            }
        } else {
            // 书城/赚钱/书架/我的右下角都有悬浮元素（用户反馈）：内容铺到
            // 屏底后它们沉进 Dock 带，固定抬到 Dock 上方 4dp。
            compensateFabs(root, rootW, rootH, tol, st);
        }
        if (fixed > 0 && !st.logged) {
            st.logged = true;
            Glass.log("Dock:番茄页根铺到屏底（本轮 " + fixed + " 处）");
        }
    }

    /**
     * 把停在底栏上沿的 pager 本体扩到屏底（0.2.8）。pager 扩了，里面的页根
     * 才有地方长；只改页根会被 pager 量测吃掉。原值记账，幂等。
     */
    private static int growPagers(ViewGroup root, ViewGroup bar, int barTop, int barH,
                                  int rootW, int rootH, int tol, FqState st) {
        int grown = 0;
        // 0.2.9：广度优先 + 预算 5000。0.2.8 的深度优先 1200 预算在 Compose
        // 大树里还没走到 pager 就耗尽了（日志 pager已撑=0）。
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            if (v == null) continue;
            // 0.2.10 修根跳过 bug：旧版先判 v==root 就 continue，root 的子节点
            // 永远没入栈，整趟扫描只看了 root 一个节点（番茄/联通/电信诊断全零、
            // 修复从没触发的真因）。先把子节点入栈，再跳过 root/bar 本身。
            if (v != bar && v instanceof ViewGroup) {
                addChildren(stack, (ViewGroup) v);
            }
            if (v == root || v == bar) continue;
            String cn = v.getClass().getName();
            if (!cn.contains("ViewPager")) continue;
            if (!v.isShown() || v.getWidth() < rootW * 0.85f) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            if (bottom < barTop - tol || bottom > barTop + barH + tol) continue;
            if (expandRoot(v, rootH, st)) grown++;
        }
        return grown;
    }

    /**
     * 子节点入栈（闪退/内存守卫）：队列封顶防 Compose 大树把队列撑爆；
     * getChildCount 与 getChildAt 之间宿主若在布局回调里改树，逐个复核下标防越界。
     */
    private static void addChildren(java.util.ArrayDeque<View> stack, ViewGroup g) {
        int n = g.getChildCount();
        for (int i = 0; i < n && i < g.getChildCount(); i++) {
            if (stack.size() >= 8000) return;
            View c = g.getChildAt(i);
            if (c != null) stack.add(c);
        }
    }

    /** 把一个页根扩到屏底：高度补满、底边距与下内边距归零、祖先放开裁剪。幂等。 */
    private static boolean expandRoot(View page, int rootH, FqState st) {
        boolean changed = false;
        try {
            Saved sv = st.roots.get(page);
            if (sv == null) {
                sv = new Saved();
                ViewGroup.LayoutParams lp0 = page.getLayoutParams();
                sv.height = lp0 == null ? 0 : lp0.height;
                sv.bottomMargin = lp0 instanceof ViewGroup.MarginLayoutParams
                        ? ((ViewGroup.MarginLayoutParams) lp0).bottomMargin : 0;
                sv.paddingBottom = page.getPaddingBottom();
                st.roots.put(page, sv);
            }
            int[] loc = new int[2];
            page.getLocationInWindow(loc);
            int desired = rootH - Math.max(0, loc[1]);
            ViewGroup.LayoutParams lp = page.getLayoutParams();
            if (lp != null && desired > 0 && lp.height != desired) {
                lp.height = desired;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                }
                page.setLayoutParams(lp);
                changed = true;
            }
            // padding 无条件归零（旧实现被「高度需要补」挡住，容器已满时连 padding 都不清）。
            if (page.getPaddingBottom() != 0) {
                page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                        page.getPaddingRight(), 0);
                changed = true;
            }
            if (page instanceof ViewGroup && ((ViewGroup) page).getClipToPadding()) {
                ((ViewGroup) page).setClipToPadding(false);
                changed = true;
            }
            ViewParent up = page.getParent();
            int hops = 0;
            while (up instanceof ViewGroup && hops++ < 4) {
                ViewGroup g = (ViewGroup) up;
                // 只对「比屏底短」的祖先放裁剪：全高祖先也放开的话，滚动内容会
                // 穿过顶栏一路画到状态栏（书城/书架/我的顶栏穿透的来源之一）。
                int[] clipLoc = new int[2];
                g.getLocationInWindow(clipLoc);
                if (clipLoc[1] + g.getHeight() < rootH - 2) {
                    if (g.getClipChildren()) { g.setClipChildren(false); changed = true; }
                    if (g.getClipToPadding()) { g.setClipToPadding(false); changed = true; }
                }
                // 0.2.9：祖先本身停在屏底上方（如 Coordinator 停在 2620）时，
                // 只放裁剪不够，祖先高度也要补到屏底，否则子项长不出去。
                int[] gloc = new int[2];
                g.getLocationInWindow(gloc);
                int gbottom = gloc[1] + g.getHeight();
                ViewGroup.LayoutParams glp = g.getLayoutParams();
                if (glp != null && gbottom < rootH - 2 && g.getWidth() >= page.getWidth() * 0.85f) {
                    int gdesired = rootH - Math.max(0, gloc[1]);
                    if (gdesired > 0 && glp.height != gdesired) {
                        glp.height = gdesired;
                        if (glp instanceof ViewGroup.MarginLayoutParams) {
                            ((ViewGroup.MarginLayoutParams) glp).bottomMargin = 0;
                        }
                        g.setLayoutParams(glp);
                        changed = true;
                    }
                }
                up = g.getParent();
            }
            if (changed) page.requestLayout();
        } catch (Throwable ignored) {
        }
        return changed;
    }

    /**
     * 把 content 的 navigationBars 下 inset 归零（短剧页除外）。
     *
     * Compose 页面读 WindowInsets 算底部 padding；归零后内容自己铺到屏底，
     * 这是治 Compose 自绘底色的正招。只动 navigationBars 一种 inset，
     * 状态栏 / 刘海 / 输入法一个字节都不碰。
     */
    private static void hookInsets(Activity act, final FqState st) {
        View content = null;
        try {
            content = act.findViewById(android.R.id.content);
        } catch (Throwable ignored) {
        }
        if (content == null) return;
        // content 被宿主换掉（setContentView 重建）时旧监听跟着旧 View 没了，要重挂；
        // 同一个 content 不重复挂。
        if (st.insetsHooked && st.insetsContent != null
                && st.insetsContent.get() == content) return;
        // 顶掉宿主自己的监听会连带丢掉它给顶栏/状态栏留的 padding，
        // 内容就穿过顶栏到状态栏（小红书当年同病，退出这条路才好）。
        // 先反射取出宿主原监听并链式调用，只改它返回值的 nav 下 inset。
        View.OnApplyWindowInsetsListener read = readInsetsListener(content);
        // 读到的若是我们自己上次挂的，绝不能链它——会自调用递归到栈溢出闪退。
        final View.OnApplyWindowInsetsListener orig =
                read == st.ourInsetsListener ? null : read;
        try {
            View.OnApplyWindowInsetsListener ours = new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(View v,
                                                                     android.view.WindowInsets insets) {
                    try {
                        if (orig != null) {
                            android.view.WindowInsets r = orig.onApplyWindowInsets(v, insets);
                            if (r != null) insets = r;
                            if (insets.isConsumed()) return insets;
                        }
                        // 短剧已铺满，insets 例外保持原样，只补控件位置。
                        if (st.drama) return insets;
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            int nav = android.view.WindowInsets.Type.navigationBars();
                            android.graphics.Insets in = insets.getInsets(nav);
                            android.graphics.Insets zero =
                                    android.graphics.Insets.of(in.left, in.top, in.right, 0);
                            return new android.view.WindowInsets.Builder(insets)
                                    .setInsets(nav, zero)
                                    .setInsetsIgnoringVisibility(nav, zero)
                                    .build();
                        }
                    } catch (Throwable ignored) {
                    }
                    return insets;
                }
            };
            st.ourInsetsListener = ours;
            content.setOnApplyWindowInsetsListener(ours);
            content.requestApplyInsets();
            st.insetsHooked = true;
            st.insetsContent = new java.lang.ref.WeakReference<View>(content);
            Glass.log("Dock:番茄 insets 监听已链宿主原监听=" + (orig != null));
        } catch (Throwable ignored) {
        }
    }


    /** 反射读 View 现有的 OnApplyWindowInsetsListener（宿主的），读不到返回 null。 */
    private static View.OnApplyWindowInsetsListener readInsetsListener(View v) {
        try {
            java.lang.reflect.Method m = View.class.getDeclaredMethod("getListenerInfo");
            m.setAccessible(true);
            Object info = m.invoke(v);
            if (info == null) return null;
            java.lang.reflect.Field f = info.getClass()
                    .getDeclaredField("mOnApplyWindowInsetsListener");
            f.setAccessible(true);
            Object l = f.get(info);
            return l instanceof View.OnApplyWindowInsetsListener
                    ? (View.OnApplyWindowInsetsListener) l : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 短剧页挂布局监听：新 item 布局同帧就补偿，不等 800ms tick（防先沉后跳）。 */
    private static void hookDramaLayout(final ViewGroup root, final FqState st) {
        if (st.dramaLayoutHooked && st.dramaLayoutRoot != null
                && st.dramaLayoutRoot.get() == root) return;
        // 换 root 先摘旧监听：旧监听不摘会累积，每趟布局多跑一遍扫描
        // （主线程重活）且强引用旧状态。摘不掉也不抛。
        try {
            ViewGroup old = st.dramaLayoutRoot == null ? null : st.dramaLayoutRoot.get();
            if (old != null && st.dramaLayoutListener != null
                    && old.getViewTreeObserver().isAlive()) {
                old.getViewTreeObserver()
                        .removeOnGlobalLayoutListener(st.dramaLayoutListener);
            }
            if (old != null && st.dramaPreDraw != null
                    && old.getViewTreeObserver().isAlive()) {
                old.getViewTreeObserver().removeOnPreDrawListener(st.dramaPreDraw);
            }
        } catch (Throwable ignored) {
        }
        st.dramaLayoutHooked = false;
        st.dramaLayoutListener = null;
        st.dramaPreDraw = null;
        try {
            android.view.ViewTreeObserver.OnGlobalLayoutListener listener =
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            // 闪退守卫：布局监听里抛异常会直接崩宿主，必须全包；
                            // 节流+防重入：短剧播放/弹幕会高频触发布局，每帧全树
                            // 扫描是主线程重活（ANR/被系统杀的来源之一），60ms 一趟足够。
                            try {
                                if (st.layoutPassRunning) return;
                                long now = android.os.SystemClock.uptimeMillis();
                                if (now - st.lastLayoutPass < 60L) return;
                                ViewGroup r = st.dramaLayoutRoot == null
                                        ? null : st.dramaLayoutRoot.get();
                                if (r == null || !r.isAttachedToWindow()) {
                                    // root 已离树：自摘监听，不留累积扫描。
                                    try {
                                        if (r != null && st.dramaLayoutListener != null
                                                && r.getViewTreeObserver().isAlive()) {
                                            r.getViewTreeObserver()
                                                    .removeOnGlobalLayoutListener(
                                                            st.dramaLayoutListener);
                                        }
                                    } catch (Throwable ignored2) {
                                    }
                                    st.dramaLayoutHooked = false;
                                    st.dramaLayoutListener = null;
                                    return;
                                }
                                if (r.getWidth() <= 0 || r.getHeight() <= 0) return;
                                st.lastLayoutPass = now;
                                st.layoutPassRunning = true;
                                try {
                                    int tol = (int) (24f * r.getResources()
                                            .getDisplayMetrics().density);
                                    if (st.drama) {
                                        if (st.dramaExt > 0) {
                                            compensateDramaOverlays(r, r.getWidth(),
                                                    r.getHeight(), tol, st);
                                        }
                                    } else {
                                        // 切 tab 新页右下悬浮元素布局同帧就抬，
                                        // 出现即在 Dock 上方，不先沉后跳。
                                        compensateFabs(r, r.getWidth(),
                                                r.getHeight(), tol, st);
                                    }
                                } finally {
                                    st.layoutPassRunning = false;
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    };
            root.getViewTreeObserver().addOnGlobalLayoutListener(listener);
            // 绘制前守卫：宿主入场/翻页动画逐帧改 translationY 时，
            // 每帧绘制前写回锁存抬高量，控件位置钉死、不漂移。
            android.view.ViewTreeObserver.OnPreDrawListener preDraw =
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            try {
                                if (!st.drama) return true;
                                for (java.util.Map.Entry<View, Integer> e
                                        : st.fallbackLift.entrySet()) {
                                    View v = e.getKey();
                                    Integer amt = e.getValue();
                                    if (v == null || amt == null) continue;
                                    if (v.isAttachedToWindow() && v.isShown()
                                            && v.getTranslationY() != -amt.intValue()) {
                                        v.setTranslationY(-amt.intValue());
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            return true;
                        }
                    };
            root.getViewTreeObserver().addOnPreDrawListener(preDraw);
            st.dramaPreDraw = preDraw;
            st.dramaLayoutListener = listener;
            st.dramaLayoutHooked = true;
            st.dramaLayoutRoot = new java.lang.ref.WeakReference<ViewGroup>(root);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 短剧控件统一抬高（唯一机制）：实测每个控件未抬时的底边，
     * 成组（横向重叠+纵向相邻：操作栏/文案/原著条/进度条）同量，
     * 组内最下那颗的底边精确停在 Dock 上方 4dp（targetBottom），
     * 其余保持原生间距。translationY 用绝对值设定（=-抬高量），
     * 每趟按未抬几何重算 —— 幂等，不增量叠加。
     *
     * 旧法为何越抬越高：①固定抬高按「延伸量+额外量」整抬，没被延伸
     * 带下去的控件（锚屏底的 overlay）白抬一个延伸量；②实测兜底是
     * 增量式（当前值再减差额），成组时已抬成员被新种子反复带入组里
     * 重复减，fallbackLift 只增不减。统一高度的目标线一直是对的，
     * 错在两套机制叠加且增量记账。
     */
    private static int compensateDramaOverlays(ViewGroup root, int rootW, int rootH,
                                               int tol, FqState st) {
        if (st.targetBottom <= 0 || st.dockBottom <= 0
                || rootW <= 0 || rootH <= 0) return 0;
        int[] videoBudget = new int[]{8000};
        ArrayList<View> cand = new ArrayList<View>();
        ArrayList<int[]> geo = new ArrayList<int[]>(); // 未抬 left, top, right, bottom
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int[] loc = new int[2];
        int bottomCap = Math.max(st.dockBottom + 2 * tol, rootH + tol);
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            if (v == null) continue;
            boolean take = false;
            if (v != root && !isOwnOrBar(v, st) && v.isShown()
                    && v.getHeight() >= Math.max(2, tol / 12)
                    && v.getHeight() <= rootH * 0.62f
                    && v.getWidth() >= tol
                    && !(v.getWidth() >= rootW * 0.9f && v.getHeight() >= rootH * 0.4f)
                    && !(v instanceof SurfaceView) && !(v instanceof TextureView)) {
                float ty = v.getTranslationY();
                Integer rec = st.fallbackLift.get(v);
                // 已锁存的控件宿主改了 ty 也不丢：几何按锁存量还原，
                // 绘制前守卫再把 ty 写回锁存值，位置钉死不漂移。
                boolean ours = ty == 0f || rec != null;
                if (ours) {
                    v.getLocationInWindow(loc);
                    int effTy = rec != null ? -rec.intValue() : (int) ty;
                    int top = loc[1] - effTy; // 还原未抬几何
                    int bottom = top + v.getHeight();
                    if (top > rootH * 0.35f
                            // 主候选底边压过目标线；次候选在目标线上方 72dp 内，
                            // 只在成组时同量（保间距）；贴屏底的背景/视频层不认。
                            && bottom > st.targetBottom - 3 * tol
                            && bottom <= bottomCap
                            && hasControlContent(v)
                            && !hasFullscreenVideo(v, rootW, rootH, 0, videoBudget)) {
                        cand.add(v);
                        geo.add(new int[]{loc[0], top, loc[0] + v.getWidth(), bottom});
                        take = true; // 最外层已认，子树不入栈防双重上抬
                    }
                }
            }
            if (!take && !isOwnOrBar(v, st) && v instanceof ViewGroup) {
                addChildren(stack, (ViewGroup) v);
            }
        }
        // 分组：按未抬底边从低到高，种子是组内最下那颗，
        // 组抬高量 = 种子底边 - 目标线（不压线则 0，还原）。
        int n = cand.size();
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                return geo.get(b)[3] - geo.get(a)[3];
            }
        });
        int[] amount = new int[n];
        boolean[] assigned = new boolean[n];
        for (int oi = 0; oi < n; oi++) {
            int i = order[oi];
            if (assigned[i]) continue;
            int amt = Math.max(0, geo.get(i)[3] - st.targetBottom);
            ArrayList<Integer> group = new ArrayList<Integer>();
            group.add(i);
            assigned[i] = true;
            amount[i] = amt;
            boolean grew = true;
            while (grew) {
                grew = false;
                for (int j = 0; j < n; j++) {
                    if (assigned[j]) continue;
                    for (int k = 0; k < group.size(); k++) {
                        int[] a = geo.get(group.get(k));
                        int[] b = geo.get(j);
                        int overlap = Math.min(a[2], b[2]) - Math.max(a[0], b[0]);
                        int narrower = Math.min(a[2] - a[0], b[2] - b[0]);
                        boolean nearY = b[1] <= a[3] + 2 * tol && b[3] >= a[1] - 2 * tol;
                        if (overlap > narrower / 2 && nearY) {
                            assigned[j] = true;
                            amount[j] = amt;
                            group.add(j);
                            grew = true;
                            break;
                        }
                    }
                }
            }
        }
        // 固定量锁存：高度已对（用户确认），之后每趟重算只会因候选集/
        // 分组/入场动画变化而漂移。首趟最大组量锁存，会话内恒用它；
        // targetBottom 变化超过 24dp（旋转/改 Dock 设置）才重锁。
        int maxAmt = 0;
        for (int a : amount) if (a > maxAmt) maxAmt = a;
        if (maxAmt > 0) {
            if (st.pinnedAmount <= 0
                    || Math.abs(st.targetBottom - st.pinnedTarget) > tol) {
                st.pinnedAmount = maxAmt;
                st.pinnedTarget = st.targetBottom;
            }
            for (int i = 0; i < n; i++) {
                if (amount[i] > 0) amount[i] = st.pinnedAmount;
            }
        }
        int hits = 0;
        int totalAmt = 0;
        java.util.HashSet<View> candSet = new java.util.HashSet<View>(cand);
        for (int i = 0; i < n; i++) {
            View v = cand.get(i);
            // 绝对设定，不增量：重算多少趟结果都一样。
            if (v.getTranslationY() != -amount[i]) v.setTranslationY(-amount[i]);
            if (amount[i] > 0) {
                st.fallbackLift.put(v, amount[i]);
                hits++;
                totalAmt += amount[i];
            } else {
                st.fallbackLift.remove(v);
            }
        }
        restoreStaleLifts(st, candSet, rootH);
        if (hits > 0) {
            long sig = ((long) hits << 16) + totalAmt;
            if (sig != st.fallbackDiagSig) {
                st.fallbackDiagSig = sig;
                Glass.log("Dock:番茄短剧控件统一上抬=" + hits
                        + " 量=" + totalAmt + "px 目标底边=" + st.targetBottom);
            }
        }
        return hits;
    }

    /**
     * 清理不再是候选的旧抬高：祖先已被整组抬（子控件再抬就是双重）、
     * 已离树（回收复用不能带着旧抬高）、未抬底边已不压目标线 —— 还原。
     * 宿主改了 translationY 的只销账不碰；隐藏但还在树上的保留，
     * 显示时同帧已在位。
     */
    private static void restoreStaleLifts(FqState st, java.util.HashSet<View> candSet,
                                          int rootH) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fallbackLift.entrySet())) {
                View v = e.getKey();
                if (v == null || candSet.contains(v)) continue;
                int rec = e.getValue() == null ? 0 : e.getValue().intValue();
                float ty = v.getTranslationY();
                if (ty != -rec) {
                    // 宿主清零/动画改值：还在树上就写回锁存量钉住，
                    // 不销账（销账后下一趟重算正是漂移来源）。
                    if (v.isAttachedToWindow() && v.isShown()) {
                        v.setTranslationY(-rec);
                        continue;
                    }
                    st.fallbackLift.remove(v);
                    continue;
                }
                boolean ancestorLifted = false;
                ViewParent up = v.getParent();
                int hops = 0;
                while (up instanceof View && hops++ < 32) {
                    if (candSet.contains(up)) { ancestorLifted = true; break; }
                    up = up.getParent();
                }
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int unliftedBottom = loc[1] - (int) ty + v.getHeight();
                if (ancestorLifted || !v.isAttachedToWindow()
                        || unliftedBottom <= st.targetBottom + 1
                        || loc[1] - (int) ty <= rootH * 0.35f) {
                    v.setTranslationY(0f);
                    st.fallbackLift.remove(v);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isOwnOrBar(View v, FqState st) {
        ViewGroup bar = st.barRef == null ? null : st.barRef.get();
        if (v == bar) return true;
        try {
            return v.getClass().getName().startsWith("com.aurora.");
        } catch (Throwable t) {
            return false;
        }
    }

    /** 带文字/可点/图片内容才算控件；纯背景/渐变层不抬。 */
    private static boolean hasControlContent(View v) {
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(v);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 200) {
            View c = stack.poll();
            if (c == null) continue;
            try {
                if (c.isClickable()) return true;
                if (c instanceof android.widget.TextView) {
                    CharSequence t = ((android.widget.TextView) c).getText();
                    if (t != null && t.length() > 0) return true;
                }
                if (c instanceof android.widget.ImageView) return true;
            } catch (Throwable ignored) {
            }
            if (c instanceof ViewGroup) addChildren(stack, (ViewGroup) c);
        }
        return false;
    }

    /**
     * 非短剧页（书城/赚钱/书架/我的）右下悬浮元素固定抬高。
     *
     * 四页右下角各有悬浮元素（回顶/红包/继续阅读类），id 各异且可能随
     * 版本变，不认 id、只认几何（同陌陌/拼多多）：贴右、底边压过目标线
     * （Dock 上方 4dp）、悬浮量级尺寸、带文字/可点/图片内容、不在滚动
     * 容器里（列表项抬了会跟着列表走）。单次实测：未抬底边 = 当前底边
     * − translationY（实际值，不用记账还原，防宿主清零后棘轮叠加），
     * translationY 绝对设定，跑多少趟结果一样。上下叠放的成组同量、
     * 间距不变，组内最下那颗底边停在目标线。布局监听同帧扫描，
     * 出现即在抬高位、无升起过程；不再命中还原。
     */
    private static int compensateFabs(ViewGroup root, int rootW, int rootH,
                                      int tol, FqState st) {
        if (st.targetBottom <= 0 || rootW <= 0 || rootH <= 0) return 0;
        // 底栏不在屏上（二级/阅读页 Dock 不显示）不扫，免误抬那边的元素。
        ViewGroup bar = st.barRef == null ? null : st.barRef.get();
        if (bar == null || !bar.isAttachedToWindow() || !bar.isShown()) return 0;
        float d = root.getResources().getDisplayMetrics().density;
        if (!(d > 0f) || d > 10f) return 0;
        ArrayList<View> cand = new ArrayList<View>();
        ArrayList<int[]> geo = new ArrayList<int[]>(); // 未抬 left, top, right, bottom
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int[] loc = new int[2];
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            if (v == null) continue;
            boolean take = false;
            if (v != root && !isOwnOrBar(v, st) && isFabCandidate(v, root, rootW, rootH, d, st)) {
                v.getLocationInWindow(loc);
                int rawBottom = loc[1] + v.getHeight() - (int) v.getTranslationY();
                cand.add(v);
                geo.add(new int[]{loc[0], rawBottom - v.getHeight(),
                        loc[0] + v.getWidth(), rawBottom});
                take = true; // 最外层已认，子树不入栈防双重上抬
            }
            if (!take && !isOwnOrBar(v, st) && v instanceof ViewGroup) {
                addChildren(stack, (ViewGroup) v);
            }
        }
        // 分组同短剧：种子是组内最下那颗，组量 = 种子底边 − 目标线。
        int n = cand.size();
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                return geo.get(b)[3] - geo.get(a)[3];
            }
        });
        int maxLift = (int) (168f * d);
        int[] amount = new int[n];
        boolean[] assigned = new boolean[n];
        for (int oi = 0; oi < n; oi++) {
            int i = order[oi];
            if (assigned[i]) continue;
            int amt = Math.max(0, geo.get(i)[3] - st.targetBottom);
            if (amt > maxLift) amt = maxLift;
            ArrayList<Integer> group = new ArrayList<Integer>();
            group.add(i);
            assigned[i] = true;
            amount[i] = amt;
            boolean grew = true;
            while (grew) {
                grew = false;
                for (int j = 0; j < n; j++) {
                    if (assigned[j]) continue;
                    for (int k = 0; k < group.size(); k++) {
                        int[] a = geo.get(group.get(k));
                        int[] b = geo.get(j);
                        int overlap = Math.min(a[2], b[2]) - Math.max(a[0], b[0]);
                        int narrower = Math.min(a[2] - a[0], b[2] - b[0]);
                        // 纵向相邻（间距 ≤32dp）才成组，远处的不被带得过高。
                        boolean nearY = b[1] <= a[3] + (int) (32f * d)
                                && b[3] >= a[1] - (int) (32f * d);
                        if (overlap > narrower / 2 && nearY) {
                            assigned[j] = true;
                            amount[j] = amt;
                            group.add(j);
                            grew = true;
                            break;
                        }
                    }
                }
            }
        }
        int hits = 0;
        int totalAmt = 0;
        java.util.HashSet<View> candSet = new java.util.HashSet<View>(cand);
        for (int i = 0; i < n; i++) {
            View v = cand.get(i);
            if (v.getTranslationY() != -amount[i]) v.setTranslationY(-amount[i]);
            if (amount[i] > 0) {
                st.fabLift.put(v, amount[i]);
                hits++;
                totalAmt += amount[i];
            } else {
                st.fabLift.remove(v);
            }
        }
        restoreStaleFabLifts(st, candSet);
        long sig = ((long) hits << 16) + totalAmt;
        if (sig != st.fabDiagSig) {
            st.fabDiagSig = sig;
            Glass.log("Dock:番茄右下悬浮上抬=" + hits
                    + " 量=" + totalAmt + "px 目标底边=" + st.targetBottom);
        }
        return hits;
    }

    /** 右下悬浮元素几何判据。已抬的按未抬底边判（当前底边 − translationY）。 */
    private static boolean isFabCandidate(View v, ViewGroup root, int rootW, int rootH,
                                          float d, FqState st) {
        if (!v.isShown()) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < 36f * d || w > 240f * d) return false;
        if (h < 32f * d || h > 110f * d) return false;
        // 宿主自己在用 translationY（入场/拖动动画）别打架，我们抬的值除外。
        float ty = v.getTranslationY();
        Integer prev = st.fabLift.get(v);
        if (ty != 0f && (prev == null || ty != -prev.intValue())) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int rawBottom = loc[1] + h - (int) ty;
        int rawTop = rawBottom - h;
        int right = loc[0] + w;
        // 贴右缘（容忍右内边距），左界在右部。
        if (right < rootW - 32f * d) return false;
        if (loc[0] < rootW * 0.4f) return false;
        // 底边压过目标线（Dock 上方 4dp）才需要抬；顶边在屏幕下部，
        // 底边不超出屏底太多（屏外 pager 邻页/半藏元素不认）。
        if (rawBottom <= st.targetBottom + 4f * d) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * 0.6f) return false;
        if (!hasControlContent(v)) return false;
        // 滚动容器里的元素是列表项，抬了会跟着列表走，不碰。
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 24) {
            String cn = p.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView")) {
                return false;
            }
            p = ((View) p).getParent();
        }
        return true;
    }

    /**
     * 清理不再是候选的旧抬高：祖先已被整组抬（双重）、已离树、未抬底边
     * 已不压目标线 —— 还原。宿主改了 translationY 的只销账不碰；
     * 隐藏但还在树上的保留，显示时同帧已在位。
     */
    private static void restoreStaleFabLifts(FqState st,
                                             java.util.HashSet<View> candSet) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fabLift.entrySet())) {
                View v = e.getKey();
                if (v == null || candSet.contains(v)) continue;
                int rec = e.getValue() == null ? 0 : e.getValue().intValue();
                float ty = v.getTranslationY();
                if (ty != -rec) {
                    st.fabLift.remove(v);
                    continue;
                }
                boolean ancestorLifted = false;
                ViewParent up = v.getParent();
                int hops = 0;
                while (up instanceof View && hops++ < 32) {
                    if (candSet.contains(up)) { ancestorLifted = true; break; }
                    up = up.getParent();
                }
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int unliftedBottom = loc[1] - (int) ty + v.getHeight();
                if (ancestorLifted || !v.isAttachedToWindow()
                        || unliftedBottom <= st.targetBottom + 1) {
                    v.setTranslationY(0f);
                    st.fabLift.remove(v);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreFabLifts(FqState st) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fabLift.entrySet())) {
                View v = e.getKey();
                int amt = e.getValue() == null ? 0 : e.getValue().intValue();
                if (v != null && v.getTranslationY() == -amt) {
                    v.setTranslationY(0f);
                }
            }
        } catch (Throwable ignored) {
        }
        st.fabLift.clear();
    }

    private static void restoreDramaCompensation(FqState st) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fallbackLift.entrySet())) {
                View v = e.getKey();
                int amt = e.getValue() == null ? 0 : e.getValue().intValue();
                if (v != null && v.getTranslationY() == -amt) {
                    v.setTranslationY(0f);
                }
            }
        } catch (Throwable ignored) {
        }
        st.fallbackLift.clear();
    }

    /** 平台收起判定探针：现在是不是短剧页（选中文字/整屏视频面）。 */
    public static boolean isDramaPageOf(Activity act, ViewGroup bar) {
        try {
            if (act == null || bar == null || act.getWindow() == null) return false;
            View decor = act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return false;
            ViewGroup root = (ViewGroup) decor;
            if (root.getWidth() <= 0 || root.getHeight() <= 0) return false;
            return isDramaPage(bar, root, root.getWidth(), root.getHeight());
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isDramaPage(ViewGroup bar, ViewGroup root, int rootW, int rootH) {
        try {
            String label = selectedLabelText(bar);
            if (label != null && label.contains("短剧")) return true;
            if (label != null && label.length() > 0) return false;
        } catch (Throwable ignored) {
        }
        // 文字读不到：整屏视频表面 = 短剧页。带节点预算：这条探针在每次按下
        // 触摸时都会跑，无预算全树扫描是主线程重活。
        return hasFullscreenVideo(root, rootW, rootH, 0, new int[]{4000});
    }

    private static boolean hasFullscreenVideo(View v, int rootW, int rootH, int depth,
                                              int[] budget) {
        if (v == null || depth > 14) return false;
        if (budget != null && budget[0]-- <= 0) return false;
        try {
            if ((v instanceof SurfaceView || v instanceof TextureView)
                    && v.getWidth() >= rootW * 0.9f && v.getHeight() >= rootH * 0.8f
                    && v.isShown()) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                int n = g.getChildCount();
                for (int i = 0; i < n && i < 24 && i < g.getChildCount(); i++) {
                    if (hasFullscreenVideo(g.getChildAt(i), rootW, rootH, depth + 1,
                            budget)) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isComposeView(View v) {
        try {
            String n = v.getClass().getName();
            return n.contains("ComposeView") || n.contains("ComposeHost")
                    || n.contains("androidx.compose");
        } catch (Throwable t) {
            return false;
        }
    }
}
