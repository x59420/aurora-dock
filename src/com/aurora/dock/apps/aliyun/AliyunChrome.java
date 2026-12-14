package com.aurora.dock.apps.aliyun;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.RelativeLayout;

import com.aurora.dock.Glass;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.WeakHashMap;

/**
 * 阿里云盘的页面规则（0.2.7）。
 *
 * 底色去不掉的根因（日志 + 代码对照）：通用让位把外层容器补到了屏底，
 * 但主页的列表子项是 ConstraintLayout 的 0dp 子项、bottom 约束钉在 TabLayout 上沿 ——
 * 父容器长高不改变它的底边，2524~2772 那一带只有容器自己的页面底色在画，
 * 列表一个像素都没进来。摘背景摘不到整屏容器，拉边距拉的是外层。
 *
 * 这里只做一件事：找到「底边停在底栏上沿、整宽、装着滚动内容」的那个子项，
 * 把它的 bottom 锚点从底栏改到父容器底边（ConstraintLayout 反射改约束 /
 * RelativeLayout 改规则），列表自己就铺满屏底。反射失败时退回给子项本身
 * 负 bottomMargin + 放开祖先裁剪。原值全部记下，重复调用幂等。
 *
 * 窗口链拉伸与导航栏 inset 归零仍走 GenericChrome（已验证的那条路，不动）。
 */
public final class AliyunChrome {

    private AliyunChrome() {}

    private static final class State {
        long sig = Long.MIN_VALUE;
        long lastAt;
        boolean logged;
        // 子项 -> {bottomToTop, bottomToBottom, bottomMargin, paddingBottom}
        final WeakHashMap<View, int[]> saved = new WeakHashMap<View, int[]>();
    }

    private static final WeakHashMap<Activity, State> STATES = new WeakHashMap<Activity, State>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        // 已验证的通用部分（窗口链拉伸 + zeroNavInsets）照旧。
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - st.lastAt < 500L) return;
        st.lastAt = now;
        try {
            View root = bar.getRootView();
            if (root == null || root.getHeight() <= 0) return;
            int[] bloc = new int[2];
            bar.getLocationInWindow(bloc);
            int barTop = bloc[1];
            int barH = bar.getHeight() > 0 ? bar.getHeight() : origBarH;
            if (barH <= 0) return;
            long sig = (((long) root.getWidth() * 31L + root.getHeight()) * 31L + barTop) * 31L + barH;
            // 几何没变也每 500ms 复核一次锚点（宿主重排会把约束写回去），
            // 但只在签名变化或锚点漂移时才真正写布局，避免喂宿主重排。
            int fixed = reanchor(bar, barTop, barH, st);
            if (fixed > 0 && sig != st.sig) {
                st.sig = sig;
                if (!st.logged) {
                    st.logged = true;
                    Glass.log("Dock:阿里云盘内容约束改锚到屏底（" + fixed + " 处）");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 找底边钉在底栏上沿的内容子项并改锚；返回本轮真正改了几处。 */
    private static int reanchor(ViewGroup bar, int barTop, int barH, State st) {
        int fixed = 0;
        float d = bar.getResources().getDisplayMetrics().density;
        int tol = (int) (24f * d);
        // 底栏的父层与祖父层里找候选（TabLayout 常挂在整屏 ConstraintLayout 下，
        // 也可能隔一层壳）。
        ViewGroup scope = bar.getParent() instanceof ViewGroup ? (ViewGroup) bar.getParent() : null;
        for (int level = 0; level < 2 && scope != null; level++) {
            int parentW = scope.getWidth();
            if (parentW > 0) {
                for (int i = 0; i < scope.getChildCount(); i++) {
                    View c = scope.getChildAt(i);
                    if (c == null || c == bar || c.getVisibility() != View.VISIBLE) continue;
                    if (c.getWidth() < parentW * 0.8f) continue;
                    int[] loc = new int[2];
                    c.getLocationInWindow(loc);
                    int bottom = loc[1] + c.getHeight();
                    // 底边停在底栏上沿附近（还没铺到屏底）才需要改锚。
                    if (Math.abs(bottom - barTop) > tol) continue;
                    if (!hasScrollable(c, 3)) continue;
                    if (fixChild(c, bar, barH, st)) fixed++;
                }
            }
            ViewParent up = scope.getParent();
            scope = up instanceof ViewGroup ? (ViewGroup) up : null;
        }
        return fixed;
    }

    private static boolean fixChild(View c, ViewGroup bar, int barH, State st) {
        ViewGroup.LayoutParams lp = c.getLayoutParams();
        if (lp == null) return false;
        boolean changed = false;
        int[] orig = st.saved.get(c);
        if (orig == null) {
            orig = new int[]{Integer.MIN_VALUE, Integer.MIN_VALUE,
                    lp instanceof ViewGroup.MarginLayoutParams
                            ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0,
                    c.getPaddingBottom()};
            st.saved.put(c, orig);
        }
        // ① ConstraintLayout：bottom 锚在底栏上 -> 改锚父容器底边。
        if (lp.getClass().getName().contains("ConstraintLayout$LayoutParams")) {
            try {
                Field fTop = lp.getClass().getField("bottomToTop");
                Field fBottom = lp.getClass().getField("bottomToBottom");
                int bt = fTop.getInt(lp);
                int bb = fBottom.getInt(lp);
                if (orig[0] == Integer.MIN_VALUE) {
                    orig[0] = bt;
                    orig[1] = bb;
                }
                int barId = bar.getId();
                if (bt == barId || bb == barId) {
                    fTop.setInt(lp, -1);
                    fBottom.setInt(lp, 0); // PARENT_ID
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    changed = true;
                }
            } catch (Throwable ignored) {
                // 反射失败走下面的兜底。
            }
        }
        // ② RelativeLayout：ABOVE(底栏) -> ALIGN_PARENT_BOTTOM。
        if (!changed && lp instanceof RelativeLayout.LayoutParams) {
            try {
                RelativeLayout.LayoutParams rlp = (RelativeLayout.LayoutParams) lp;
                int[] rules = rlp.getRules();
                if (rules[RelativeLayout.ABOVE] == bar.getId()
                        || rules[RelativeLayout.ALIGN_BOTTOM] == bar.getId()) {
                    rlp.removeRule(RelativeLayout.ABOVE);
                    rlp.removeRule(RelativeLayout.ALIGN_BOTTOM);
                    rlp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
                    rlp.bottomMargin = 0;
                    changed = true;
                }
            } catch (Throwable ignored) {
            }
        }
        // ③ 兜底：给子项本身负 bottomMargin（不是外层容器）+ 放开祖先裁剪。
        if (!changed && lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            int want = orig[2] - barH;
            if (mlp.bottomMargin != want) {
                mlp.bottomMargin = want;
                changed = true;
            }
            unclipUpward(c, 3);
        }
        if (c.getPaddingBottom() != 0) {
            c.setPadding(c.getPaddingLeft(), c.getPaddingTop(), c.getPaddingRight(), 0);
            changed = true;
        }
        if (c instanceof ViewGroup && ((ViewGroup) c).getClipToPadding()) {
            ((ViewGroup) c).setClipToPadding(false);
            changed = true;
        }
        if (changed) {
            try {
                c.setLayoutParams(lp);
            } catch (Throwable ignored) {
            }
        }
        return changed;
    }

    private static void unclipUpward(View v, int hops) {
        View cur = v;
        for (int i = 0; i < hops && cur != null; i++) {
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                if (g.getClipChildren()) g.setClipChildren(false);
                if (g.getClipToPadding()) g.setClipToPadding(false);
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
    }

    private static boolean hasScrollable(View v, int depth) {
        if (v == null || depth < 0) return false;
        try {
            String n = v.getClass().getName();
            if (n.contains("Recycler") || n.contains("Pager") || n.contains("Scroll")
                    || n.contains("ListView") || n.contains("GridView")) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount() && i < 16; i++) {
                    if (hasScrollable(g.getChildAt(i), depth - 1)) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
