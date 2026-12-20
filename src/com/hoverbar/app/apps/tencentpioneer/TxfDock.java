package com.hoverbar.app.apps.tencentpioneer;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

/**
 * 腾讯先锋（0.1.154，单独文件）。
 *
 * 日志「底栏命中链」给出的答案：底栏位置盖着一层**纯 View**
 * （1280x191 @2516、自带 ColorDrawable、alpha 1.0），底栏自己已压到 0，
 * 但这一层兄弟没被摘 —— 屏幕上那条底色就是它。
 *
 * 这里只做这一件事：把「和底栏同框、带纯色背景、不是底栏本身」的那层背景摘掉，
 * 每轮确认（宿主会把它写回来）。让位仍走 0.1.55 原版 takeOverBand55。
 */
public final class TxfDock {

    private TxfDock() {}

    public static boolean onTick(Activity act, TxfDockController.Holder h) {
        if (h == null || h.bar == null) return true;
        try {
            TxfDockController.takeOverBand55(act, h);
            clearBarTwin(h);
        } catch (Throwable ignored) {
        }
            return true;
    }

    /** 摘掉「和底栏同框」的那层纯色兄弟。 */
    private static void clearBarTwin(TxfDockController.Holder h) {
        try {
            ViewGroup bar = h.bar;
            Rect br = TxfDockController.windowRectOf(bar);
            if (br.width() <= 0 || br.height() <= 0) return;
            View root = bar.getRootView();
            if (!(root instanceof ViewGroup)) return;
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add((ViewGroup) root);
            int budget = 4000;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v == bar) continue;
                try {
                    if (v == h.layer.view()) continue;
                } catch (Throwable ignored) {
                }
                try {
                    if (v.getVisibility() != View.VISIBLE) continue;
                    if (v.getBackground() == null) {
                        if (v instanceof ViewGroup) pushChildren(q, (ViewGroup) v);
                        continue;
                    }
                    Rect r = TxfDockController.windowRectOf(v);
                    // 0.1.155：命中链里那层是 1280x191@2516，而底栏是 @2581 —— 差 65px，
                    // 严格的「同框」判据把它排除了。改成按重叠比例：同宽 + 高度相近 + 与底栏纵向重叠 >60%。
                    int overlapTop = Math.max(r.top, br.top);
                    int overlapBottom = Math.min(r.bottom, br.bottom);
                    int overlap = Math.max(0, overlapBottom - overlapTop);
                    boolean sameBand = Math.abs(r.width() - br.width()) <= 8
                            && r.height() <= (int) (br.height() * 1.8f)
                            && overlap >= br.height() * 0.6f;
                    if (sameBand && !isContentCard(v, bar)) {
                        v.setBackground(null);
                        com.hoverbar.app.Glass.log("Dock:腾讯先锋摘掉底栏同框底色层 " + v.getClass().getSimpleName()
                                + " " + r.width() + "x" + r.height());
                    }
                    if (v instanceof ViewGroup) pushChildren(q, (ViewGroup) v);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }


    /** 内容卡片：高过 Dock(72dp)、带文字/图标/可点子项、非底栏祖先（2026-12-18 补遗漏）。 */
    private static boolean isContentCard(View v, View bar) {
        try {
            float d = v.getResources().getDisplayMetrics().density;
            if (!(v instanceof ViewGroup) || v.getHeight() <= 72f * d) return false;
            if (bar != null) {
                android.view.ViewParent p = bar.getParent();
                while (p instanceof View) {
                    if (p == v) return false;
                    p = ((View) p).getParent();
                }
            }
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(v);
            int budget = 160;
            while (!q.isEmpty() && budget-- > 0) {
                View c = q.poll();
                if (c != v && (c instanceof android.widget.TextView
                        || c instanceof android.widget.ImageView || c.isClickable())) return true;
                if (c instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) c;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void pushChildren(java.util.ArrayDeque<View> q, ViewGroup g) {
        for (int i = 0, n = g.getChildCount(); i < n; i++) q.add(g.getChildAt(i));
    }
}
