package com.hoverbar.app.apps.momo;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 陌陌底色：只压透明。官方包主布局里底栏 LinearLayout#tabwidget
 * 外面有一层包装 FrameLayout#maintab_bottom_container 带背景，
 * 里面还有一条 1dp 分隔线；Dock 后面那条底色就是包装层背景。
 * 切页后有界 60 帧复查：包装层与分隔线背景压透明并登记拦截宿主
 * 写回，导航栏压透明；不动内容层、不动高度、不动边距/内边距。
 * 每页实测一行日志（包装背景/导航栏），说真话。
 * 原值记在 UnifiedDock 账上，拆除时统一还原。
 */
public final class MomoBaseColor {

    private MomoBaseColor() {}

    private static final class State {
        int generation;
        int cleared;
        // 清过的层去重记名：旧版每帧重复计数，60帧x2层报成120层假数。
        final java.util.Set<View> seen =
                Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
        final StringBuilder names = new StringBuilder();
    }

    private static String layerName(View v) {
        String id = null;
        try {
            id = v.getId() == View.NO_ID ? null
                    : v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable ignored) {}
        return v.getClass().getSimpleName() + (id == null ? "" : "#" + id);
    }

    private static void countCleared(State state, View v) {
        if (state.seen.add(v)) {
            state.cleared++;
            if (state.names.length() > 0) state.names.append(';');
            state.names.append(layerName(v));
        }
    }

    private static final Map<View, State> STATES =
            Collections.synchronizedMap(new WeakHashMap<View, State>());

    /** 切页（或挂载验真通过）后调用：有界逐帧复查，帧数用完就停。 */
    public static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        if (bar == null || decor == null) return;
        State st = STATES.get(bar);
        if (st == null) {
            st = new State();
            STATES.put(bar, st);
        }
        final State state = st;
        final int gen = ++state.generation;
        state.cleared = 0; state.seen.clear(); state.names.setLength(0);
        recheck(bar, decor, selected, state, gen, 60);
    }

    public static void onTeardown(View bar) {
        State st = STATES.remove(bar);
        if (st != null) st.generation++;
    }

    private static void recheck(View bar, ViewGroup decor, int selected,
                                State state, int gen, int framesLeft) {
        if (gen != state.generation || !bar.isAttachedToWindow()) return;
        apply(bar, state);
        if (framesLeft <= 1) {
            logTruth(bar, selected, state);
            return;
        }
        decor.postOnAnimation(() ->
                recheck(bar, decor, selected, state, gen, framesLeft - 1));
    }

    private static void apply(View bar, State state) {
        try {
            float density = bar.getResources().getDisplayMetrics().density;
            // 包装层 maintab_bottom_container：背景 + 分隔线一起清。
            Object po = bar.getParent();
            View wrapper = po instanceof View ? (View) po : null;
            if (wrapper != null) {
                if (UnifiedDock.pressTransparentExternal(bar, wrapper)) {
                    countCleared(state, wrapper);
                }
                if (wrapper instanceof ViewGroup) {
                    ViewGroup wg = (ViewGroup) wrapper;
                    for (int i = 0; i < wg.getChildCount(); i++) {
                        View c = wg.getChildAt(i);
                        if (c == null || c == bar) continue;
                        if (c.getHeight() <= (int) (4 * density)
                                && UnifiedDock.pressTransparentExternal(bar, c)) {
                            countCleared(state, c);
                        }
                    }
                }
            }
            UnifiedDock.reapplyTransparentNavExternal(bar);
        } catch (Throwable ignored) {}
    }

    /** 每页实测一行：只报量到的数，底色没去净就明说。 */
    private static void logTruth(View bar, int selected, State state) {
        try {
            Object po = bar.getParent();
            View wrapper = po instanceof View ? (View) po : null;
            boolean wrapperClear = wrapper == null || wrapper.getBackground() == null;
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            boolean navClear = nav == Color.TRANSPARENT;
            String detail = "格=" + selected
                    + " 包装层=" + (wrapper == null ? "无" : layerName(wrapper))
                    + " 包装背景=" + (wrapperClear ? "已清" : "还在")
                    + " 原生栏alpha=" + bar.getAlpha()
                    + " 导航栏=" + (navClear ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")")
                    + " 本次清唯一层=" + state.cleared + "层["
                    + state.names + "] "
                    + UnifiedDock.ancestorWindowTruthExternal(bar);
            if (wrapperClear && navClear && bar.getAlpha() <= 0.01f
                    && UnifiedDock.ancestorWindowCleanExternal(bar)) {
                Glass.log("陌陌:底色复查实测 " + detail);
            } else {
                Glass.warn("陌陌:底色复查没去净 " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
