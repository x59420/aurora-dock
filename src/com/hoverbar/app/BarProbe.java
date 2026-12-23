package com.hoverbar.app;

import android.view.View;
import android.view.ViewGroup;

import java.util.HashSet;
import java.util.Set;

/**
 * 底栏结构探针（0.2.82）。
 *
 * 只干一件事：几何认到底栏时，把这条底栏的**类名 / 资源 id / 控件树 / 尺寸**记一条日志。
 * 用处是把还靠几何认栏的 14 家换成精确类名（用户定的「底栏认栏从几何换类名/资源 id」）——
 * 没有真机、拿不到宿主 xmltree 的情况下，这一条日志就是那 14 家缺的锚点。
 *
 * 走 {@link Glass#log}，和别的 I 级流水同一把闸：
 *   · 详细日志总开关关着 → 一个字都不记（默认态）；
 *   · 设置页「只记这几家」 → 只开哪家记哪家；
 *   · 同一次运行里同一条底栏（类名+id 相同）只记一次，最多 8 条，不刷屏。
 *
 * 不改任何布局、不读像素、不碰显隐，纯读结构。
 */
public final class BarProbe {

    private static final Set<String> SEEN = new HashSet<String>();

    private BarProbe() {
    }

    /**
     * 认栏失败诊断（0.2.85）：四档全落空时记一行，说明
     * 「认栏被调用了没有 / 四档各自差在哪」—— 以前认不到什么都不记，
     * 用户点完 9 家一个探针行都没有，根本分不清是没调用还是没认到。
     *
     * 同一次运行里同一条根容器只记一次（最多 12 条），不会刷屏。
     * detail 由各家 findTabLayout 传进来（哪几档试过、哪档没配置）。
     *
     * 0.2.87：按清单总规矩「认栏失败必须记一行原因并记警告级（详细日志关着也要进上传日志），
     * 不许静默」——原来这条跟探针共用 Glass.verbose() 那把闸（默认详细关着就是一个字不记），
     * 改成 Glass.warnOnce：警告级、不受详细开关限制、同一个 key 一次运行只落一条。
     */
    public static void onMiss(String pkg, android.view.View root, String detail) {
        try {
            if (root == null) return;
            String cls = root.getClass().getName();
            String key = cls + "|" + detail;
            synchronized (MISS_SEEN) {
                if (MISS_SEEN.contains(key)) return;
                if (MISS_SEEN.size() >= 12) return;
                MISS_SEEN.add(key);
            }
            int[] st = geometryStats(root);
            Glass.warnOnce("bar-miss|" + key, "底栏认栏失败 pkg=" + pkg + " 根=" + cls
                    + " 尺寸=" + dp(root, root.getWidth()) + "x" + dp(root, root.getHeight()) + "dp"
                    + " " + detail
                    + " 节点=" + st[0] + " 贴底=" + st[1] + " 宽合格=" + st[2]
                    + " 矮合格=" + st[3] + " 格子候选=" + st[4]);
            Evidence.fail("认栏", 0L, "识别", cls + " " + detail);
        } catch (Throwable ignored) {
        }
    }

    private static final Set<String> MISS_SEEN = new HashSet<String>();

    /** 认栏失败的几何统计：节点数 / 贴底 / 宽合格 / 矮合格 / 四道同时合格。 */
    private static int[] geometryStats(android.view.View root) {
        int nodes = 0, bottom = 0, wide = 0, shortH = 0, cells = 0;
        try {
            int sw = root.getWidth();
            int sh = root.getHeight();
            float d = root.getResources().getDisplayMetrics().density;
            int gap = Math.max((int) (24f * d), 1);
            java.util.ArrayDeque<android.view.View> q = new java.util.ArrayDeque<android.view.View>();
            q.add(root);
            int budget = 1500;
            int[] loc = new int[2];
            while (!q.isEmpty() && budget-- > 0) {
                android.view.View v = q.poll();
                if (v == null) continue;
                nodes++;
                if (v instanceof android.view.ViewGroup) {
                    android.view.ViewGroup g = (android.view.ViewGroup) v;
                    int n = g.getChildCount();
                    if (n >= 3 && n <= 6 && sh > 0) {
                        g.getLocationInWindow(loc);
                        int gh = g.getHeight();
                        boolean b = loc[1] + gh >= sh - gap;
                        boolean w = sw > 0 && g.getWidth() >= (int) (sw * 0.8f);
                        boolean s = gh > 0 && gh <= (int) (sh * 0.22f);
                        if (b) bottom++;
                        if (w) wide++;
                        if (s) shortH++;
                        if (b && w && s) cells++;
                    }
                    for (int i = 0; i < n; i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return new int[]{nodes, bottom, wide, shortH, cells};
    }

    /** 认到一条底栏时调一次；一切异常都吞掉，绝不影响 Dock 本身。 */
    public static void onBar(View bar) {
        if (bar == null) return;
        try {
            if (!Glass.verbose()) return;
            String cls = bar.getClass().getName();
            String id = idName(bar);
            String key = id.length() > 0 ? cls + "#" + id : cls;
            synchronized (SEEN) {
                if (SEEN.contains(key)) return;
                if (SEEN.size() >= 8) return;
                SEEN.add(key);
            }
            ViewGroup g = bar instanceof ViewGroup ? (ViewGroup) bar : null;
            Glass.log("底栏探针 " + key
                    + " 尺寸=" + dp(bar, bar.getWidth()) + "x" + dp(bar, bar.getHeight()) + "dp"
                    + " 子项=" + (g == null ? 0 : g.getChildCount())
                    + " 树=" + tree(bar));
            Evidence.ok("认栏", 0L, "识别", key);
        } catch (Throwable ignored) {
        }
    }

    private static String tree(View bar) {
        if (!(bar instanceof ViewGroup)) return "-";
        ViewGroup g = (ViewGroup) bar;
        StringBuilder sb = new StringBuilder("[");
        int n = Math.min(g.getChildCount(), 6);
        for (int i = 0; i < n; i++) {
            View c = g.getChildAt(i);
            if (c == null) continue;
            if (sb.length() > 1) sb.append("; ");
            sb.append(c.getClass().getSimpleName());
            String cid = idName(c);
            if (cid.length() > 0) sb.append('#').append(cid);
            sb.append(' ').append(dp(c, c.getWidth())).append('x').append(dp(c, c.getHeight()));
            // 再钻一层：图标/文字挂在哪一格（认格子形状用）
            if (c instanceof ViewGroup) {
                ViewGroup cg = (ViewGroup) c;
                int m = Math.min(cg.getChildCount(), 3);
                for (int j = 0; j < m; j++) {
                    View d = cg.getChildAt(j);
                    if (d == null) continue;
                    sb.append('>').append(d.getClass().getSimpleName());
                    String did = idName(d);
                    if (did.length() > 0) sb.append('#').append(did);
                }
            }
        }
        return sb.append(']').toString();
    }

    private static String idName(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return "";
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable t) {
            return "";
        }
    }

    private static int dp(View v, int px) {
        try {
            float d = v.getResources().getDisplayMetrics().density;
            if (d <= 0f) return px;
            return Math.round(px / d);
        } catch (Throwable t) {
            return px;
        }
    }
}
