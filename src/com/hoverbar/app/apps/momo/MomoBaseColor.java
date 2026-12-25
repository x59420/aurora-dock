package com.hoverbar.app.apps.momo;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 陌陌底色（2026-12-26 用户真机：底色没有去除）。
 *
 * <p>官方包 9.23.9 主布局 activity_maintabs.xml 结构：内容层
 * FrameLayout#tabcontent 全屏但 layout_marginBottom=@dimen/maintabbottomtabbar
 * 给原生栏留位；底栏 LinearLayout#tabwidget 外面还有一层包装
 * FrameLayout#maintab_bottom_container，背景 @color/color_fff_to_0000，
 * 里面除了 tabwidget 还有一条 1dp 分隔线 View。统一机制的包装链判据
 * 要求唯一可见子，包装层有两个可见子所以没清，Dock 后面那条底色
 * 就是包装层背景；内容层下边距留位，底部那截也露窗口底。
 *
 * <p>本家做法（只动陌陌）：切页后有界 60 帧复查——清包装层背景和
 * 分隔线背景并登记拦截宿主写回；内容层伸到屏底、下内边距补回栏高
 * （页面高度不变），内容层背景设页面底色延伸到 Dock 后面；
 * 重压导航栏透明。只看栏的父层、直接兄弟和内容层当前页，不扫页面。
 * 每页实测一行日志（包装背景/导航栏/内容下边距/下内边距），说真话。
 * 原值记在 UnifiedDock 账上，拆除时统一还原。
 */
public final class MomoBaseColor {

    private MomoBaseColor() {}

    private static final class State {
        int generation;
        int cleared;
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
        state.cleared = 0;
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
                if (wrapper.getBackground() != null
                        && UnifiedDock.clearBgExternal(bar, wrapper)) {
                    state.cleared++;
                }
                if (wrapper instanceof ViewGroup) {
                    ViewGroup wg = (ViewGroup) wrapper;
                    for (int i = 0; i < wg.getChildCount(); i++) {
                        View c = wg.getChildAt(i);
                        if (c == null || c == bar) continue;
                        if (c.getBackground() != null
                                && c.getHeight() <= (int) (4 * density)
                                && UnifiedDock.clearBgExternal(bar, c)) {
                            state.cleared++;
                        }
                    }
                }
            }
            // 内容层 tabcontent：包装层的最大兄弟，伸到屏底保页面高度。
            View content = contentOf(bar, wrapper);
            if (content != null) {
                int barH = bar.getHeight() > 0 ? bar.getHeight()
                        : wrapper != null && wrapper.getHeight() > 0
                        ? wrapper.getHeight() : (int) (52 * density);
                UnifiedDock.paveContentWithPaddingExternal(
                        bar, content, barH, pageBgColor(bar, content));
            }
            UnifiedDock.reapplyTransparentNavExternal(bar);
        } catch (Throwable ignored) {}
    }

    /** 内容层：包装层的最大可见兄弟（tabcontent）。 */
    private static View contentOf(View bar, View wrapper) {
        View anchor = wrapper != null ? wrapper : bar;
        Object po = anchor.getParent();
        if (!(po instanceof ViewGroup)) return null;
        ViewGroup root = (ViewGroup) po;
        View best = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c == null || c == anchor || c.getVisibility() != View.VISIBLE) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        return best;
    }

    private static int pageBgColor(View bar, View content) {
        try {
            if (content instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) content;
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    View c = g.getChildAt(i);
                    if (c == null || c.getVisibility() != View.VISIBLE) continue;
                    int col = solidBg(c);
                    if (col != 0) return col;
                }
                int col = solidBg(content);
                if (col != 0) return col;
            }
        } catch (Throwable ignored) {}
        boolean dark = (bar.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        return dark ? 0xFF101010 : 0xFFFFFFFF;
    }

    private static int solidBg(View v) {
        Drawable bg = v.getBackground();
        if (bg instanceof ColorDrawable) {
            int c = ((ColorDrawable) bg).getColor();
            if (Color.alpha(c) > 200) return c;
        }
        return 0;
    }

    /** 每页实测一行：只报量到的数，底色没去净就明说。 */
    private static void logTruth(View bar, int selected, State state) {
        try {
            float density = bar.getResources().getDisplayMetrics().density;
            Object po = bar.getParent();
            View wrapper = po instanceof View ? (View) po : null;
            boolean wrapperClear = wrapper == null || wrapper.getBackground() == null;
            View content = contentOf(bar, wrapper);
            int margin = -1;
            int pad = -1;
            if (content != null) {
                ViewGroup.LayoutParams lp = content.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    margin = ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
                }
                pad = content.getPaddingBottom();
            }
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            boolean navClear = nav == Color.TRANSPARENT;
            String detail = "格=" + selected
                    + " 包装背景=" + (wrapperClear ? "已清" : "还在")
                    + " 导航栏=" + (navClear ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")")
                    + " 内容下边距=" + Math.round(margin / density) + "dp"
                    + " 内容下内边距=" + Math.round(pad / density) + "dp"
                    + " 本次清=" + state.cleared + "层";
            if (wrapperClear && navClear && margin == 0) {
                Glass.log("陌陌:底色复查通过 " + detail);
            } else {
                Glass.warn("陌陌:底色复查没去净 " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
