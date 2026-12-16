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
 * 所以不认 id、只认几何：可点击、贴右缘、底边落进 Dock 带、尺寸是悬浮
 * 按钮量级，且不在滚动容器里（防误抬列表项里的按钮，抬了会跟着列表走）。
 *
 * 上抬量 = 底边 −（Dock 上沿 − 4dp 间隙），translationY 实现，触摸区域跟随，
 * 不动原生布局。布局监听同帧扫描（切 tab 新按钮出现即抬，不先沉后跳）；
 * 不再命中的已抬按钮还原，避免页面切换后残留偏移。
 */
public final class MomoChrome {

    private MomoChrome() {}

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

    /** 切 tab 后新页按钮布局同帧就抬，不等下一轮 tick（防先被盖住再跳上去）。 */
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
            // 原生底栏可能已被压成 0 高：loc 是底边不是上沿，按「底边 − 原栏高」
            // 还原上沿再算 Dock 上沿（同淘宝/贴吧/京东/拼多多，栏高正常时等值）。
            int barTop = barLoc[1] + bar.getHeight() - barH;
            // Dock 64dp 高、与原生底栏同中心（IsoOverlay 同公式）。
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
                if (isFab(v, root, rootW, rootH, dockTop, d, st)) {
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
            long sig = matched.size();
            if (sig != st.diagSig) {
                st.diagSig = sig;
                Glass.log("Dock:陌陌悬浮按钮上抬=" + matched.size()
                        + " dockTop=" + dockTop);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 右下悬浮按钮几何判据。已抬的按钮底边在 Dock 上方，按折回的未抬底边判。 */
    private static boolean isFab(View v, ViewGroup root, int rootW, int rootH,
                                 int dockTop, float d, State st) {
        if (!v.isShown() || !v.isClickable()) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < 40f * d || w > 230f * d) return false;
        if (h < 34f * d || h > 84f * d) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        Float prev = st.lifted.get(v);
        int rawBottom = loc[1] + h + (prev == null ? 0 : (int) prev.floatValue());
        int rawTop = rawBottom - h;
        int right = loc[0] + w;
        // 贴右缘（截图里 pill 右端甚至探出屏外），左界在右半屏。
        if (right < rootW - 16f * d) return false;
        if (loc[0] < rootW * 0.5f) return false;
        // 底边落进 Dock 带、顶边在屏幕下部；底边不超出屏底太多。
        if (rawBottom <= dockTop + 4f * d) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * 0.68f) return false;
        // 宿主自己在用 translationY 做动画的别打架（我们抬过的值除外）。
        float ty = v.getTranslationY();
        if (ty != 0f && (prev == null || ty != -prev.floatValue())) return false;
        // 滚动容器里的按钮是列表项，抬了会跟着列表走，不碰。
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 16) {
            String cn = p.getClass().getName();
            // ViewPager 不排除：悬浮按钮本就住在 tab 页里；列表项在 RecyclerView 里。
            if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView")) {
                return false;
            }
            p = ((View) p).getParent();
        }
        return true;
    }
}
