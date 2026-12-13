package com.aurora.dock.apps;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * 各家里共用的页面小工具（0.2.0）。
 *
 * 只放「跟哪一家无关」的东西：读选中格、读文字、找父链、找 id / 名字。
 * 只属于某一家的逻辑一律在 hosts/&lt;app&gt;/ 里。
 */
public final class ChromeKit {

    private ChromeKit() {}

    // ------------------------------------------------------------------ 公共小工具

    /** 底栏里当前选中的那一格（原生底栏都有 isSelected，按水平中心排序就是页签顺序）。 */
    public static int selectedIndex(View bar) {
        try {
            final ArrayList<View> hits = new ArrayList<View>();
            collectSelected(bar, hits, 0);
            if (hits.isEmpty()) return -1;
            final ArrayList<int[]> centers = new ArrayList<int[]>();
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                centers.add(new int[]{loc[0] + v.getWidth() / 2, i});
            }
            java.util.Collections.sort(centers, new java.util.Comparator<int[]>() {
                @Override
                public int compare(int[] a, int[] b) {
                    return a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0);
                }
            });
            for (int i = 0; i < centers.size(); i++) {
                if (centers.get(i)[1] == 0) return i;
            }
            return centers.size() == 1 ? 0 : -1;
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /**
     * 底栏里当前选中那一格的文字（读不到就返回 null）。
     *
     * 拼多多 / 番茄这类自绘底栏的选中标记经常读不到，但文字几乎总在 ——
     * 「聊天 / 个人中心 / 领券」这些页签按文字认最稳。
     */
    public static String selectedLabelText(View bar) {
        try {
            final ArrayList<View> hits = new ArrayList<View>();
            collectSelected(bar, hits, 0);
            if (hits.isEmpty()) return null;
            final ArrayList<int[]> centers = new ArrayList<int[]>();
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                centers.add(new int[]{loc[0] + v.getWidth() / 2, i});
            }
            java.util.Collections.sort(centers, new java.util.Comparator<int[]>() {
                @Override
                public int compare(int[] a, int[] b) {
                    return a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0);
                }
            });
            String text = textOf(hits.get(centers.get(0)[1]));
            if (text != null && text.length() > 0) return text;
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static View prevSibling(View v) {
        try {
            ViewParent p = v == null ? null : v.getParent();
            if (!(p instanceof ViewGroup)) return null;
            ViewGroup g = (ViewGroup) p;
            int idx = g.indexOfChild(v);
            for (int i = idx - 1; i >= 0; i--) {
                View c = g.getChildAt(i);
                if (c != null && c.getVisibility() != View.GONE && c.getWidth() > 0) return c;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 这一格里的文字（优先 TextView，其次 contentDescription）。 */    private static String textOf(View v) {
        if (v == null) return null;
        try {
            if (v instanceof android.widget.TextView) {
                CharSequence cs = ((android.widget.TextView) v).getText();
                if (cs != null && cs.length() > 0) return cs.toString();
            }
            CharSequence cd = v.getContentDescription();
            if (cd != null && cd.length() > 0) return cd.toString();
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    String t = textOf(g.getChildAt(i));
                    if (t != null && t.length() > 0) return t;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void collectSelected(View v, ArrayList<View> out, int depth) {
        if (v == null || depth > 4) return;
        if (v.isSelected() && v.getWidth() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectSelected(g.getChildAt(i), out, depth + 1);
        }
    }

    public static View findByIdName(ViewGroup parent, String idName, int depth) {
        if (parent == null || depth > 12) return null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null) continue;
            if (nameOf(c).equals(idName)) return c;
            if (c instanceof ViewGroup) {
                View hit = findByIdName((ViewGroup) c, idName, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    public static View findByName(ViewGroup parent, String name, int depth) {
        if (parent == null || depth > 12) return null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null) continue;
            if (nameOf(c).equals(name)) return c;
            if (c instanceof ViewGroup) {
                View hit = findByName((ViewGroup) c, name, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    public static View findByNameInAncestors(View start, String name) {
        View cur = start;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            if (nameOf(cur).equals(name)) return cur;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return null;
    }

    public static ArrayList<View> ancestorsOf(View start, View stopAt) {
        ArrayList<View> out = new ArrayList<View>();
        View cur = start;
        int guard = 0;
        while (cur != null && guard++ < 24) {
            out.add(cur);
            if (cur == stopAt) break;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return out;
    }

    /** 资源名（没有 id 或取不到就返回空串）。 */
    public static String nameOf(View v) {
        try {
            if (v == null || v.getId() == View.NO_ID) return "";
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable t) {
            return "";
        }
    }
}
