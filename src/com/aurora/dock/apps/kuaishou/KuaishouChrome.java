package com.aurora.dock.apps.kuaishou;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import com.aurora.dock.Glass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 快手页面规则（用户真机反馈三条）：
 *
 * 1. 选中态：每次打开内容是「精选」、Dock 选中却画在「首页」。快手底栏
 *    不给 isSelected 标记、也没有 getCurrentTab，平台兜底恒为 0（首页）。
 *    纯文字底栏选中格靠文字颜色区分（选中白/品牌橙、未选中灰），
 *    probeSelected 按每格标签色找离群的那一格。
 * 2. 频道底色：首页商城/发现/同城、精选频道容器停在原生底栏上沿，
 *    Dock 后只剩底色带。同抖音频道法几何兜底：整宽页面容器延伸到底，
 *    贴屏底纯底色带清背景；有文字/可点的底栏不动。
 * 3. 控件抬高：底边压进 Dock 带的控件（右侧操作栏、作者/文案、进度条）
 *    固定抬到 Dock 上方 4dp，横向重叠的成组同量、间距不变，出现即在
 *    抬高位（布局监听同帧），无升起过程；不再命中还原。
 * 4. 展开抽屉：首页左上角、我右上角展开按钮点开的侧边抽屉/菜单开着时
 *    Dock 收起来（drawerOpen 几何判据，只判不改，布局一个像素不动）。
 */
public final class KuaishouChrome {

    private KuaishouChrome() {}

    private static final class State {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        long lastScanAt;
        String bandSig = "";
        String liftSig = "";
    }

    private static final WeakHashMap<Activity, State> STATES =
            new WeakHashMap<Activity, State>();
    private static String probeSig = "";

    // ------------------------------------------------------------ 选中探针

    /** 按标签文字颜色认选中格；认不出返回 -1（平台再走旧兜底）。 */
    public static int probeSelected(List<View> tabs) {
        try {
            if (tabs == null || tabs.size() < 3) return -1;
            int n = tabs.size();
            int[] colors = new int[n];
            int got = 0;
            for (int i = 0; i < n; i++) {
                colors[i] = labelColor(tabs.get(i), 0);
                if (colors[i] != 0) got++;
            }
            if (got < 3) return -1;
            // 品牌橙（accent #FF4906 一带）直接认。
            for (int i = 0; i < n; i++) {
                int c = colors[i];
                if (c == 0) continue;
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                if (r > 200 && g > 40 && g < 140 && b < 90) return logProbe(i, colors);
            }
            // 离群色：其余格同色、只有一格不同，那格就是选中。
            for (int i = 0; i < n; i++) {
                if (colors[i] == 0) continue;
                int same = 0, diff = 0;
                for (int j = 0; j < n; j++) {
                    if (j == i || colors[j] == 0) continue;
                    if (nearColor(colors[i], colors[j])) same++; else diff++;
                }
                if (diff >= 2 && same == 0) return logProbe(i, colors);
            }
            // 亮度离群：选中白、未选中灰时最亮且明显高一截的那格。
            int best = -1, bestLum = -1, secondLum = -1;
            for (int i = 0; i < n; i++) {
                if (colors[i] == 0) continue;
                int lum = luminance(colors[i]);
                if (lum > bestLum) { secondLum = bestLum; bestLum = lum; best = i; }
                else if (lum > secondLum) secondLum = lum;
            }
            if (best >= 0 && bestLum - secondLum >= 40) return logProbe(best, colors);
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static int logProbe(int idx, int[] colors) {
        StringBuilder sb = new StringBuilder();
        sb.append(idx).append(':');
        for (int c : colors) sb.append(Integer.toHexString(c)).append(',');
        if (!sb.toString().equals(probeSig)) {
            probeSig = sb.toString();
            Glass.log("Dock:快手选中探针=" + idx + " 标签色=" + sb);
        }
        return idx;
    }

    private static int labelColor(View v, int depth) {
        if (v == null || depth > 4) return 0;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence t = tv.getText();
            if (t != null && t.length() > 0 && tv.getCurrentTextColor() != 0) {
                return tv.getCurrentTextColor();
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                int c = labelColor(g.getChildAt(i), depth + 1);
                if (c != 0) return c;
            }
        }
        return 0;
    }

    private static boolean nearColor(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) <= 24
                && Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) <= 24
                && Math.abs((a & 0xFF) - (b & 0xFF)) <= 24;
    }

    private static int luminance(int c) {
        return (((c >> 16) & 0xFF) * 3 + ((c >> 8) & 0xFF) * 6 + (c & 0xFF)) / 10;
    }

    // ------------------------------------------------------------ 页面规则

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        State st = STATES.get(act);
        if (st == null) {
            st = new State();
            STATES.put(act, st);
        }
        scan(act, bar, origBarH, st);
        hookLayout(act, bar, origBarH, st);
    }

    private static void hookLayout(final Activity act, final ViewGroup bar,
                                   final int origBarH, final State st) {
        if (st.layoutHooked) return;
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        st.layoutHooked = true;
        try {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            scan(act, bar, origBarH, st);
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    private static void scan(Activity act, ViewGroup bar, int origBarH, State st) {
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - st.lastScanAt < 120) return;
            st.lastScanAt = now;
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth(), rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barLoc[1] <= 0 || barH <= 0) return;
            int barTop = barLoc[1] + bar.getHeight() - barH;
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            clearChannelBand(root, bar, d, st);
            liftControls(root, bar, dockTop, d, st);
        } catch (Throwable ignored) {
        }
    }

    /** 频道底色带：整宽容器延伸到底 + 贴底纯底色带清背景（同抖音频道法）。 */
    private static void clearChannelBand(ViewGroup root, ViewGroup bar, float d, State st) {
        int rootW = root.getWidth(), rootH = root.getHeight();
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int[] loc = new int[2];
        int expanded = 0, cleared = 0, budget = 1600;
        StringBuilder names = new StringBuilder();
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
            if (v == root || v == bar || !v.isShown()) continue;
            if (v.getWidth() < rootW * 0.9f) continue;
            v.getLocationInWindow(loc);
            if (loc[0] + v.getWidth() <= rootW / 2 || loc[0] >= rootW / 2) continue;
            int gapBelow = rootH - (loc[1] + v.getHeight());
            if (v.getHeight() >= rootH / 2
                    && gapBelow >= (24f * d) && gapBelow <= (160f * d)) {
                if (containsView(v, bar)) continue;
                boolean changed = false;
                ViewParent p = v.getParent();
                if (p instanceof ViewGroup && p != root) {
                    ViewGroup parent = (ViewGroup) p;
                    if (parent.getPaddingBottom() != 0) {
                        parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(),
                                parent.getPaddingRight(), 0);
                        changed = true;
                    }
                    if (parent.getClipToPadding()) parent.setClipToPadding(false);
                }
                if (v instanceof ViewGroup && ((ViewGroup) v).getClipToPadding()) {
                    ((ViewGroup) v).setClipToPadding(false);
                }
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mp = (ViewGroup.MarginLayoutParams) lp;
                    if (mp.bottomMargin != 0
                            || mp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                        mp.bottomMargin = 0;
                        mp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                        v.setLayoutParams(mp);
                        changed = true;
                    }
                }
                if (changed) {
                    v.requestLayout();
                    expanded++;
                    if (names.length() < 120) names.append(v.getClass().getSimpleName()).append(' ');
                }
            } else if (v.getHeight() >= 20f * d && v.getHeight() <= 120f * d
                    && gapBelow >= -8f * d && gapBelow <= 8f * d
                    && v.getBackground() != null) {
                if (containsView(v, bar) || containsView(bar, v)) continue;
                if (hasInteractiveContent(v)) continue;
                v.setBackground(null);
                cleared++;
                if (names.length() < 120) names.append(v.getClass().getSimpleName()).append(' ');
            }
        }
        String sig = expanded + "/" + cleared + " " + names;
        if ((expanded > 0 || cleared > 0) && !sig.equals(st.bandSig)) {
            st.bandSig = sig;
            Glass.log("Dock:快手频道底色带 延伸=" + expanded + " 清带=" + cleared + " 类=" + names);
        }
    }

    /** 控件固定抬高：种子（底边压进 Dock 带）+ 横向重叠相邻控件成组同量。 */
    private static void liftControls(ViewGroup root, ViewGroup bar, int dockTop,
                                     float d, State st) {
        int rootW = root.getWidth(), rootH = root.getHeight();
        int targetBottom = dockTop - (int) (4f * d);
        int nearTop = targetBottom - (int) (80f * d);
        ArrayList<View> cands = new ArrayList<View>();
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 4000;
        int[] loc = new int[2];
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == root || v == bar || !v.isShown()) {
                if (v instanceof ViewGroup && v != bar) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
                }
                continue;
            }
            if (isControl(v, root, bar, targetBottom, nearTop, rootH, d, st)) {
                cands.add(v);
                continue; // 最外层命中不再下钻，防子控件二次抬高
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        // 成组：横向重叠的候选同组，组抬高量 = 组内最下底边 − 目标线。
        int n = cands.size();
        int[] group = new int[n];
        for (int i = 0; i < n; i++) group[i] = i;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (xOverlap(cands.get(i), cands.get(j))) union(group, i, j);
            }
        }
        HashSet<View> matched = new HashSet<View>();
        int liftedCount = 0;
        for (int i = 0; i < n; i++) {
            int lift = 0;
            for (int j = 0; j < n; j++) {
                if (find(group, j) != find(group, i)) continue;
                lift = Math.max(lift, rawBottom(cands.get(j), st) - targetBottom);
            }
            if (lift < 4f * d) continue;
            if (lift > 120f * d) lift = (int) (120f * d);
            View v = cands.get(i);
            if (v.getTranslationY() != -lift) v.setTranslationY(-lift);
            st.lifted.put(v, (float) lift);
            matched.add(v);
            liftedCount++;
        }
        // 不再命中的还原（核对宿主没改过 translationY 才动）。
        ArrayList<View> restore = new ArrayList<View>();
        for (java.util.Map.Entry<View, Float> e : st.lifted.entrySet()) {
            if (!matched.contains(e.getKey())) restore.add(e.getKey());
        }
        for (View v : restore) {
            Float prev = st.lifted.remove(v);
            if (prev != null && v.getTranslationY() == -prev.floatValue()) {
                v.setTranslationY(0f);
            }
        }
        String sig = liftedCount + "@" + targetBottom;
        if (liftedCount > 0 && !sig.equals(st.liftSig)) {
            st.liftSig = sig;
            Glass.log("Dock:快手控件上抬=" + liftedCount + " dockTop=" + dockTop
                    + " target=" + targetBottom);
        }
    }

    private static boolean isControl(View v, ViewGroup root, ViewGroup bar,
                                     int targetBottom, int nearTop, int rootH,
                                     float d, State st) {
        int w = v.getWidth(), h = v.getHeight();
        if (w < 24f * d || h < 2f * d || h > 120f * d) return false;
        int bottom = rawBottom(v, st);
        if (bottom <= nearTop || bottom > rootH + 8f * d) return false;
        // 全宽只认薄条（进度条）；整宽底栏类不动。
        if (w >= root.getWidth() * 0.9f && h > 16f * d) return false;
        if (containsView(v, bar) || containsView(bar, v)) return false;
        if (inScrollContainer(v, root)) return false;
        return v.isClickable() || hasInteractiveContent(v);
    }

    private static int rawBottom(View v, State st) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        Float prev = st.lifted.get(v);
        int curLift = prev == null ? 0 : (int) prev.floatValue();
        return loc[1] + v.getHeight() + curLift;
    }

    private static boolean xOverlap(View a, View b) {
        int[] la = new int[2], lb = new int[2];
        a.getLocationInWindow(la);
        b.getLocationInWindow(lb);
        return la[0] < lb[0] + b.getWidth() && lb[0] < la[0] + a.getWidth();
    }

    private static int find(int[] g, int i) {
        while (g[i] != i) { g[i] = g[g[i]]; i = g[i]; }
        return i;
    }

    private static void union(int[] g, int a, int b) {
        g[find(g, a)] = find(g, b);
    }

    private static boolean inScrollContainer(View v, View root) {
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 12) {
            String n = p.getClass().getName();
            if (n.contains("RecyclerView") || n.contains("ScrollView")
                    || n.contains("ViewPager") || n.contains("ListView")) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    private static boolean hasInteractiveContent(View v) {
        int budget = 60;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(v);
        while (!queue.isEmpty() && budget-- > 0) {
            View cur = queue.poll();
            if (cur.isClickable()) return true;
            if (cur instanceof TextView) {
                CharSequence t = ((TextView) cur).getText();
                if (t != null && t.length() > 0) return true;
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static boolean containsView(View parent, View child) {
        View cur = child;
        int hops = 0;
        while (cur != null && hops++ < 24) {
            if (cur == parent) return true;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    // ------------------------------------------------------------ 展开抽屉

    private static String drawerSig = "";

    /**
     * 首页左上角 / 我右上角展开的侧边抽屉或菜单是不是开着（同抖音抽屉法）。
     * 几何认：decor 近层（深度 ≤3）可见面板，贴左或贴右、宽 30%~92% 屏、
     * 高 >50% 屏。整宽 feed/评论/分享面板（≥92%）不认，Pager 不认，
     * 含原生底栏 / Dock 层 / shield 的容器不认。只判不改，不动布局。
     */
    public static boolean drawerOpen(View decor, View bar, View shield, View layerView) {
        boolean open = false;
        String detail = "";
        try {
            if (decor instanceof ViewGroup && decor.getWidth() > 0 && decor.getHeight() > 0) {
                int sw = decor.getWidth(), sh = decor.getHeight();
                int[] dLoc = new int[2];
                decor.getLocationInWindow(dLoc);
                ArrayDeque<View> queue = new ArrayDeque<View>();
                ArrayDeque<Integer> depths = new ArrayDeque<Integer>();
                queue.add(decor); depths.add(0);
                int budget = 400;
                while (!queue.isEmpty() && budget-- > 0 && !open) {
                    View v = queue.poll();
                    int depth = depths.poll();
                    if (v != decor && v.getVisibility() == View.VISIBLE
                            && v.getWidth() >= sw * 0.30f && v.getWidth() <= sw * 0.92f
                            && v.getHeight() > sh * 0.50f
                            && !v.getClass().getName().contains("ViewPager")
                            && !containsView(v, bar) && !containsView(v, layerView)
                            && !containsView(v, shield)
                            && (layerView == null || !containsView(layerView, v))) {
                        int[] loc = new int[2];
                        v.getLocationInWindow(loc);
                        int left = loc[0] - dLoc[0];
                        int right = left + v.getWidth();
                        boolean stickLeft = left <= sw * 0.08f;
                        boolean stickRight = right >= sw * 0.92f;
                        // 抽屉从顶部展开：顶边在屏上部，排除贴底的半屏面板。
                        boolean fromTop = loc[1] - dLoc[1] <= sh * 0.25f;
                        if ((stickLeft || stickRight) && fromTop) {
                            open = true;
                            detail = " 侧=" + (stickLeft ? "左" : "右")
                                    + " 宽=" + v.getWidth() + "/" + sw
                                    + " 高=" + v.getHeight() + "/" + sh
                                    + " 类=" + v.getClass().getSimpleName();
                        }
                    }
                    if (!open && depth < 3 && v instanceof ViewGroup
                            && v.getVisibility() == View.VISIBLE) {
                        ViewGroup g = (ViewGroup) v;
                        for (int i = 0; i < g.getChildCount(); i++) {
                            queue.add(g.getChildAt(i));
                            depths.add(depth + 1);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        String sig = open + detail;
        if (!sig.equals(drawerSig)) {
            drawerSig = sig;
            Glass.log("Dock:快手抽屉/菜单展开=" + open + detail);
        }
        return open;
    }
}
