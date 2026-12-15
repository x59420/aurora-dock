package com.aurora.dock;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Compose 宿主的底栏探测（0.2.7 重写）。
 *
 * Spotify / X 这类宿主整屏都是 Compose 画的：视图树里只有一个 Compose 画布，
 * 底下那排格子不是 View 节点，几何判据认不到东西。
 *
 * 0.2.7 前的版本只读语义树几何（格数 + 左右界），玻璃盖在原生底栏像素上采样，
 * 效果就是「盖了一层玻璃」。现在照 LiquidTab 处理 Compose 宿主的模式补齐：
 * 识别要拿到**每格的矩形、文案、选中态**，玻璃自己画导航、点击走无障碍动作
 * （或合成触摸打回 ComposeView），原生底栏不再被当作背景采样。
 *
 * 读取路径：优先无障碍节点树（`createAccessibilityNodeInfo`，Compose 的虚拟
 * 层级带 bounds / contentDescription / isSelected / ACTION_CLICK，API 稳定）；
 * 读不到再退回语义树反射（旧路径，只补几何）。
 *
 * 全部吞异常：读不到就当没有，绝不允许因为探测失败把宿主弄崩。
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
        /** 每格的窗口矩形（左→右）。 */
        Rect[] rects;
        /** 每格文案（contentDescription / text，读不到为 null）。 */
        String[] labels;
        /** 选中格下标；-1 = 读不到。 */
        int selected = -1;
        /** 承载底栏的 ComposeView（点击转发目标）。 */
        View composeView;
    }

    private static final class Cell {
        Rect rect;
        String label;
        boolean selected;
        boolean clickable;
    }

    /** 最近一次探测的诊断计数：[a11y原始, a11y成行, 语义原始, 语义成行]，-1=没走那条路。 */
    static final int[] lastDiag = new int[]{-1, -1, -1, -1};

    private ComposeProbe() {
    }

    static Result probe(Activity act, View decor) {
        lastDiag[0] = -1; lastDiag[1] = -1; lastDiag[2] = -1; lastDiag[3] = -1;
        Result r = probeA11y(act, decor);
        if (r != null) return r;
        return probeSemantics(act, decor);
    }

    /**
     * 点击第 index 格：优先无障碍 ACTION_CLICK（命中最准），
     * 失败退回合成触摸打到 ComposeView 的格中心。返回是否已派发。
     */
    static boolean clickTab(Activity act, View decor, int index) {
        try {
            Result r = probeA11y(act, decor);
            if (r == null || r.rects == null || index < 0 || index >= r.rects.length) {
                return false;
            }
            if (clickA11y(act, decor, index)) return true;
            View cv = r.composeView != null ? r.composeView : findComposeView(decor);
            if (cv == null) return false;
            Rect cell = r.rects[index];
            int[] loc = new int[2];
            cv.getLocationInWindow(loc);
            float x = cell.centerX() - loc[0];
            float y = cell.centerY() - loc[1];
            long now = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent down = android.view.MotionEvent.obtain(
                    now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            android.view.MotionEvent up = android.view.MotionEvent.obtain(
                    now, now + 48, android.view.MotionEvent.ACTION_UP, x, y, 0);
            try {
                cv.dispatchTouchEvent(down);
                cv.dispatchTouchEvent(up);
            } finally {
                down.recycle();
                up.recycle();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 无障碍路径

    private static Result probeA11y(Activity act, View decor) {
        AccessibilityNodeInfo root = null;
        try {
            if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return null;
            View compose = findComposeView(decor);
            if (compose == null) return null;
            root = compose.createAccessibilityNodeInfo();
            if (root == null) return null;
            int sh = decor.getHeight();
            int sw = decor.getWidth();
            // 无障碍 bounds 是屏幕坐标，换算回窗口坐标（decor 在屏幕上的偏移）。
            int[] screenLoc = new int[2];
            decor.getLocationOnScreen(screenLoc);
            List<Cell> cells = new ArrayList<Cell>();
            collectA11y(root, sh, cells, new int[]{6000}, screenLoc);
            lastDiag[0] = cells.size();
            Result out = buildResult(act, cells, sw, sh);
            lastDiag[1] = out == null ? 0 : out.count;
            if (out != null) out.composeView = compose;
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            if (root != null) {
                try { root.recycle(); } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean clickA11y(Activity act, View decor, int index) {
        AccessibilityNodeInfo root = null;
        try {
            View compose = findComposeView(decor);
            if (compose == null) return false;
            root = compose.createAccessibilityNodeInfo();
            if (root == null) return false;
            List<AccessibilityNodeInfo> nodes = new ArrayList<AccessibilityNodeInfo>();
            collectClickableA11y(root, decor.getHeight(), nodes, new int[]{3000});
            // 与 probe 相同的行过滤后按 left 排序，index 对齐。
            List<Cell> cells = new ArrayList<Cell>();
            for (int i = 0; i < nodes.size(); i++) {
                AccessibilityNodeInfo n = nodes.get(i);
                Cell c = new Cell();
                c.rect = new Rect();
                n.getBoundsInScreen(c.rect);
                c.clickable = true;
                cells.add(c);
            }
            List<Cell> row = filterRow(act, cells, decor.getWidth(), decor.getHeight());
            if (row == null || index < 0 || index >= row.size()) return false;
            Rect want = row.get(index).rect;
            for (int i = 0; i < nodes.size(); i++) {
                Rect b = new Rect();
                nodes.get(i).getBoundsInScreen(b);
                if (b.equals(want)) {
                    return nodes.get(i).performAction(
                            AccessibilityNodeInfo.ACTION_CLICK);
                }
            }
            return false;
        } catch (Throwable t) {
            return false;
        } finally {
            if (root != null) {
                try { root.recycle(); } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void collectA11y(AccessibilityNodeInfo node, int sh,
                                    List<Cell> out, int[] budget, int[] screenLoc) {
        if (node == null || budget[0]-- <= 0) return;
        try {
            Rect b = new Rect();
            node.getBoundsInScreen(b);
            b.offset(-screenLoc[0], -screenLoc[1]);
            boolean clickable = node.isClickable()
                    || hasAction(node, AccessibilityNodeInfo.ACTION_CLICK);
            if (clickable && b.width() > 0 && b.height() > 0
                    && b.bottom >= sh * 0.84f && b.height() <= sh * 0.14f) {
                Cell c = new Cell();
                c.rect = b;
                c.clickable = true;
                c.selected = node.isSelected();
                CharSequence cd = node.getContentDescription();
                CharSequence tx = node.getText();
                String label = cd != null && cd.length() > 0 ? cd.toString()
                        : (tx != null && tx.length() > 0 ? tx.toString() : null);
                if (label == null) label = childLabel(node);
                c.label = label;
                out.add(c);
            }
            int n = node.getChildCount();
            for (int i = 0; i < n; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) {
                    collectA11y(child, sh, out, budget, screenLoc);
                    try { child.recycle(); } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void collectClickableA11y(AccessibilityNodeInfo node, int sh,
                                             List<AccessibilityNodeInfo> out, int[] budget) {
        if (node == null || budget[0]-- <= 0) return;
        try {
            Rect b = new Rect();
            node.getBoundsInScreen(b);
            boolean clickable = node.isClickable()
                    || hasAction(node, AccessibilityNodeInfo.ACTION_CLICK);
            if (clickable && b.width() > 0 && b.height() > 0
                    && b.bottom >= sh * 0.84f && b.height() <= sh * 0.14f) {
                out.add(AccessibilityNodeInfo.obtain(node));
            }
            int n = node.getChildCount();
            for (int i = 0; i < n; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) {
                    collectClickableA11y(child, sh, out, budget);
                    try { child.recycle(); } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasAction(AccessibilityNodeInfo node, int actionId) {
        try {
            List<AccessibilityNodeInfo.AccessibilityAction> actions = node.getActionList();
            if (actions == null) return false;
            for (int i = 0; i < actions.size(); i++) {
                if (actions.get(i).getId() == actionId) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String childLabel(AccessibilityNodeInfo node) {
        try {
            int n = node.getChildCount();
            for (int i = 0; i < n && i < 8; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child == null) continue;
                CharSequence cd = child.getContentDescription();
                CharSequence tx = child.getText();
                String s = cd != null && cd.length() > 0 ? cd.toString()
                        : (tx != null && tx.length() > 0 ? tx.toString() : null);
                try { child.recycle(); } catch (Throwable ignored) {
                }
                if (s != null) return s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------ 行过滤与组装

    private static Result buildResult(Activity act, List<Cell> raw, int sw, int sh) {
        List<Cell> row = filterRow(act, raw, sw, sh);
        if (row == null) return null;
        int top = Integer.MAX_VALUE;
        int bottom = 0;
        int left = Integer.MAX_VALUE;
        int right = 0;
        Result out = new Result();
        out.rects = new Rect[row.size()];
        out.labels = new String[row.size()];
        for (int i = 0; i < row.size(); i++) {
            Cell c = row.get(i);
            out.rects[i] = c.rect;
            out.labels[i] = c.label;
            if (c.selected) out.selected = i;
            top = Math.min(top, c.rect.top);
            bottom = Math.max(bottom, c.rect.bottom);
            left = Math.min(left, c.rect.left);
            right = Math.max(right, c.rect.right);
        }
        if (right - left < sw * 0.60f) return null;
        if (bottom - top <= 0) return null;
        out.count = row.size();
        out.barTop = top;
        out.barBottom = bottom;
        out.barLeft = left;
        out.barRight = right;
        return out;
    }

    /** 把候选格过滤成「一排」：去重、底边齐、宽度同量级（悬浮按钮靠底边容差排除）。 */
    private static List<Cell> filterRow(Activity act, List<Cell> raw, int sw, int sh) {
        if (raw == null) return null;
        List<Cell> items = new ArrayList<Cell>();
        for (int i = 0; i < raw.size(); i++) {
            Cell c = raw.get(i);
            if (c.rect.width() < sw * 0.06f || c.rect.width() > sw * 0.65f) continue;
            items.add(c);
        }
        Collections.sort(items, new Comparator<Cell>() {
            @Override
            public int compare(Cell a, Cell b) {
                return (b.rect.width() * b.rect.height())
                        - (a.rect.width() * a.rect.height());
            }
        });
        List<Cell> keep = new ArrayList<Cell>();
        for (int i = 0; i < items.size(); i++) {
            Cell c = items.get(i);
            boolean dup = false;
            for (int j = 0; j < keep.size(); j++) {
                if (overlapRatio(c.rect, keep.get(j).rect) > 0.6f) { dup = true; break; }
            }
            if (!dup) keep.add(c);
        }
        if (keep.size() < 3) return null;
        Collections.sort(keep, new Comparator<Cell>() {
            @Override
            public int compare(Cell a, Cell b) {
                return a.rect.left - b.rect.left;
            }
        });
        float den = act.getResources().getDisplayMetrics().density;
        int tol = Math.max(1, (int) (12f * den));
        // 0.2.9：按底边聚类取最大一簇（旧版锚最大底边，带内混进一个底边更低的
        // 列表按钮就会把真格子全过滤掉，Google Play 就是这样探不到行）。
        List<Cell> row = new ArrayList<Cell>();
        for (int i = 0; i < keep.size(); i++) {
            List<Cell> cluster = new ArrayList<Cell>();
            for (int j = 0; j < keep.size(); j++) {
                if (Math.abs(keep.get(j).rect.bottom - keep.get(i).rect.bottom) <= tol) {
                    cluster.add(keep.get(j));
                }
            }
            if (cluster.size() > row.size()) row = cluster;
        }
        if (row.size() < 3 || row.size() > 6) return null;
        int widths = 0;
        for (int i = 0; i < row.size(); i++) widths += row.get(i).rect.width();
        int median = widths / row.size();
        List<Cell> even = new ArrayList<Cell>();
        for (int i = 0; i < row.size(); i++) {
            Cell c = row.get(i);
            if (c.rect.width() < median * 0.55f || c.rect.width() > median * 1.9f) continue;
            even.add(c);
        }
        if (even.size() < 3 || even.size() > 6) return null;
        return even;
    }

    // ------------------------------------------------------------------ 语义树兜底（旧路径）

    private static Result probeSemantics(Activity act, View decor) {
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
            List<Cell> cells = new ArrayList<Cell>();
            collect(root, loc, sh, cells, new int[]{6000});
            lastDiag[2] = cells.size();
            Result out = buildResult(act, cells, sw, sh);
            lastDiag[3] = out == null ? 0 : out.count;
            if (out != null) out.composeView = compose;
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void collect(Object node, int[] loc, int sh, List<Cell> out, int[] budget) {
        if (node == null || budget[0]-- <= 0) return;
        Rect r = boundsOf(node);
        if (r != null && r.width() > 0 && r.height() > 0) {
            Rect win = new Rect(r);
            win.offset(loc[0], loc[1]);
            if (win.bottom >= sh * 0.84f && win.height() <= sh * 0.14f) {
                Cell c = new Cell();
                c.rect = win;
                c.clickable = true;
                c.selected = semanticsSelected(node);
                c.label = semanticsLabel(node);
                out.add(c);
            }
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

    /** 语义配置里的 Selected 属性（反射，读不到当未选中）。 */
    private static boolean semanticsSelected(Object node) {
        try {
            Object config = call(node, "getConfig");
            if (config == null) return false;
            Object key = semanticsKey("Selected");
            if (key == null) return false;
            Method get = find(config.getClass(), "get",
                    Class.forName("androidx.compose.ui.semantics.SemanticsPropertyKey"));
            if (get == null) return false;
            Object v = get.invoke(config, key);
            return v instanceof Boolean && (Boolean) v;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String semanticsLabel(Object node) {
        try {
            Object config = call(node, "getConfig");
            if (config == null) return null;
            String s = semanticsString(config, "ContentDescription");
            if (s != null) return s;
            return semanticsString(config, "Text");
        } catch (Throwable t) {
            return null;
        }
    }

    private static String semanticsString(Object config, String keyName) {
        try {
            Object key = semanticsKey(keyName);
            if (key == null) return null;
            Method get = find(config.getClass(), "get",
                    Class.forName("androidx.compose.ui.semantics.SemanticsPropertyKey"));
            if (get == null) return null;
            Object v = get.invoke(config, key);
            if (v instanceof List) {
                List<?> list = (List<?>) v;
                if (!list.isEmpty()) {
                    Object first = list.get(0);
                    String s = annotatedText(first);
                    if (s != null && s.length() > 0) return s;
                }
            } else if (v != null) {
                String s = annotatedText(v);
                if (s != null && s.length() > 0) return s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String annotatedText(Object v) {
        if (v == null) return null;
        if (v instanceof CharSequence) return v.toString();
        try {
            Object t = call(v, "getText");
            if (t != null) return t.toString();
        } catch (Throwable ignored) {
        }
        return v.toString();
    }

    private static Object semanticsKey(String name) {
        try {
            Class<?> props = Class.forName("androidx.compose.ui.semantics.SemanticsProperties");
            Object inst = props.getField("INSTANCE").get(null);
            Method m = find(props, "get" + name);
            if (m == null) return null;
            return m.invoke(inst);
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

    private static Rect boundsOf(Object node) {
        try {
            Object r = call(node, "getBoundsInRoot");
            Rect out = toRect(r);
            if (out != null) return out;
        } catch (Throwable ignored) {
        }
        try {
            Method m = find(node.getClass(), "getBoundsInRoot", Rect.class);
            if (m != null) {
                Rect fill = new Rect();
                m.invoke(node, fill);
                return fill.isEmpty() ? null : fill;
            }
        } catch (Throwable ignored) {
        }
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
