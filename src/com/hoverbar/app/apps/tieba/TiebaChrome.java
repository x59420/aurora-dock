package com.hoverbar.app.apps.tieba;

import android.app.Activity;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import com.hoverbar.app.Glass;

import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * 百度贴吧左下角「管理」＋按钮上抬（用户截图：消息页左侧栏底部蓝色＋/管理，
 * 被 Dock 盖住点不到；同陌陌/拼多多悬浮按钮逻辑，镜像到左侧，
 * 抬到 Dock 上方）。
 *
 * 成因：按钮原生锚在左侧栏底边（底栏之上），内容铺到屏底后跟着沉进
 * Dock 带。认法：几何为主（贴左缘、底边落进 Dock 带、尺寸是侧栏按钮
 * 量级、不在滚动容器里），子树带「管理」文字/语义的优先放行尺寸；
 * 无语义时须可点击，防误抬列表项。
 *
 * 上抬量 = 底边 −（Dock 上沿 − 4dp 间隙），translationY 实现，触摸区域
 * 跟随，不动原生布局。布局监听同帧扫描（切页按钮出现即抬，不先沉后
 * 跳）；不再命中的已抬按钮还原，避免页面切换后残留偏移。
 */
public final class TiebaChrome {

    private TiebaChrome() {}

    private static final class State {
        /** 已上抬的按钮 → 上抬量 px（还原时核对宿主没改过 translationY）。 */
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        /** 已抬按钮 → 抬升时的 dockTop（锁存判据：上沿没动不重算量）。 */
        final WeakHashMap<View, Integer> liftedDockTop = new WeakHashMap<View, Integer>();
        /** 已抬按钮 → 目标底边（窗口坐标）：绘制前按绝对底边钉，不只钉 ty。 */
        final WeakHashMap<View, Integer> liftedTarget = new WeakHashMap<View, Integer>();
        /** 已抬按钮 → 最近一次命中的时刻（漏认滞回：瞬时漏认不立刻还原）。 */
        final WeakHashMap<View, Long> lastMatched = new WeakHashMap<View, Long>();
        boolean layoutHooked;
        boolean preDrawHooked;
        long diagSig = Long.MIN_VALUE;
        long lastPinLogAt;
        /** 稳住的 dockTop：可见区底边瞬时跳变不许带着按钮跳。 */
        int stableDockTop;
        int pendingDockTop;
        long pendingSince;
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

    /** 切页后按钮布局同帧就抬，不等下一轮 tick（防先被盖住再跳上去）。 */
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
                                // 绘制前钉绝对底边（目标线），不只钉自身 ty：
                                // 旧法恒钉 -lift 只能挡宿主改按钮自身 ty，
                                // 点击时祖先容器位移、侧栏布局重排、按钮
                                // 高度变化都会让底边跟着跑——高度对了、
                                // 一点还是往上跳就是它。按实测底边与目标
                                // 的差反向补 ty，画出的每一帧底边恒在目标线。
                                // 偏差过大（>64dp）多半是切页/回收/宿主
                                // 真要移走，不硬拽，交给 scan 还原。
                                for (java.util.Map.Entry<View, Float> e
                                        : new ArrayList<java.util.Map.Entry<View, Float>>(
                                                st.lifted.entrySet())) {
                                    View v = e.getKey();
                                    Integer target = v == null ? null
                                            : st.liftedTarget.get(v);
                                    if (v == null || e.getValue() == null
                                            || target == null || !v.isShown()) {
                                        continue;
                                    }
                                    int[] loc = new int[2];
                                    v.getLocationInWindow(loc);
                                    // 按压缩放时视觉底边 = pivot 处按
                                    // scaleY 收缩后的位置，loc+height
                                    // 量不到，按钮看着往上跳。按视觉
                                    // 底边钉，scaleY=1 时与旧法一致。
                                    int bottom = loc[1] + Math.round(
                                            v.getPivotY() + (v.getHeight()
                                                    - v.getPivotY()) * v.getScaleY());
                                    int diff = bottom - target.intValue();
                                    if (diff == 0) continue;
                                    float d = v.getResources().getDisplayMetrics().density;
                                    if (Math.abs(diff) > 64f * d) continue;
                                    float newTy = v.getTranslationY() - diff;
                                    // 动态钉底先更新守卫目标（第7项），
                                    // 否则自己的修正会被分发点改回旧目标。
                                    TiebaLayoutGuard.ownTranslationY(v, 0f, newTy);
                                    v.setTranslationY(newTy);
                                    // 记账同步钉后量，scan 锁存/还原不打架。
                                    st.lifted.put(v, -newTy);
                                    long now = SystemClock.elapsedRealtime();
                                    if (Math.abs(diff) > 2 && now - st.lastPinLogAt > 2000) {
                                        st.lastPinLogAt = now;
                                        Glass.log("Dock:贴吧管理按钮钉底修正 diff=" + diff
                                                + " bottom=" + bottom + " target=" + target
                                                + " ty=" + Math.round(newTy)
                                                + " h=" + v.getHeight()
                                                + " scaleY=" + v.getScaleY()
                                                + " pressed=" + v.isPressed());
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
            if (barLoc[1] <= 0 || barH <= 0) return;
            // 原生底栏可能已被压成 0 高（让位）：此时 loc 是底栏底边不是上沿，
            // 直接套公式会把 Dock 上沿算低（淘宝结算栏踩过）。先按
            // 「底边 − 原栏高」还原原生栏上沿，再算 Dock 上沿
            // （Dock 64dp 高、与原生底栏同中心，IsoOverlay 同公式）。
            int barTop = barLoc[1] + bar.getHeight() - barH;
            // Dock 实际定位不是与原生栏同中心：GlassDockController 按
            // 「可见区底边（与屏底−导航栏取小）− bottomGap − 高度」放，
            // 默认 8+64=72dp。旧同中心公式在贴吧（内容铺到物理屏底、
            // 原生栏约 56dp）把上沿算低约 12dp，按钮底边停进 Dock 里，
            // 用户真机反馈「抬得不够高」。按实际定位公式算，并读用户
            // 设置的高度/底边距；量不到可见区时退回同中心公式。
            int rawDockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            // dockTop 迟滞（点击跳的真根因）：Glass.dockTop 按窗口
            // 可见区底边算，点「＋管理」开面板/宿主改窗口时可见区
            // 底边瞬时跳变（日志 12-17 23:32 dockTop 一秒内
            // 2538→2473、target 跟着移 65px、钉底修正 diff=-65）。
            // 旧锁存只容 dockTop ±2px，跳变即失效重算 lift/target，
            // 按钮当场往上跳一下。改法：中等跳变（≤48dp）先按旧
            // dockTop 钉住，持续 800ms 还在新值才认（导航栏真显隐）；
            // 大跳变（旋转/改设置）立刻认。按钮目标线因此恒定。
            int dockTop = rawDockTop;
            long nowMs = SystemClock.elapsedRealtime();
            if (st.stableDockTop == 0
                    || Math.abs(rawDockTop - st.stableDockTop) > 48f * d) {
                st.stableDockTop = rawDockTop;
                st.pendingDockTop = 0;
            } else if (Math.abs(rawDockTop - st.stableDockTop) <= 2) {
                st.pendingDockTop = 0;
                dockTop = st.stableDockTop;
            } else if (Math.abs(rawDockTop - st.pendingDockTop) <= 2
                    && nowMs - st.pendingSince > 800) {
                st.stableDockTop = rawDockTop;
                st.pendingDockTop = 0;
            } else {
                if (Math.abs(rawDockTop - st.pendingDockTop) > 2) {
                    st.pendingDockTop = rawDockTop;
                    st.pendingSince = nowMs;
                    Glass.log("Dock:贴吧管理按钮 dockTop 跳变先稳住 raw="
                            + rawDockTop + " stable=" + st.stableDockTop);
                    final Activity fAct = act;
                    final ViewGroup fBar = bar;
                    final int fOrig = origBarH;
                    final State fSt = st;
                    root.postDelayed(new Runnable() {
                        @Override public void run() {
                            scan(fAct, fBar, fOrig, fSt);
                        }
                    }, 850);
                }
                dockTop = st.stableDockTop;
            }
            // 用户 2026-12-16 22:29：管理钮再抬高一点点（间隙 4dp→10dp）。
            int targetBottom = dockTop - (int) (10f * d);
            int maxLift = (int) (120f * d);

            java.util.HashSet<View> matched = new java.util.HashSet<View>();
            long now = SystemClock.elapsedRealtime();
            // 已抬按钮先直接复验：全树 BFS 预算截断/顺序变化漏认一轮时
            // 不丢记账（旧法漏认即还原、下一轮再抬回来，点击跳一下）。
            for (View lv : new ArrayList<View>(st.lifted.keySet())) {
                if (lv != null && isManageButton(lv, root, rootW, rootH, dockTop, d, st)) {
                    matched.add(lv);
                    st.lastMatched.put(lv, now);
                }
            }
            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(root);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 8000) {
                View v = stack.poll();
                if (v == null || v == bar) continue;
                if (isManageButton(v, root, rootW, rootH, dockTop, d, st)) {
                    int[] loc = new int[2];
                    v.getLocationInWindow(loc);
                    // 单次实测（同番茄/拼多多合并法）：布局底边 = 当前底边
                    // − 自身 translationY，与记账无关、绝对设定、幂等。
                    // 旧法用记账 prev 还原，点击时宿主清零/改 translationY
                    // （重绑/按压动画）后原始底边被算高一个 prev，抬升量
                    // 叠加——点一下自己往上跑就是它；ty 与记账不符时旧判据
                    // 还会判不命中、把记账还原掉，之后再也补不回来（不够高）。
                    float ty = v.getTranslationY();
                    Float prev = st.lifted.get(v);
                    // 已抬过子级时外层容器不再抢抬（父子交替命中
                    // 会让整块位置跳一截）；子级失效后外层下轮接手。
                    if (prev == null && hasLiftedDescendant(v, st)) {
                        // 不入栈子树，子级照常由记账/preDraw 钉住，
                        // 本轮把它记为仍命中防误还原。
                        for (View lv : st.lifted.keySet()) {
                            if (lv != null && isDescendantOf(lv, v)) {
                                matched.add(lv);
                                st.lastMatched.put(lv, now);
                            }
                        }
                        continue;
                    }
                    int layoutBottom = loc[1] + v.getHeight() - Math.round(ty);
                    int lift = layoutBottom - targetBottom;
                    // 锁存：已抬且 Dock 上沿没动（±2px）就恒用旧量，
                    // 点击改布局/动画帧不重算，位置不跳；Dock 位置
                    // 真变（旋转/改设置）才按新目标重算。
                    Integer prevDockTop = st.liftedDockTop.get(v);
                    if (prev != null && prevDockTop != null
                            && Math.abs(prevDockTop.intValue() - dockTop) <= 2
                            && Math.abs(lift - prev.floatValue()) <= 24f * d) {
                        lift = Math.round(prev.floatValue());
                    }
                    if (lift > maxLift) lift = maxLift;
                    if (lift >= (int) (4f * d)) {
                        // 之前抬过子级（外层容器这轮才认到）先摘掉子级
                        // 抬升，防父子双抬叠加。
                        unliftDescendants(v, st);
                        // 固定高度：最终底边恒钉目标线，不保留宿主点击
                        // 动画偏移（旧法 delta 跟随，点击时按钮往上跑）。
                        float want = -lift;
                        TiebaLayoutGuard.ownTranslationY(v, 0f, want);
                        if (ty != want) v.setTranslationY(want);
                        st.lifted.put(v, (float) lift);
                        st.liftedDockTop.put(v, dockTop);
                        st.liftedTarget.put(v, targetBottom);
                        st.lastMatched.put(v, now);
                        matched.add(v);
                        continue; // 最外层已抬，子树不再入栈防双重上抬
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
            // 不再命中的已抬按钮还原（切页/按钮消失后不留偏移）；
            // 但瞬时漏认不立刻还原：BFS 预算截断的一轮、点击动画/
            // 布局重排中判据抖动的一轮，旧法都会先还原再抬回来，
            // 看着就是点击跳一下。按钮还在显示且 700ms 内命中过就
            // 先留着（绘制前钉底保位置），真消失/切页超时再还原。
            boolean budgetHit = visited >= 8000 && !stack.isEmpty();
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                if (v.isShown() && v.isAttachedToWindow()) {
                    Long last = st.lastMatched.get(v);
                    if (last != null && now - last.longValue() < (budgetHit ? 3000 : 700)) {
                        continue;
                    }
                }
                unlift(v, st);
            }
            int liftSum = 0;
            for (View mv : matched) {
                Float lf = st.lifted.get(mv);
                if (lf != null) liftSum += Math.round(lf.floatValue());
            }
            long sig = matched.size() * 100000L + dockTop + liftSum * 7L;
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:贴吧管理按钮上抬=" + matched.size()
                        + " dockTop=" + dockTop + " target=" + targetBottom
                        + " lift=" + liftSum);
                if (matched.size() > 0) {
                    StringBuilder names = new StringBuilder();
                    for (View mv : matched) {
                        if (mv == null || names.length() >= 120) continue;
                        names.append(mv.getClass().getSimpleName()).append(' ');
                    }
                    com.hoverbar.app.Evidence.ok("抬高", 0L, "hook:raise",
                            "贴吧管理按钮上抬=" + matched.size()
                                    + " target=" + targetBottom + " lift=" + liftSum
                                    + " 明细=" + names.toString().trim());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 左下「管理」按钮判据。已抬的按钮底边在 Dock 上方，按折回的未抬底边判。 */
    private static boolean isManageButton(View v, ViewGroup root, int rootW, int rootH,
                                          int dockTop, float d, State st) {
        if (!v.isShown()) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < 32f * d || h < 28f * d) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        Float prev = st.lifted.get(v);
        // 已抬且实测底边还钉在目标线附近（贴左缘）就恒命中：点击时
        // 祖先位移/高度变化/语义文字变化让下面任一判据瞬时抖动，
        // 旧法判不命中→还原→再抬，点击跳一下。位置对就是它。
        if (prev != null && loc[0] <= 20f * d
                && Math.abs((loc[1] + h) - (dockTop - (int) (10f * d))) <= 64f * d) {
            return true;
        }
        // 未抬底边单次实测 = 当前底边 − ty，与宿主点击动画偏移无关、
        // 恒定不变。旧法再加 delta（宿主偏移）：点击动画把 ty 带偏时
        // rawBottom 跟着偏、可能跌出 Dock 带判不命中→记账被还原→
        // 下一轮再抬回来，这就是「点击还是会跳」。
        float ty0 = v.getTranslationY();
        int rawBottom = loc[1] + h - Math.round(ty0);
        int rawTop = rawBottom - h;
        // 贴左缘（侧栏按钮），右界在左四分之一。
        if (loc[0] > 20f * d) return false;
        if (loc[0] + w > rootW * 0.28f) return false;
        // 底边落进 Dock 带、顶边在屏幕下部；底边不超出屏底太多。
        if (rawBottom <= dockTop + 4f * d) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * 0.68f) return false;
        // 语义命中（子树「管理」）放宽尺寸（＋图标+标签+内边距的整块容器
        // 可能比 110dp 略大）；无语义须可点击且尺寸严格，防误抬装饰/列表项。
        boolean semantic = hasManageText(v);
        if (semantic) {
            // 外层整块容器认不到会退而抬内层文字，整块底边仍压在
            // Dock 里看着不够高；语义+贴左+底边进带已足够确定，放宽。
            if (w > 160f * d || h > 180f * d) return false;
        } else {
            if (!v.isClickable()) return false;
            if (w > 110f * d || h > 110f * d) return false;
        }
        // 宿主 translationY 动画不判不命中：scan 保留 delta 只维护
        // 抬升基准，动画帧里也保持命中，不再还原记账（旧法点一下
        // 就丢记账、之后补不回来）。无语义且宿主偏移过大的疑似
        // 动画中列表项仍不碰。
        if (!semantic && prev == null && Math.abs(ty0) > 40f * d) return false;
        // 滚动容器里的按钮多半是列表项，抬了会跟着列表走，不碰；
        // 但语义命中「管理」+ 上面的严格几何（贴左缘/底边进 Dock 带）
        // 已足够确定就是侧栏底部那颗——它若挂在左侧栏的 RecyclerView 里
        // 当固定尾项，旧判据会误杀、永远不抬。语义命中时放行，
        // translationY 触摸跟随、布局监听同帧复扫，回收重绑也能立刻补抬。
        if (!semantic) {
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
        }
        return true;
    }

    /** 摘掉我们加的抬升基准，保留宿主自己的 translationY 偏移。 */
    private static void unlift(View v, State st) {
        Float lift = st.lifted.remove(v);
        st.liftedDockTop.remove(v);
        st.liftedTarget.remove(v);
        st.lastMatched.remove(v);
        TiebaLayoutGuard.release(v, TiebaLayoutGuard.TRANSLATION_Y);
        if (lift == null) return;
        float ty = v.getTranslationY();
        if (ty != 0f) v.setTranslationY(ty + lift.floatValue());
    }

    /** 外层容器命中时，摘掉此前抬过的子级，防父子双抬。 */
    private static void unliftDescendants(View v, State st) {
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (st.lifted.containsKey(c)) unlift(c, st);
            unliftDescendants(c, st);
        }
    }

    private static boolean isDescendantOf(View v, View anc) {
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && hops++ < 32) {
            if (p == anc) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    private static boolean hasLiftedDescendant(View v, State st) {
        for (View lv : st.lifted.keySet()) {
            if (lv != null && lv != v && isDescendantOf(lv, v)) return true;
        }
        return false;
    }

    /** 子树里有没有「管理」文字或语义（＋图标与标签同容器时整块一起抬）。 */
    private static boolean hasManageText(View v) {
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.toString().contains("管理")) return true;
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && "管理".equals(t.toString().trim())) return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasManageText(g.getChildAt(i))) return true;
            }
        }
        return false;
    }
}
