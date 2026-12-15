package com.aurora.dock.apps.telecom;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import com.aurora.dock.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * 中国电信的页面规则（0.2.7）。
 *
 * 「底色偶尔能去除、立马又恢复」的三条机制与对策：
 * ① 铺底的顶部锚点校验被首页轮播/公告的常态位移误触发，每轮还原刚补好的高度、
 *    三振后 15 秒不再补 —— 适配器打开 growAnchorExempt 豁免校验；
 * ② 宿主切 tab / 刷数据时重设内容容器 LayoutParams，平台补写节拍 800ms 跟不上 ——
 *    这里给内容根挂 OnLayoutChangeListener，布局一变就在同一帧把高度/边距/内边距写回去；
 * ③ 窗口链拉伸仍走 GenericChrome（已验证路径，不动）。
 */
public final class TelecomChrome {

    private TelecomChrome() {}

    private static final class State {
        final WeakHashMap<View, int[]> saved = new WeakHashMap<View, int[]>();
        boolean listening;
        long lastPass;
        boolean logged;
        long diagSig = Long.MIN_VALUE;
    }

    private static final WeakHashMap<Activity, State> STATES = new WeakHashMap<Activity, State>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastPass < 400L) return;
        st.lastPass = now;
        try {
            hookLayoutListener(act, bar, st);
            int[] diag = new int[3];
            int fixed = fixContentRoots(act, bar, origBarH, st, diag);
            long sig = ((long) diag[0] * 131L + diag[1]) * 131L + fixed;
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:电信诊断 内容根候选=" + diag[0] + " 已扩=" + fixed
                        + " 最近底边差=" + diag[1] + "px 扫描节点=" + diag[2]);
            }
            if (fixed > 0 && !st.logged) {
                st.logged = true;
                Glass.log("Dock:电信内容铺到屏底并挂布局守卫（" + fixed + " 处）");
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
                    fixContentRoots(act, bar, 0, st, new int[3]);
                } catch (Throwable ignored) {
                }
            }
        });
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
        int barTop = bloc[1];
        if (barTop <= 0) return 0;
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
            if (!v.isShown() || v.getWidth() < rootW * 0.8f) continue;
            if (v.getHeight() < rootH * 0.25f) continue;
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int bottom = loc[1] + v.getHeight();
            int delta = Math.abs(bottom - barTop);
            if (delta < nearest) nearest = delta;
            boolean nearBar = bottom >= barTop - tol && bottom <= barTop + bar.getHeight() + tol;
            boolean drifted = st.saved.containsKey(v) && bottom < rootH - tol;
            if (!nearBar && !drifted) continue;
            diag[0]++;
            if (expand(v, rootH, st)) fixed++;
        }
        diag[1] = nearest == Integer.MAX_VALUE ? -1 : nearest;
        return fixed;
    }

    private static boolean expand(View page, int rootH, State st) {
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
            int[] loc = new int[2];
            page.getLocationInWindow(loc);
            int desired = rootH - Math.max(0, loc[1]);
            if (desired > 0 && lp.height != desired) {
                lp.height = desired;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                }
                page.setLayoutParams(lp);
                changed = true;
            }
            if (page.getPaddingBottom() != 0) {
                page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                        page.getPaddingRight(), 0);
                changed = true;
            }
            if (page instanceof ViewGroup && ((ViewGroup) page).getClipToPadding()) {
                ((ViewGroup) page).setClipToPadding(false);
                changed = true;
            }
        } catch (Throwable ignored) {
        }
        return changed;
    }
}
