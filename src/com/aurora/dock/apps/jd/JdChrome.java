package com.aurora.dock.apps.jd;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.aurora.dock.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * 京东购物车底部结算栏上抬（用户截图：全选/合计/去结算栏被 Dock 压住）。
 * 几何+文字判据认结算栏（整宽、底边落进 Dock 带、子树带「去结算/全选」），
 * translationY 抬到 Dock 上沿上方 4dp，触摸跟随、不动原生布局；
 * 布局监听同帧扫描，切页不再命中时还原。
 */
public final class JdChrome {

    private JdChrome() {}

    private static final class State {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        int diagN = -1;
        String diagSig = "";
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        scan(act, bar, origBarH, st);
        final State fst = st;
        if (!st.layoutHooked) {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor != null) {
                st.layoutHooked = true;
                try {
                    decor.getViewTreeObserver().addOnGlobalLayoutListener(
                            new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                                @Override public void onGlobalLayout() {
                                    scan(act, bar, origBarH, fst);
                                }
                            });
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void scan(Activity act, ViewGroup bar, int origBarH, State st) {
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barLoc[1] <= 0 || barH <= 0) {
                String sig = "badbar:" + barLoc[1] + "/" + barH + "/" + origBarH;
                if (!sig.equals(st.diagSig)) {
                    st.diagSig = sig;
                    Glass.log("Dock:京东结算栏未扫 barLocY=" + barLoc[1]
                            + " barH=" + barH + " origBarH=" + origBarH);
                }
                return;
            }
            // 原生底栏若被压成 0 高，loc 是底边不是上沿：按「底边 − 原栏高」
            // 还原上沿再算 Dock 上沿（同贴吧/淘宝，栏高正常时等值）。
            int barTop = barLoc[1] + bar.getHeight() - barH;
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (140f * d);

            // 深搜 + 底带剪枝：京东页面树很大，旧 BFS 4000 上限可能还没走到
            // 结算栏所在分支就耗尽（门票开了也抬不起来）。只沿「够得着底带」
            // 的分支往下走，整高容器始终放行。
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.push(root);
            java.util.HashSet<View> matched = new java.util.HashSet<View>();
            int visited = 0;
            String nearMiss = "";
            while (!stack.isEmpty() && visited++ < 8000) {
                View v = stack.pop();
                if (v == null || v == bar) continue;
                if (v != root && v.getHeight() < rootH * 0.5f) {
                    int[] vl = new int[2];
                    v.getLocationInWindow(vl);
                    Float pv = st.lifted.get(v);
                    int rawBottomV = vl[1] + v.getHeight()
                            + (pv == null ? 0 : (int) pv.floatValue());
                    if (rawBottomV < dockTop - 170f * d) continue;
                }
                if (isCheckoutBar(v, rootW, rootH, dockTop, d)) {
                    int[] loc = new int[2];
                    v.getLocationInWindow(loc);
                    Float prev = st.lifted.get(v);
                    float curLift = prev == null ? 0f : prev.floatValue();
                    int rawBottom = loc[1] + v.getHeight() + (int) curLift;
                    int lift = rawBottom - targetBottom;
                    if (lift > maxLift) lift = maxLift;
                    if (lift >= (int) (4f * d)) {
                        if (v.getTranslationY() != -lift) v.setTranslationY(-lift);
                        st.lifted.put(v, (float) lift);
                        matched.add(v);
                        continue;
                    }
                }
                if (nearMiss.isEmpty() && v.getWidth() >= rootW * 0.55f
                        && v.getHeight() >= 28f * d && v.getHeight() <= 170f * d
                        && (hasText(v, "结算") || hasText(v, "全选"))) {
                    int[] nl = new int[2];
                    v.getLocationInWindow(nl);
                    nearMiss = v.getClass().getSimpleName() + " w=" + v.getWidth()
                            + " h=" + v.getHeight() + " bottom=" + (nl[1] + v.getHeight());
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) stack.push(g.getChildAt(i));
                }
            }
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                Float lift = st.lifted.remove(v);
                if (lift != null && v.getTranslationY() == -lift.floatValue()) {
                    v.setTranslationY(0f);
                }
            }
            String sig = matched.size() + "|" + nearMiss + "|" + dockTop;
            if (st.diagN != matched.size() || !sig.equals(st.diagSig)) {
                st.diagN = matched.size();
                st.diagSig = sig;
                Glass.log("Dock:京东结算栏上抬=" + matched.size()
                        + " dockTop=" + dockTop + " target=" + targetBottom
                        + " visited=" + visited
                        + (matched.isEmpty() && !nearMiss.isEmpty()
                                ? " 近失=" + nearMiss : ""));
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isCheckoutBar(View v, int rootW, int rootH, int dockTop, float d) {
        if (v.getVisibility() != View.VISIBLE) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < rootW * 0.55f || h < 32f * d || h > 140f * d) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int bottom = loc[1] + h;
        // 未抬时底边在 Dock 带内/屏底附近；已抬时底边在 target 附近也认（幂等）。
        if (bottom < dockTop - 28f * d || loc[1] < rootH * 0.55f) return false;
        return hasText(v, "结算") || hasText(v, "全选") || hasText(v, "合计");
    }

    private static boolean hasText(View v, String needle) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.toString().contains(needle)) return true;
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.toString().contains(needle)) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasText(g.getChildAt(i), needle)) return true;
            }
        }
        return false;
    }
}
