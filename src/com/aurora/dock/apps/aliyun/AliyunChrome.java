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
            int[] diag = new int[3];
            int fixed = reanchor(root, bar, barTop, barH, st, diag);
            if (sig != st.sig) {
                st.sig = sig;
                // 诊断（0.2.8）：命中与未命中都记一行，日志能直接定位卡在哪。
                Glass.log("Dock:阿里云盘诊断 候选=" + diag[0] + " 已改锚=" + fixed
                        + " 最近底边差=" + diag[1] + "px 扫描节点=" + diag[2]
                        + " barTop=" + barTop);
                if (fixed > 0 && !st.logged) {
                    st.logged = true;
                    Glass.log("Dock:阿里云盘内容约束改锚到屏底（" + fixed + " 处）");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 找底边钉在底栏上沿的内容子项并改锚；返回本轮真正改了几处。
     *
     * 0.2.8：改全树扫描（0.2.7 只看底栏父/祖父层的子项，列表容器不在那两层就漏）。
     * 候选 = 整宽、底边停在底栏上沿附近、且（约束锚在底栏上 或 装着滚动内容）。
     * diag[0]=候选数，diag[1]=整宽视图里离底栏上沿最近的底边差（诊断用），diag[2]=扫描节点数。
     */
    private static int reanchor(View root, ViewGroup bar, int barTop, int barH,
                                State st, int[] diag) {
        int fixed = 0;
        float d = bar.getResources().getDisplayMetrics().density;
        int tol = (int) (32f * d);
        int rootW = root.getWidth();
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 3000;
        int nearest = Integer.MAX_VALUE;
        while (!q.isEmpty() && budget-- > 0) {
            View c = q.poll();
            if (c == null) continue;
            diag[2]++;
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
            if (c == bar || c.getVisibility() != View.VISIBLE || c.getWidth() <= 0) continue;
            if (c.getWidth() < rootW * 0.7f) continue;
            int[] loc = new int[2];
            c.getLocationInWindow(loc);
            int bottom = loc[1] + c.getHeight();
            int delta = Math.abs(bottom - barTop);
            if (delta < nearest) nearest = delta;
            boolean anchored = anchoredToBar(c, bar);
            if (!anchored && delta > tol) continue;
            if (!anchored && !hasScrollable(c, 4)) continue;
            diag[0]++;
            boolean did = fixChild(c, bar, barH, st);
            // 0.2.9：改锚只解决「约束钉在底栏」；父容器本身停在底栏上沿时
            // 子项再怎么锚也到不了屏底（文件/我的页就是这样）。沿祖先链把
            // 停在底栏带上方的整宽容器逐层扩到屏底。
            if (expandChain(c, root.getHeight(), st)) did = true;
            if (did) fixed++;
        }
        diag[1] = nearest == Integer.MAX_VALUE ? -1 : nearest;
        return fixed;
    }

    /** ConstraintLayout 子项的 bottom 是否锚在底栏上。 */
    private static boolean anchoredToBar(View c, ViewGroup bar) {
        try {
            ViewGroup.LayoutParams lp = c.getLayoutParams();
            if (lp == null || !lp.getClass().getName().contains("ConstraintLayout$LayoutParams")) {
                return false;
            }
            int barId = bar.getId();
            if (barId == View.NO_ID) return false;
            return lp.getClass().getField("bottomToTop").getInt(lp) == barId
                    || lp.getClass().getField("bottomToBottom").getInt(lp) == barId;
        } catch (Throwable t) {
            return false;
        }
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

    /**
     * 沿祖先链扩到屏底：当前视图或其整宽祖先的底边停在屏底上方时，
     * 把高度补到屏底（ConstraintLayout 的 0dp 匹配约束子项跳过改高、改扩父层）。
     */
    private static boolean expandChain(View c, int rootH, State st) {
        boolean changed = false;
        View cur = c;
        int[] loc = new int[2];
        for (int hop = 0; hop < 5 && cur != null; hop++) {
            cur.getLocationInWindow(loc);
            int bottom = loc[1] + cur.getHeight();
            if (bottom >= rootH - 2) break;
            ViewGroup.LayoutParams lp = cur.getLayoutParams();
            if (lp == null) break;
            boolean clMatch = lp.height == 0
                    && lp.getClass().getName().contains("ConstraintLayout$LayoutParams");
            if (!clMatch) {
                int desired = rootH - Math.max(0, loc[1]);
                if (desired > 0 && lp.height != desired) {
                    lp.height = desired;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    try {
                        cur.setLayoutParams(lp);
                    } catch (Throwable ignored) {
                    }
                    changed = true;
                }
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                if (g.getClipChildren()) { g.setClipChildren(false); changed = true; }
                if (g.getClipToPadding()) { g.setClipToPadding(false); changed = true; }
            }
            if (cur.getPaddingBottom() != 0) {
                cur.setPadding(cur.getPaddingLeft(), cur.getPaddingTop(),
                        cur.getPaddingRight(), 0);
                changed = true;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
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
