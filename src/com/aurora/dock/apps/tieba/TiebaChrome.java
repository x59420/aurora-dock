package com.aurora.dock.apps.tieba;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import com.aurora.dock.Glass;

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
        boolean layoutHooked;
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

    /** 切页后按钮布局同帧就抬，不等下一轮 tick（防先被盖住再跳上去）。 */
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
            int dockTop = Glass.dockTop(act, decor, rootH, d,
                    barTop + (barH - (int) (64f * d)) / 2);
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (120f * d);

            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(root);
            java.util.HashSet<View> matched = new java.util.HashSet<View>();
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 4000) {
                View v = stack.poll();
                if (v == null || v == bar) continue;
                if (isManageButton(v, root, rootW, rootH, dockTop, d, st)) {
                    int[] loc = new int[2];
                    v.getLocationInWindow(loc);
                    // loc 含已生效的 translationY；先折回未抬底边再算上抬量，幂等。
                    Float prev = st.lifted.get(v);
                    float curLift = prev == null ? 0f : prev.floatValue();
                    int rawBottom = loc[1] + v.getHeight() + (int) curLift;
                    int lift = rawBottom - targetBottom;
                    if (lift > maxLift) lift = maxLift;
                    if (lift >= (int) (4f * d)) {
                        if (v.getTranslationY() != -lift) v.setTranslationY(-lift);
                        st.lifted.put(v, (float) lift);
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
            // 宿主自己写过 translationY 的不碰。
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                Float lift = st.lifted.remove(v);
                if (lift != null && v.getTranslationY() == -lift.floatValue()) {
                    v.setTranslationY(0f);
                }
            }
            long sig = matched.size() * 100000L + dockTop;
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:贴吧管理按钮上抬=" + matched.size()
                        + " dockTop=" + dockTop + " target=" + targetBottom);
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
        int rawBottom = loc[1] + h + (prev == null ? 0 : (int) prev.floatValue());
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
            if (w > 130f * d || h > 140f * d) return false;
        } else {
            if (!v.isClickable()) return false;
            if (w > 110f * d || h > 110f * d) return false;
        }
        // 宿主自己在用 translationY 做动画的别打架（我们抬过的值除外）。
        float ty = v.getTranslationY();
        if (ty != 0f && (prev == null || ty != -prev.floatValue())) return false;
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
