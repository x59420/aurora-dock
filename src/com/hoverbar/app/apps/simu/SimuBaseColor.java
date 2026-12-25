package com.hoverbar.app.apps.simu;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 丝目底色压透明不动高度（2026-12-26 用户定 + 0.2.163 真机日志）。
 *
 * <p>官方包 5.18.0 主布局 activity_main.xml：根 FrameLayout#rootView
 * 无背景；内容 FrameLayout#container 全屏、layout_marginBottom=55dp
 * （给原生栏留位）、无背景；原生栏 LinearLayout#layoutTabs 55dp、
 * 背景 @color/mainTabBg（#ff1f1f2f）贴底。主题 AppTheme 窗口底
 * @color/window（#ff100e1c），导航栏/状态栏同色。
 *
 * <p>0.2.163 真机日志（06:49）实测五格：container/root/content 底
 * 都是 2772/2772、内容下边距 0dp、下内边距 55dp、背景来源=窗口底、
 * 背景色=0xff100e1c，动态/我的采样垫色也是 0xff100e1c，底色还是在。
 * 根子是旧办法把 container 拉满屏底后拿窗口底色涂到 Dock 后面——
 * 涂的那条就是用户看到的底色。整套删除：不再导航 inset 归零、
 * 不再祖先链拉满、不再 container 下边距归零/下内边距补 55dp、
 * 不再把窗口底色涂到 container 或采样垫色。
 *
 * <p>本家做法（只动丝目）：底色层逐层完全压透明——原生栏背景
 * （统一机制已压，栏高不归零）、container 背景、rootView 背景、
 * 祖先链背景、decor 背景、窗口背景；每层登记拦截宿主写回，压的
 * 是哪几层进日志。内容高度/位置不动：container 原生下边距 55dp/
 * 下内边距原样，首页卡片停原生位置，页根背景是页面自己的不压
 * （只记日志）。导航栏重压透明。采样模糊不停、采样不垫色
 * （不涂窗口底色）。拆除时窗口背景还原，其余层统一机制账本还原。
 */
public final class SimuBaseColor {

    private SimuBaseColor() {}

    private static final class State {
        int generation;
        final Map<String, String> pressed = new LinkedHashMap<>();
        Drawable origWindowBg;
        boolean windowPressed;
        int nativeMargin = Integer.MIN_VALUE;
        int nativePad = -1;
        int nativeBarH = -1;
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
        recheck(bar, decor, selected, state, gen, 60);
    }

    public static void onTeardown(View bar) {
        State st = STATES.remove(bar);
        if (st != null) {
            st.generation++;
            restoreWindowBg(bar, st);
        }
        UnifiedDock.setBackdropSuppressedExternal(bar, false);
        UnifiedDock.setPaintFillExternal(bar, 0);
    }

    private static void recheck(View bar, ViewGroup decor, int selected,
                                State state, int gen, int framesLeft) {
        if (gen != state.generation || !bar.isAttachedToWindow()) return;
        apply(bar, decor, state);
        if (framesLeft <= 1) {
            logTruth(bar, decor, selected, state);
            return;
        }
        decor.postOnAnimation(() ->
                recheck(bar, decor, selected, state, gen, framesLeft - 1));
    }

    private static void apply(View bar, ViewGroup decor, State state) {
        try {
            if (!state.windowPressed && state.origWindowBg == null) {
                state.origWindowBg = decor.getBackground();
            }
            if (state.nativeBarH < 0 && bar.getHeight() > 0) {
                state.nativeBarH = bar.getHeight();
            }
            View container = containerOf(bar);
            if (container != null) {
                // 原生边距/内边距记一笔，复查对账没被改过。
                if (state.nativeMargin == Integer.MIN_VALUE) {
                    state.nativeMargin = bottomMargin(container);
                    state.nativePad = container.getPaddingBottom();
                }
                // container 背景压透明，不再涂窗口底色到 Dock 后面。
                press(bar, state, "container", container);
            }
            // rootView + 祖先链 + decor 背景压透明：container 没盖住
            // 的底部那截露的就是这几层和窗口背景。只压背景，
            // 不拉高度、不清内边距、不动 inset。
            Object cur = bar.getParent();
            int hops = 0;
            while (cur instanceof ViewGroup && hops++ < 8) {
                ViewGroup a = (ViewGroup) cur;
                press(bar, state, a == decor ? "decor" : "祖先层", a);
                if (a == decor) break;
                cur = a.getParent();
            }
            pressWindowBg(bar, decor, state);
            UnifiedDock.reapplyTransparentNavExternal(bar);
            // 采样模糊不停（停采玻璃没模糊）；采样不垫色，
            // 不再把窗口底色 0xff100e1c 涂进采样层。
            UnifiedDock.setBackdropSuppressedExternal(bar, false);
            UnifiedDock.setPaintFillExternal(bar, 0);
        } catch (Throwable ignored) {}
    }

    /** 压一层底色完全透明并登记层名/原色进日志账（同层只记一次）。 */
    private static void press(View bar, State state, String name, View v) {
        if (v == null) return;
        String key = name + "@" + System.identityHashCode(v);
        String before = bgDesc(v);
        boolean ok = UnifiedDock.pressTransparentExternal(bar, v);
        if (!state.pressed.containsKey(key)) {
            state.pressed.put(key, name + "(" + v.getClass().getSimpleName()
                    + " 原背景=" + before + (ok ? " 已压透明" : " 没压掉") + ")");
        }
    }

    /** 窗口背景压透明：主题 @color/window #ff100e1c 就是那条底色。 */
    private static void pressWindowBg(View bar, ViewGroup decor, State state) {
        try {
            Window w = windowOf(decor);
            if (w == null) {
                state.pressed.put("window", "窗口背景(没拿到Window 没压掉)");
                return;
            }
            if (!state.windowPressed) {
                state.pressed.put("window",
                        "窗口背景(原背景=" + bgDesc(decor) + " 已压透明)");
            }
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            state.windowPressed = true;
        } catch (Throwable t) {
            state.pressed.put("window", "窗口背景(压失败 " + t + ")");
        }
    }

    private static void restoreWindowBg(View bar, State state) {
        try {
            if (!state.windowPressed) return;
            Object po = bar.getParent();
            View anchor = po instanceof View ? (View) po : bar;
            Window w = windowOf(anchor);
            if (w != null) w.setBackgroundDrawable(state.origWindowBg);
            state.windowPressed = false;
        } catch (Throwable ignored) {}
    }

    private static Window windowOf(View v) {
        Context ctx = v == null ? null : v.getContext();
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return ((Activity) ctx).getWindow();
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }

    /** 背景实测描述：纯色报色值，非纯色报类名，空报无。 */
    private static String bgDesc(View v) {
        Drawable bg = v.getBackground();
        if (bg == null) return "无";
        if (bg instanceof ColorDrawable) {
            return "0x" + Integer.toHexString(((ColorDrawable) bg).getColor());
        }
        return bg.getClass().getSimpleName();
    }

    /** 内容层 container：栏的最大直接兄弟。 */
    private static View containerOf(View bar) {
        Object po = bar.getParent();
        if (!(po instanceof ViewGroup)) return null;
        ViewGroup root = (ViewGroup) po;
        View best = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c == null || c == bar || c.getVisibility() != View.VISIBLE) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        return best;
    }

    /** 当前页根：container 最上面一层可见子层（fragment 根），只记日志不压。 */
    private static View pageRootOf(View container) {
        if (!(container instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) container;
        for (int i = g.getChildCount() - 1; i >= 0; i--) {
            View c = g.getChildAt(i);
            if (c != null && c.getVisibility() == View.VISIBLE) return c;
        }
        return null;
    }

    private static int bottomMargin(View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            return ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
        }
        return -1;
    }

    /** 选中格标签：只看底栏直接子格内的 TextView，不扫页面。 */
    private static String cellLabel(View bar, int selected) {
        if (!(bar instanceof ViewGroup)) return "";
        ViewGroup g = (ViewGroup) bar;
        int idx = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c == null || c.getVisibility() == View.GONE) continue;
            if (idx++ != selected) continue;
            return firstText(c, 0);
        }
        return "";
    }

    private static String firstText(View v, int depth) {
        if (v == null || depth > 3) return "";
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && cs.length() > 0) return cs.toString().trim();
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                String t = firstText(g.getChildAt(i), depth + 1);
                if (!t.isEmpty()) return t;
            }
        }
        return "";
    }

    private static int bottomInDecor(View v, ViewGroup decor) {
        if (v == null) return -1;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        int[] dloc = new int[2];
        decor.getLocationInWindow(dloc);
        return loc[1] - dloc[1] + v.getHeight();
    }

    /** 每页实测一行：压了哪几层、高度位置没变、没压净就明说。 */
    private static void logTruth(View bar, ViewGroup decor, int selected, State state) {
        try {
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            String label = cellLabel(bar, selected);
            View container = containerOf(bar);
            View pageRoot = pageRootOf(container);
            float density = bar.getResources().getDisplayMetrics().density;
            int margin = container == null ? -1 : bottomMargin(container);
            int pad = container == null ? -1 : container.getPaddingBottom();
            boolean containerClear = container == null
                    || container.getBackground() == null;
            boolean decorClear = decor.getBackground() == null;
            boolean heightNative = margin == state.nativeMargin
                    && pad == state.nativePad;
            boolean barNative = bar.getHeight() > 0
                    && (state.nativeBarH < 0 || bar.getHeight() == state.nativeBarH);
            boolean navClear = nav == Color.TRANSPARENT;
            String detail = "格=" + selected
                    + " 标签=" + (label.isEmpty() ? "?" : label)
                    + " 压透明层=" + state.pressed.values()
                    + " container底=" + bottomInDecor(container, decor)
                    + "/" + decor.getHeight()
                    + " 页根底=" + bottomInDecor(pageRoot, decor)
                    + " 页根背景=" + (pageRoot == null ? "?" : bgDesc(pageRoot))
                    + "(页面自己的不压)"
                    + " 内容下边距=" + Math.round(margin / density) + "dp"
                    + " 内容下内边距=" + Math.round(pad / density) + "dp"
                    + (heightNative ? "(原生没改)" : "(被改了!原生边距="
                            + state.nativeMargin + "px 内边距=" + state.nativePad + "px)")
                    + " 原生栏高=" + bar.getHeight() + "px"
                    + (barNative ? "(原生没归零)" : "(被改了!)")
                    + " decor背景=" + (decorClear ? "已压透明" : "还在")
                    + " 窗口背景=" + (state.windowPressed ? "已压透明" : "没压掉")
                    + " 导航栏=" + (navClear ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")")
                    + " 采样垫色=不垫(不涂窗口底色) 停采=否";
            if (containerClear && decorClear && state.windowPressed
                    && navClear && heightNative && barNative) {
                Glass.log("丝目:底色复查通过(压透明不动高度) " + detail);
            } else {
                Glass.warn("丝目:底色复查没去净 " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
