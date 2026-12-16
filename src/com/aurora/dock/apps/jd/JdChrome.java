package com.aurora.dock.apps.jd;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.aurora.dock.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 京东自家页面规则：选中格探针 + 购物车结算栏上抬。
 *
 * 选中：原生只读出 3 格、声明补齐 5 格，平台 isSelected 递归扫描会先命中
 * 消息格子树里的标记（打开内容是首页、选中却画在消息，0.2.28 真机）。
 * 这里按底栏标签文字颜色自认：京东选中标签是品牌红，未选中灰，
 * 认到直接返回声明五格序号，平台探针优先、不再走 isSelected/currentTab。
 *
 * 结算栏：旧法全树 DFS 逐节点 hasText 子树递归，京东 pager 五页全高
 * 不剪枝，8000 预算常耗尽在购物车页之前，认不到就不抬。改文字命中
 * 先行：单趟 DFS 只找带「结算/全选/合计」的文字节点（屏外 pager 邻页
 * 横向剪枝），命中后爬祖先到整宽栏容器，translationY 抬到 Dock 上沿
 * 上方 4dp，触摸跟随、不动原生布局；布局监听同帧扫描、pre-draw 守卫
 * 防宿主刷回位移，切页不再命中时还原。
 */
public final class JdChrome {

    private JdChrome() {}

    // ------------------------------------------------------------ 选中探针

    private static String probeSig = "";

    /** 按标签文字颜色认选中格，返回声明五格序号；认不出返回 -1。 */
    public static int probeSelected(ViewGroup bar) {
        try {
            if (bar == null) return -1;
            String[] labels = JdAssets.fixedLabels();
            int[] colors = new int[labels.length];
            boolean[] found = new boolean[labels.length];
            collectLabels(bar, labels, colors, found, 0, new int[]{2000});
            int got = 0;
            for (boolean f : found) if (f) got++;
            if (got < 3) return -1;
            // 品牌红（accent #E2231A 一带）直接认。
            for (int i = 0; i < labels.length; i++) {
                if (!found[i]) continue;
                int c = colors[i];
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                if (r > 170 && r - g > 70 && r - b > 70) return logProbe(i, colors, found);
            }
            // 离群色：其余格同色、只有一格不同，那格就是选中。
            for (int i = 0; i < labels.length; i++) {
                if (!found[i]) continue;
                int same = 0, diff = 0;
                for (int j = 0; j < labels.length; j++) {
                    if (j == i || !found[j]) continue;
                    if (nearColor(colors[i], colors[j])) same++; else diff++;
                }
                if (diff >= 2 && same == 0) return logProbe(i, colors, found);
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void collectLabels(View v, String[] labels, int[] colors,
                                      boolean[] found, int depth, int[] budget) {
        if (v == null || depth > 8 || budget[0]-- <= 0) return;
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
            CharSequence t = ((TextView) v).getText();
            if (t != null) {
                String s = t.toString().trim();
                for (int i = 0; i < labels.length; i++) {
                    if (!found[i] && labels[i].equals(s)) {
                        found[i] = true;
                        colors[i] = ((TextView) v).getCurrentTextColor();
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectLabels(g.getChildAt(i), labels, colors, found, depth + 1, budget);
            }
        }
    }

    private static boolean nearColor(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) < 24
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) < 24
                && Math.abs((a & 0xFF) - (b & 0xFF)) < 24;
    }

    private static int logProbe(int idx, int[] colors, boolean[] found) {
        StringBuilder sb = new StringBuilder();
        sb.append(idx).append(':');
        for (int i = 0; i < colors.length; i++) {
            sb.append(found[i] ? Integer.toHexString(colors[i]) : "-").append(',');
        }
        if (!sb.toString().equals(probeSig)) {
            probeSig = sb.toString();
            Glass.log("Dock:京东选中探针=" + idx + " 标签色=" + sb);
        }
        return idx;
    }

    // ------------------------------------------------------------ 结算栏上抬

    private static final class State {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        boolean preDrawHooked;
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
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        if (!st.layoutHooked) {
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
        if (!st.preDrawHooked) {
            st.preDrawHooked = true;
            try {
                decor.getViewTreeObserver().addOnPreDrawListener(
                        new android.view.ViewTreeObserver.OnPreDrawListener() {
                            @Override public boolean onPreDraw() {
                                // 宿主重排/动画刷回 translationY 时绘制前写回，
                                // 结算栏不先沉底再升起。
                                for (java.util.Map.Entry<View, Float> e
                                        : fst.lifted.entrySet()) {
                                    View v = e.getKey();
                                    if (v != null && e.getValue() != null
                                            && v.getTranslationY() != -e.getValue()) {
                                        v.setTranslationY(-e.getValue());
                                    }
                                }
                                return true;
                            }
                        });
            } catch (Throwable ignored) {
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
            // 原生底栏若被压成 0 高，loc 是底边不是上沿：按「底边 − 原栏高」
            // 还原上沿再算 Dock 上沿（同贴吧/淘宝，栏高正常时等值）。
            // bar 坐标异常（购物车页底栏被藏/还没布局）也不放弃扫描：
            // dockTop 走实际定位公式，兜底按屏底估。
            int fallback = (barLoc[1] > 0 && barH > 0)
                    ? barLoc[1] + bar.getHeight() - barH + (barH - (int) (64f * d)) / 2
                    : rootH - (int) (72f * d);
            int dockTop = Glass.dockTop(act, decor, rootH, d, fallback);
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (140f * d);

            // 单趟 DFS 找文字命中：屏外（pager 邻页）横向剪枝、够不着底带
            // 的矮分支剪枝，预算不再耗在邻页整棵树上。
            ArrayDeque<View> stack = new ArrayDeque<View>();
            stack.push(root);
            List<View> hits = new ArrayList<View>();
            int visited = 0;
            int[] loc = new int[2];
            while (!stack.isEmpty() && visited++ < 12000) {
                View v = stack.pop();
                if (v == null || v == bar) continue;
                if (v != root) {
                    if (v.getVisibility() != View.VISIBLE) continue;
                    v.getLocationInWindow(loc);
                    // 横向整棵在屏外：pager 邻页，不入栈。
                    if (loc[0] + v.getWidth() <= 0 || loc[0] >= rootW) continue;
                    if (v.getHeight() < rootH * 0.5f) {
                        Float pv = st.lifted.get(v);
                        int rawBottomV = loc[1] + v.getHeight()
                                + (pv == null ? 0 : (int) pv.floatValue());
                        if (rawBottomV < dockTop - 170f * d) continue;
                    }
                }
                if (isCheckoutText(v)) hits.add(v);
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) {
                        stack.push(g.getChildAt(i));
                    }
                }
            }

            // 命中文字爬祖先到整宽栏容器（取仍在栏高量级内的最高一层，
            // 抬整条栏不是只抬按钮行）。
            HashSet<View> matched = new HashSet<View>();
            String nearMiss = "";
            for (View hit : hits) {
                View barView = climbToBar(hit, root, rootW, rootH, dockTop, d, st);
                if (barView == null) {
                    if (nearMiss.isEmpty()) {
                        hit.getLocationInWindow(loc);
                        nearMiss = hit.getClass().getSimpleName()
                                + " text=" + textOf(hit)
                                + " bottom=" + (loc[1] + hit.getHeight());
                    }
                    continue;
                }
                if (matched.contains(barView)) continue;
                barView.getLocationInWindow(loc);
                Float prev = st.lifted.get(barView);
                float curLift = prev == null ? 0f : prev.floatValue();
                int rawBottom = loc[1] + barView.getHeight() + (int) curLift;
                int lift = rawBottom - targetBottom;
                if (lift > maxLift) lift = maxLift;
                if (lift >= (int) (4f * d)) {
                    if (barView.getTranslationY() != -lift) {
                        barView.setTranslationY(-lift);
                    }
                    st.lifted.put(barView, (float) lift);
                    matched.add(barView);
                } else if (nearMiss.isEmpty()) {
                    nearMiss = barView.getClass().getSimpleName()
                            + " lift=" + lift + " rawBottom=" + rawBottom;
                }
            }
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                Float lift = st.lifted.remove(v);
                if (lift != null && v.getTranslationY() == -lift.floatValue()) {
                    v.setTranslationY(0f);
                }
            }
            String sig = matched.size() + "|" + hits.size() + "|" + nearMiss + "|" + dockTop;
            if (st.diagN != matched.size() || !sig.equals(st.diagSig)) {
                st.diagN = matched.size();
                st.diagSig = sig;
                Glass.log("Dock:京东结算栏上抬=" + matched.size()
                        + " dockTop=" + dockTop + " target=" + targetBottom
                        + " visited=" + visited + " hits=" + hits.size()
                        + (matched.isEmpty() && !nearMiss.isEmpty()
                                ? " 近失=" + nearMiss : ""));
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isCheckoutText(View v) {
        String s = textOf(v);
        return s != null && (s.contains("结算") || s.contains("全选")
                || s.contains("合计"));
    }

    private static String textOf(View v) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) return t.toString();
        }
        CharSequence cd = v.getContentDescription();
        return cd == null ? null : cd.toString();
    }

    /** 从文字命中爬到整宽栏容器；爬不到返回 null。 */
    private static View climbToBar(View hit, ViewGroup root, int rootW, int rootH,
                                   int dockTop, float d, State st) {
        View best = null;
        View v = hit;
        int[] loc = new int[2];
        for (int hop = 0; hop < 10 && v != null && v != root; hop++) {
            int w = v.getWidth();
            int h = v.getHeight();
            if (w >= rootW * 0.55f && h >= 28f * d && h <= 160f * d) {
                v.getLocationInWindow(loc);
                Float pv = st.lifted.get(v);
                int rawBottom = loc[1] + h + (pv == null ? 0 : (int) pv.floatValue());
                int rawTop = rawBottom - h;
                if (rawBottom >= dockTop - 28f * d && rawTop >= rootH * 0.5f) {
                    best = v;
                }
            }
            if (h > 160f * d && best != null) break;
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        return best;
    }
}
