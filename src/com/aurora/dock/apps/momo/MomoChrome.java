package com.aurora.dock.apps.momo;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.aurora.dock.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * 陌陌右下角悬浮按钮上抬（用户截图：小宇宙蓝 pill / 消息圆形按钮 / 直播粉 pill，
 * 三个界面右下角都有，被 Dock 盖住一半点不到；用户决定移到 Dock 上方）。
 *
 * 成因：按钮原生锚在内容底边上方（底栏之上），内容铺到屏底后它跟着沉进
 * Dock 带。三个界面是三个不同的按钮（发布/动态类），id 各异且可能随版本变，
 * 所以不认 id、只认几何：贴右缘、底边压过目标线（Dock 上方 4dp）、尺寸是
 * 悬浮按钮量级、带文字/可点/图片内容。
 *
 * 2026-12-16 用户反馈三处都没抬高（日志 22:31 上传无陌陌段，代码审计）：
 * 旧判据太窄——必须自身可点击（pill 容器常不可点、可点的是子 View）、
 * 贴右缘 16dp 内、宽 ≤230dp、高 ≤84dp、顶边在屏高 68% 以下、祖先有
 * RecyclerView/ScrollView 一律否决，且 BFS 预算 4000 不剪不可见/屏外
 * pager 邻页子树，大树里常耗尽在到达按钮之前。现与番茄右下悬浮对齐：
 * 内容判据替代自身可点击、尺寸/贴右放宽、滚动树里严格悬浮形放行、
 * DFS 剪不可见与横向屏外子树、预算 9000 + 时间封顶，诊断行带近失原因
 * 计数，下一版日志能直接定点卡在哪条。
 *
 * 上抬量 = 底边 −（Dock 上沿 − 4dp 间隙），translationY 绝对设定，触摸
 * 区域跟随，不动原生布局；上下叠放的成组同量、间距不变。布局监听同帧
 * 扫描（切 tab 新按钮出现即抬，不先沉后跳）；不再命中的已抬按钮还原，
 * 隐藏但还在树上的保留（切回来同帧已在位）。
 */
public final class MomoChrome {

    private MomoChrome() {}

    private static final class State {
        /** 已上抬的按钮 → 上抬量 px（还原时核对宿主没改过 translationY）。 */
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        boolean preDrawHooked;
        boolean scanning;
        long diagSig = Long.MIN_VALUE;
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
        hookLayout(act, bar, origBarH, st);
    }

    /** 切 tab 后新页按钮布局同帧就抬，不等下一轮 tick（防先被盖住再跳上去）。 */
    private static void hookLayout(final Activity act, final ViewGroup bar,
                                   final int origBarH, final State st) {
        if (st.layoutHooked) return;
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (decor == null) return;
        st.layoutHooked = true;
        if (!st.preDrawHooked) {
            st.preDrawHooked = true;
            try {
                decor.getViewTreeObserver().addOnPreDrawListener(
                        new android.view.ViewTreeObserver.OnPreDrawListener() {
                            @Override public boolean onPreDraw() {
                                // 点击/重绑时宿主改 translationY 把按钮往上带：
                                // 绘制前只压回钉定位（不拦宿主下沉隐藏）。
                                for (java.util.Map.Entry<View, Float> e
                                        : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                st.lifted.entrySet())) {
                                    View v = e.getKey();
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

    // 近失原因下标（诊断行用）。
    private static final int R_SIZE = 0, R_RIGHT = 1, R_BOTTOM = 2,
            R_CONTENT = 3, R_SCROLL = 4, R_TY = 5;

    private static void scan(Activity act, ViewGroup bar, int origBarH, State st) {
        if (st.scanning) return;
        st.scanning = true;
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            // 底栏不在屏上（二级页 Dock 不显示）不扫，免误抬那边的元素；
            // 已抬的保留记账，回主页面同帧已在位。
            if (!bar.isAttachedToWindow() || !bar.isShown()) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;
            if (!(d > 0f) || d > 10f) return;

            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barLoc[1] <= 0 || barH <= 0) return;
            // 原生底栏可能已被压成 0 高：loc 是底边不是上沿，按「底边 − 原栏高」
            // 还原上沿再算 Dock 上沿（同淘宝/贴吧/京东/拼多多，栏高正常时等值）。
            int barTop = barLoc[1] + bar.getHeight() - barH;
            // Dock 64dp 高、与原生底栏同中心（IsoOverlay 同公式）。
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (168f * d);

            ArrayList<View> cand = new ArrayList<View>();
            ArrayList<int[]> geo = new ArrayList<int[]>(); // 未抬 left, top, right, bottom
            int[] near = new int[6];
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.push(root);
            int visited = 0;
            int[] loc = new int[2];
            long scanT0 = android.os.SystemClock.uptimeMillis();
            while (!stack.isEmpty() && visited++ < 9000) {
                if ((visited & 255) == 0
                        && android.os.SystemClock.uptimeMillis() - scanT0 > 14) break;
                View v = stack.pop();
                if (v == null || v == bar) continue;
                if (v != root) {
                    if (!v.isShown() || v.getAlpha() < 0.05f) continue;
                    // 自家玻璃层不碰。
                    if (v.getClass().getName().startsWith("com.aurora.dock")) continue;
                    v.getLocationInWindow(loc);
                    // 横向整棵屏外（pager 邻页）剪掉，不耗预算。
                    if (loc[0] + v.getWidth() <= 0 || loc[0] >= rootW) continue;
                    int reason = checkFab(v, root, rootW, rootH, targetBottom, d, st, loc);
                    if (reason == -1) {
                        int rawBottom = loc[1] + v.getHeight()
                                - Math.round(v.getTranslationY());
                        if (cand.size() < 64) {
                            cand.add(v);
                            geo.add(new int[]{loc[0], rawBottom - v.getHeight(),
                                    loc[0] + v.getWidth(), rawBottom});
                        }
                        continue; // 最外层已认，子树不入栈防双重上抬
                    }
                    if (reason >= 0) near[reason]++;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = g.getChildCount() - 1; i >= 0; i--) {
                        View c = g.getChildAt(i);
                        if (c != null && c != bar) stack.push(c);
                    }
                }
            }

            // 分组：种子是组内最下那颗，组量 = 种子底边 − 目标线，
            // 纵向相邻（间距 ≤32dp）且横向重叠过半的同量，间距不变。
            int n = cand.size();
            Integer[] order = new Integer[n];
            for (int i = 0; i < n; i++) order[i] = i;
            java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
                @Override public int compare(Integer a, Integer b) {
                    return geo.get(b)[3] - geo.get(a)[3];
                }
            });
            int[] amount = new int[n];
            boolean[] assigned = new boolean[n];
            for (int oi = 0; oi < n; oi++) {
                int i = order[oi];
                if (assigned[i]) continue;
                int amt = Math.max(0, geo.get(i)[3] - targetBottom);
                if (amt > maxLift) amt = maxLift;
                ArrayList<Integer> group = new ArrayList<Integer>();
                group.add(i);
                assigned[i] = true;
                amount[i] = amt;
                boolean grew = true;
                while (grew) {
                    grew = false;
                    for (int j = 0; j < n; j++) {
                        if (assigned[j]) continue;
                        for (int k = 0; k < group.size(); k++) {
                            int[] a = geo.get(group.get(k));
                            int[] b = geo.get(j);
                            int overlap = Math.min(a[2], b[2]) - Math.max(a[0], b[0]);
                            int narrower = Math.min(a[2] - a[0], b[2] - b[0]);
                            boolean nearY = b[1] <= a[3] + (int) (32f * d)
                                    && b[3] >= a[1] - (int) (32f * d);
                            if (overlap > narrower / 2 && nearY) {
                                assigned[j] = true;
                                amount[j] = amt;
                                group.add(j);
                                grew = true;
                                break;
                            }
                        }
                    }
                }
            }

            int hits = 0;
            int totalAmt = 0;
            java.util.HashSet<View> matched = new java.util.HashSet<View>(cand);
            for (int i = 0; i < n; i++) {
                View v = cand.get(i);
                // 单次实测、绝对设定：跑多少趟结果一样，不棘轮。
                if (v.getTranslationY() != -amount[i]) v.setTranslationY(-amount[i]);
                if (amount[i] > 0) {
                    unclipAncestors(v, root, geo.get(i)[1] - amount[i],
                            geo.get(i)[3] - amount[i]);
                    st.lifted.put(v, (float) amount[i]);
                    hits++;
                    totalAmt += amount[i];
                } else {
                    st.lifted.remove(v);
                }
            }
            // 不再命中的已抬按钮还原（切页/按钮消失后不留偏移）；
            // 隐藏但还在树上的保留，宿主改过 translationY 的只摘我们的
            // 抬升基准、保留宿主自己的偏移。
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                if (v.isAttachedToWindow() && !v.isShown()) continue;
                Float lift = st.lifted.remove(v);
                if (lift != null && v.getTranslationY() != 0f) {
                    v.setTranslationY(v.getTranslationY() + lift.floatValue());
                }
            }
            long sig = ((long) hits << 40) + ((long) totalAmt << 20)
                    + near[0] * 100000L + near[1] * 10000L + near[2] * 1000L
                    + near[3] * 100L + near[4] * 10L + near[5];
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:陌陌悬浮按钮上抬=" + hits
                        + " 量=" + totalAmt + "px dockTop=" + dockTop
                        + " 目标底边=" + targetBottom + " 扫描=" + visited
                        + " 近失[尺寸=" + near[R_SIZE] + " 贴右=" + near[R_RIGHT]
                        + " 底边=" + near[R_BOTTOM] + " 内容=" + near[R_CONTENT]
                        + " 滚动=" + near[R_SCROLL] + " 位移=" + near[R_TY] + "]");
            }
        } catch (Throwable ignored) {
        } finally {
            st.scanning = false;
        }
    }

    /**
     * 右下悬浮按钮几何判据。已抬的按未抬底边判（当前底边 − translationY）。
     * 返回 -1 命中；>=0 是近失原因下标（只对右下区域的元素计数，诊断用）；
     * -2 与右下无关不计数。
     */
    private static int checkFab(View v, ViewGroup root, int rootW, int rootH,
                                int targetBottom, float d, State st, int[] loc) {
        int w = v.getWidth();
        int h = v.getHeight();
        int right = loc[0] + w;
        int rawBottom = loc[1] + h - Math.round(v.getTranslationY());
        // 只对右下区域的元素记近失，免得诊断行被全屏元素淹没。
        boolean region = right > rootW * 0.7f && rawBottom > rootH * 0.72f;
        if (w < 32f * d || w > 300f * d || h < 28f * d || h > 140f * d) {
            return region ? R_SIZE : -2;
        }
        if (right < rootW - 48f * d || loc[0] < rootW * 0.3f) {
            return region ? R_RIGHT : -2;
        }
        // 底边压过目标线才需要抬；顶边在屏幕下部，底边不超出屏底太多
        // （半藏/屏外元素不认）。
        if (rawBottom <= targetBottom + 2f * d
                || rawBottom > rootH + 24f * d
                || rawBottom - h < rootH * 0.5f) {
            return region ? R_BOTTOM : -2;
        }
        // 宿主自己在用 translationY（入场/拖动动画）别打架，我们抬的值除外；
        // 小偏移（≤16dp）不否决，几何按实际 ty 还原。
        float ty = v.getTranslationY();
        Float prev = st.lifted.get(v);
        if (ty != 0f && Math.abs(ty) > 16f * d
                && (prev == null || ty != -prev.floatValue())) {
            return R_TY;
        }
        if (!hasControlContent(v)) return R_CONTENT;
        // 滚动容器里的元素多是列表项，抬了会跟着列表走；但悬浮按钮也可能
        // 挂在滚动树里，一刀切否决它永远抬不起来。滚动树里只认严格悬浮形：
        // 贴右缘 36dp 内、宽 ≤240dp、高 ≤110dp（列表项通常整宽，进不了）。
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 24) {
            String cn = p.getClass().getName();
            // ViewPager 不排除：悬浮按钮本就住在 tab 页里。
            if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView")) {
                if (right < rootW - 36f * d || w > 240f * d || h > 110f * d) {
                    return R_SCROLL;
                }
                break;
            }
            p = ((View) p).getParent();
        }
        return -1;
    }

    /** 容器自身不可点也认：子树里有可点/文字/图片就是控件内容。 */
    private static boolean hasControlContent(View v) {
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.push(v);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 200) {
            View c = stack.pop();
            if (c == null) continue;
            try {
                if (c.isClickable()) return true;
                if (c instanceof android.widget.TextView) {
                    CharSequence t = ((android.widget.TextView) c).getText();
                    if (t != null && t.length() > 0) return true;
                }
                if (c instanceof android.widget.ImageView) return true;
            } catch (Throwable ignored) {
            }
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View ch = g.getChildAt(i);
                    if (ch != null) stack.push(ch);
                }
            }
        }
        return false;
    }

    /** 只放开几何上真会裁到抬高后位置的祖先 clip，防按钮被父容器裁没。 */
    private static void unclipAncestors(View v, ViewGroup root,
                                        int liftedTop, int liftedBottom) {
        try {
            int[] loc = new int[2];
            ViewParent up = v.getParent();
            int hops = 0;
            while (up instanceof ViewGroup && up != root && hops++ < 10) {
                ViewGroup g = (ViewGroup) up;
                g.getLocationInWindow(loc);
                int gTop = loc[1] - (int) g.getTranslationY();
                int gBottom = gTop + g.getHeight();
                if (gTop > liftedTop - 2 || gBottom < liftedBottom + 2) {
                    if (g.getClipChildren()) g.setClipChildren(false);
                    if (g.getClipToPadding()) g.setClipToPadding(false);
                }
                up = g.getParent();
            }
        } catch (Throwable ignored) {
        }
    }
}
