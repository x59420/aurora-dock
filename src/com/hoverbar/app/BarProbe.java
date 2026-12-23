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
