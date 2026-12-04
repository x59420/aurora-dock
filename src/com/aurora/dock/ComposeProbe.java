package com.aurora.dock;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Compose 宿主的底栏探测。
 *
 * Play 商店 / X / Threads / GitHub / Spotify 的新版界面整屏都是 Compose 画的：
 * 视图树里只有一个 Compose 画布，底下那排格子根本不是 View 节点，
 * 所以「屏幕下方有一排等宽可点 View」这条几何判据在它们身上永远认不到东西。
 *
 * Compose 自己有一棵语义树（无障碍用的那套），每个可点格子都在里面，带位置和尺寸。
 * 这里反射读那棵树，把底部那一条里的格子挑出来，用来定底栏的位置和格数。
 *
 * 全部反射、全部吞异常：这些 App 的混淆程度不一，读不到就当没有，
 * 外面会退回按宿主默认格数接管，绝不允许因为探测失败把宿主弄崩。
 */
final class ComposeProbe {

    static final class Result {
        int count;
        /** 底栏在窗口坐标里的上下边。 */
        int barTop;
        int barBottom;
        /** 原生那一排格子的左右边界：玻璃按它对齐，才能和原生一样长。 */
        int barLeft;
        int barRight;
    }

    private ComposeProbe() {
    }

    static Result probe(Activity act, View decor) {
        try {
            if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return null;
            View compose = findComposeView(decor);
            if (compose == null) return null;
            Object owner = call(compose, "getSemanticsOwner");
            if (owner == null) return null;
            Object root = call(owner, "getRootSemanticsNode");
            if (root == null) root = call(owner, "getUnmergedRootSemanticsNode");
            if (root == null) return null;

            int[] loc = new int[2];
            compose.getLocationInWindow(loc);
            int sh = decor.getHeight();
            int sw = decor.getWidth();
            List<Rect> raw = new ArrayList<Rect>();
            collect(root, loc, sh, raw, new int[]{0});

            List<Rect> items = new ArrayList<Rect>();
            for (int i = 0; i < raw.size(); i++) {
                Rect r = raw.get(i);
                if (r.width() < sw * 0.08f || r.width() > sw * 0.60f) continue;
                items.add(r);
            }
            // 同一个格子会被父节点、子节点各报一次：面积从大到小，重叠六成以上只留一个。
            Collections.sort(items, new Comparator<Rect>() {
                @Override
                public int compare(Rect a, Rect b) {
                    return (b.width() * b.height()) - (a.width() * a.height());
                }
            });
            List<Rect> keep = new ArrayList<Rect>();
            for (int i = 0; i < items.size(); i++) {
                Rect r = items.get(i);
                boolean dup = false;
                for (int j = 0; j < keep.size(); j++) {
                    if (overlapRatio(r, keep.get(j)) > 0.6f) { dup = true; break; }
                }
                if (!dup) keep.add(r);
            }
            if (keep.size() < 3 || keep.size() > 6) return null;

            // 必须真的是「一排」：底边齐、横向铺开。
            Collections.sort(keep, new Comparator<Rect>() {
                @Override
                public int compare(Rect a, Rect b) {
                    return a.left - b.left;
                }
            });
            // 底栏里每一格是同一行、同一条底边的。悬浮按钮（X 那个发帖按钮）
            // 比底栏高十几 dp，差一点点就会被算成多出来的一格 —— 按 12dp 卡死。
            float den = act.getResources().getDisplayMetrics().density;
            int tol = Math.max(1, (int) (12f * den));
            int baseBottom = keep.get(0).bottom;
            for (int i = 0; i < keep.size(); i++) baseBottom = Math.max(baseBottom, keep.get(i).bottom);
            List<Rect> row = new ArrayList<Rect>();
            for (int i = 0; i < keep.size(); i++) {
                Rect r = keep.get(i);
                if (Math.abs(r.bottom - baseBottom) > tol) continue;
                row.add(r);
            }
            if (row.size() < 3 || row.size() > 6) return null;
            keep = row;
            // 宽度也得是一个量级（真格子宽度差不多，混进来的圆按钮会明显窄）。
            int widths = 0;
            for (int i = 0; i < keep.size(); i++) widths += keep.get(i).width();
            int median = widths / keep.size();
            List<Rect> even = new ArrayList<Rect>();
            for (int i = 0; i < keep.size(); i++) {
                Rect r = keep.get(i);
                if (r.width() < median * 0.55f || r.width() > median * 1.9f) continue;
                even.add(r);
            }
            if (even.size() < 3 || even.size() > 6) return null;
            keep = even;

            int top = Integer.MAX_VALUE;
            int bottom = 0;
            int left = Integer.MAX_VALUE;
            int right = 0;
            for (int i = 0; i < keep.size(); i++) {
                Rect r = keep.get(i);
                top = Math.min(top, r.top);
                bottom = Math.max(bottom, r.bottom);
                left = Math.min(left, r.left);
                right = Math.max(right, r.right);
            }
            if (right - left < sw * 0.60f) return null;
            if (bottom - top <= 0) return null;

            Result out = new Result();
            out.count = keep.size();
            out.barTop = top;
            out.barBottom = bottom;
            out.barLeft = left;
            out.barRight = right;
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 找那块 Compose 画布：优先按类名，退一步按「有没有 getSemanticsOwner」。 */
    private static View findComposeView(View root) {
        try {
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            View loose = null;
            int budget = 400;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                String cn = v.getClass().getName();
                if (cn.contains("AndroidComposeView")) return v;
                if (loose == null && hasMethod(v.getClass(), "getSemanticsOwner")) loose = v;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            return loose;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean hasMethod(Class<?> c, String name) {
        while (c != null && c != Object.class) {
            try {
                c.getDeclaredMethod(name);
                return true;
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return false;
    }

    private static void collect(Object node, int[] loc, int sh, List<Rect> out, int[] budget) {
        if (node == null || budget[0]-- <= 0) return;
        Rect r = boundsOf(node);
        if (r != null && r.width() > 0 && r.height() > 0) {
            Rect win = new Rect(r);
            win.offset(loc[0], loc[1]);
            // 只看屏幕最下面那一条，并且高度像一格底栏（不会是一整页）。
            if (win.bottom >= sh * 0.84f && win.height() <= sh * 0.14f) out.add(win);
        }
        List<?> kids = childrenOf(node);
        if (kids != null) {
            for (int i = 0; i < kids.size(); i++) {
                try {
                    collect(kids.get(i), loc, sh, out, budget);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static Rect boundsOf(Object node) {
        try {
            Object r = call(node, "getBoundsInRoot");
            Rect out = toRect(r);
            if (out != null) return out;
        } catch (Throwable ignored) {
        }
        // 老版本是「填一个 Rect 进去」的形式。
        try {
            Method m = find(node.getClass(), "getBoundsInRoot", Rect.class);
            if (m != null) {
                Rect fill = new Rect();
                m.invoke(node, fill);
                return fill.isEmpty() ? null : fill;
            }
        } catch (Throwable ignored) {
        }
        // 再退一步：位置 + 尺寸自己拼。
        try {
            Object pos = call(node, "getPositionInRoot");
            Object size = call(node, "getSize");
            float x = num(pos, "getX");
            float y = num(pos, "getY");
            float w = num(size, "getWidth");
            float h = num(size, "getHeight");
            if (w > 0 && h > 0) {
                return new Rect((int) x, (int) y, (int) (x + w), (int) (y + h));
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Compose 的 Rect 是 androidx.compose.ui.geometry.Rect；有的版本直接给 android Rect。 */
    private static Rect toRect(Object r) {
        if (r == null) return null;
        if (r instanceof Rect) return (Rect) r;
        try {
            int l = (int) num(r, "getLeft");
            int t = (int) num(r, "getTop");
            int rr = (int) num(r, "getRight");
            int b = (int) num(r, "getBottom");
            if (rr > l && b > t) return new Rect(l, t, rr, b);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static List<?> childrenOf(Object node) {
        try {
            Object kids = call(node, "getChildren");
            if (kids instanceof List) return (List<?>) kids;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static float num(Object o, String method) {
        try {
            Object v = call(o, method);
            if (v instanceof Number) return ((Number) v).floatValue();
        } catch (Throwable ignored) {
        }
        return 0f;
    }

    private static Object call(Object target, String name) {
        if (target == null) return null;
        try {
            Method m = find(target.getClass(), name);
            if (m == null) return null;
            m.setAccessible(true);
            return m.invoke(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method find(Class<?> c, String name, Class<?>... args) {
        Class<?> cur = c;
        while (cur != null && cur != Object.class) {
            try {
                Method m = cur.getDeclaredMethod(name, args);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
            }
            cur = cur.getSuperclass();
        }
        return null;
    }

    private static float overlapRatio(Rect a, Rect b) {
        try {
            int l = Math.max(a.left, b.left);
            int t = Math.max(a.top, b.top);
            int r = Math.min(a.right, b.right);
            int bt = Math.min(a.bottom, b.bottom);
            if (r <= l || bt <= t) return 0f;
            float inter = (float) (r - l) * (bt - t);
            float small = Math.min((float) a.width() * a.height(), (float) b.width() * b.height());
            return small <= 0 ? 0f : inter / small;
        } catch (Throwable t) {
            return 0f;
        }
    }
}
