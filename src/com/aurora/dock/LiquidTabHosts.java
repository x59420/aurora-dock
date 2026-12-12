package com.aurora.dock;

import android.app.Activity;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

import io.github.offlineglass.hook.adapters.douyin.DouyinBridge;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * LiquidTab 的**宿主专用页面规则**（0.1.70）。
 *
 * 用户的要求：「抖音 / 淘宝 / 拼多多 / 闲鱼 / YouTube 这几个也要按照那个仓库做，
 * 只是 dock 依旧是我的 dock，其它逻辑按照它的」。
 *
 * 所以这里只搬 LiquidTab 各适配目录里**跟页面结构有关**的那部分 —— 底色留在哪一层、
 * 宿主把底栏高度当成什么占位留着、哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、
 * 手势和点击转发，全部还是我们自己的那套（IsoOverlay + FloatingBottomBar），一行没动。
 *
 * 逐条对得上 LiquidTab 的源码：
 * ① 拼多多 —— pdd/PddNavigationState.kt#suppressNativeChrome
 * ② 闲鱼   —— xianyu/XianyuPageChrome.kt
 * ③ YouTube —— youtube/YouTubeShortsLayout.kt
 * 抖音 / 淘宝 的页面特例在 LiquidTab 里跟它自己的渲染管线绑得太深（视频层、光学采样、
 * 浮层让位），硬搬会把画面弄缺一块，所以这两家只用 {@link LiquidTabPort} 的通用那三手，
 * 这里不加破坏性改动。
 *
 * 所有方法都是幂等的、都带节流，失败就安静跳过 —— 这一层绝不能把宿主弄崩。
 */
final class LiquidTabHosts {

    private LiquidTabHosts() {
    }

    static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        String pkg;
        try {
            pkg = act.getPackageName();
        } catch (Throwable t) {
            return;
        }
        try {
            if (Hosts.PDD.equals(pkg)) pdd(act, bar);
            else if (Hosts.XIANYU.equals(pkg)) xianyu(act, bar, origBarH);
            else if (Hosts.YT.equals(pkg)) youtube(act, bar, origBarH);
            // 0.1.76（用户第 8 条）：「把我的抖音删掉，直接用它的」——
            // 抖音这一家不再用我们那份简化移植，直接执行 LiquidTab 原样的
            // DouyinPageController（源码整份在 io.github.offlineglass.hook.adapters.douyin）。
            else if (Hosts.DOUYIN.equals(pkg)) DouyinBridge.apply(act, bar, origBarH);
            else if (Hosts.TAOBAO.equals(pkg)) taobao(act, bar);
            else if (Hosts.FANQIE.equals(pkg)) fanqie(act, bar);
            else if (isGenericHost(pkg)) genericHost(act, bar);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ ① 拼多多

    /** 拼多多的工作台：主内容容器 + 它原来的高度 / 下边距（用来还原）。 */
    private static final class PddState {
        View mainContent;
        int originalHeight;
        int originalBottomMargin;
        boolean insetRemoved;
        long lastLog;
        /** 这一页要不要回收底栏占位（连续两轮确认，防换页那两帧来回改布局 = 闪）。 */
        boolean wantInset;
        int wantHits;
    }

    private static final WeakHashMap<Activity, PddState> PDD = new WeakHashMap<Activity, PddState>();
    private static final int PDD_HOME = 0;
    private static final int PDD_PROMOTION = 2;
    private static final int PDD_CHAT = 3;

    /**
     * 拼多多的底栏（PddTabView）外面是 MainFrameContainerView：
     *  - 底栏正上方有一条 1~2dp 的整宽 View，那是分隔线，也是「那条色带」的一部分 → 压掉；
     *  - 兄弟里整宽、占七成高以上的是主内容 → 聊天页 / 点我领券页把它的高度和下边距还给屏底。
     *
     * LiquidTab 的原注释写得很清楚：只在「聊天 / 领券」这两个页签去占位，别的页签原样还回去，
     * 不然每页都改一次布局，宿主就一直重排 —— 用户看到的「点我领券一直闪」就是这么来的。
     */
    private static void pdd(Activity act, ViewGroup bar) {
        if (!bar.getClass().getName().endsWith(".PddTabView")) return;
        ViewParent pp = bar.getParent();
        if (!(pp instanceof ViewGroup)) return;
        ViewGroup frame = (ViewGroup) pp;
        if (!frame.getClass().getName().endsWith(".MainFrameContainerView")) return;

        PddState st = PDD.get(act);
        if (st == null) {
            st = new PddState();
            PDD.put(act, st);
        }
        // 主内容被宿主换掉了（换页重建）→ 记账全部作废，重新认。
        if (st.mainContent != null
                && (!st.mainContent.isAttachedToWindow() || st.mainContent.getParent() != frame)) {
            st.mainContent = null;
            st.originalHeight = 0;
            st.originalBottomMargin = 0;
            st.insetRemoved = false;
        }

        // 0.1.79：照 LiquidTab `PddNavigationState.suppressNativeChrome` 的第一步 ——
        // 底栏这棵子树（PddTabView）自己 alpha 归零、背景 / tint / 前景全摘。
        // 我们以前只摘了它的 background，alpha 还留着，壳上那层底色照样画出来。
        suppressPddChrome(frame, bar);

        float d = act.getResources().getDisplayMetrics().density;
        int dividerMax = Math.max(1, (int) (2f * d));
        int fullW = (int) (frame.getWidth() * 0.95f);

        for (int i = 0; i < frame.getChildCount(); i++) {
            View sib = frame.getChildAt(i);
            if (sib == null || sib == bar) continue;
            boolean sibFull = sib.getWidth() > 0 && sib.getWidth() >= fullW;
            if (!sibFull) continue;

            // 分隔线：裸 View、1~2dp、正好在底栏上沿那一段 → 直接压掉（只压这一层，不碰内容）。
            if (sib.getClass() == View.class
                    && sib.getHeight() >= 1 && sib.getHeight() <= dividerMax
                    && sib.getTop() >= bar.getTop() - sib.getHeight()
                    && sib.getTop() <= bar.getBottom()) {
                if (sib.getAlpha() != 0f) sib.setAlpha(0f);
                continue;
            }
            // 主内容：整宽、占七成高以上的 FrameLayout。
            if (st.mainContent == null && sib instanceof FrameLayout
                    && sib.getHeight() >= frame.getHeight() * 0.70f) {
                st.mainContent = sib;
                try {
                    ViewGroup.LayoutParams lp = sib.getLayoutParams();
                    if (lp != null && lp.height > 0) st.originalHeight = lp.height;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        st.originalBottomMargin = ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        View content = st.mainContent;
        if (content == null) return;

        // 0.1.72（用户第 6 条）：这一段「内容让位」整体停用。
        //
        // LiquidTab 的 pdd 适配（PddNavigationState）里没有改内容高度 / 边距这一步 ——
        // 它只压原生 chrome、抬顶部浮标。我们以前按页签改 MainFrameContainerView 的
        // 高度和边距，而拼多多每页成批重建实例，改一次就重排一次：
        // 「点我领券」「错过等一年」那两页的闪就是这么来的。
        // 现在只保留「压分隔线 + 抬顶部按钮」，内容布局一个像素都不动。
        int sel = selectedIndex(bar);
        String selText = selectedLabelText(bar);
        boolean want = false;
        if (false) {
            boolean chatLike = sel == PDD_CHAT
                    || (selText != null && (selText.contains("聊天") || selText.contains("消息")));
            boolean promoLike = sel == PDD_PROMOTION
                    || (selText != null && (selText.contains("领券") || selText.contains("等一年")));
            boolean profileLike = sel == 4 || (selText != null
                    && (selText.contains("个人中心") || selText.contains("我的")));
            want = chatLike || promoLike || profileLike;
        }
        if (want != st.wantInset) {
            if (++st.wantHits < 2) {
                liftPddTopAction(act, bar);
                return;
            }
            st.wantHits = 0;
            st.wantInset = want;
        }
        boolean removeInset = st.wantInset;
        if (removeInset && !st.insetRemoved) {
            try {
                ViewGroup.LayoutParams lp = content.getLayoutParams();
                if (lp != null) {
                    if (st.originalHeight <= 0 && lp.height > 0) st.originalHeight = lp.height;
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    content.setLayoutParams(lp);
                    content.requestLayout();
                    frame.requestLayout();
                    st.insetRemoved = true;
                }
            } catch (Throwable ignored) {
            }
        } else if (!removeInset && st.insetRemoved) {
            try {
                ViewGroup.LayoutParams lp = content.getLayoutParams();
                if (lp != null) {
                    if (st.originalHeight > 0) lp.height = st.originalHeight;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = st.originalBottomMargin;
                    }
                    content.setLayoutParams(lp);
                    content.requestLayout();
                    frame.requestLayout();
                    st.insetRemoved = false;
                }
            } catch (Throwable ignored) {
            }
        }

        // 顶部的「返回顶部」浮标：LiquidTab 的 adjustFloatingActions，抬到玻璃上沿上方 10dp。
        // 跟页签无关，每一轮都跟着玻璃位置走。
        liftPddTopAction(act, bar);
    }

    /**
     * 拼多多底栏外壳压制（0.1.79）。
     *
     * 照 LiquidTab `PddNavigationState.suppressNativeChrome`：`PddTabView` 整棵 alpha 归零、
     * background / backgroundTintList / foreground 全摘；它外面那层 `MainFrameContainerView`
     * 和再上一层（宿主画「底栏这一条底色」的位置）的背景一起摘掉。
     *
     * 只摘像素（alpha / 背景），不动子 View、不动布局 —— 图标和点击都还是原生的。
     * 每一步只在第一次真正改动时打一条日志，下次看 log 就知道底色到底住在哪一层。
     */
    /** 0.1.85：外壳背景只说明一次，不再反复摘。 */
    private static boolean PDD_SHELL_STRIPPED = false;

    private static void suppressPddChrome(ViewGroup frame, ViewGroup bar) {
        try {
            if (bar.getAlpha() != 0f) {
                bar.setAlpha(0f);
                Glass.log("Dock:拼多多底栏 alpha 归零 " + bar.getClass().getSimpleName());
            }
            if (bar.getBackground() != null) {
                bar.setBackground(null);
                Glass.log("Dock:拼多多底栏背景已摘 " + bar.getClass().getSimpleName());
            }
            try {
                if (bar.getBackgroundTintList() != null) bar.setBackgroundTintList(null);
            } catch (Throwable ignored) {
            }
            try {
                if (bar.getForeground() != null) bar.setForeground(null);
            } catch (Throwable ignored) {
            }
            // 0.1.85（日志：`拼多多底栏外壳背景已摘 MainFrameContainerView` 每 1~3 秒重来一次）：
            // 外壳那两层不再动。
            //
            // 它是整页的大容器，宿主每隔一两秒就把自己的背景（#ff1a1a1a）写回来一次；
            // 我们一摘，这一层就 invalidate，整页跟着重绘 —— 用户看到的就是「一直在闪」，
            // 而且摘掉之后露出来的是页面白底，「底色」还会随宿主写回 / 我们摘掉来回变。
            // 这两层在玻璃背后，留着它反而是稳定的深色；压住底栏自己（alpha / 背景）就够了。
            if (!PDD_SHELL_STRIPPED) {
                PDD_SHELL_STRIPPED = true;
                Glass.log("Dock:拼多多外壳背景不再摘（改为保留，避免整页重绘）");
            }
        } catch (Throwable ignored) {
        }
    }

    private static final WeakHashMap<Activity, WeakReference<View>> PDD_TOP =
            new WeakHashMap<Activity, WeakReference<View>>();
    private static final WeakHashMap<View, Float> PDD_TOP_BASE = new WeakHashMap<View, Float>();
    private static final WeakHashMap<Activity, Long> PDD_TOP_PROBE = new WeakHashMap<Activity, Long>();

    /**
     * 拼多多首页那个「返回顶部」小圆钮：原生位置在底栏上方，玻璃一出来就压在它身上。
     * LiquidTab 的做法是把它沿 y 轴抬到「玻璃上沿 − 10dp」，其他一律不动
     * （只在找不到时才按几何兜底：右下角、可点、34~112dp 的方块）。
     */
    private static void liftPddTopAction(Activity act, ViewGroup bar) {
        if (!bar.isAttachedToWindow()) return;
        long now = android.os.SystemClock.uptimeMillis();
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        View target = null;
        WeakReference<View> ref = PDD_TOP.get(act);
        if (ref != null) {
            View v = ref.get();
            if (v != null && v.isAttachedToWindow() && v.isShown()) target = v;
        }
        if (target == null) {
            Long probe = PDD_TOP_PROBE.get(act);
            if (probe != null && now - probe < 500L) return;
            PDD_TOP_PROBE.put(act, now);
            target = findPddTopAction((ViewGroup) decor, bar);
            if (target == null) return;
            PDD_TOP.put(act, new WeakReference<View>(target));
        }

        float d = act.getResources().getDisplayMetrics().density;
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barTop = barLoc[1];
        if (barTop <= 0) return;
        int desiredBottom = barTop - (int) (10f * d);

        Float base = PDD_TOP_BASE.get(target);
        if (base == null) {
            base = target.getTranslationY();
            PDD_TOP_BASE.put(target, base);
        }
        int[] loc = new int[2];
        target.getLocationInWindow(loc);
        int currentBottom = loc[1] + target.getHeight();
        float wanted = base - Math.max(0, currentBottom - desiredBottom);
        if (Math.abs(target.getTranslationY() - wanted) > 0.5f) {
            target.setTranslationY(wanted);
        }
    }

    private static View findPddTopAction(ViewGroup root, ViewGroup bar) {
        float d = root.getResources().getDisplayMetrics().density;
        int minSize = (int) (34f * d);
        int maxSize = (int) (112f * d);
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barTop = barLoc[1];

        View labelled = null;
        View fallback = null;
        float fallbackScore = Float.MAX_VALUE;

        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2500) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == bar) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!v.isShown() || v.getAlpha() <= 0.02f) continue;

            String label = v instanceof TextView ? String.valueOf(((TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            String idName = "";
            try {
                idName = nameOf(v).toLowerCase(java.util.Locale.US);
            } catch (Throwable ignored) {
            }
            boolean isTop = label.contains("顶部") || label.contains("回顶部")
                    || idName.contains("back_top") || idName.contains("backtop")
                    || idName.contains("to_top");
            if (isTop) {
                View cur = v;
                View best = v;
                int hops = 0;
                while (cur != null && hops++ < 7) {
                    if (cur.getWidth() >= minSize && cur.getWidth() <= maxSize
                            && cur.getHeight() >= minSize && cur.getHeight() <= maxSize) {
                        best = cur;
                        if (cur.isClickable()) labelled = cur;
                    }
                    ViewParent up = cur.getParent();
                    cur = up instanceof View ? (View) up : null;
                }
                if (labelled == null) labelled = best;
            }
            if (v.getWidth() >= minSize && v.getWidth() <= maxSize
                    && v.getHeight() >= minSize && v.getHeight() <= maxSize && v.isClickable()) {
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                if (loc[0] + v.getWidth() * 0.5f >= root.getWidth() * 0.72f
                        && bottom > barTop && loc[1] < barTop + bar.getHeight()) {
                    float score = Math.abs(v.getWidth() - v.getHeight())
                            + Math.abs(bottom - barTop) * 0.1f;
                    if (score < fallbackScore) {
                        fallbackScore = score;
                        fallback = v;
                    }
                }
            }
        }
        return labelled != null ? labelled : fallback;
    }

    // ------------------------------------------------------------------ ② 闲鱼

    private static final class XyState {
        ViewGroup pager;
        View nativeRow;
        View shell;
        int homeContainerId = View.NO_ID;
        int homeRefreshId = View.NO_ID;
        int lastReserve;
        long lastPass;
    }

    private static final WeakHashMap<Activity, XyState> XY = new WeakHashMap<Activity, XyState>();

    /**
     * 闲鱼：底栏是 id 为 indicator_item_container 的那一层，真正的页面容器是它的
     * 兄弟 id_pager（MainNavigateTabViewPager）。页面根把「底栏高度」当成下边距 / 下内边距
     * 留着 → 玻璃底下永远是空的，透出来就是自己那层底。
     *
     * LiquidTab 的做法（XianyuPageChrome）：
     *  - 页面根的下边距等于 reserve 的 → 归零；
     *  - 页面根的下内边距等于 reserve 的 → 归零；
     *  - 消息页是 Flutter，页面里没有 Android 底色可摘，只能把 Flutter 页面的视口往下拉
     *    一个底栏高度（bottomMargin = -底栏高），让那截占位跑到屏幕外面去；
     *  - 首页的列表边界顺着系统导航栏那一段再往下延一点（只在系统栏高度以内）。
     */
    private static void xianyu(Activity act, ViewGroup bar, int origBarH) {
        long now = android.os.SystemClock.uptimeMillis();
        XyState st = XY.get(act);
        if (st == null) {
            st = new XyState();
            XY.put(act, st);
        }
        // 每 300ms 跑一遍就够，页面根本身是有状态的，跑太勤只会让它重排。
        if (now - st.lastPass < 300L) return;
        st.lastPass = now;

        // 先把整个壳压掉（LiquidTab `XianyuAdapter.suppressNativeBottomChrome`）：
        // 闲鱼那条底色不是内层画的，是外面的壳（id_indicator / MainNavigateTabIndicator）画的，
        // 壳上还挂着背景图。只压内层 alpha / 摘内层背景，那一层壳的像素永远还在。
        suppressXianyuShell(bar);

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        View shellV = act.findViewById(android.R.id.content);
        if (!(shellV instanceof ViewGroup)) return;
        ViewGroup shell = (ViewGroup) shellV;

        if (st.shell != shell) {
            st.shell = shell;
            try {
                Resources r = act.getResources();
                st.homeContainerId = r.getIdentifier("home_container", "id", "com.taobao.idlefish");
                st.homeRefreshId = r.getIdentifier("home_swipe_refresh", "id", "com.taobao.idlefish");
            } catch (Throwable ignored) {
            }
            st.pager = null;
            st.nativeRow = null;
        }
        if (st.nativeRow == null) st.nativeRow = findByIdName(shell, "indicator_item_container", 0);
        if (st.pager == null) {
            ViewParent sp = shell.getParent();
            if (sp instanceof ViewGroup) {
                View p = findByIdName((ViewGroup) sp, "id_pager", 0);
                if (p instanceof ViewGroup) st.pager = (ViewGroup) p;
            }
        }
        ViewGroup pager = st.pager;
        if (pager == null) return;
        int reserve = (st.nativeRow != null && st.nativeRow.getHeight() > 0)
                ? st.nativeRow.getHeight() : bar.getHeight();
        // 0.1.77（用户第 2 条：消息 / 我的 tab 的底色又回来了）：
        // 0.1.76 把闲鱼放回「底栏高度归零 + 内容铺底」的让位路线（Hosts.zeroBarHeight），
        // 于是 applyZeroBar 每轮把底栏的布局高度写成 0 —— nativeRow 和 bar 都量出 0，
        // 以前这里直接 return，下面 releaseXy 一整套（消息页 Flutter 视口 / 我的页
        // 页根 padding / 首页列表边界）一次都不跑，那两页的底色就再也去不掉。
        // 0.1.69 能去掉，是因为那一版底栏还有真实高度。归零前的原值在 barOrigH 里，
        // 拿它兜底即可，既保留 0.1.76 的位置，又回到 0.1.69 的去底色效果。
        if (reserve <= 0) reserve = origBarH;
        if (reserve <= 0) {
            try {
                reserve = Math.round(56f * act.getResources().getDisplayMetrics().density);
            } catch (Throwable ignored) {
            }
        }
        if (reserve <= 0) return;
        if (st.lastReserve != reserve) {
            st.lastReserve = reserve;
            Glass.log("Dock:闲鱼占位高度=" + reserve + "px（原生底栏 " + bar.getHeight()
                    + " / 归零前 " + origBarH + "）");
        }

        View root = pager.getRootView();
        int[] rootLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        int screenBottom = rootLoc[1] + root.getHeight();
        int gestureReserve = 0;
        try {
            android.view.WindowInsets wi = pager.getRootWindowInsets();
            if (wi != null && android.os.Build.VERSION.SDK_INT >= 30) {
                gestureReserve = wi.getInsetsIgnoringVisibility(
                        android.view.WindowInsets.Type.navigationBars()).bottom;
            }
        } catch (Throwable ignored) {
        }
        final int shellH = st.shell.getHeight();
        final int fc = gestureReserve;
        releaseXy(pager, 0, reserve, shellH, screenBottom, fc, st);
    }

    private static void releaseXy(View view, int depth, int reserve, int shellH,
                                  int screenBottom, int gestureReserve, XyState st) {
        if (view == null) return;
        ViewGroup.LayoutParams lp0 = view.getLayoutParams();
        ViewGroup.MarginLayoutParams lp = lp0 instanceof ViewGroup.MarginLayoutParams
                ? (ViewGroup.MarginLayoutParams) lp0 : null;

        // 消息页：Flutter 的页面视口整体往下拉一个底栏高度（它把占位画在 texture 里，
        // 没有 Android 底色可以摘）。
        if (depth == 1 && shellH > 0 && lp != null
                && view.getClass().getName().equals("io.flutter.embedding.android.FlutterSplashView")
                && lp.height == ViewGroup.LayoutParams.MATCH_PARENT) {
            if (lp.bottomMargin != -shellH) {
                lp.bottomMargin = -shellH;
                view.setLayoutParams(lp);
            }
        }
        // 个人中心这类：把 reserve 当下内边距留在页面根上。
        if (depth == 1 && Math.abs(view.getPaddingBottom() - reserve) <= 2) {
            ViewParent par = view.getParent();
            if (par instanceof View && ((View) par).getWidth() > 0
                    && view.getWidth() >= ((View) par).getWidth() * 0.9f) {
                view.setPadding(view.getPaddingLeft(), view.getPaddingTop(),
                        view.getPaddingRight(), 0);
            }
        }
        if (depth > 0 && lp != null && lp.height == ViewGroup.LayoutParams.MATCH_PARENT
                && Math.abs(lp.bottomMargin - reserve) <= 2) {
            ViewParent par = view.getParent();
            if (par instanceof View && ((View) par).getWidth() > 0
                    && view.getWidth() >= ((View) par).getWidth() * 0.9f) {
                lp.bottomMargin = 0;
                view.setLayoutParams(lp);
            }
        }
        // 首页：列表边界顺着系统导航栏那段再往下延（只在系统栏高度以内）。
        boolean homeBoundary = (st.homeContainerId != View.NO_ID && view.getId() == st.homeContainerId)
                || (st.homeRefreshId != View.NO_ID && view.getId() == st.homeRefreshId);
        ViewParent homeParent = view.getParent();
        boolean homeFullWidth = homeParent instanceof View
                && ((View) homeParent).getWidth() > 0
                && view.getWidth() >= ((View) homeParent).getWidth() * 0.9f;
        if (homeBoundary && homeFullWidth && lp != null && gestureReserve > 0 && view.isLaidOut()
                && lp.height == ViewGroup.LayoutParams.MATCH_PARENT) {
            int[] loc = new int[2];
            view.getLocationInWindow(loc);
            int baseBottom = loc[1] + view.getHeight() + lp.bottomMargin;
            int gap = screenBottom - baseBottom;
            if (gap >= 1 && gap <= gestureReserve && lp.bottomMargin != -gap) {
                lp.bottomMargin = -gap;
                view.setLayoutParams(lp);
            }
        }
        if (view instanceof ViewGroup && depth < 3) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                releaseXy(g.getChildAt(i), depth + 1, reserve, shellH, screenBottom, gestureReserve, st);
            }
        }
    }

    /**
     * 闲鱼的壳：从底栏往上找 `id_indicator` 或 `MainNavigateTabIndicator` 那一层，
     * 整层 alpha 归零（记原值，退出时还原）、elevation / translationZ 归零，
     * 再把几个具名的导航表面（`home_indicator_root` / `indicator_item_container` /
     * `indicator_bg` / `indicator_itmes`）的背景和前景摘掉。
     *
     * LiquidTab 的原注释：「壳上带背景图、分隔线和发布按钮，只压它的像素，图标和点击全部保留」。
     */
    private static void suppressXianyuShell(ViewGroup bar) {
        try {
            ViewGroup shell = null;
            View cur = bar;
            int guard = 0;
            while (cur != null && guard++ < 16) {
                if (cur instanceof ViewGroup) {
                    String n = nameOf(cur);
                    String cls = cur.getClass().getName();
                    if ("id_indicator".equals(n)
                            || cls.equals("com.taobao.idlefish.maincontainer.MainNavigateTabIndicator")) {
                        shell = (ViewGroup) cur;
                        break;
                    }
                }
                ViewParent up = cur.getParent();
                cur = up instanceof View ? (View) up : null;
            }
            if (shell == null) return;
            if (shell.getAlpha() != 0f) SelfMask.mask(shell);
            if (shell.getElevation() != 0f) shell.setElevation(0f);
            if (shell.getTranslationZ() != 0f) shell.setTranslationZ(0f);
            String[] ids = new String[]{"home_indicator_root", "indicator_item_container",
                    "indicator_bg", "indicator_itmes"};
            for (int i = 0; i < ids.length; i++) {
                View v = findByIdName(shell, ids[i], 0);
                if (v != null && (v.getBackground() != null || v.getForeground() != null)) {
                    SelfMask.clearBackground(v);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ ③ YouTube

    private static final class YtState {
        ViewGroup page;
        int baseMargin;
        int extension;
        long lastScan;
        final WeakHashMap<View, Integer> paddings = new WeakHashMap<View, Integer>();
    }

    private static final WeakHashMap<Activity, YtState> YT = new WeakHashMap<Activity, YtState>();

    /**
     * YouTube Shorts：Shorts 的根是 reel_watch_fragment_root，它上面还有一层
     * pane_fragment_container 把底栏高度当成 paddingBottom 留着。
     *
     * LiquidTab（YouTubeShortsLayout）两步：
     *  - 先把 pane_fragment_container 的下内边距（= 底栏高度）归零；
     *  - 再算「页面底边到内容区底边」的差，把 Shorts 根的下边距按这个差往下延（不超过内容区的四分之一），
     *    这样解码层的位置不动，只是底下那截占位被吃掉。
     */
    /**
     * YouTube —— 0.1.71（用户第 2 条）：**Shorts 页不再下沉**。
     *
     * 0.1.70 照 LiquidTab 的 YouTubeShortsLayout 把 Shorts 根的下边距往下延、
     * 把 pane_fragment_container 的 paddingBottom 归零，页面向下铺满 ——
     * 用户看到的就是「Shorts 界面整个往下沉」。现在这两条都不做：
     * Shorts 页保持原生布局一个像素不动，玻璃就浮在它上面。
     * （以前延过的先按原值还回去，避免热更新时旧值留在页面上。）
     */
    private static void youtube(Activity act, ViewGroup bar, int origBarH) {
        YtState st = YT.get(act);
        if (st == null) return;
        restoreYt(st);
    }

    private static void restoreYt(YtState st) {
        try {
            for (View v : st.paddings.keySet()) {
                Integer p = st.paddings.get(v);
                if (v != null && p != null && v.getPaddingBottom() != p) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), p);
                }
            }
            st.paddings.clear();
            View page = st.page;
            if (page != null) {
                ViewGroup.LayoutParams lp = page.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                    if (m.bottomMargin != st.baseMargin) {
                        m.bottomMargin = st.baseMargin;
                        page.setLayoutParams(m);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        st.page = null;
        st.extension = 0;
    }

    // ------------------------------------------------------------------ ⑤ 淘宝

    private static final WeakHashMap<Activity, Long> TB_LAST = new WeakHashMap<Activity, Long>();
    private static final WeakHashMap<Activity, View> TB_CART = new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, View> TB_FEED = new WeakHashMap<Activity, View>();
    private static final WeakHashMap<Activity, Long> TB_FEED_PROBE = new WeakHashMap<Activity, Long>();
    /** 购物车 Weex 视口的原始内边距（抬结算栏用）。 */
    private static final WeakHashMap<View, int[]> TB_CART_PAD = new WeakHashMap<View, int[]>();
    private static boolean TB_CART_LOGGED = false;

    /**
     * 淘宝购物车（第 4 格）：`icart_weex_root_view` 里最大的滚动容器本来只占它自己那点高度，
     * 玻璃底下就是它页面根的底色。
     *
     * 照 `taobao/TaobaoPageChrome.kt#extendTaobaoCartFeedUnderGlass`：
     * 把那个滚动容器的高度拉到「购物车根底边 − 它自己的顶边」，再把上面 8 层祖先的裁剪放开，
     * 内容就铺到玻璃下面去了 —— 底栏那一条不再占位置。
     *
     * 只在购物车这一格动，别的页签一个像素不碰（LiquidTab 的 adjustCart 也是 `selectedIndex != 3` 直接返回）。
     */
    private static void taobao(Activity act, ViewGroup bar) {
        long now = android.os.SystemClock.uptimeMillis();
        Long last = TB_LAST.get(act);
        if (last != null && now - last < 300L) return;
        TB_LAST.put(act, now);

        // 首页那条「立即领取 / 领券」横条：LiquidTab 的 adjustCoupon。所有页签都可能出现，
        // 所以放在 selectedIndex 判断之前。
        adjustTaobaoCoupon(act, bar);

        // 0.1.76（用户第 2 条）：淘宝退回到 0.1.71 —— 那一版就是「选中格 == 购物车」
        // 才动 Weex 视口的内边距。0.1.72 把这道门票去掉之后，别的页签上只要那个
        // Weex 根还在树里就会一直被补 padding，配合下面 0.1.73 那份重复实现，
        // 购物车结算栏被顶了两次。现在恢复门票，并且只由这一处写内边距。
        if (selectedIndex(bar) != 3) return;

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        View cart = TB_CART.get(act);
        if (cart == null || !cart.isAttachedToWindow() || !cart.isShown()) {
            int id;
            try {
                id = act.getResources().getIdentifier("icart_weex_root_view", "id", act.getPackageName());
            } catch (Throwable t) {
                return;
            }
            if (id == 0) return;
            View v = decor.findViewById(id);
            if (!(v instanceof ViewGroup)) return;
            cart = v;
            TB_CART.put(act, cart);
        }
        int cartW = cart.getWidth();
        int cartH = cart.getHeight();
        if (cartW <= 0 || cartH <= 0) return;

        // 0.1.71（用户第 6 条后半）：把购物车底部那条「结算」抬到 Dock 上方。
        //
        // 照 LiquidTab `TaobaoPageChrome.adjustCart`：购物车是整屏的 Weex 场景，
        // 结算栏钉在 Weex 视口底边 —— 平移 Android 子 View 对它无效（它自己画）。
        // 唯一有效的做法是给 Weex 视口本身留出「玻璃 + 安全间距」那么高的下内边距，
        // Weex 就会把原生结算栏摆在玻璃正上方。原值记下来，切走那一格就还回去。
        try {
            int[] barLoc0 = new int[2];
            bar.getLocationInWindow(barLoc0);
            int barTop0 = barLoc0[1];
            float d0 = act.getResources().getDisplayMetrics().density;
            if (barTop0 > 0) {
                int[] cl = new int[2];
                cart.getLocationInWindow(cl);
                int cartBottom0 = cl[1] + cartH;
                int[] base = TB_CART_PAD.get(cart);
                if (base == null) {
                    base = new int[]{cart.getPaddingLeft(), cart.getPaddingTop(),
                            cart.getPaddingRight(), cart.getPaddingBottom()};
                    TB_CART_PAD.put(cart, base);
                }
                int want = cartBottom0 - (barTop0 - (int) (4f * d0));
                int max = (int) (cartH * 0.45f);
                if (want < base[3]) want = base[3];
                if (want > max) want = max;
                if (cart.getPaddingBottom() != want) {
                    cart.setPadding(base[0], base[1], base[2], want);
                    cart.requestLayout();
                    if (!TB_CART_LOGGED) {
                        TB_CART_LOGGED = true;
                        Glass.log("Dock:淘宝购物车结算栏已抬到玻璃上方（Weex 内边距 " + want
                                + "px，玻璃上沿 " + barTop0 + "）");
                    }
                }
                if (cart instanceof ViewGroup) {
                    ViewGroup cg = (ViewGroup) cart;
                    if (cg.getClipToPadding()) cg.setClipToPadding(false);
                }
            }
        } catch (Throwable ignored) {
        }

        View feed = TB_FEED.get(act);
        if (feed == null || !feed.isAttachedToWindow() || !feed.isShown()) {
            Long probe = TB_FEED_PROBE.get(act);
            if (probe != null && now - probe < 500L) return;
            TB_FEED_PROBE.put(act, now);
            feed = biggestScroller((ViewGroup) cart, cartW);
            if (feed == null || feed.getHeight() < cartH * 0.3f) return;
            TB_FEED.put(act, feed);
        }

        int[] cartLoc = new int[2];
        int[] feedLoc = new int[2];
        cart.getLocationInWindow(cartLoc);
        feed.getLocationInWindow(feedLoc);
        int desired = (cartLoc[1] + cartH) - feedLoc[1];
        if (desired <= feed.getHeight()) return;
        try {
            ViewGroup.LayoutParams lp = feed.getLayoutParams();
            if (lp != null && lp.height != desired) {
                lp.height = desired;
                feed.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
        // 上面 8 层祖先放开裁剪，多出来的那一段才画得出来。
        ViewParent up = feed.getParent();
        int hops = 0;
        while (up instanceof ViewGroup && hops++ < 8) {
            ViewGroup g = (ViewGroup) up;
            try {
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
            } catch (Throwable ignored) {
            }
            up = g.getParent();
        }
    }

    private static View biggestScroller(ViewGroup root, int rootW) {
        View best = null;
        int bestH = 0;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 800) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == root || !v.isShown()) continue;
            String cls = v.getClass().getName().toLowerCase(java.util.Locale.US);
            boolean scrollable = cls.contains("scroll") || cls.contains("recycler");
            if (scrollable && v.getWidth() >= rootW * 0.85f && v.getHeight() > bestH) {
                best = v;
                bestH = v.getHeight();
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return best;
    }

    // 淘宝首页那条领券横条：{原 translationY}（LiquidTab 的 taobaoCouponBaseTranslations）。
    private static final WeakHashMap<View, Float> TB_COUPON_BASE = new WeakHashMap<View, Float>();
    private static final WeakHashMap<Activity, WeakReference<View>> TB_COUPON =
            new WeakHashMap<Activity, WeakReference<View>>();
    private static final WeakHashMap<Activity, Long> TB_COUPON_PROBE = new WeakHashMap<Activity, Long>();

    /**
     * 淘宝首页底部那条领券横条（LiquidTab `TaobaoPageChrome.adjustCoupon`）。
     *
     * 那条横条的原生位置正好压在底栏上，玻璃出来以后它要么被盖住、要么把玻璃顶上去。
     * LiquidTab 的做法是**只挪它**（translationY），底边停在玻璃上沿往上 4dp，并且
     * 放开上面 6 层祖先的裁剪 —— 布局结构一个像素不动，所以来回切页不会跳。
     *
     * 认法：优先稳定 id `homepage_pop_view`（淘宝把它当整块运营模块的容器）；
     * 认不到就按几何兜底：整宽（≥92%）、高 28~100dp、底边贴着原生底栏顶边的那一层。
     */
    private static void adjustTaobaoCoupon(Activity act, ViewGroup bar) {
        if (!bar.isAttachedToWindow()) return;
        long now = android.os.SystemClock.uptimeMillis();

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;

        View strip = null;
        WeakReference<View> ref = TB_COUPON.get(act);
        if (ref != null) {
            View v = ref.get();
            if (v != null && v.isAttachedToWindow() && v.isShown()) strip = v;
        }
        if (strip == null) {
            int id = 0;
            try {
                id = act.getResources().getIdentifier("homepage_pop_view", "id", act.getPackageName());
            } catch (Throwable ignored) {
            }
            if (id != 0) {
                View v = root.findViewById(id);
                if (v != null && v.isAttachedToWindow() && v.isShown()) {
                    strip = v;
                    TB_COUPON.put(act, new WeakReference<View>(v));
                }
            }
        }
        if (strip == null) {
            Long probe = TB_COUPON_PROBE.get(act);
            if (probe != null && now - probe < 500L) return;
            TB_COUPON_PROBE.put(act, now);
            strip = findTaobaoCouponByGeometry(root, bar);
            if (strip == null) return;
            TB_COUPON.put(act, new WeakReference<View>(strip));
        }
        if (strip == null || !strip.isAttachedToWindow()) return;

        float d = act.getResources().getDisplayMetrics().density;
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barTop = barLoc[1];
        if (barTop <= 0) return;
        int desiredBottom = barTop - (int) (4f * d);

        Float base = TB_COUPON_BASE.get(strip);
        if (base == null) {
            base = strip.getTranslationY();
            TB_COUPON_BASE.put(strip, base);
        }
        int[] loc = new int[2];
        strip.getLocationInWindow(loc);
        float applied = strip.getTranslationY() - base;
        int originalBottom = (int) (loc[1] + strip.getHeight() - applied);
        float wanted = base + (desiredBottom - originalBottom);
        if (Math.abs(strip.getTranslationY() - wanted) > 0.5f) {
            strip.setTranslationY(wanted);
        }
        // 位移以后要能画到底栏那一条里，上面 6 层祖先放开裁剪。
        ViewParent up = strip.getParent();
        int hops = 0;
        while (up instanceof ViewGroup && hops++ < 6) {
            ViewGroup g = (ViewGroup) up;
            try {
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
            } catch (Throwable ignored) {
            }
            up = g.getParent();
        }
    }

    private static View findTaobaoCouponByGeometry(ViewGroup root, ViewGroup bar) {
        float d = root.getResources().getDisplayMetrics().density;
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barTop = barLoc[1];
        int minH = (int) (28f * d);
        int maxH = (int) (100f * d);
        View best = null;
        int bestScore = Integer.MAX_VALUE;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 1500) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == root || v == bar) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!v.isShown()) continue;
            if (v.getWidth() < root.getWidth() * 0.92f) continue;
            if (v.getHeight() < minH || v.getHeight() > maxH) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int top = loc[1];
            int bottom = top + v.getHeight();
            if (top >= barTop) continue;
            if (bottom < barTop - (int) (8f * d) || bottom > barTop + (int) (14f * d)) continue;
            int score = Math.abs(bottom - barTop) + (v instanceof ViewGroup ? 0 : 20);
            if (score < bestScore) {
                bestScore = score;
                best = v;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ ⑥ 番茄小说

    private static final class FqState {
        View page;
        int originalHeight;
        int originalBottomMargin;
        /** 页根原来的下内边距（Compose 页面常把 insets 落在这里）。 */
        int originalPaddingBottom = -1;
        boolean expanded;
        long lastPass;
    }

    private static final WeakHashMap<Activity, FqState> FQ = new WeakHashMap<Activity, FqState>();

    /**
     * 番茄小说「我的」那一页：底栏高度被它当成页面根的下边距 / 下内边距留着，
     * 底下那一截就是它自己的底色（用户报的「书城和赚钱去掉了，消息 / 我的没有」）。
     *
     * 做法跟闲鱼的 `XianyuPageChrome` 同一个思路：把**页面根**的高度还给屏底，
     * 底下的内容自己就盖上来了 —— 不清背景、不压 alpha，所以不会出现整页变透明。
     *
     * 只处理「我的」这一格（索引 3）；切到别的页签立刻还原。
     */
    private static void fanqie(Activity act, ViewGroup bar) {
        long now = android.os.SystemClock.uptimeMillis();
        FqState st = FQ.get(act);
        if (st == null) {
            st = new FqState();
            FQ.put(act, st);
        }
        // 0.1.71（用户第 8 条「番茄还是卡顿」）：这一趟要遍历整棵树，400ms 一轮太重。
        // 页根找到之后本来就很便宜，只有「还没找到」那几轮贵 —— 现在 800ms 一轮，
        // 节点上限 900 → 600。
        if (now - st.lastPass < 800L) return;
        st.lastPass = now;

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;

        // 0.1.72（用户第 2 条：「书架和我的底色还是没有去除」）：
        //
        // 这里不再拿「选中格 == 3 / 4」当门票。番茄的页面是 Compose 画的
        // （日志里那几棵 `SafeComposeHost / AndroidComposeView`），底栏的自绘选中态
        // 经常读不到（sel = -1、文字也读空），于是书架 / 我的两页一次都没扩过。
        //
        // 现在的判据只看几何：页根底边落在底栏上沿附近、且没到屏底 → 补到屏底。
        // 书城那几页本来就铺满（desired <= 当前高度），不会被改。
        int sel = selectedIndex(bar);
        String selText = selectedLabelText(bar);
        if (st.page != null && !st.page.isAttachedToWindow()) {
            st.page = null;
            st.expanded = false;
        }
        if (st.page == null) {
            float d = act.getResources().getDisplayMetrics().density;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barTop = barLoc[1];
            if (barTop <= 0) return;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            View best = null;
            int bestArea = 0;
            ArrayList<View> stack = new ArrayList<View>();
            stack.add(root);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 600) {
                View v = stack.remove(stack.size() - 1);
                if (v == null || v == root || v == bar) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                if (!v.isShown() || v.getWidth() < rootW * 0.9f) continue;
                if (v.getHeight() < rootH * 0.4f) continue;
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                // 底边落在「底栏上沿」附近（±24dp / 一个底栏高）才认，避免抓到大卡片。
                if (bottom < barTop - (int) (24f * d) || bottom > barTop + bar.getHeight()) continue;
                int area = v.getWidth() * v.getHeight();
                if (area > bestArea) {
                    bestArea = area;
                    best = v;
                }
            }
            if (best == null) return;
            st.page = best;
            try {
                ViewGroup.LayoutParams lp = best.getLayoutParams();
                if (lp != null && lp.height > 0) st.originalHeight = lp.height;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    st.originalBottomMargin = ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
                }
            } catch (Throwable ignored) {
            }
        }

        View page = st.page;
        if (page == null) return;
        if (!st.expanded) {
            try {
                int[] loc = new int[2];
                page.getLocationInWindow(loc);
                int desired = root.getHeight() - loc[1];
                ViewGroup.LayoutParams lp = page.getLayoutParams();
                if (lp != null && desired > page.getHeight()) {
                    lp.height = desired;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    page.setLayoutParams(lp);
                    // 0.1.72：番茄的页面是 Compose 画的，光把高度补到屏底还不够 ——
                    // 页根自己的 paddingBottom 常常就是「导航栏 / 底栏高度」那一截，
                    // 内容按 padding 缩在里面，底下照样是一条底色。这里一起归零。
                    if (st.originalPaddingBottom < 0) {
                        st.originalPaddingBottom = page.getPaddingBottom();
                        if (st.originalPaddingBottom > 0) {
                            page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                                    page.getPaddingRight(), 0);
                        }
                    }
                    page.requestLayout();
                    st.expanded = true;
                }
            } catch (Throwable ignored) {
            }
            // 上面几层放开裁剪，多出来的那一段才画得出来。
            ViewParent up = page.getParent();
            int hops = 0;
            while (up instanceof ViewGroup && hops++ < 4) {
                ViewGroup g = (ViewGroup) up;
                try {
                    if (g.getClipChildren()) g.setClipChildren(false);
                    if (g.getClipToPadding()) g.setClipToPadding(false);
                } catch (Throwable ignored) {
                }
                up = g.getParent();
            }
        }
    }

    private static void restoreFq(FqState st) {
        if (st == null || !st.expanded || st.page == null) return;
        try {
            ViewGroup.LayoutParams lp = st.page.getLayoutParams();
            if (lp != null) {
                if (st.originalHeight > 0) lp.height = st.originalHeight;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = st.originalBottomMargin;
                }
                if (st.originalPaddingBottom > 0) {
                    st.page.setPadding(st.page.getPaddingLeft(), st.page.getPaddingTop(),
                            st.page.getPaddingRight(), st.originalPaddingBottom);
                }
                st.originalPaddingBottom = -1;
                st.page.setLayoutParams(lp);
                st.page.requestLayout();
            }
        } catch (Throwable ignored) {
        }
        st.expanded = false;
        st.page = null;
    }

    // ------------------------------------------------------------------ 公共小工具

    /** 底栏里当前选中的那一格（原生底栏都有 isSelected，按水平中心排序就是页签顺序）。 */
    private static int selectedIndex(View bar) {
        try {
            final ArrayList<View> hits = new ArrayList<View>();
            collectSelected(bar, hits, 0);
            if (hits.isEmpty()) return -1;
            final ArrayList<int[]> centers = new ArrayList<int[]>();
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                centers.add(new int[]{loc[0] + v.getWidth() / 2, i});
            }
            java.util.Collections.sort(centers, new java.util.Comparator<int[]>() {
                @Override
                public int compare(int[] a, int[] b) {
                    return a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0);
                }
            });
            for (int i = 0; i < centers.size(); i++) {
                if (centers.get(i)[1] == 0) return i;
            }
            return centers.size() == 1 ? 0 : -1;
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /**
     * 底栏里当前选中那一格的文字（读不到就返回 null）。
     *
     * 拼多多 / 番茄这类自绘底栏的选中标记经常读不到，但文字几乎总在 ——
     * 「聊天 / 个人中心 / 领券」这些页签按文字认最稳。
     */
    private static String selectedLabelText(View bar) {
        try {
            final ArrayList<View> hits = new ArrayList<View>();
            collectSelected(bar, hits, 0);
            if (hits.isEmpty()) return null;
            final ArrayList<int[]> centers = new ArrayList<int[]>();
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                centers.add(new int[]{loc[0] + v.getWidth() / 2, i});
            }
            java.util.Collections.sort(centers, new java.util.Comparator<int[]>() {
                @Override
                public int compare(int[] a, int[] b) {
                    return a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0);
                }
            });
            String text = textOf(hits.get(centers.get(0)[1]));
            if (text != null && text.length() > 0) return text;
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------- ⑦ 小红书 / 贴吧 / 阿里云盘 / 电信 / 联通

    /**
     * 这一批的移植来源（0.1.75）：
     *
     * <pre>
     *   小红书   —— xhs/XhsAdapter.kt#prepareContentForInstall
     *               把 android.R.id.content 的**导航栏 inset 归零**，宿主自己的内容
     *               就会铺到导航栏下面（页面结构一个 View 都不用动）。
     *   百度贴吧 —— tieba/TiebaNativeChrome.kt#removeTiebaNativeTabInset
     *               沿底栏的祖先链把「比屏底短一截」的容器拉满（paddingBottom=0 /
     *               bottomMargin=0 / height=MATCH_PARENT），并且**只在几何签名变化时做一次**。
     *   阿里云盘 / 中国电信 / 中国联通
     *               LiquidTab 没有这三家，但它们和贴吧是同一种结构（底栏在竖排容器里、
     *               窗口链短一截），走上面同一条通用路径。
     * </pre>
     *
     * 为什么前面十几版一直"搬不干净"：这一层以前只有拼多多 / 闲鱼 / YouTube / 抖音 /
     * 淘宝 / 番茄六家，用户点名的九家里有五家根本没进这里 —— 它们走的是旧的几何清扫，
     * 所以别人那边去掉了、我们这边去不掉。
     */
    private static final class GenericState {
        long sig = Long.MIN_VALUE;
        boolean insetsHooked;
        int passes;
        long lastLogAt;
    }

    private static final WeakHashMap<Activity, GenericState> GENERIC =
            new WeakHashMap<Activity, GenericState>();

    /**
     * 走「通用移植路径」的三家：阿里云盘 / 中国电信 / 中国联通（同构）。
     *
     * 0.1.76（用户第 1、4 条）：小红书 / 百度贴吧退出这一层 —— 用户要求这两家回到
     * 0.1.70 的行为。0.1.75 把它们加进来之后，inset 归零 + 窗口链拉伸把 Dock 一路
     * 拽到了手势条上，正是那一版之后才有的毛病。
     */
    private static boolean isGenericHost(String pkg) {
        return Hosts.ALIYUN.equals(pkg) || Hosts.TELECOM.equals(pkg)
                || Hosts.UNICOM.equals(pkg);
    }

    static void genericHost(Activity act, ViewGroup bar) {
        if (act == null || bar == null) return;
        GenericState st = GENERIC.get(act);
        if (st == null) {
            st = new GenericState();
            GENERIC.put(act, st);
        }
        // inset 归零是照小红书那份实现搬的，只在有参照的两家开：
        // 换监听器会顶掉宿主自己的 OnApplyWindowInsetsListener，没有参照的三家不能盲上。
        String pkg = "";
        try {
            pkg = act.getPackageName();
        } catch (Throwable ignored) {
        }
        // 0.1.76：小红书 / 贴吧已退出这一层，这里只剩三家同构的宿主走窗口链拉伸。
        stretchChain(act, bar, st);
    }

    /**
     * 把 content 的「导航栏」下内边距归零（小红书那条）。
     *
     * 宿主算内容高度时会减掉导航栏那一条，于是屏幕最下面永远留着一条谁也画不到的带 ——
     * 玻璃透过去就是那条死色。归零之后宿主自己会把内容铺下去，不改任何页面 View。
     *
     * 只动 navigationBars 这一种 inset：状态栏 / 刘海 / 输入法一个字节都不碰
     * （LiquidTab 的注释专门强调过这一点）。
     */
    private static void zeroNavInsets(Activity act, GenericState st) {
        if (st.insetsHooked) return;
        View content = null;
        try {
            content = act.findViewById(android.R.id.content);
        } catch (Throwable ignored) {
        }
        if (content == null) return;
        try {
            content.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(View v,
                                                                     android.view.WindowInsets insets) {
                    try {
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
        } catch (Throwable ignored) {
        }
    }

    /**
     * 沿底栏的祖先链把窗口拉到屏底（贴吧那条）。
     *
     * 关键在「只在几何签名变化时做一次」—— LiquidTab 的注释写得很清楚：
     * 宿主滚动 / 切主题时会重新写一遍底栏布局，如果我们每帧都在改 margin/height，
     * 就等于一直喂它重排，玻璃会上下跳、页面会闪。这里同一个尺寸只做一次结构改动。
     */
    private static void stretchChain(Activity act, ViewGroup bar, GenericState st) {
        View rootView = bar.getRootView();
        if (!(rootView instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) rootView;
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw <= 0 || rh <= 0) return;
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        long sig = (((long) rw * 31L + rh) * 31L + bar.getWidth()) * 31L
                + bar.getHeight() * 7L + loc[1];
        if (sig == st.sig) return;
        st.sig = sig;
        st.passes++;
        boolean dirty = false;
        // ① 祖先链：比屏底短一截又高过整屏大半的，就是「留了导航栏占位」的那几层。
        ViewParent p = bar.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != root && hops++ < 6) {
            ViewGroup a = (ViewGroup) p;
            int hgt = a.getHeight();
            if (hgt > rh * 0.35f && hgt < rh - 20) {
                try {
                    if (a.getPaddingBottom() > 40) {
                        a.setPadding(a.getPaddingLeft(), a.getPaddingTop(), a.getPaddingRight(), 0);
                        dirty = true;
                    }
                    ViewGroup.LayoutParams lp = a.getLayoutParams();
                    if (lp != null) {
                        boolean change = false;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                            if (mlp.bottomMargin != 0) {
                                mlp.bottomMargin = 0;
                                change = true;
                            }
                        }
                        if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            change = true;
                        }
                        if (change) {
                            a.setLayoutParams(lp);
                            dirty = true;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            p = a.getParent();
        }
        if (root.getPaddingBottom() > 40) {
            root.setPadding(root.getPaddingLeft(), root.getPaddingTop(),
                    root.getPaddingRight(), 0);
            dirty = true;
        }
        // ② 底栏上面那个内容容器：高度补到屏底。
        //    只动它（它下面没有兄弟），所以顶部的搜索框 / 标题栏不会被挤走 ——
        //    上一版阿里云盘日志里那句「铺底会把顶部控件挤走，已还原高度」就是全树乱拉长造成的。
        View scope = prevSibling(bar);
        if (scope != null && scope.getLayoutParams() != null) {
            try {
                int[] sl = new int[2];
                scope.getLocationInWindow(sl);
                int bottom = sl[1] + scope.getHeight();
                if (bottom > 0 && bottom < rh - 8) {
                    ViewGroup.LayoutParams lp = scope.getLayoutParams();
                    int want = rh - Math.max(0, sl[1]);
                    int cur = lp.height;
                    boolean growable = cur == ViewGroup.LayoutParams.MATCH_PARENT
                            || cur == ViewGroup.LayoutParams.WRAP_CONTENT
                            || (cur > 0 && cur < want);
                    if (growable && want > 0) {
                        lp.height = Math.max(cur, want);
                        scope.setLayoutParams(lp);
                        dirty = true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (dirty && System.currentTimeMillis() - st.lastLogAt > 3000L) {
            st.lastLogAt = System.currentTimeMillis();
            Glass.log("Dock:窗口链拉到屏底（第 " + st.passes + " 次，"
                    + act.getPackageName() + "）");
        }
    }

    /** 底栏上面那个兄弟（内容那一支）。 */
    private static View prevSibling(View v) {
        try {
            ViewParent p = v == null ? null : v.getParent();
            if (!(p instanceof ViewGroup)) return null;
            ViewGroup g = (ViewGroup) p;
            int idx = g.indexOfChild(v);
            for (int i = idx - 1; i >= 0; i--) {
                View c = g.getChildAt(i);
                if (c != null && c.getVisibility() != View.GONE && c.getWidth() > 0) return c;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 这一格里的文字（优先 TextView，其次 contentDescription）。 */    private static String textOf(View v) {
        if (v == null) return null;
        try {
            if (v instanceof android.widget.TextView) {
                CharSequence cs = ((android.widget.TextView) v).getText();
                if (cs != null && cs.length() > 0) return cs.toString();
            }
            CharSequence cd = v.getContentDescription();
            if (cd != null && cd.length() > 0) return cd.toString();
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    String t = textOf(g.getChildAt(i));
                    if (t != null && t.length() > 0) return t;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void collectSelected(View v, ArrayList<View> out, int depth) {
        if (v == null || depth > 4) return;
        if (v.isSelected() && v.getWidth() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectSelected(g.getChildAt(i), out, depth + 1);
        }
    }

    private static View findByIdName(ViewGroup parent, String idName, int depth) {
        if (parent == null || depth > 12) return null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null) continue;
            if (nameOf(c).equals(idName)) return c;
            if (c instanceof ViewGroup) {
                View hit = findByIdName((ViewGroup) c, idName, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static View findByName(ViewGroup parent, String name, int depth) {
        if (parent == null || depth > 12) return null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null) continue;
            if (nameOf(c).equals(name)) return c;
            if (c instanceof ViewGroup) {
                View hit = findByName((ViewGroup) c, name, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static View findByNameInAncestors(View start, String name) {
        View cur = start;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            if (nameOf(cur).equals(name)) return cur;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return null;
    }

    private static ArrayList<View> ancestorsOf(View start, View stopAt) {
        ArrayList<View> out = new ArrayList<View>();
        View cur = start;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            out.add(cur);
            if (cur == stopAt) break;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return out;
    }

    /** 资源名（没有 id 或取不到就返回空串）。 */
    private static String nameOf(View v) {
        try {
            if (v == null || v.getId() == View.NO_ID) return "";
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable t) {
            return "";
        }
    }
}
