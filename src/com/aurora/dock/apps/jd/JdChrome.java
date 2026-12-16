package com.aurora.dock.apps.jd;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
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
 *
 * 2026-12-16 日志实证（0.2.30 22:10 购物车页）：上抬=0 hits=0
 * visited=266——新版购物车结算栏不在 View 文字树里（Compose/自绘），
 * 文字判据恒零命中。兜底两路（仅购物车格选中时）：①几何认整宽底栏
 * 容器（排除原生底栏祖先链与自家玻璃层）直接 translationY 抬；
 * ②结算栏在整高 ComposeView 画布内时，用无障碍语义节点确认「结算」
 * 及其底边，给 ComposeView 加底部 padding 把底栏顶到 Dock 上方，
 * 离开购物车还原。近失诊断带候选/语义底边，下次日志可定点。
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
        View paddedView;
        int paddedOrig;
        int paddedAdded;
        int paddedRawBottom;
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
                                    // 只压上跑：宿主下沉（隐藏/入场）不打架。
                                    if (v != null && e.getValue() != null
                                            && v.getTranslationY() < -e.getValue() - 2f) {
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
            // 原生底栏祖先链：几何兜底不能把底栏外壳当结算栏抬。
            HashSet<View> barChain = new HashSet<View>();
            for (View p = bar; p != null; p = p.getParent() instanceof View
                    ? (View) p.getParent() : null) barChain.add(p);
            ArrayDeque<View> stack = new ArrayDeque<View>();
            stack.push(root);
            List<View> hits = new ArrayList<View>();
            List<View> geoCands = new ArrayList<View>();
            List<View> composeViews = new ArrayList<View>();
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
                        int rawBottomV = loc[1] + v.getHeight()
                                - Math.round(v.getTranslationY());
                        if (rawBottomV < dockTop - 170f * d) continue;
                    }
                }
                if (isCheckoutText(v)) hits.add(v);
                if (v != root) {
                    String cn = v.getClass().getName();
                    if (cn.contains("ComposeView") && v.getWidth() >= rootW * 0.9f
                            && v.getHeight() >= rootH * 0.7f) {
                        composeViews.add(v);
                    }
                    if (!barChain.contains(v) && !cn.startsWith("com.aurora")
                            && v.getAlpha() > 0.05f
                            && v.getWidth() >= rootW * 0.9f
                            && v.getHeight() >= 40f * d
                            && v.getHeight() <= 175f * d) {
                        v.getLocationInWindow(loc);
                        int rawB = loc[1] + v.getHeight()
                                - Math.round(v.getTranslationY());
                        if (rawB >= dockTop - 6f * d && rawB <= rootH
                                && rawB - v.getHeight() >= rootH * 0.55f
                                && !isDescendantOf(v, bar)) {
                            geoCands.add(v);
                        }
                    }
                }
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
                // 单次实测布局底边：点击/重绑宿主改 translationY 后旧记账法
                // 把底边算高一个 prev，结算栏越点越往上跑、太高。
                int rawBottom = loc[1] + barView.getHeight()
                        - Math.round(barView.getTranslationY());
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
            // 文字零命中兜底（日志实证新版结算栏不在 View 文字树）：
            // 仅购物车格选中时走，避免把其它页底栏/横条误抬。
            int probeIdx = matched.isEmpty() ? probeSelected(bar) : -1;
            boolean cartTab = probeIdx == 3;
            if (cartTab && hits.isEmpty()) {
                View geo = pickGeoCandidate(geoCands, d);
                if (geo != null) {
                    geo.getLocationInWindow(loc);
                    int rawBottom = loc[1] + geo.getHeight()
                            - Math.round(geo.getTranslationY());
                    int lift = Math.min(rawBottom - targetBottom, maxLift);
                    if (lift >= (int) (4f * d)) {
                        if (geo.getTranslationY() != -lift) {
                            geo.setTranslationY(-lift);
                        }
                        st.lifted.put(geo, (float) lift);
                        matched.add(geo);
                        nearMiss = "几何兜底 " + geo.getClass().getSimpleName()
                                + " " + geo.getWidth() + "x" + geo.getHeight()
                                + " rawBottom=" + rawBottom;
                    }
                }
                if (matched.isEmpty()) {
                    String r = composePaddingLift(composeViews, st, dockTop,
                            targetBottom, maxLift, rootH, d);
                    if (!r.isEmpty()) nearMiss = r;
                    if (st.paddedView != null) matched.add(st.paddedView);
                }
            }
            if (!matched.isEmpty() && st.paddedView != null
                    && !matched.contains(st.paddedView)) {
                restorePadding(st);
            }
            if (!cartTab && matched.isEmpty() && st.paddedView != null
                    && probeIdx >= 0) {
                restorePadding(st);
            }
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                Float lift = st.lifted.remove(v);
                if (lift != null && v.getTranslationY() != 0f) {
                    v.setTranslationY(v.getTranslationY() + lift.floatValue());
                }
            }
            String sig = matched.size() + "|" + hits.size() + "|" + nearMiss + "|" + dockTop;
            if (st.diagN != matched.size() || !sig.equals(st.diagSig)) {
                st.diagN = matched.size();
                st.diagSig = sig;
                Glass.log("Dock:京东结算栏上抬=" + matched.size()
                        + " dockTop=" + dockTop + " target=" + targetBottom
                        + " visited=" + visited + " hits=" + hits.size()
                        + (!nearMiss.isEmpty() ? " 近失=" + nearMiss : ""));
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

    private static boolean isDescendantOf(View v, View anc) {
        for (View p = v.getParent() instanceof View ? (View) v.getParent() : null;
                p != null; p = p.getParent() instanceof View
                ? (View) p.getParent() : null) {
            if (p == anc) return true;
        }
        return false;
    }

    /** 几何候选里挑最高的整宽底栏容器（领券条+结算栏合体优先整条抬）。 */
    private static View pickGeoCandidate(List<View> cands, float d) {
        View best = null;
        for (View c : cands) {
            if (!hasClickable(c, new int[]{400})) continue;
            if (hasScrollableCover(c, new int[]{400})) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        return best;
    }

    private static boolean hasClickable(View v, int[] budget) {
        if (v == null || budget[0]-- <= 0) return false;
        if (v.isClickable()) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasClickable(g.getChildAt(i), budget)) return true;
            }
        }
        return false;
    }

    private static boolean hasScrollableCover(View v, int[] budget) {
        if (v == null || budget[0]-- <= 0) return false;
        String cn = v.getClass().getName();
        if ((cn.contains("RecyclerView") || cn.contains("ScrollView")
                || cn.contains("WebView") || cn.contains("ListView"))
                && v.getHeight() > 0) {
            return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getHeight() >= v.getHeight() * 0.8f
                        && hasScrollableCover(c, budget)) return true;
            }
        }
        return false;
    }

    private static void restorePadding(State st) {
        try {
            if (st.paddedView != null) {
                st.paddedView.setPadding(st.paddedView.getPaddingLeft(),
                        st.paddedView.getPaddingTop(),
                        st.paddedView.getPaddingRight(), st.paddedOrig);
            }
        } catch (Throwable ignored) {
        }
        st.paddedView = null;
        st.paddedAdded = 0;
        st.paddedRawBottom = 0;
    }

    /**
     * 结算栏在整高 ComposeView 画布内：无障碍语义确认「结算」底边后
     * 加底部 padding 顶起；已顶起时按锁存的原始底边维持，不反复搜语义。
     * 返回诊断串（空=没认到）。
     */
    private static String composePaddingLift(List<View> composeViews, State st,
            int dockTop, int targetBottom, int maxLift, int rootH, float d) {
        try {
            if (st.paddedView != null) {
                int want = Math.max(0, Math.min(
                        st.paddedRawBottom - targetBottom, maxLift));
                if (want != st.paddedAdded) {
                    st.paddedAdded = want;
                    st.paddedView.setPadding(st.paddedView.getPaddingLeft(),
                            st.paddedView.getPaddingTop(),
                            st.paddedView.getPaddingRight(),
                            st.paddedOrig + want);
                }
                return "Compose语义padding维持 added=" + want;
            }
            for (View cv : composeViews) {
                int[] win = new int[2];
                int[] scr = new int[2];
                cv.getLocationInWindow(win);
                cv.getLocationOnScreen(scr);
                int dy = win[1] - scr[1];
                AccessibilityNodeInfo rootNode = cv.createAccessibilityNodeInfo();
                if (rootNode == null) continue;
                Rect found = findCheckoutNode(rootNode, new int[]{3000});
                try { rootNode.recycle(); } catch (Throwable ignored) {}
                if (found == null) continue;
                int bottomWin = found.bottom + dy;
                if (bottomWin < dockTop - 28f * d || bottomWin > rootH) {
                    return "Compose语义结算底边=" + bottomWin + " 不在Dock带";
                }
                int added = Math.min(bottomWin - targetBottom, maxLift);
                if (added < (int) (4f * d)) return "";
                st.paddedView = cv;
                st.paddedOrig = cv.getPaddingBottom();
                st.paddedAdded = added;
                st.paddedRawBottom = bottomWin;
                cv.setPadding(cv.getPaddingLeft(), cv.getPaddingTop(),
                        cv.getPaddingRight(), st.paddedOrig + added);
                return "Compose语义padding added=" + added
                        + " 结算底边=" + bottomWin;
            }
        } catch (Throwable ignored) {
        }
        return composeViews.isEmpty() ? "" : "Compose语义无结算节点";
    }

    private static Rect findCheckoutNode(AccessibilityNodeInfo node, int[] budget) {
        if (node == null || budget[0]-- <= 0) return null;
        CharSequence t = node.getText();
        CharSequence cd = node.getContentDescription();
        String s = (t == null ? "" : t.toString())
                + (cd == null ? "" : cd.toString());
        if (s.contains("结算")) {
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            if (r.height() > 0 && r.width() > 0) return r;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            Rect r = findCheckoutNode(child, budget);
            try { child.recycle(); } catch (Throwable ignored) {}
            if (r != null) return r;
        }
        return null;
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
                int rawBottom = loc[1] + h - Math.round(v.getTranslationY());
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
