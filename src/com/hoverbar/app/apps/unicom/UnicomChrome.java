package com.hoverbar.app.apps.unicom;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;

import com.hoverbar.app.Glass;

import java.util.WeakHashMap;

/**
 * 中国联通的页面规则（0.2.7；底色修复见下）。
 *
 * 「底色偶尔能去除、立马又恢复」的三条机制与对策：
 * ① 铺底的顶部锚点校验被首页轮播/公告的常态位移误触发，每轮还原刚补好的高度、
 *    三振后 15 秒不再补 —— 适配器打开 growAnchorExempt 豁免校验；
 * ② 宿主切 tab / 刷数据时重设内容容器 LayoutParams，平台补写节拍 800ms 跟不上 ——
 *    这里给内容根挂 OnLayoutChangeListener，布局一变就在同一帧把高度/边距/内边距写回去；
 * ③ 窗口链拉伸仍走 UnicomWindowChain（已验证路径，不动）。
 *
 * 0.2.24 真机反馈「联通底色没去除」（电信同代码已去除）—— 官方包
 * （unicom-13.3.apk）res/layout/main_layout.xml 结构与电信不同，这才是漏检点：
 * <pre>
 *   CustomLinearLayout（竖排，match_parent）
 *    └ MyFragmentTabHost（background=@color/theme_color 纯白，height=0dp + weight=1）
 *       └ RelativeLayout（match_parent）
 *          ├ LinearLayout（竖排，match_parent）          ← 内容列
 *          │   ├ FrameLayout @android:id/tabcontent（0dp）
 *          │   ├ FrameLayout @id/recl_KingKong（height=0dp + weight=1）← 内容根
 *          │   ├ TabWidget（gone）
 *          │   └ View（整宽，height=50dp = @dimen/main_tab_height，无背景）← 纯占位条
 *          └ MainTabView（height=60dp，alignParentBottom，浮在内容之上）← 底栏
 * </pre>
 * 内容根底边停在屏底上方 50dp，占位条那一带透出 TabHost 的纯白底 —— 就是那条底色。
 * 旧 expand() 给内容根写显式高度（屏高 - top），但它在竖排 LinearLayout 里
 * weight=1：LinearLayout 量测时把超出量（显式高度 + 占位条 50dp - 父高）按权重
 * 从它身上扣回去，补多少扣多少，底边纹丝不动；它里面的 fragment 根倒是被补高了，
 * 却被内容根的 clipChildren 裁在 50dp 之上。平台 growContentToBottom 写的是
 * 同一种显式高度，同样被权重吃掉。所以判据其实命中了（候选/已扩都会有数），
 * 只是写下去的高度不生效 —— 电信内容根不在权重列里，同代码才有效。
 *
 * 对策（只动联通这一家）：候选若是「竖排 LinearLayout 里的 weight&gt;0 子项」，
 * 不写显式高度，改收起它下方那条纯占位条（plain View、整宽、无背景、高度不超过
 * 底栏高 + 容差，且中间没有别的可见内容兄弟），权重自己就会把内容根铺到屏底；
 * 宿主把占位条刷回来，下一轮（400ms 节拍 / 布局监听）再收。顺带给 paddingBottom
 * 归零加守卫：容器里有锚底子项（alignParentBottom / gravity=bottom / 约束布局）
 * 时不归零，避免电信出现过的「元素消失」（锚底子项被 padding 变化顶出可视区）；
 * 滚动容器照常归零，列表才能画到底栏下面。
 */
public final class UnicomChrome {

    private UnicomChrome() {}

    private static final class State {
        final WeakHashMap<View, int[]> saved = new WeakHashMap<View, int[]>();
        boolean listening;
        boolean preDrawHooked;
        int preDrawCancels;
        long navSig = Long.MIN_VALUE;
        /** 收起过的占位条（绘制前查漂移用）。 */
        final WeakHashMap<View, Boolean> spacers = new WeakHashMap<View, Boolean>();
        long lastPass;
        boolean logged;
        boolean spacerLogged;
        long diagSig = Long.MIN_VALUE;
        long lastDiagLogAt;
        int origBarH;
        /** 已抬悬浮按钮 → 抬升量（translationY = -量）。 */
        final WeakHashMap<View, Float> fabLifted = new WeakHashMap<View, Float>();
        boolean fabHooked;
        long lastFabScan;
        long fabDiagSig = Long.MIN_VALUE;
    }

    private static final WeakHashMap<Activity, State> STATES = new WeakHashMap<Activity, State>();

    // diag 下标：0 候选 1 最近底边差 2 扫描节点 3 权重候选 4 本轮收起占位条
    //            5 宽够但未显示 6 宽够但高不足 7 宽高够但底边不在容差 8 padding 守卫跳过
    private static final int DIAG_N = 9;

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        UnicomWindowChain.apply(act, bar);
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        if (origBarH > 0) st.origBarH = origBarH;
        // 右下悬浮按钮（回顶部）抬高不走下面 400ms 内容根节拍：
        // 按钮滚动出现时要同帧在位，扫描自带 120ms 节流 + 布局监听。
        try {
            hookFab(act, bar, st);
            scanFabs(act, bar, st);
        } catch (Throwable ignored) {
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastPass < 400L) return; // 铺底节流恢复400ms（审计恢复）
        st.lastPass = now;
        try {
            hookLayoutListener(act, bar, st);
            hookPreDraw(act, bar, st);
            logNavState(act, st);
            int[] diag = new int[DIAG_N];
            int fixed = fixContentRoots(act, bar, origBarH, st, diag);
            // 签名不含扫描节点数（随列表回收抖动）；日志节流 5s，免得滚动时刷屏。
            long sig = fixed;
            for (int i = 0; i < DIAG_N; i++) if (i != 2) sig = sig * 131L + diag[i];
            if (sig != st.diagSig && now - st.lastDiagLogAt >= 5000L) {
                st.diagSig = sig;
                st.lastDiagLogAt = now;
                Glass.log("Dock:联通诊断 内容根候选=" + diag[0] + " 已扩=" + fixed
                        + " 最近底边差=" + diag[1] + "px 扫描节点=" + diag[2]
                        + " 权重候选=" + diag[3] + " 收占位条=" + diag[4]
                        + " 未命中[未显示=" + diag[5] + " 高不足=" + diag[6]
                        + " 底边不在容差=" + diag[7] + " padding守卫=" + diag[8] + "]");
            }
            if (fixed > 0 && !st.logged) {
                st.logged = true;
                Glass.log("Dock:联通内容铺到屏底并挂布局守卫（" + fixed + " 处）");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 内容根布局一变就同步重施（同一帧），把「恢复窗口」从 800ms 压到零。 */
    private static void hookLayoutListener(final Activity act, final ViewGroup bar, final State st) {
        if (st.listening) return;
        View content = act.findViewById(android.R.id.content);
        if (content == null) return;
        st.listening = true;
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int orr, int ob) {
                try {
                    fixContentRoots(act, bar, st.origBarH, st, new int[DIAG_N]);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /**
     * 绘制前占位条防闪（用户：系统导航栏那里每次闪一下再消失）。
     *
     * 宿主切 tab / 刷数据把 50dp 占位条刷回原高时，布局监听在 layout 阶段改回、
     * requestLayout 排到下一帧 —— 中间画出来的那一帧，导航栏那一带就是 TabHost
     * 的纯白底，下一帧内容铺满又消失。挂 preDraw：这一帧还没画，占位条漂移就
     * 当场收回并取消这一帧绘制（return false），重排后的下一帧直接是铺满的样子。
     * 连续取消封顶 2 帧，宿主若每帧都刷回也不至于冻屏，退回旧节拍纠正。
     */
    private static void hookPreDraw(final Activity act, final ViewGroup bar, final State st) {
        if (st.preDrawHooked) return;
        final View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        st.preDrawHooked = true;
        decor.getViewTreeObserver().addOnPreDrawListener(
                new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        try {
                            boolean drift = false;
                            for (View sp : st.spacers.keySet()) {
                                if (sp != null && sp.isAttachedToWindow()
                                        && sp.getVisibility() != View.GONE
                                        && sp.getHeight() > 0) {
                                    drift = true;
                                    break;
                                }
                            }
                            if (!drift) {
                                st.preDrawCancels = 0;
                                return true;
                            }
                            fixContentRoots(act, bar, st.origBarH, st, new int[DIAG_N]);
                            if (st.preDrawCancels >= 2) return true;
                            st.preDrawCancels++;
                            Glass.log("Dock:联通占位条绘制前收回并取消闪帧（第"
                                    + st.preDrawCancels + "帧）");
                            return false;
                        } catch (Throwable ignored) {
                            return true;
                        }
                    }
                });
    }

    /**
     * 导航栏状态变化诊断：颜色 / systemUiVisibility / 窗口 flags 任一变化打一行。
     * 闪的那一帧到底是宿主写回颜色、清 LAYOUT_HIDE_NAVIGATION、还是我们
     * 还原窗口 flags，下轮日志按时间对证，不再猜。只在 apply 节拍（400ms）读，
     * 稳态零日志。
     */
    private static void logNavState(Activity act, State st) {
        try {
            android.view.Window w = act.getWindow();
            if (w == null) return;
            int color = w.getNavigationBarColor();
            int sysUi = w.getDecorView().getSystemUiVisibility();
            int winFlags = w.getAttributes().flags;
            long sig = ((long) color << 32) ^ ((long) sysUi << 8) ^ winFlags;
            if (sig == st.navSig) return;
            boolean first = st.navSig == Long.MIN_VALUE;
            st.navSig = sig;
            if (!first) {
                Glass.log("Dock:联通导航栏状态变 色=#" + Integer.toHexString(color)
                        + " sysUi=0x" + Integer.toHexString(sysUi)
                        + " winFlags=0x" + Integer.toHexString(winFlags));
            }
        } catch (Throwable ignored) {
        }
    }

    /** 找底边停在底栏上沿附近的整宽内容根，补高到屏底 + 边距/内边距归零。幂等、只写漂移值。 */
    private static int fixContentRoots(Activity act, ViewGroup bar, int origBarH, State st, int[] diag) {
        View rootV = bar.getRootView();
        if (!(rootV instanceof ViewGroup)) return 0;
        ViewGroup root = (ViewGroup) rootV;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return 0;
        int[] bloc = new int[2];
        bar.getLocationInWindow(bloc);
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        if (bloc[1] <= 0 || barH <= 0) return 0;
        // 底栏压成 0 高时 bloc 是底边：按「底边 − 原栏高」还原上沿。
        int barTop = bloc[1] + bar.getHeight() - barH;
        float d = act.getResources().getDisplayMetrics().density;
        int tol = (int) (32f * d);
        int fixed = 0;
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int nearest = Integer.MAX_VALUE;
        while (!stack.isEmpty() && visited++ < 5000) {
            View v = stack.poll();
            diag[2]++;
            if (v == null) continue;
            // 0.2.10 修根跳过 bug：旧版先判 v==root 就 continue，root 的子节点
            // 永远没入栈，整趟扫描只看了 root 一个节点（番茄/联通/电信诊断全零、
            // 修复从没触发的真因）。先把子节点入栈，再跳过 root/bar 本身。
            if (v != bar && v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (v == root || v == bar) continue;
            if (v.getWidth() < rootW * 0.8f) continue;
            // 未命中只数「像内容根」的：整宽且够高，免得列表子项把分布冲烂。
            if (!v.isShown()) { if (v.getHeight() >= rootH * 0.25f) diag[5]++; continue; }
            if (v.getHeight() < rootH * 0.25f) {
                if (v.getHeight() >= rootH * 0.12f) diag[6]++;
                continue;
            }
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            int delta = Math.abs(bottom - barTop);
            if (delta < nearest) nearest = delta;
            boolean nearBar = bottom >= barTop - tol && bottom <= barTop + barH + tol;
            boolean drifted = st.saved.containsKey(v) && bottom < rootH - tol;
            if (!nearBar && !drifted) { diag[7]++; continue; }
            diag[0]++;
            if (isWeightChild(v)) diag[3]++;
            if (expand(v, rootH, barH, tol, st, diag)) fixed++;
        }
        diag[1] = nearest == Integer.MAX_VALUE ? -1 : nearest;
        return fixed;
    }

    /** 竖排 LinearLayout 里的 weight&gt;0 子项：写显式高度会被权重分配吃掉（见类注释）。 */
    private static boolean isWeightChild(View v) {
        try {
            if (!(v.getParent() instanceof LinearLayout)) return false;
            if (((LinearLayout) v.getParent()).getOrientation() != LinearLayout.VERTICAL) return false;
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            return lp instanceof LinearLayout.LayoutParams
                    && ((LinearLayout.LayoutParams) lp).weight > 0f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean expand(View page, int rootH, int barH, int tol, State st, int[] diag) {
        boolean changed = false;
        try {
            int[] sv = st.saved.get(page);
            ViewGroup.LayoutParams lp = page.getLayoutParams();
            if (lp == null) return false;
            if (sv == null) {
                sv = new int[]{lp.height,
                        lp instanceof ViewGroup.MarginLayoutParams
                                ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0,
                        page.getPaddingBottom()};
                st.saved.put(page, sv);
            }
            if (isWeightChild(page)) {
                // 权重子项不写显式高度（补多少被扣多少）；收起下方纯占位条，
                // 让权重把腾出的高度分给它，内容根自然铺到父容器底。
                if (collapseSpacersAfter(page, barH, tol, st, diag)) changed = true;
                // 旧版 expand / 平台 growContentToBottom 可能已把显式高度写进来：
                // 原生本是 0dp+weight 的，恢复 0dp 让权重接管，免得和占位条收起叠加过冲。
                // （平台先写、我们首次见到时已是显式值的 sv[0]>0，不动它：
                //   显式高度 + 占位条已收，同样铺满，且平台见底边到屏底就不再写。）
                boolean dirty = false;
                // 守卫登记（第7项）：权重子项高度恒 0（平台补高/宿主写显式高
                // 都在分发点改回，权重接管）、下边距恒 0。
                if (sv[0] == 0) UnicomLayoutGuard.ownHeight(page, 0, 0);
                if (sv[0] == 0 && lp.height != 0) {
                    lp.height = 0;
                    dirty = true;
                }
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    UnicomLayoutGuard.ownBottomMargin(page, sv[1], 0);
                }
                if (lp instanceof ViewGroup.MarginLayoutParams
                        && ((ViewGroup.MarginLayoutParams) lp).bottomMargin != 0) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    dirty = true;
                }
                if (dirty) {
                    page.setLayoutParams(lp);
                    changed = true;
                }
            } else {
                int[] loc = new int[2];
                page.getLocationInWindow(loc);
                int desired = rootH - Math.max(0, loc[1]);
                if (desired > 0) {
                    UnicomLayoutGuard.ownHeight(page, sv[0], desired);
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        UnicomLayoutGuard.ownBottomMargin(page, sv[1], 0);
                    }
                }
                if (desired > 0 && lp.height != desired) {
                    lp.height = desired;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    page.setLayoutParams(lp);
                    changed = true;
                }
            }
            if (canZeroPadding(page)) {
                UnicomLayoutGuard.ownPaddingBottom(page, sv[2], 0);
                if (page.getPaddingBottom() != 0) {
                    page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                            page.getPaddingRight(), 0);
                    changed = true;
                }
            } else if (page.getPaddingBottom() != 0) {
                // 有锚底子项的容器归零 padding 会把子项顶出可视区（电信元素消失同类），跳过；
                // 之前登记过也注销，别让守卫替我们归零。
                UnicomLayoutGuard.release(page, UnicomLayoutGuard.PADDING_BOTTOM);
                diag[8]++;
            }
            if (page instanceof ViewGroup && ((ViewGroup) page).getClipToPadding()) {
                ((ViewGroup) page).setClipToPadding(false);
                changed = true;
            }
        } catch (Throwable ignored) {
        }
        return changed;
    }

    /**
     * 收起权重内容根下方紧挨着的纯占位条（官方 main_layout 里那条 50dp plain View）。
     * 只认：plain View（非容器/非控件）、整宽、无背景无前景、不可点、显式高度
     * 不超过底栏高 + 容差；中间隔着别的可见内容兄弟就停手，绝不误伤真内容。
     */
    private static boolean collapseSpacersAfter(View page, int barH, int tol, State st, int[] diag) {
        boolean changed = false;
        try {
            LinearLayout parent = (LinearLayout) page.getParent();
            int idx = parent.indexOfChild(page);
            if (idx < 0) return false;
            for (int i = idx + 1; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == null || sib.getVisibility() == View.GONE) continue;
                if (!isPlainSpacer(sib, parent.getWidth(), barH + tol)) break;
                ViewGroup.LayoutParams slp = sib.getLayoutParams();
                if (slp == null) continue;
                if (!st.saved.containsKey(sib)) {
                    st.saved.put(sib, new int[]{slp.height, 0, sib.getPaddingBottom()});
                }
                st.spacers.put(sib, Boolean.TRUE);
                // 守卫登记（第7项）：占位条高度恒 0，宿主刷回在分发点改回。
                UnicomLayoutGuard.ownHeight(sib, st.saved.get(sib)[0], 0);
                if (slp.height == 0) continue;
                int was = slp.height;
                slp.height = 0;
                sib.setLayoutParams(slp);
                diag[4]++;
                changed = true;
                if (!st.spacerLogged) {
                    st.spacerLogged = true;
                    Glass.log("Dock:联通占位条已收起 " + sib.getClass().getSimpleName()
                            + " 高=" + was + "px→0 内容根=" + page.getClass().getSimpleName()
                            + "（weight 子项，显式补高会被权重吃掉）");
                }
            }
        } catch (Throwable ignored) {
        }
        return changed;
    }

    private static boolean isPlainSpacer(View v, int parentW, int maxH) {
        try {
            if (v.getClass() != View.class) return false;
            if (v.isClickable() || v.isLongClickable()) return false;
            if (v.getBackground() != null || v.getForeground() != null) return false;
            if (parentW > 0 && v.getWidth() < parentW * 0.8f) return false;
            int h = v.getHeight();
            return h > 0 && h <= maxH;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * paddingBottom 能不能归零：滚动容器可以（列表要画到底栏下面）；
     * 装着锚底子项的容器不可以 —— RelativeLayout 的 alignParentBottom、
     * FrameLayout 的 gravity=bottom 都按 padding 定位，归零会把子项往下顶、
     * 顶出可视区（电信元素消失同类问题）。约束布局子项位置同样受 padding 影响，保守跳过。
     */
    private static boolean canZeroPadding(View page) {
        try {
            if (scrollableLike(page)) return true;
            if (!(page instanceof ViewGroup)) return true;
            ViewGroup g = (ViewGroup) page;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == null || c.getVisibility() == View.GONE) continue;
                ViewGroup.LayoutParams clp = c.getLayoutParams();
                if (clp == null) continue;
                if (clp instanceof RelativeLayout.LayoutParams) {
                    int[] rules = ((RelativeLayout.LayoutParams) clp).getRules();
                    if (rules[RelativeLayout.ALIGN_PARENT_BOTTOM] != 0) return false;
                } else if (clp instanceof FrameLayout.LayoutParams) {
                    int grav = ((FrameLayout.LayoutParams) clp).gravity;
                    if ((grav & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) return false;
                } else if (clp.getClass().getName().contains("Constraint")) {
                    return false;
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean scrollableLike(View v) {
        String n = v.getClass().getName();
        return n.contains("RecyclerView") || n.contains("ScrollView")
                || n.contains("ListView") || n.contains("GridView")
                || n.contains("WebView");
    }

    // ---------------------------------------------------------- 悬浮按钮上抬

    /**
     * 右下角悬浮按钮上抬（用户 2026-12-18 14:49 截图：首页右下回顶部钮被
     * Dock 盖住大半、只露一角）。
     *
     * 联通分类此前没有任何悬浮按钮抬高：内容铺到屏底后，回顶部钮还停在
     * 原生锚位（贴原生底栏上沿），Dock 64dp + 8dp 间距比原生栏高，
     * 钮的下大半正落进 Dock 带。按拼多多/陌陌同口径写联通自家一份：
     * 几何扫描右下悬浮钮，translationY 绝对设定抬到 Dock 上沿上方 4dp
     * （单次实测原始底边 = 当前底边 − 自身 translationY，幂等不棘轮），
     * 触摸跟随、不动原生布局；布局监听同帧扫描（滚动出现即在抬高位，
     * 不先沉后跳）；绘制前压回点击动画的上跑；不再命中的还原。
     * 滚动容器里的元素是列表项不碰，带回顶部语义的除外（悬浮钮也可能
     * 挂在滚动树里，一刀切否决它永远抬不起来）。
     */
    private static void hookFab(final Activity act, final ViewGroup bar, final State st) {
        if (st.fabHooked) return;
        final View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        st.fabHooked = true;
        try {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            try {
                                scanFabs(act, bar, st);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            decor.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            // 点击动画把钮往上带时绘制前压回钉定位；
                            // 只防上跑，宿主下沉隐藏不打架。
                            try {
                                for (java.util.Map.Entry<View, Float> e
                                        : new java.util.ArrayList<java.util.Map.Entry<View, Float>>(
                                                st.fabLifted.entrySet())) {
                                    View v = e.getKey();
                                    if (v != null && e.getValue() != null
                                            && v.getTranslationY() < -e.getValue() - 2f) {
                                        v.setTranslationY(-e.getValue());
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            return true;
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    private static void scanFabs(Activity act, ViewGroup bar, State st) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastFabScan < 120L) return;
        st.lastFabScan = now;
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup) || !bar.isAttachedToWindow()) return;
        ViewGroup root = (ViewGroup) decor;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW <= 0 || rootH <= 0) return;
        float d = act.getResources().getDisplayMetrics().density;
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barH = st.origBarH > 0 ? st.origBarH : bar.getHeight();
        if (barLoc[1] <= 0 || barH <= 0) return;
        // 底栏压成 0 高时 loc 是底边：按「底边 − 原栏高」还原上沿再算
        // Dock 上沿（同 fixContentRoots 口径，算低了钮抬不够仍被压）。
        int barTop = barLoc[1] + bar.getHeight() - barH;
        int dockTop = Glass.dockTop(act, decor, rootH, d,
                barTop + (barH - (int) (64f * d)) / 2);
        int targetBottom = dockTop - (int) (4f * d);
        int maxLift = (int) (120f * d);

        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        java.util.ArrayList<View> cands = new java.util.ArrayList<View>();
        String pillNear = "";
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 4000) {
            View v = stack.poll();
            if (v == null || v == bar) continue;
            if (isFab(v, root, rootW, rootH, dockTop, d, st)) {
                cands.add(v);
                continue; // 最外层已认，子树不再入栈防双重上抬
            }
            // 红色药丸钮近失诊断：带「切换/全开封」文字却没认上的，
            // 记一笔几何，下轮日志直接看卡在哪个判据。
            if (pillNear.isEmpty() && v.isShown() && hasPillLabel(v)) {
                int[] pl = new int[2];
                v.getLocationInWindow(pl);
                pillNear = " 药丸近失=" + v.getClass().getSimpleName()
                        + " " + v.getWidth() + "x" + v.getHeight()
                        + "@" + pl[0] + "," + (pl[1] + v.getHeight()
                        - Math.round(v.getTranslationY()))
                        + " click=" + v.isClickable();
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        // 上下叠放的双钮（回顶部 + 客服之类）横向重叠且纵向相邻时同量
        // 上抬，间距不变、最下那颗底边停 Dock 上方 4dp，不叠成一颗。
        int n = cands.size();
        int[] rawL = new int[n];
        int[] rawT = new int[n];
        int[] rawB = new int[n];
        for (int i = 0; i < n; i++) {
            View v = cands.get(i);
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            rawL[i] = loc[0];
            rawB[i] = loc[1] + v.getHeight() - Math.round(v.getTranslationY());
            rawT[i] = rawB[i] - v.getHeight();
        }
        boolean[] done = new boolean[n];
        java.util.HashSet<View> matched = new java.util.HashSet<View>();
        int maxApplied = 0;
        for (int i = 0; i < n; i++) {
            if (done[i]) continue;
            java.util.ArrayList<Integer> group = new java.util.ArrayList<Integer>();
            group.add(i);
            done[i] = true;
            for (int gi = 0; gi < group.size(); gi++) {
                int a = group.get(gi);
                for (int j = 0; j < n; j++) {
                    if (done[j]) continue;
                    boolean overlapX = rawL[j] < rawL[a] + cands.get(a).getWidth()
                            && rawL[a] < rawL[j] + cands.get(j).getWidth();
                    int gapY = Math.max(rawT[j] - rawB[a], rawT[a] - rawB[j]);
                    if (overlapX && gapY <= (int) (32f * d)) {
                        done[j] = true;
                        group.add(j);
                    }
                }
            }
            int lift = 0;
            for (int idx : group) lift = Math.max(lift, rawB[idx] - targetBottom);
            if (lift > maxLift) lift = maxLift;
            if (lift < (int) (4f * d)) continue;
            maxApplied = Math.max(maxApplied, lift);
            for (int idx : group) {
                View v = cands.get(idx);
                // 绝对设定恒钉目标线；只有宿主明显下沉隐藏（ty 正向
                // >24dp）才不硬拽回，记账保留待其回来。
                if (v.getTranslationY() <= 24f * d) {
                    UnicomLayoutGuard.ownTranslationY(v, 0f, -lift);
                    if (v.getTranslationY() != -lift) v.setTranslationY(-lift);
                } else {
                    UnicomLayoutGuard.release(v, UnicomLayoutGuard.TRANSLATION_Y);
                }
                st.fabLifted.put(v, (float) lift);
                matched.add(v);
            }
        }
        // 不再命中的还原；只摘自己那份量，宿主偏移保留。
        for (View v : new java.util.ArrayList<View>(st.fabLifted.keySet())) {
            if (v == null || matched.contains(v)) continue;
            Float lift = st.fabLifted.remove(v);
            UnicomLayoutGuard.release(v, UnicomLayoutGuard.TRANSLATION_Y);
            if (lift != null && v.getTranslationY() != 0f) {
                v.setTranslationY(v.getTranslationY() + lift.floatValue());
            }
        }
        StringBuilder detail = new StringBuilder();
        for (View v : matched) {
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            detail.append(" [").append(v.getClass().getSimpleName())
                    .append(" ").append(v.getWidth()).append("x").append(v.getHeight())
                    .append("@").append(loc[0]).append(",")
                    .append(loc[1] + v.getHeight() - Math.round(v.getTranslationY()))
                    .append("]");
        }
        long sig = matched.size() * 100000L + maxApplied
                + (pillNear.isEmpty() ? 0 : 7);
        if (sig != st.fabDiagSig) {
            st.fabDiagSig = sig;
            Glass.log("Dock:联通悬浮按钮上抬=" + matched.size()
                    + " 量=" + maxApplied + "px 目标底边=" + targetBottom
                    + " dockTop=" + dockTop + detail + pillNear);
            if (matched.size() > 0) {
                com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                        "联通悬浮按钮上抬=" + matched.size()
                                + " 目标底边=" + targetBottom
                                + " 明细=" + detail.toString().trim());
            }
        }
    }

    /** 右下悬浮按钮几何判据（回顶部圆钮量级）。已抬的按未抬底边判。 */
    private static boolean isFab(View v, ViewGroup root, int rootW, int rootH,
                                 int dockTop, float d, State st) {
        if (!v.isShown() || v.getAlpha() <= 0.02f) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        // 红色药丸钮（用户 2026-12-20 13:54 截图「切换全开封」）：
        // 宽扁药丸、带文字语义，量级和回顶部圆钮不同，单独放宽。
        boolean pill = w >= 48f * d && w <= 160f * d
                && h >= 18f * d && h <= 64f * d && w > h * 1.8f
                && (hasPillLabel(v) || hasPillLabelDeep(v));
        if (w < (pill ? 48f : 32f) * d || w > (pill ? 160f : 120f) * d) return false;
        boolean labeled = pill || hasFabLabel(v)
                || ((h > 96f * d || !v.isClickable()) && hasFabLabelDeep(v));
        if (h < (pill ? 18f : 32f) * d
                || h > (pill ? 64f : labeled ? 180f : 96f) * d) return false;
        if (!v.isClickable() && !labeled) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int rawBottom = loc[1] + h - Math.round(v.getTranslationY());
        int rawTop = rawBottom - h;
        // 右下角：中心在右四分之一、左界过半屏、右缘不探出太多。
        // 药丸钮宽、中心偏左，中心线放宽到右三分之一。
        if (loc[0] + w * 0.5f < rootW * (pill ? 0.66f : 0.72f)) return false;
        if (loc[0] < rootW * (pill ? 0.45f : 0.5f)) return false;
        if (loc[0] + w > rootW + 24f * d) return false;
        // 底边落进 Dock 带、顶边在屏幕下部。带语义的叠放上钮放宽到
        // Dock 上沿上方 80dp 内也认，跟下钮同量上抬防相撞；无语义的
        // 须底边真落进 Dock 带，防误抬普通元素（如中部 AI 客服 pill）。
        int bottomFloor = labeled ? dockTop - (int) (80f * d) : dockTop + (int) (4f * d);
        if (rawBottom <= bottomFloor) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * (labeled ? 0.60f : 0.68f)) return false;
        // 已抬过的点击动画改 translationY 不判不命中；未抬过且偏移
        // 过大疑似动画中列表项不碰。
        float ty = v.getTranslationY();
        if (st.fabLifted.get(v) == null && Math.abs(ty) > 40f * d) return false;
        // 滚动容器里的元素多是列表项，抬了会跟着列表走；带回顶部
        // 语义的悬浮钮可能挂在滚动树里，放行。
        if (!labeled) {
            android.view.ViewParent p = v.getParent();
            int hops = 0;
            while (p instanceof View && p != root && hops++ < 16) {
                String cn = p.getClass().getName();
                if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                        || cn.contains("ListView")) {
                    return false;
                }
                p = ((View) p).getParent();
            }
        }
        return true;
    }

    private static boolean hasFabLabelDeep(View v) {
        try {
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(v);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 64) {
                View u = stack.poll();
                if (u == null) continue;
                if (u != v && hasFabLabel(u)) return true;
                if (u instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) u;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 红色药丸钮文字语义（切换/全开封一类活动钮）。 */
    private static boolean hasPillLabel(View v) {
        try {
            String label = v instanceof android.widget.TextView
                    ? String.valueOf(((android.widget.TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            return label.contains("全开封")
                    || (label.contains("切换") && label.length() <= 12);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasPillLabelDeep(View v) {
        try {
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(v);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 64) {
                View u = stack.poll();
                if (u == null) continue;
                if (u != v && hasPillLabel(u)) return true;
                if (u instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) u;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasFabLabel(View v) {
        try {
            String label = v instanceof android.widget.TextView
                    ? String.valueOf(((android.widget.TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            String idName = "";
            try {
                if (v.getId() != View.NO_ID) {
                    idName = v.getResources().getResourceEntryName(v.getId());
                }
            } catch (Throwable ignored) {
            }
            idName = idName.toLowerCase(java.util.Locale.US);
            return label.contains("顶部") || label.contains("回顶")
                    || idName.contains("back_top") || idName.contains("backtop")
                    || idName.contains("to_top") || idName.contains("gotop")
                    || idName.contains("go_top");
        } catch (Throwable ignored) {
            return false;
        }
    }
}
