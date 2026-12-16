package com.aurora.dock.apps.youtube;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;



import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.ChromeKit.*;
import com.aurora.dock.Glass;

/**
 * YouTube 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class YoutubeChrome {

    private YoutubeChrome() {}

    // ------------------------------------------------------------------ ③ YouTube

    private static final class YtState {
        ViewGroup page;
        int baseMargin;
        int extension;
        long lastScan;
        final WeakHashMap<View, Integer> paddings = new WeakHashMap<View, Integer>();
    }

    private static final WeakHashMap<Activity, YtState> YT = new WeakHashMap<Activity, YtState>();

    /**
     * YouTube Shorts：Shorts 的根是 reel_watch_fragment_root，它上面还有一层
     * pane_fragment_container 把底栏高度当成 paddingBottom 留着。
     *
     * LiquidTab（YouTubeShortsLayout）两步：
     *  - 先把 pane_fragment_container 的下内边距（= 底栏高度）归零；
     *  - 再算「页面底边到内容区底边」的差，把 Shorts 根的下边距按这个差往下延（不超过内容区的四分之一），
     *    这样解码层的位置不动，只是底下那截占位被吃掉。
     */
    /**
     * YouTube —— 0.1.71（用户第 2 条）：**Shorts 页不再下沉**。
     *
     * 0.1.70 照 LiquidTab 的 YouTubeShortsLayout 把 Shorts 根的下边距往下延、
     * 把 pane_fragment_container 的 paddingBottom 归零，页面向下铺满 ——
     * 用户看到的就是「Shorts 界面整个往下沉」。现在这两条都不做：
     * Shorts 页保持原生布局一个像素不动，玻璃就浮在它上面。
     * （以前延过的先按原值还回去，避免热更新时旧值留在页面上。）
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        YtState st = YT.get(act);
        if (st == null) return;
        restoreYt(st);
    }

    private static void restoreYt(YtState st) {
        try {
            for (View v : st.paddings.keySet()) {
                Integer p = st.paddings.get(v);
                if (v != null && p != null && v.getPaddingBottom() != p) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), p);
                }
            }
            st.paddings.clear();
            View page = st.page;
            if (page != null) {
                ViewGroup.LayoutParams lp = page.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                    if (m.bottomMargin != st.baseMargin) {
                        m.bottomMargin = st.baseMargin;
                        page.setLayoutParams(m);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        st.page = null;
        st.extension = 0;
    }


    // ------------------------------------------------------------------ 评论弹层与保留判据（0.2.5 从 GlassDockController 搬入）

    private static final class SheetState {
        boolean held;
        long holdUntil;
        long scanAt;
    }

    private static final WeakHashMap<Activity, SheetState> SHEETS = new WeakHashMap<Activity, SheetState>();

    private static final ThreadLocal<int[]> LOC_A = new ThreadLocal<int[]>() {
        @Override protected int[] initialValue() { return new int[2]; }
    };
    private static final ThreadLocal<int[]> LOC_B = new ThreadLocal<int[]>() {
        @Override protected int[] initialValue() { return new int[2]; }
    };

    /**
     * YouTube 的评论区 / 底部弹层是不是开在最上面（0.1.71）。
     *
     * 认法按结构，不认某一个固定类名：
     *   · 资源名里带 engagement_panel / bottom_sheet（YouTube 的评论区就是 engagement_panel），
     *     或者类名里带 BottomSheet；
     *   · 可见、够宽（≥85% 屏宽）、够高（≥15% 屏高）、底边压在屏幕下部。
     *
     * 这三条同时成立时，屏幕上最下面那一块就是它 —— Dock 绝不能浮在它上面。
     */
    public static boolean sheetOpen(Activity act, View decor, View bar,
                                  View shield, View layerView) {
        if (!(decor instanceof ViewGroup)) return false;
        SheetState st = act == null ? null : SHEETS.get(act);
        if (st == null && act != null) {
            st = new SheetState();
            SHEETS.put(act, st);
        }
        try {
            int sw = decor.getWidth();
            int sh = decor.getHeight();
            if (sw <= 0 || sh <= 0) return false;
            // 扫一次不便宜（YouTube 是 Litho，树很大）：200ms 一轮 + 认到之后粘 1.5 秒。
            long now = SystemClock.uptimeMillis();
            if (st != null) {
                if (st.holdUntil > now) return true;
                if (now - st.scanAt < 200L) return st.held;
                st.scanAt = now;
            }
            ArrayDeque<View> q = new ArrayDeque<View>();
            q.add(decor);
            int budget = 6000;
            boolean backTopLeft = false;
            boolean subscribe = false;
            while (!q.isEmpty() && budget-- > 0) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v == shield) continue;
                if (layerView != null && v == layerView) continue;
                String idName = "";
                try {
                    if (v.getId() != View.NO_ID) {
                        idName = v.getResources().getResourceEntryName(v.getId());
                    }
                } catch (Throwable ignored) {
                }
                // 他人主页：左上返回 + 上半屏「订阅」按钮。contentPageSwapped
                // 几何指纹认不到时（页高不足 86%/基线含同类层）靠这条收 Dock；
                // Shorts 只有订阅 pill 没有左上返回，不误收。
                try {
                    CharSequence cd = v.getContentDescription();
                    Rect vr = (cd != null || v instanceof TextView) ? rectIn(v, decor) : null;
                    if (cd != null && vr.left < sw * 0.2f && vr.top < sh * 0.15f
                            && (cd.toString().contains("返回") || cd.toString().contains("Back")
                            || cd.toString().contains("Navigate up"))) backTopLeft = true;
                    if (v instanceof TextView && vr.top < sh * 0.5f) {
                        CharSequence t = ((TextView) v).getText();
                        if (t != null && ("订阅".equals(t.toString().trim())
                                || "Subscribe".equals(t.toString().trim()))) subscribe = true;
                    }
                    if (backTopLeft && subscribe) {
                        if (st != null) { st.held = true; st.holdUntil = now + 1500L; }
                        Glass.log("Dock:YouTube 他人主页（返回+订阅），收 Dock");
                        return true;
                    }
                } catch (Throwable ignored) {
                }
                String cls = v.getClass().getSimpleName();
                boolean looksSheet = (idName != null
                        && (idName.contains("engagement_panel") || idName.contains("bottom_sheet")))
                        || (cls != null && cls.contains("BottomSheet"));
                if (looksSheet) {
                    Rect r = rectIn(v, decor);
                    if (r.width() >= sw * 0.85f && r.height() >= sh * 0.15f
                            && r.bottom >= sh * 0.90f && r.top > sh * 0.10f) {
                        if (st != null) {
                            st.held = true;
                            st.holdUntil = now + 1500L;
                        }
                        return true;
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        if (st != null) st.held = false;
        return false;
    }

    public static Boolean retainWhenNativeHidden(View decor, View bar) {
        if (decor == null) return null;
        try {
            View shorts = findByEntryName(decor, "reel_watch_fragment_root");
            if (shorts != null && shorts.isShown() && shorts.getHeight() > 0) return Boolean.TRUE;

            int sel = selectedIndexOf(bar);
            if (sel != 0) return null;
            View watch = findByEntryName(decor,
                    "next_gen_watch_layout_no_player_fragment_container");
            if (watch == null || !watch.isShown()) return Boolean.TRUE;
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * YouTube 当前选中格（4 格：首页/Shorts/＋/你，认不出来返回 -1）。
     * 不能只收集 isSelected 的 View 再排序取位次：正常只有一个选中格，
     * 位次恒为 0，retain 的 sel != 0 门票永远放行（与淘宝/拼多多/平台层
     * 刚修的同病）。改按选中 View 中心在底栏宽度里的位置算格号。
     */
    private static int selectedIndexOf(View bar) {
        final int count = 4;
        if (bar == null || bar.getWidth() <= 0) return -1;
        try {
            final ArrayList<View> hits = new ArrayList<View>();
            collectSelectedViews(bar, hits, 0);
            if (hits.isEmpty()) return -1;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            final ArrayList<Integer> centers = new ArrayList<Integer>();
            for (int i = 0; i < hits.size(); i++) {
                View v = hits.get(i);
                if (v == bar || v.getWidth() > bar.getWidth() * 2 / count) continue;
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                centers.add(loc[0] + v.getWidth() / 2);
            }
            if (centers.isEmpty()) return -1;
            java.util.Collections.sort(centers);
            int center = centers.get(centers.size() / 2);
            int idx = (center - barLoc[0]) * count / bar.getWidth();
            if (idx < 0) idx = 0;
            if (idx > count - 1) idx = count - 1;
            return idx;
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void collectSelectedViews(View v, ArrayList<View> out, int depth) {
        if (v == null || depth > 4) return;
        if (v.isSelected() && v.getWidth() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectSelectedViews(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static Rect rectIn(View v, View root) {
        int[] vl = LOC_A.get();
        int[] rl = LOC_B.get();
        try {
            v.getLocationInWindow(vl);
            root.getLocationInWindow(rl);
        } catch (Throwable ignored) {
        }
        return new Rect(vl[0] - rl[0], vl[1] - rl[1],
                vl[0] - rl[0] + v.getWidth(), vl[1] - rl[1] + v.getHeight());
    }

    /** 按资源 entry 名找视图（YouTube 那几个 id 是稳定的资源名）。 */
    private static View findByEntryName(View root, String entry) {
        if (!(root instanceof ViewGroup)) return null;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if (v.getId() != View.NO_ID) {
                try {
                    if (entry.equals(v.getResources().getResourceEntryName(v.getId()))) return v;
                } catch (Throwable ignored) {
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return null;
    }
}
