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
        int dramaLift;
        int dockTop;
        int dockBottom;
        int targetBottom;
        long dramaDiagSig = Long.MIN_VALUE;
        long fallbackDiagSig = Long.MIN_VALUE;
        boolean dramaLayoutHooked;
        java.lang.ref.WeakReference<ViewGroup> barRef;
        final java.util.WeakHashMap<View, Boolean> dramaCompensated =
                new java.util.WeakHashMap<View, Boolean>();
        /** 实测兜底已抬总量（px），防重复抬、供还原。 */
        final java.util.WeakHashMap<View, Integer> fallbackLift =
                new java.util.WeakHashMap<View, Integer>();
    }

    private static final WeakHashMap<Activity, FqState> FQ = new WeakHashMap<Activity, FqState>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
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
            if (!drama) restoreDramaCompensation(st);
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
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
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
        if (drama) {
            // 短剧铺满：页根/pager 已扩到屏底（铺满本来就好，不动），
            // 视频面进 Dock 背后无黑带；锚底控件被延伸带下去的，按延伸量抬回原生位。
            int ext = rootH - barTop;
            int maxExt = (int) (140f * d);
            if (ext > maxExt) ext = maxExt;
            st.dramaExt = Math.max(0, ext);
            // 控件固定抬高：只抬延伸量只回到原生锚点，Dock 64dp 与原生栏
            // 同中心、上沿更高，控件底边仍贴/压 Dock。再加一截到 Dock
            // 上方 4dp（用户定间隙），抬高量固定，出现即在位。
            int dockTop = Glass.dockTop(act, root, rootH, d, barTop + barH / 2 - (int) (32f * d));
            st.dockTop = dockTop;
            st.dockBottom = dockTop + (int) (com.aurora.dock.DockPrefs.heightDp(act) * d);
            st.targetBottom = dockTop - (int) (4f * d);
            st.barRef = new java.lang.ref.WeakReference<ViewGroup>(bar);
            int extra = barTop - (dockTop - (int) (4f * d));
            if (extra < 0) extra = 0;
            int maxExtra = (int) (32f * d);
            if (extra > maxExtra) extra = maxExtra;
            st.dramaLift = st.dramaExt + extra;
            hookDramaLayout(root, st);
            int hits = compensateDramaOverlays(root, rootW, rootH, tol, st);
            long dsig = ((long) st.dramaExt << 8) + hits;
            if (dsig != st.dramaDiagSig) {
                st.dramaDiagSig = dsig;
                Glass.log("Dock:番茄短剧铺满 延伸=" + st.dramaExt + " 控件固定抬高=" + st.dramaLift + " 控件补偿=" + hits);
            }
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
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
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
        if (st.insetsHooked) return;
        View content = null;
        try {
            content = act.findViewById(android.R.id.content);
        } catch (Throwable ignored) {
        }
        if (content == null) return;
        // 顶掉宿主自己的监听会连带丢掉它给顶栏/状态栏留的 padding，
        // 内容就穿过顶栏到状态栏（小红书当年同病，退出这条路才好）。
        // 先反射取出宿主原监听并链式调用，只改它返回值的 nav 下 inset。
        final View.OnApplyWindowInsetsListener orig = readInsetsListener(content);
        try {
            content.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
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
            });
            content.requestApplyInsets();
            st.insetsHooked = true;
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
        if (st.dramaLayoutHooked) return;
        st.dramaLayoutHooked = true;
        try {
            root.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            if (!st.drama || st.dramaExt <= 0) return;
                            compensateDramaOverlays(root, root.getWidth(),
                                    root.getHeight(),
                                    (int) (24f * root.getResources()
                                            .getDisplayMetrics().density), st);
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    /**
     * 短剧锚底控件补偿：底边被延伸带到屏底附近、高度不超过六成屏、
     * 不含视频表面的可见 overlay，translationY 上抬延伸量回原生锚点。
     * 只认几何不认 id；嵌套只补最外层；宿主动画写了别的值就不打架。
     */
    private static int compensateDramaOverlays(ViewGroup root, int rootW, int rootH,
                                               int tol, FqState st) {
        int ext = st.dramaExt;
        int lift = st.dramaLift > 0 ? st.dramaLift : ext;
        if (ext <= 0 || rootW <= 0 || rootH <= 0) return 0;
        int hits = 0;
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            if (v == null || v == root) {
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                continue;
            }
            if (isOwnOrBar(v, st)) continue; // 原生栏/Dock 自己永不抬，也不进子树
            boolean compensated = st.dramaCompensated.containsKey(v);
            if (compensated) {
                // 已补过（含实测兜底补差后 translationY 不再等于 -lift）：
                // 不再下钻，防子控件被二次抬高；宿主清零了就补回。
                if (v.getTranslationY() == 0f) v.setTranslationY(-lift);
                hits++;
                continue;
            }
            if (!st.fallbackLift.containsKey(v) && v.isShown()
                    && v.getHeight() > 0 && v.getHeight() <= rootH * 0.62f
                    // 窄控件（右侧分享栏宽不足屏宽 8%）也要认：下限 24dp。
                    && v.getWidth() >= tol
                    && !(v instanceof SurfaceView) && !(v instanceof TextureView)) {
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                // 底边落进 Dock 带（屏底往上 ext）就算被盖：进度条等控件
                // 原生位离栏上沿有一段距离时，延伸后底边不在屏底而在带内，
                // 旧判据只认贴屏底会漏补，控件被 Dock/挡板挡住点不到。
                boolean sankToBottom = bottom >= rootH - ext && bottom <= rootH + tol;
                boolean inBottomRegion = loc[1] > rootH * 0.35f;
                if (sankToBottom && inBottomRegion
                        && !hasFullscreenVideo(v, rootW, rootH, 0)
                        && (v.getTranslationY() == 0f
                            || v.getTranslationY() == -lift
                            || v.getTranslationY() == -ext)) {
                    if (v.getTranslationY() != -lift) v.setTranslationY(-lift);
                    st.dramaCompensated.put(v, Boolean.TRUE);
                    hits++;
                    continue; // 最外层已补，子树不再入栈防双重上抬
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return hits + liftDockBandControls(root, rootW, rootH, tol, st);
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

    /**
     * 实测兜底（截图：原著/在看条、分享钮被 Dock 压住）：固定抬高只认
     * 「底边沉到屏底带」的控件，锚在原生栏附近、底边正压进 Dock 带的
     * （原著条贴 Dock 上沿、右侧分享栏窄且底边在 Dock 内）全漏。
     * 补偿后直接量几何：底边压过 Dock 上方 4dp 目标线、且还在 Dock
     * 带附近（不认贴屏底的背景/视频层）的控件，按差额上抬到目标线。
     * 横向重叠且纵向相邻的成组同量抬（分享图标+计数、标题+原著条），
     * 间距不变；只认带文字/可点/图片内容的，纯背景渐变层不碰。
     */
    private static int liftDockBandControls(ViewGroup root, int rootW, int rootH,
                                            int tol, FqState st) {
        if (st.targetBottom <= 0 || st.dockBottom <= 0) return 0;
        ArrayList<View> cand = new ArrayList<View>();
        ArrayList<int[]> geo = new ArrayList<int[]>(); // left, top, right, bottom
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int[] loc = new int[2];
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            if (v == null) continue;
            boolean take = false;
            if (v != root && !isOwnOrBar(v, st) && v.isShown()
                    && v.getHeight() >= tol / 2 && v.getHeight() <= rootH * 0.45f
                    && v.getWidth() >= tol
                    && !(v instanceof SurfaceView) && !(v instanceof TextureView)
                    && (v.getTranslationY() == 0f
                        || st.fallbackLift.containsKey(v)
                        || st.dramaCompensated.containsKey(v))) {
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                if (loc[1] > rootH * 0.35f
                        // 主候选底边压过目标线；次候选在目标线上方 72dp 内，
                        // 只在与主候选成组时同量抬（标题/评论钮保间距不被撞）。
                        && bottom > st.targetBottom - 3 * tol
                        && bottom <= st.dockBottom + 2 * tol
                        && !hasFullscreenVideo(v, rootW, rootH, 0)
                        && hasControlContent(v)) {
                    cand.add(v);
                    geo.add(new int[]{loc[0], loc[1], loc[0] + v.getWidth(), bottom});
                    take = true; // 最外层已认，子树不入栈防双重上抬
                }
            }
            if (!take && !isOwnOrBar(v, st) && v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        if (cand.isEmpty()) return 0;
        // 按底边从低到高分组：组内同量抬（取最下那颗的差额），间距不变。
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
            if (geo.get(i)[3] <= st.targetBottom + 1) continue; // 次候选不作组种子
            int amt = geo.get(i)[3] - st.targetBottom;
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
        int hits = 0;
        int totalAmt = 0;
        for (int i = 0; i < n; i++) {
            if (amount[i] <= 0) continue;
            View v = cand.get(i);
            Integer prev = st.fallbackLift.get(v);
            int prevAmt = prev == null ? 0 : prev.intValue();
            v.setTranslationY(v.getTranslationY() - amount[i]);
            st.fallbackLift.put(v, prevAmt + amount[i]);
            hits++;
            totalAmt += amount[i];
        }
        if (hits > 0) {
            long sig = ((long) hits << 16) + totalAmt;
            if (sig != st.fallbackDiagSig) {
                st.fallbackDiagSig = sig;
                Glass.log("Dock:番茄短剧控件实测上抬=" + hits
                        + " 量=" + totalAmt + "px 目标底边=" + st.targetBottom);
            }
        }
        return hits;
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
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static void restoreDramaCompensation(FqState st) {
        try {
            for (java.util.Map.Entry<View, Integer> e
                    : new ArrayList<java.util.Map.Entry<View, Integer>>(
                            st.fallbackLift.entrySet())) {
                View v = e.getKey();
                int amt = e.getValue() == null ? 0 : e.getValue().intValue();
                if (v != null && (v.getTranslationY() == -amt
                        || v.getTranslationY() == -(amt + st.dramaLift)
                        || v.getTranslationY() == -(amt + st.dramaExt))) {
                    v.setTranslationY(0f);
                }
            }
        } catch (Throwable ignored) {
        }
        st.fallbackLift.clear();
        try {
            for (View v : new ArrayList<View>(st.dramaCompensated.keySet())) {
                if (v != null && (v.getTranslationY() == -st.dramaLift
                        || v.getTranslationY() == -st.dramaExt)) {
                    v.setTranslationY(0f);
                }
            }
        } catch (Throwable ignored) {
        }
        st.dramaCompensated.clear();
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
        // 文字读不到：整屏视频表面 = 短剧页。
        return hasFullscreenVideo(root, rootW, rootH, 0);
    }

    private static boolean hasFullscreenVideo(View v, int rootW, int rootH, int depth) {
        if (v == null || depth > 14) return false;
        try {
            if ((v instanceof SurfaceView || v instanceof TextureView)
                    && v.getWidth() >= rootW * 0.9f && v.getHeight() >= rootH * 0.8f
                    && v.isShown()) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount() && i < 24; i++) {
                    if (hasFullscreenVideo(g.getChildAt(i), rootW, rootH, depth + 1)) return true;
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
