package com.aurora.dock.apps.pdd;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import com.aurora.dock.Glass;


import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.ChromeKit.*;

/**
 * 拼多多 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class PddChrome {

    private PddChrome() {}

    // ------------------------------------------------------------------ ① 拼多多

    /**
     * 拼多多的底栏（PddTabView）外面是 MainFrameContainerView：
     * 底栏正上方有一条 1~2dp 的整宽 View，那是分隔线，也是「那条色带」的一部分 → 压掉。
     * 内容布局一个像素都不动（改高度/边距会让拼多多每页重排闪烁），
     * 只做压原生 chrome + 压分隔线 + 抬悬浮按钮。
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (!bar.getClass().getName().endsWith(".PddTabView")) return;
        ViewParent pp = bar.getParent();
        if (!(pp instanceof ViewGroup)) return;
        ViewGroup frame = (ViewGroup) pp;
        if (!frame.getClass().getName().endsWith(".MainFrameContainerView")) return;

        suppressPddChrome(frame, bar);

        float d = act.getResources().getDisplayMetrics().density;
        int dividerMax = Math.max(1, (int) (2f * d));
        int fullW = (int) (frame.getWidth() * 0.95f);
        for (int i = 0; i < frame.getChildCount(); i++) {
            View sib = frame.getChildAt(i);
            if (sib == null || sib == bar) continue;
            if (sib.getWidth() <= 0 || sib.getWidth() < fullW) continue;
            // 分隔线：裸 View、1~2dp、正好在底栏上沿那一段 → 直接压掉（只压这一层，不碰内容）。
            if (sib.getClass() == View.class
                    && sib.getHeight() >= 1 && sib.getHeight() <= dividerMax
                    && sib.getTop() >= bar.getTop() - sib.getHeight()
                    && sib.getTop() <= bar.getBottom()) {
                if (sib.getAlpha() != 0f) sib.setAlpha(0f);
            }
        }

        liftPddFloatingActions(act, bar, origBarH);
    }

    /**
     * 拼多多底栏外壳压制（0.1.79）。
     *
     * 照 LiquidTab `PddNavigationState.suppressNativeChrome`：`PddTabView` 整棵 alpha 归零、
     * background / backgroundTintList / foreground 全摘；它外面那层 `MainFrameContainerView`
     * 和再上一层（宿主画「底栏这一条底色」的位置）的背景一起摘掉。
     *
     * 只摘像素（alpha / 背景），不动子 View、不动布局 —— 图标和点击都还是原生的。
     * 每一步只在第一次真正改动时打一条日志，下次看 log 就知道底色到底住在哪一层。
     */
    /** 0.1.85：外壳背景只说明一次，不再反复摘。 */
    private static boolean PDD_SHELL_STRIPPED = false;

    private static void suppressPddChrome(ViewGroup frame, ViewGroup bar) {
        try {
            if (bar.getAlpha() != 0f) {
                bar.setAlpha(0f);
                Glass.log("Dock:拼多多底栏 alpha 归零 " + bar.getClass().getSimpleName());
            }
            if (bar.getBackground() != null) {
                bar.setBackground(null);
                Glass.log("Dock:拼多多底栏背景已摘 " + bar.getClass().getSimpleName());
            }
            try {
                if (bar.getBackgroundTintList() != null) bar.setBackgroundTintList(null);
            } catch (Throwable ignored) {
            }
            try {
                if (bar.getForeground() != null) bar.setForeground(null);
            } catch (Throwable ignored) {
            }
            // 0.1.85（日志：`拼多多底栏外壳背景已摘 MainFrameContainerView` 每 1~3 秒重来一次）：
            // 外壳那两层不再动。
            //
            // 它是整页的大容器，宿主每隔一两秒就把自己的背景（#ff1a1a1a）写回来一次；
            // 我们一摘，这一层就 invalidate，整页跟着重绘 —— 用户看到的就是「一直在闪」，
            // 而且摘掉之后露出来的是页面白底，「底色」还会随宿主写回 / 我们摘掉来回变。
            // 这两层在玻璃背后，留着它反而是稳定的深色；压住底栏自己（alpha / 背景）就够了。
            if (!PDD_SHELL_STRIPPED) {
                PDD_SHELL_STRIPPED = true;
                Glass.log("Dock:拼多多外壳背景不再摘（改为保留，避免整页重绘）");
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------- 悬浮按钮上抬

    /**
     * 右下角悬浮按钮上抬（首页「返回顶部」+ 个人中心右下角红色搜索钮，用户截图
     * 7989_8_gpgp：搜索钮被 Dock 盖住一半点不到）。
     *
     * 旧实现只缓存一个目标（先认到的返回顶部钮），切到个人中心后缓存还占着，
     * 搜索钮永远轮不到；且抬升目标是原生栏上沿，Dock 64dp 比原生栏高，
     * 抬完仍压在 Dock 上半截。改同陌陌逻辑：几何扫描全部悬浮按钮，
     * translationY 抬到 Dock 上沿上方 4dp，触摸跟随、不动原生布局；
     * 布局监听同帧扫描（切 tab 新按钮出现即抬，不先沉后跳）；
     * 不再命中的还原。滚动容器里的按钮是列表项，不碰。
     */
    private static final class FabState {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        /** 多多视频控件整组抬高记账（与悬浮钮分开，视频页只跑这一套）。 */
        final WeakHashMap<View, Float> videoLifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        boolean preDrawHooked;
        long diagSig = Long.MIN_VALUE;
        long videoDiagSig = Long.MIN_VALUE;
    }

    private static final WeakHashMap<Activity, FabState> PDD_FAB =
            new WeakHashMap<Activity, FabState>();

    private static void liftPddFloatingActions(final Activity act, final ViewGroup bar,
                                               final int origBarH) {
        if (!bar.isAttachedToWindow()) return;
        FabState st = PDD_FAB.get(act);
        if (st == null) {
            st = new FabState();
            PDD_FAB.put(act, st);
        }
        scanPddFabs(act, bar, origBarH, st);
        if (!st.layoutHooked) {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor != null) {
                st.layoutHooked = true;
                final FabState fst = st;
                if (!st.preDrawHooked) {
                    st.preDrawHooked = true;
                    try {
                        decor.getViewTreeObserver().addOnPreDrawListener(
                                new android.view.ViewTreeObserver.OnPreDrawListener() {
                                    @Override public boolean onPreDraw() {
                                        // 点击动画把控件往上带时绘制前压回钉定位；
                                        // 只防上跑，宿主下沉隐藏不打架。
                                        for (java.util.Map.Entry<View, Float> e
                                                : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                        fst.lifted.entrySet())) {
                                            View v = e.getKey();
                                            if (v != null && e.getValue() != null
                                                    && v.getTranslationY() < -e.getValue() - 2f) {
                                                v.setTranslationY(-e.getValue());
                                            }
                                        }
                                        for (java.util.Map.Entry<View, Float> e
                                                : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                        fst.videoLifted.entrySet())) {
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
                                    scanPddFabs(act, bar, origBarH, fst);
                                }
                            });
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void scanPddFabs(Activity act, ViewGroup bar, int origBarH, FabState st) {
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup) || !bar.isAttachedToWindow()) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;

            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barLoc[1] <= 0 || barH <= 0) return;
            // 原生底栏可能已被压成 0 高（让位）：此时 loc 是底栏底边不是上沿，
            // 直接套公式会把 Dock 上沿算低一个原栏高，搜索钮抬不够、仍被 Dock 压住
            // （淘宝结算栏/贴吧管理/京东结算栏踩过同一坑）。先按
            // 「底边 − 原栏高」还原原生栏上沿，再算 Dock 上沿
            // （Dock 64dp 高、与原生底栏同中心，IsoOverlay 同公式；栏高正常时等值）。
            int barTop = barLoc[1] + bar.getHeight() - barH;
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (120f * d);

            // 多多视频页控件（右侧操作栏/文案/进度条）整组抬高单独一套：
            // 悬浮钮扫描只认右下 1~2 颗、逐颗算量，翻页时量在日志里
            // 0~388px 乱跳（22:14~22:15），控件相对位置被拆散、没到原位。
            // 视频页只跑整组那套，悬浮钮记账先还原防双重上抬；离开视频页
            // 反过来还原视频记账，悬浮钮照常。
            if (PddDock.videoPage()) {
                restoreLifts(st.lifted, null);
                scanPddVideoControls(root, bar, rootW, rootH, dockTop,
                        targetBottom, d, st);
                return;
            }
            restoreLifts(st.videoLifted, null);

            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(root);
            java.util.HashSet<View> matched = new java.util.HashSet<View>();
            java.util.ArrayList<View> cands = new java.util.ArrayList<View>();
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 4000) {
                View v = stack.poll();
                if (v == null || v == bar) continue;
                if (isPddFab(v, root, rootW, rootH, dockTop, d, st)) {
                    cands.add(v);
                    continue; // 最外层已认，子树不再入栈防双重上抬
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
            // 单次实测（同番茄/IG 合并法）：原始底边 = 当前底边 − 自身
            // translationY，与记账无关、绝对设定、幂等。旧法用记账 prev
            // 还原，宿主把 translationY 清零（重排/回收）后原始底边被算高
            // 一个 prev，抬升量棘轮式叠加——个人中心搜索钮越抬越高就是它。
            int n = cands.size();
            int[] rawL = new int[n];
            int[] rawT = new int[n];
            int[] rawB = new int[n];
            for (int i = 0; i < n; i++) {
                View v = cands.get(i);
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                rawL[i] = loc[0];
                rawB[i] = loc[1] + v.getHeight() - Math.round(v.getTranslationY());
                rawT[i] = rawB[i] - v.getHeight();
            }
            // 聊天页搜索+回顶部是上下叠着的两个钮：逐个抬到同一目标底边会
            // 叠成一颗。只把横向重叠且纵向相邻（间距 ≤32dp）的候选成组，
            // 同量上抬（取组内最下底边需要的量），间距不变、最下那颗底边
            // 停在 Dock 上方 4dp。纵向不相邻的横向重叠候选各自实测，
            // 不被更低的候选带得过高。固定高度无升起过程。
            boolean[] done = new boolean[n];
            int maxApplied = 0;
            for (int i = 0; i < n; i++) {
                if (done[i]) continue;
                java.util.ArrayList<Integer> group = new java.util.ArrayList<Integer>();
                group.add(i);
                done[i] = true;
                for (int gi = 0; gi < group.size(); gi++) {
                    int a = group.get(gi);
                    for (int j = 0; j < n; j++) {
                        if (done[j]) continue;
                        boolean overlapX = rawL[j] < rawL[a] + cands.get(a).getWidth()
                                && rawL[a] < rawL[j] + cands.get(j).getWidth();
                        int gapY = Math.max(rawT[j] - rawB[a], rawT[a] - rawB[j]);
                        if (overlapX && gapY <= (int) (32f * d)) {
                            done[j] = true;
                            group.add(j);
                        }
                    }
                }
                int lift = 0;
                for (int idx : group) lift = Math.max(lift, rawB[idx] - targetBottom);
                if (lift > maxLift) lift = maxLift;
                if (lift < (int) (4f * d)) continue;
                maxApplied = Math.max(maxApplied, lift);
                for (int idx : group) {
                    View v = cands.get(idx);
                    // 绝对设定恒钉目标线。旧条件 ty <= -lift+24dp 在 ty=0
                    // （原生位）时恒假，量算出来却从没写进 translationY，
                    // 控件一直停在原生位被 Dock 压着（日志量一直在变、
                    // 位置没动）。只有宿主明显下沉隐藏（ty 正向 >24dp）
                    // 才不硬拽回，记账保留待其回来；点击小位移直接压回。
                    if (v.getTranslationY() <= 24f * d
                            && v.getTranslationY() != -lift) {
                        v.setTranslationY(-lift);
                    }
                    st.lifted.put(v, (float) lift);
                    matched.add(v);
                }
            }
            // 不再命中的还原；宿主自己写过 translationY 的不碰。
            restoreLifts(st.lifted, matched);
            long sig = matched.size() * 100000L + maxApplied;
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:拼多多悬浮按钮上抬=" + matched.size()
                        + " 量=" + maxApplied + "px 目标底边=" + targetBottom
                        + " dockTop=" + dockTop);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 还原记账里的抬高（matched 里的保留）；只摘自己那份量，宿主偏移保留。 */
    private static void restoreLifts(WeakHashMap<View, Float> map,
                                     java.util.HashSet<View> matched) {
        for (View v : new ArrayList<View>(map.keySet())) {
            if (v == null || (matched != null && matched.contains(v))) continue;
            Float lift = map.remove(v);
            if (lift != null && v.getTranslationY() != 0f) {
                v.setTranslationY(v.getTranslationY() + lift.floatValue());
            }
        }
    }

    /**
     * 多多视频控件整组抬高：右侧操作栏 / 左下文案作者 / 进度条同量上抬，
     * 组内最下底边精确停在 Dock 上方 4dp（targetBottom），原生间距不变。
     *
     * 日志证据（0.2.30，22:14~22:15 视频页）：悬浮钮扫描在视频页只认到
     * 右下 1~2 颗，量随翻页在 0~388px 间跳（上限 120dp 顶格），其余控件
     * 没人管、被认到的又逐颗算量 —— 控件相对位置拆散、没到原位；且旧
     * 写入条件恒假，量根本没落到 translationY 上。
     *
     * 单次实测幂等：未抬底边 = 当前底边 − 自身 translationY，绝对设定。
     * 翻页中入场页控件底边还在屏下（> rootH+8dp）不认、离场页底边已升过
     * 目标线上方 72dp 不认，两页都不乱抬，停稳后同帧到位、无升起过程；
     * 量封顶 110dp（底边贴屏底时需抬约 96dp），防瞬态几何把控件拽飞。
     */
    private static void scanPddVideoControls(ViewGroup root, ViewGroup bar,
                                             int rootW, int rootH, int dockTop,
                                             int targetBottom, float d,
                                             FabState st) {
        int maxLift = (int) (110f * d);
        int secondaryBand = (int) (72f * d);
        ArrayList<View> cand = new ArrayList<View>();
        ArrayList<int[]> geo = new ArrayList<int[]>(); // 未抬 left, top, right, bottom
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(root);
        int visited = 0;
        int[] loc = new int[2];
        long scanT0 = android.os.SystemClock.uptimeMillis();
        while (!stack.isEmpty() && visited++ < 5000) {
            if ((visited & 255) == 0
                    && android.os.SystemClock.uptimeMillis() - scanT0 > 14L) break;
            View v = stack.poll();
            if (v == null || v == bar) continue;
            String cn = v.getClass().getName();
            if (cn.startsWith("com.aurora.")) continue; // 自家玻璃层整棵跳过
            boolean take = false;
            if (v != root && v.isShown() && v.getAlpha() > 0.02f
                    && v.getWidth() >= 12f * d
                    && v.getHeight() >= Math.max(2, (int) (2f * d))
                    && v.getHeight() <= rootH * 0.62f
                    && !(v.getWidth() >= rootW * 0.9f
                            && v.getHeight() >= rootH * 0.4f)
                    && !isVideoSurface(v)) {
                float ty = v.getTranslationY();
                Float rec = st.videoLifted.get(v);
                // 已记账的宿主改 ty 也不丢；未记账带大位移的是翻页/入场
                // 动画中的瞬态几何，不认（停稳 ty 回小再认）。
                if (rec != null || Math.abs(ty) <= 24f * d) {
                    v.getLocationInWindow(loc);
                    int effTy = rec != null ? -Math.round(rec.floatValue())
                            : Math.round(ty);
                    int top = loc[1] - effTy;
                    int bottom = top + v.getHeight();
                    if (top > rootH * 0.35f
                            && bottom > targetBottom - secondaryBand
                            && bottom <= rootH + (int) (8f * d)
                            && hasControlContent(v)
                            && !containsVideoSurface(v, rootW, rootH)) {
                        if (cand.size() < 64) {
                            cand.add(v);
                            geo.add(new int[]{loc[0], top,
                                    loc[0] + v.getWidth(), bottom});
                        }
                        take = true; // 最外层已认，子树不入栈防双重上抬
                    }
                }
            }
            if (!take && v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    if (c != null) stack.add(c);
                }
            }
        }
        // 分组：种子是最下那颗，组量 = 种子底边 − 目标线；纵向相邻
        // （间距 ≤48dp）且横向重叠过半、或同在底部带内的控件同组同量
        // （文案在左、操作栏在右不重叠，但同属底部控件组，间距要保）。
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
            int amt = Math.max(0, Math.min(maxLift, geo.get(i)[3] - targetBottom));
            ArrayList<Integer> group = new ArrayList<Integer>();
            group.add(i);
            assigned[i] = true;
            amount[i] = amt;
            boolean grew = true;
            while (grew) {
                grew = false;
                for (int j = 0; j < n; j++) {
                    if (assigned[j]) continue;
                    // 与种子底边差太远的是另一页/上部元素，不并组防串页。
                    if (geo.get(j)[3] < geo.get(i)[3] - (int) (200f * d)) continue;
                    for (int k = 0; k < group.size(); k++) {
                        int[] a = geo.get(group.get(k));
                        int[] b = geo.get(j);
                        int overlap = Math.min(a[2], b[2]) - Math.max(a[0], b[0]);
                        int narrower = Math.min(a[2] - a[0], b[2] - b[0]);
                        boolean nearY = b[1] <= a[3] + (int) (48f * d)
                                && b[3] >= a[1] - (int) (48f * d);
                        boolean bothBottomBand = a[3] > targetBottom - secondaryBand
                                && b[3] > targetBottom - secondaryBand;
                        if (nearY && (overlap > narrower / 2 || bothBottomBand)) {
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
        int maxApplied = 0;
        java.util.HashSet<View> candSet = new java.util.HashSet<View>(cand);
        for (int i = 0; i < n; i++) {
            View v = cand.get(i);
            if (amount[i] <= 0) {
                // 底边已不压目标线（离场页）：还原记账，跟宿主自然滑走。
                Float rec = st.videoLifted.remove(v);
                if (rec != null && v.getTranslationY() != 0f) {
                    v.setTranslationY(v.getTranslationY() + rec.floatValue());
                }
                continue;
            }
            // 宿主明显下沉隐藏（ty 正向 >24dp）不硬拽回；其余绝对设定
            // 恒钉目标线（旧悬浮钮条件恒假的坑这里不重犯）。
            if (v.getTranslationY() <= 24f * d
                    && v.getTranslationY() != -amount[i]) {
                v.setTranslationY(-amount[i]);
            }
            unclipAncestors(v, root, geo.get(i)[1] - amount[i],
                    geo.get(i)[3] - amount[i]);
            st.videoLifted.put(v, (float) amount[i]);
            hits++;
            maxApplied = Math.max(maxApplied, amount[i]);
        }
        // 不再是候选的旧记账：还在底部带内（宿主瞬态改 ty 漏认）保留
        // 并写回钉住；已离带/离树（翻页回收）还原，复用不带旧抬高。
        for (View v : new ArrayList<View>(st.videoLifted.keySet())) {
            if (v == null || candSet.contains(v)) continue;
            Float rec = st.videoLifted.get(v);
            if (rec == null) continue;
            boolean keep = false;
            if (v.isAttachedToWindow() && v.isShown()) {
                int[] l2 = new int[2];
                v.getLocationInWindow(l2);
                int rawBottom = l2[1] + v.getHeight()
                        - Math.round(v.getTranslationY());
                keep = rawBottom > targetBottom - secondaryBand
                        && rawBottom <= rootH + (int) (8f * d);
            }
            if (keep) {
                if (v.getTranslationY() <= 24f * d
                        && v.getTranslationY() != -rec.floatValue()) {
                    v.setTranslationY(-rec.floatValue());
                }
            } else {
                st.videoLifted.remove(v);
                if (v.getTranslationY() != 0f) {
                    v.setTranslationY(v.getTranslationY() + rec.floatValue());
                }
            }
        }
        long sig = hits * 100000L + maxApplied;
        if (sig != st.videoDiagSig) {
            st.videoDiagSig = sig;
            Glass.log("Dock:拼多多视频控件上抬=" + hits
                    + " 量=" + maxApplied + "px 目标底边=" + targetBottom
                    + " dockTop=" + dockTop);
        }
    }

    private static boolean isVideoSurface(View v) {
        String cn = v.getClass().getName();
        return cn.contains("SurfaceView") || cn.contains("TextureView")
                || cn.contains("GLRender");
    }

    /** 子树里有大视频面的是页面容器，不是控件（抬了会带动画面）。 */
    private static boolean containsVideoSurface(View v, int rootW, int rootH) {
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(v);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 400) {
            View c = stack.poll();
            if (c == null) continue;
            if (c != v && isVideoSurface(c)
                    && c.getWidth() >= rootW * 0.5f
                    && c.getHeight() >= rootH * 0.3f) {
                return true;
            }
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View ch = g.getChildAt(i);
                    if (ch != null) stack.add(ch);
                }
            }
        }
        return false;
    }

    /** 带文字/可点/图片内容才算控件；纯背景/渐变层不抬。 */
    private static boolean hasControlContent(View v) {
        java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
        stack.add(v);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 200) {
            View c = stack.poll();
            if (c == null) continue;
            try {
                if (c.isClickable()) return true;
                if (c instanceof TextView) {
                    CharSequence t = ((TextView) c).getText();
                    if (t != null && t.length() > 0) return true;
                }
                if (c instanceof android.widget.ImageView) return true;
            } catch (Throwable ignored) {
            }
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View ch = g.getChildAt(i);
                    if (ch != null) stack.add(ch);
                }
            }
        }
        return false;
    }

    /**
     * 抬高后放开会裁掉控件的祖先裁剪（同番茄）：只放几何上真会裁到
     * 抬高后位置的祖先，全高祖先不碰，免滚动内容穿顶栏。
     */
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

    /** 右下悬浮按钮几何判据（返回顶部圆钮 / 个人中心红色搜索钮同量级）。 */
    private static boolean isPddFab(View v, ViewGroup root, int rootW, int rootH,
                                    int dockTop, float d, FabState st) {
        if (!v.isShown() || v.getAlpha() <= 0.02f) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < 32f * d || w > 120f * d) return false;
        // 聊天页双钮可能装在一个容器里（高约两颗钮）：子树带搜索/回顶部
        // 语义的容器放宽到 180dp，整组一起抬；单钮仍限 96dp。
        boolean labeled = hasFabLabel(v)
                || ((h > 96f * d || !v.isClickable()) && hasFabLabelDeep(v));
        if (h < 32f * d || h > (labeled ? 180f : 96f) * d) return false;
        // 可点击，或自带搜索/回顶部语义（RN 触摸层 clickable 标记不一定可靠）。
        if (!v.isClickable() && !labeled) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        Float prev = st.lifted.get(v);
        // 原始底边单次实测：当前底边 − 自身 translationY（记账还原在
        // 宿主清零 translationY 后会把底边算高，见 scanPddFabs）。
        int rawBottom = loc[1] + h - Math.round(v.getTranslationY());
        int rawTop = rawBottom - h;
        // 右下角：中心在右四分之一、左界过半屏、右缘不探出太多
        // （截图里搜索钮右缘离屏边还有一截，不要求贴边）。
        if (loc[0] + w * 0.5f < rootW * 0.72f) return false;
        if (loc[0] < rootW * 0.5f) return false;
        if (loc[0] + w > rootW + 24f * d) return false;
        // 底边落进 Dock 带、顶边在屏幕下部。叠放双钮的上钮底边在 Dock
        // 上方一颗钮的距离：带语义的放宽到 Dock 上沿上方 80dp 内也认，
        // 跟下钮同量上抬（见 scanPddFabs 整组逻辑），不然下钮抬上去会
        // 撞上钮。无语义的仍须底边真落进 Dock 带，防误抬普通元素。
        int bottomFloor = labeled ? dockTop - (int) (80f * d) : dockTop + (int) (4f * d);
        if (rawBottom <= bottomFloor) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * (labeled ? 0.60f : 0.68f)) return false;
        // 已抬过的点击动画改 translationY 不判不命中（旧法丢记账、
        // 先沉回再跳起）；未抬过且偏移过大疑似动画中列表项不碰。
        float ty = v.getTranslationY();
        if (prev == null && Math.abs(ty) > 40f * d) return false;
        // 滚动容器里的按钮是列表项，抬了会跟着列表走，不碰。
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 16) {
            String cn = p.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView")) {
                return false;
            }
            p = ((View) p).getParent();
        }
        return true;
    }

    /** 子树里带搜索/回顶部语义（双钮容器的语义在子钮上）。 */
    private static boolean hasFabLabelDeep(View v) {
        try {
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(v);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 64) {
                View u = stack.poll();
                if (u == null) continue;
                if (u != v && hasFabLabel(u)) return true;
                if (u instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) u;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasFabLabel(View v) {
        try {
            String label = v instanceof TextView ? String.valueOf(((TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            String idName = nameOf(v).toLowerCase(java.util.Locale.US);
            return label.contains("搜索") || label.contains("顶部")
                    || idName.contains("search") || idName.contains("back_top")
                    || idName.contains("backtop") || idName.contains("to_top");
        } catch (Throwable ignored) {
            return false;
        }
    }
}
