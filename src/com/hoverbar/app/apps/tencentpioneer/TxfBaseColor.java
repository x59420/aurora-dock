package com.hoverbar.app.apps.tencentpioneer;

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
 * 腾讯先锋底色压透明不动高度（2026-12-26 用户定 + 0.2.163 真机日志）。
 *
 * <p>官方包 8.0.0.7029501 主布局 res/UG.xml：根 ConstraintLayout
 * 背景 gamer_color_c03（#fff5f5f5）；GamerBottomTabLayout
 * （home_bottom_tab，56dp，背景 gu_skin_color_202 白）贴底；
 * BanScrollViewPager 高度 0、上贴顶、下约束到栏上沿；栏上方
 * 0.5dp 分隔线（默认 gone，背景 gu_skin_color_208）。
 *
 * <p>0.2.163 真机日志（06:49）实测：五格根背景已清、导航栏透明、
 * Pager 底 2644/2772、页底 2453、Pager 下内边距 56dp，底色还是在。
 * 2644 以下那截没有内容层盖着，露的是根容器往上祖先链/decor/
 * 窗口背景那几层底色；此前延伸 Pager 到屏底 + 下内边距补 56dp
 * 的铺底办法真机证明没去净，整套删除（不再改 Pager 高度/边距/
 * 内边距，不再给 Pager 刷页面底色）。
 *
 * <p>本家做法（只动腾讯先锋）：底色层逐层完全压透明——原生栏
 * 背景（统一机制已压，栏高不归零、布局原生）、根容器背景、栏的
 * 贴底兄弟色带/分隔线、Pager 背景、当前页贴底色带、根往上祖先链
 * 背景、decor 背景、窗口背景；每层登记拦截宿主写回，压的是哪几层
 * 进日志。内容高度/位置不动：Pager/页的边距内边距不改，页根背景
 * 是页面自己的背景不压（只记日志）。导航栏重压透明。中间「+」
 * 弹层不填充（用户已令删除），本家不碰；高亮/文字色在
 * TxfHighlight，不动。拆除时窗口背景还原，其余层由统一机制账本还原。
 */
public final class TxfBaseColor {

    private TxfBaseColor() {}

    private static final class State {
        int generation;
        final Map<String, String> pressed = new LinkedHashMap<>();
        Drawable origWindowBg;
        boolean windowPressed;
        int nativePagerPad = -1;
        int nativeBarH = -1;
    }

    private static final Map<View, State> STATES =
            Collections.synchronizedMap(new WeakHashMap<View, State>());

    /** 切页（或挂载验真通过）后调用：有界逐帧复查底色，帧数用完就停。 */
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
            // 导航栏底色切页会写回，逐帧重压透明。
            UnifiedDock.reapplyTransparentNavExternal(bar);
            if (!state.windowPressed && state.origWindowBg == null) {
                state.origWindowBg = decor.getBackground();
            }
            Object po = bar.getParent();
            if (!(po instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) po;
            float density = bar.getResources().getDisplayMetrics().density;
            int barH = (int) (56 * density);
            if (state.nativeBarH < 0 && bar.getHeight() > 0) {
                state.nativeBarH = bar.getHeight();
            }

            // 根容器背景 gamer_color_c03：Pager 没盖住的底部露的就是它往上那几层。
            press(bar, state, "根容器", root);

            // 栏的直接兄弟：贴底色带/分隔线压透明（gone 的也压，
            // 宿主切页把它显示出来时已经没色了；大块内容层单独认 Pager）。
            View pager = null;
            for (int i = 0; i < root.getChildCount(); i++) {
                View c = root.getChildAt(i);
                if (c == null || c == bar) continue;
                if (c.getHeight() > decor.getHeight() * 0.25f
                        && c.getWidth() > decor.getWidth() * 0.5f) {
                    pager = c; // 大块内容层（ViewPager）
                    continue;
                }
                if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 0) {
                    continue;
                }
                if (c instanceof TextView
                        && ((TextView) c).getText() != null
                        && ((TextView) c).getText().length() > 0) {
                    continue;
                }
                if (root.getWidth() > 0 && c.getWidth() < root.getWidth() * 0.8f) {
                    continue;
                }
                if (c.getHeight() > barH * 1.5f) continue;
                press(bar, state, "栏旁色带", c);
            }

            // Pager 背景压透明；Pager 高度/边距/内边距一律不动
            // （删掉延伸铺底：不再下边距归零、不再补 56dp 内边距、
            // 不再刷页面底色）。原生内边距记一笔，复查时对账没变。
            if (pager != null) {
                if (state.nativePagerPad < 0) {
                    state.nativePagerPad = pager.getPaddingBottom();
                }
                press(bar, state, "Pager", pager);
            }

            // 当前页：只压页内贴底色带，页根背景/下内边距保留原生。
            if (pager instanceof ViewGroup) {
                View page = currentPage((ViewGroup) pager, decor);
                if (page instanceof ViewGroup) {
                    ViewGroup pg = (ViewGroup) page;
                    for (int i = 0; i < pg.getChildCount(); i++) {
                        View c = pg.getChildAt(i);
                        if (c == null || c.getVisibility() == View.GONE) continue;
                        if (c instanceof ViewGroup
                                && ((ViewGroup) c).getChildCount() > 0) continue;
                        if (c instanceof TextView
                                && ((TextView) c).getText() != null
                                && ((TextView) c).getText().length() > 0) continue;
                        if (pg.getWidth() > 0
                                && c.getWidth() < pg.getWidth() * 0.8f) continue;
                        if (c.getHeight() > barH * 1.5f) continue;
                        int[] loc = new int[2];
                        c.getLocationInWindow(loc);
                        int[] dloc = new int[2];
                        decor.getLocationInWindow(dloc);
                        int bottom = loc[1] - dloc[1] + c.getHeight();
                        if (decor.getHeight() - bottom > barH) continue;
                        press(bar, state, "页内贴底色带", c);
                    }
                }
            }

            // 根往上祖先链 + decor 背景压透明：2644 以下露的底色
            // 就在这几层和窗口背景上。只压背景，不拉高度不清内边距。
            Object cur = root.getParent();
            int hops = 0;
            while (cur instanceof ViewGroup && hops++ < 8) {
                ViewGroup a = (ViewGroup) cur;
                press(bar, state, a == decor ? "decor" : "祖先层", a);
                if (a == decor) break;
                cur = a.getParent();
            }
            pressWindowBg(bar, decor, state);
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

    /** 窗口背景压透明：decor 底下那层，2644 以下最后露的就是它。 */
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

    /** ViewPager 当前页：可见且横向盖住屏幕中心的那一页。 */
    private static View currentPage(ViewGroup pager, ViewGroup decor) {
        int center = decor.getWidth() / 2;
        View best = null;
        for (int i = 0; i < pager.getChildCount(); i++) {
            View c = pager.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            int[] loc = new int[2];
            c.getLocationInWindow(loc);
            int[] dloc = new int[2];
            decor.getLocationInWindow(dloc);
            int left = loc[0] - dloc[0];
            if (left <= center && left + c.getWidth() >= center) return c;
            if (best == null) best = c;
        }
        return best;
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
            Object po = bar.getParent();
            if (!(po instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) po;
            View pager = null;
            for (int i = 0; i < root.getChildCount(); i++) {
                View c = root.getChildAt(i);
                if (c != null && c != bar
                        && c.getHeight() > decor.getHeight() * 0.25f
                        && c.getWidth() > decor.getWidth() * 0.5f) {
                    pager = c;
                    break;
                }
            }
            int screenH = decor.getHeight();
            int pagerBottom = bottomInDecor(pager, decor);
            int pageBottom = -1;
            String pageBg = "?";
            if (pager instanceof ViewGroup) {
                View page = currentPage((ViewGroup) pager, decor);
                if (page != null) {
                    pageBottom = bottomInDecor(page, decor);
                    pageBg = bgDesc(page);
                }
            }
            int pagerPad = pager == null ? -1 : pager.getPaddingBottom();
            boolean rootClear = root.getBackground() == null;
            boolean pagerClear = pager == null || pager.getBackground() == null;
            boolean decorClear = decor.getBackground() == null;
            boolean heightNative = state.nativePagerPad < 0
                    || pagerPad == state.nativePagerPad;
            boolean barNative = bar.getHeight() > 0
                    && (state.nativeBarH < 0 || bar.getHeight() == state.nativeBarH);
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            boolean navClear = nav == Color.TRANSPARENT;
            String detail = "格=" + selected
                    + " 压透明层=" + state.pressed.values()
                    + " 根背景=" + (rootClear ? "已压透明" : "还在")
                    + " Pager底=" + pagerBottom + "/" + screenH
                    + " 页底=" + pageBottom
                    + " 页根背景=" + pageBg + "(页面自己的不压)"
                    + " Pager下内边距=" + pagerPad + "px"
                    + (heightNative ? "(原生没改)" : "(被改了!原生=" + state.nativePagerPad + ")")
                    + " 原生栏高=" + bar.getHeight() + "px"
                    + (barNative ? "(原生没归零)" : "(被改了!)")
                    + " decor背景=" + (decorClear ? "已压透明" : "还在")
                    + " 窗口背景=" + (state.windowPressed ? "已压透明" : "没压掉")
                    + " 导航栏=" + (navClear ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")");
            if (rootClear && pagerClear && decorClear && state.windowPressed
                    && navClear && heightNative && barNative) {
                Glass.log("腾讯先锋:底色复查通过(压透明不动高度) " + detail);
            } else {
                Glass.warn("腾讯先锋:底色复查没去净 " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
