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
 * 读取路径（0.2.10）：优先语义 Tab 节点（Role.Tab / Selected+OnClick 签名，
 * 进程内反射读语义树最可靠）；再退无障碍节点树（decor 根）；最后退回
 * 语义树通用几何。找画布取面积最大的 AndroidComposeView，不再撞第一块。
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

    /**
     * 最近一次探测的诊断计数：
     * [a11y原始, a11y成行, 语义原始, 语义成行, Tab节点, 主ComposeView面积%]，
     * -1 = 没走那条路。
     */
    static final int[] lastDiag = new int[]{-1, -1, -1, -1, -1, -1};

    /** 最近一次点击走的路径（日志判读用）：语义OnClick / 无障碍Provider / 无障碍节点 / 坐标派发。 */
    static String lastClickPath = "";

    private ComposeProbe() {
    }

    static Result probe(Activity act, View decor) {
        for (int i = 0; i < lastDiag.length; i++) lastDiag[i] = -1;
        // 0.2.10：语义 Tab 节点优先。进程内直接读无障碍虚拟层级并不可靠
        // （getChild 对虚拟子节点经常解析不出来），语义树才是 Compose 宿主
        // 的真实结构；Material3 的 NavigationBarItem 在语义里带 Role.Tab +
        // Selected + OnClick，按这个签名认格子比「底部可点行」准得多。
        Result r = probeSemanticsTabs(act, decor);
        if (r != null) return r;
        r = probeA11y(act, decor);
        if (r != null) return r;
        return probeSemantics(act, decor);
    }

    /**
     * 点击第 index 格（0.2.10 三级）：
     * ① 语义 OnClick 直接调用（不依赖坐标，命中最准）；
     * ② 无障碍 ACTION_CLICK；
     * ③ 合成触摸打到主 ComposeView 的格中心。
     * 返回是否已派发。坐标级兜底（按胶囊均分）在控制器 tapVirtual 里。
     */
    static boolean clickTab(Activity act, View decor, int index) {
        try {
            if (clickTabSemantics(act, decor, index)) {
                lastClickPath = "语义OnClick";
                return true;
            }
            if (clickA11yProvider(act, decor, index)) {
                lastClickPath = "无障碍Provider";
                return true;
            }
            Result r = probeA11y(act, decor);
            if (r != null && r.rects != null && index >= 0 && index < r.rects.length) {
                if (clickA11y(act, decor, index)) {
                    lastClickPath = "无障碍节点";
                    return true;
                }
                View cv = r.composeView != null ? r.composeView : findMainComposeView(decor);
                if (cv == null) return false;
                Rect cell = r.rects[index];
                lastClickPath = "坐标派发";
                return dispatchTap(cv, cell.centerX(), cell.centerY());
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 合成 DOWN/UP 打到 target 的窗口坐标点（wx, wy）。 */
    static boolean dispatchTap(View target, float wx, float wy) {
        try {
            if (target == null || !target.isAttachedToWindow()) return false;
            int[] loc = new int[2];
            target.getLocationInWindow(loc);
            float x = wx - loc[0];
            float y = wy - loc[1];
            long now = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent down = android.view.MotionEvent.obtain(
                    now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            android.view.MotionEvent up = android.view.MotionEvent.obtain(
                    now, now + 48, android.view.MotionEvent.ACTION_UP, x, y, 0);
            // 0.2.11：标明触摸屏来源。Litho 等框架的触摸分发会看 source，
            // obtain 默认值在部分宿主上被当成非触摸事件直接丢掉（点击没反应）。
            down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try {
                target.dispatchTouchEvent(down);
                target.dispatchTouchEvent(up);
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
            View compose = findMainComposeView(decor);
            // 0.2.10：从 decor 根读整棵无障碍树（Litho 等非 Compose 宿主的
            // 虚拟子节点挂在各自的 View 下，从 ComposeView 读会整片漏掉）。
            root = decor.createAccessibilityNodeInfo();
            if (root == null) return null;
            int sh = decor.getHeight();
            int sw = decor.getWidth();
            // 无障碍 bounds 是屏幕坐标，换算回窗口坐标（decor 在屏幕上的偏移）。
            int[] screenLoc = new int[2];
            decor.getLocationOnScreen(screenLoc);
            List<Cell> cells = new ArrayList<Cell>();
            collectA11y(root, sh, cells, new int[]{6000}, screenLoc);
            // 0.2.11：再走一遍各 View 的 AccessibilityNodeProvider 虚拟层级。
            // Litho（Muse/Threads）与 Compose 的虚拟子节点在进程内用
            // node.getChild 解析不出来（要走系统无障碍通道），必须直接问
            // provider 要节点——旧版只走 getChild，这两家永远探不到格子。
            collectA11yProviders(decor, sh, cells, screenLoc);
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
            root = decor.createAccessibilityNodeInfo();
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

    // ------------------------------------------------------------------ 无障碍 Provider 虚拟层级（0.2.11）

    /** 一个 Provider 虚拟节点：点击时要拿 provider + virtualId 调 performAction。 */
    private static final class ProviderNode {
        Object provider;
        int virtualId;
        Rect rect; // 窗口坐标
        String label;
        boolean selected;
    }

    /** 遍历真实 View 树，对每个带无障碍委托的 View 收集其虚拟层级里的底部格子。 */
    private static void collectA11yProviders(View decor, int sh, List<Cell> out, int[] screenLoc) {
        List<ProviderNode> nodes = collectProviderNodes(decor, sh, screenLoc);
        for (int i = 0; i < nodes.size(); i++) {
            ProviderNode pn = nodes.get(i);
            Cell c = new Cell();
            c.rect = pn.rect;
            c.label = pn.label;
            c.selected = pn.selected;
            c.clickable = true;
            out.add(c);
        }
    }

    /** 用 Provider 的 performAction 点第 index 格（虚拟层级的正规点击通道）。 */
    private static boolean clickA11yProvider(Activity act, View decor, int index) {
        try {
            if (decor == null) return false;
            int[] screenLoc = new int[2];
            decor.getLocationOnScreen(screenLoc);
            List<ProviderNode> nodes = collectProviderNodes(decor, decor.getHeight(), screenLoc);
            if (nodes.isEmpty()) return false;
            List<Cell> cells = new ArrayList<Cell>();
            for (int i = 0; i < nodes.size(); i++) {
                Cell c = new Cell();
                c.rect = nodes.get(i).rect;
                c.clickable = true;
                cells.add(c);
            }
            List<Cell> row = filterRow(act, cells, decor.getWidth(), decor.getHeight());
            if (row == null || index < 0 || index >= row.size()) return false;
            Rect want = row.get(index).rect;
            for (int i = 0; i < nodes.size(); i++) {
                ProviderNode pn = nodes.get(i);
                if (!pn.rect.equals(want)) continue;
                Method perform = find(pn.provider.getClass(), "performAction",
                        int.class, int.class, android.os.Bundle.class);
                if (perform == null) return false;
                Object r = perform.invoke(pn.provider, pn.virtualId,
                        AccessibilityNodeInfo.ACTION_CLICK, null);
                return r instanceof Boolean && (Boolean) r;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static List<ProviderNode> collectProviderNodes(View decor, int sh, int[] screenLoc) {
        List<ProviderNode> out = new ArrayList<ProviderNode>();
        try {
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 1500;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                Object provider = accessibilityProvider(v);
                if (provider != null) {
                    collectVirtual(provider, -1, sh, out, new int[]{4000}, screenLoc, 0);
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void collectVirtual(Object provider, int virtualId, int sh,
                                       List<ProviderNode> out, int[] budget,
                                       int[] screenLoc, int depth) {
        if (provider == null || budget[0]-- <= 0 || depth > 40) return;
        AccessibilityNodeInfo node = null;
        try {
            Method create = find(provider.getClass(), "createAccessibilityNodeInfo", int.class);
            if (create == null) return;
            Object o = create.invoke(provider, virtualId);
            if (!(o instanceof AccessibilityNodeInfo)) return;
            node = (AccessibilityNodeInfo) o;
            Rect b = new Rect();
            node.getBoundsInScreen(b);
            b.offset(-screenLoc[0], -screenLoc[1]);
            boolean clickable = node.isClickable()
                    || hasAction(node, AccessibilityNodeInfo.ACTION_CLICK);
            if (clickable && b.width() > 0 && b.height() > 0
                    && b.bottom >= sh * 0.84f && b.height() <= sh * 0.14f) {
                ProviderNode pn = new ProviderNode();
                pn.provider = provider;
                pn.virtualId = virtualId;
                pn.rect = b;
                pn.selected = node.isSelected();
                CharSequence cd = node.getContentDescription();
                CharSequence tx = node.getText();
                pn.label = cd != null && cd.length() > 0 ? cd.toString()
                        : (tx != null && tx.length() > 0 ? tx.toString() : null);
                out.add(pn);
            }
            long[] childIds = childNodeIds(node);
            if (childIds != null) {
                for (int i = 0; i < childIds.length; i++) {
                    int childVirtualId = (int) (childIds[i] >> 32);
                    collectVirtual(provider, childVirtualId, sh, out, budget, screenLoc, depth + 1);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (node != null) {
                try { node.recycle(); } catch (Throwable ignored) {
                }
            }
        }
    }

    /** AccessibilityNodeInfo 的子节点 id 数组（mChildNodeIds，进程内遍历虚拟层级只能反射拿）。 */
    private static long[] childNodeIds(AccessibilityNodeInfo node) {
        try {
            java.lang.reflect.Field f = AccessibilityNodeInfo.class
                    .getDeclaredField("mChildNodeIds");
            f.setAccessible(true);
            Object v = f.get(node);
            if (v instanceof long[]) return (long[]) v;
            if (v instanceof java.util.List) {
                java.util.List<?> list = (java.util.List<?>) v;
                long[] ids = new long[list.size()];
                for (int i = 0; i < list.size(); i++) {
                    Object e = list.get(i);
                    ids[i] = e instanceof Number ? ((Number) e).longValue() : 0L;
                }
                return ids;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** View 的 AccessibilityNodeProvider（经无障碍委托反射拿；没有返回 null）。 */
    private static Object accessibilityProvider(View v) {
        try {
            Object delegate = call(v, "getAccessibilityDelegate");
            if (delegate == null) return null;
            Method m = find(delegate.getClass(), "getAccessibilityNodeProvider", View.class);
            if (m == null) return null;
            return m.invoke(delegate, v);
        } catch (Throwable t) {
            return null;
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

    // ------------------------------------------------------------------ 语义 Tab 节点（0.2.10 主路径）

    /** 一个语义 Tab 节点：节点对象留着给 OnClick 调用用。 */
    private static final class TabNode {
        Object node;
        Rect rect;
        String label;
        boolean selected;
        boolean hasSelected;
        boolean hasOnClick;
    }

    /**
     * 按 Material3 导航格子的语义签名认底栏：Role.Tab，或「带 Selected 且带
     * OnClick」。Spotify / X 的自定义底栏格子同样挂 selectable 语义
     * （Role.Tab + Selected），这一条签名覆盖绝大多数 Compose 底栏；
     * 认不到再退回通用行探测。
     */
    private static Result probeSemanticsTabs(Activity act, View decor) {
        try {
            if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return null;
            View compose = findMainComposeView(decor);
            if (compose == null) return null;
            List<TabNode> tabs = collectTabNodes(compose, decor);
            lastDiag[4] = tabs == null ? 0 : tabs.size();
            if (tabs == null || tabs.size() < 3) return null;
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            List<Cell> cells = new ArrayList<Cell>();
            for (int i = 0; i < tabs.size(); i++) {
                TabNode t = tabs.get(i);
                Cell c = new Cell();
                c.rect = t.rect;
                c.label = t.label;
                c.selected = t.selected;
                c.clickable = true;
                cells.add(c);
            }
            Result out = buildResult(act, cells, sw, sh);
            if (out != null) out.composeView = compose;
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 直接调用第 index 个 Tab 节点的语义 OnClick（不依赖坐标）。 */
    private static boolean clickTabSemantics(Activity act, View decor, int index) {
        try {
            if (decor == null) return false;
            View compose = findMainComposeView(decor);
            if (compose == null) return false;
            List<TabNode> tabs = collectTabNodes(compose, decor);
            if (tabs == null || index < 0 || index >= tabs.size()) return false;
            Object config = call(tabs.get(index).node, "getConfig");
            if (config == null) return false;
            Object onClick = configGetOrNull(config, "OnClick");
            if (onClick == null) return false;
            Method invoke = find(onClick.getClass(), "invoke");
            if (invoke == null) return false;
            Object r = invoke.invoke(onClick);
            return !(r instanceof Boolean) || (Boolean) r;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 收集语义 Tab 节点：合并树优先，不够 3 个再看未合并树。返回按 left 排序、去重后的列表。 */
    private static List<TabNode> collectTabNodes(View compose, View decor) {
        try {
            Object owner = call(compose, "getSemanticsOwner");
            if (owner == null) return null;
            int[] loc = new int[2];
            compose.getLocationInWindow(loc);
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            List<TabNode> best = null;
            String[] roots = new String[]{"getRootSemanticsNode", "getUnmergedRootSemanticsNode"};
            for (int i = 0; i < roots.length; i++) {
                Object root = call(owner, roots[i]);
                if (root == null) continue;
                List<TabNode> found = new ArrayList<TabNode>();
                collectTabs(root, loc, sw, sh, found, new int[]{8000});
                List<TabNode> dedup = dedupTabs(found);
                if (best == null || dedup.size() > best.size()) best = dedup;
                if (best.size() >= 3) break;
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void collectTabs(Object node, int[] loc, int sw, int sh,
                                    List<TabNode> out, int[] budget) {
        if (node == null || budget[0]-- <= 0) return;
        try {
            Rect r = boundsOf(node);
            if (r != null && r.width() > 0 && r.height() > 0) {
                Rect win = new Rect(r);
                win.offset(loc[0], loc[1]);
                if (win.bottom >= sh * 0.80f && win.height() <= sh * 0.16f
                        && win.width() >= sw * 0.05f && win.width() <= sw * 0.70f) {
                    Object config = call(node, "getConfig");
                    if (config != null) {
                        boolean roleTab = isRoleTab(config);
                        Object sel = configGetOrNull(config, "Selected");
                        boolean hasOnClick = configGetOrNull(config, "OnClick") != null;
                        if (roleTab || (sel instanceof Boolean && hasOnClick)) {
                            TabNode t = new TabNode();
                            t.node = node;
                            t.rect = win;
                            t.hasSelected = sel instanceof Boolean;
                            t.selected = t.hasSelected && (Boolean) sel;
                            t.hasOnClick = hasOnClick;
                            t.label = semanticsLabel(node);
                            if (t.label == null) t.label = descendantText(node, 3);
                            out.add(t);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        List<?> kids = childrenOf(node);
        if (kids != null) {
            for (int i = 0; i < kids.size(); i++) {
                try {
                    collectTabs(kids.get(i), loc, sw, sh, out, budget);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static List<TabNode> dedupTabs(List<TabNode> found) {
        List<TabNode> sorted = new ArrayList<TabNode>(found);
        Collections.sort(sorted, new Comparator<TabNode>() {
            @Override
            public int compare(TabNode a, TabNode b) {
                return (b.rect.width() * b.rect.height())
                        - (a.rect.width() * a.rect.height());
            }
        });
        List<TabNode> keep = new ArrayList<TabNode>();
        for (int i = 0; i < sorted.size(); i++) {
            TabNode t = sorted.get(i);
            boolean dup = false;
            for (int j = 0; j < keep.size(); j++) {
                if (overlapRatio(t.rect, keep.get(j).rect) > 0.6f) { dup = true; break; }
            }
            if (!dup) keep.add(t);
        }
        Collections.sort(keep, new Comparator<TabNode>() {
            @Override
            public int compare(TabNode a, TabNode b) {
                return a.rect.left - b.rect.left;
            }
        });
        return keep;
    }

    /** Role 是不是 Tab（Role.Tab 的 value = 4；读不到 value 就看 toString）。 */
    private static boolean isRoleTab(Object config) {
        try {
            Object role = configGetOrNull(config, "Role");
            if (role == null) return false;
            try {
                java.lang.reflect.Field f = role.getClass().getField("value");
                Object v = f.get(role);
                if (v instanceof Number) return ((Number) v).intValue() == 4;
            } catch (Throwable ignored) {
            }
            String s = String.valueOf(role);
            return s.equals("Tab") || s.endsWith(".Tab");
        } catch (Throwable t) {
            return false;
        }
    }

    /** 子孙节点里的第一段文本（格子文案常挂在子 Text 节点上）。 */
    private static String descendantText(Object node, int depth) {
        if (node == null || depth < 0) return null;
        try {
            List<?> kids = childrenOf(node);
            if (kids == null) return null;
            for (int i = 0; i < kids.size(); i++) {
                String s = semanticsLabel(kids.get(i));
                if (s != null && s.length() > 0) return s;
                s = descendantText(kids.get(i), depth - 1);
                if (s != null && s.length() > 0) return s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** SemanticsConfiguration.getOrNull（缺失返回 null，不抛）；没有这个方法再退 get+吞异常。 */
    private static Object configGetOrNull(Object config, String keyName) {
        try {
            Object key = semanticsKey(keyName);
            if (key == null) return null;
            Class<?> keyClass = Class.forName("androidx.compose.ui.semantics.SemanticsPropertyKey");
            Method getOrNull = find(config.getClass(), "getOrNull", keyClass);
            if (getOrNull != null) return getOrNull.invoke(config, key);
            Method get = find(config.getClass(), "get", keyClass);
            if (get == null) return null;
            try {
                return get.invoke(config, key);
            } catch (Throwable t) {
                return null;
            }
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ 语义树兜底（旧路径）

    private static Result probeSemantics(Activity act, View decor) {
        try {
            if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return null;
            View compose = findMainComposeView(decor);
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
            Object v = configGetOrNull(config, "Selected");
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
            Object v = configGetOrNull(config, keyName);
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

    /**
     * 找承载整屏 UI 的那块 Compose 画布（0.2.10）：取面积最大的
     * AndroidComposeView。旧版 BFS 撞到第一块就返回——Play / Spotify 页面里
     * 嵌着小块 ComposeView（卡片、横幅），探错画布自然探不到底栏。
     * 面积占比记进 lastDiag[5]，日志里能直接看出找对没有。
     */
    static View findMainComposeView(View root) {
        try {
            if (root == null) return null;
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(root);
            View best = null;
            long bestArea = -1;
            View loose = null;
            long looseArea = -1;
            int budget = 3000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null) continue;
                String cn = v.getClass().getName();
                long area = (long) Math.max(0, v.getWidth()) * Math.max(0, v.getHeight());
                if (cn.contains("AndroidComposeView")) {
                    if (area > bestArea) { bestArea = area; best = v; }
                } else if (hasMethod(v.getClass(), "getSemanticsOwner")) {
                    if (area > looseArea) { looseArea = area; loose = v; }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
            View out = best != null ? best : loose;
            long decorArea = (long) Math.max(1, root.getWidth()) * Math.max(1, root.getHeight());
            lastDiag[5] = out == null ? 0
                    : (int) (100L * (long) out.getWidth() * (long) out.getHeight() / decorArea);
            return out;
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
