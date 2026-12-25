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
}
