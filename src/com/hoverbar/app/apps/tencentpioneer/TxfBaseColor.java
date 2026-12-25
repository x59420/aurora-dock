package com.hoverbar.app.apps.tencentpioneer;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 腾讯先锋各页底色（2026-12-26 用户真机：首页底色去除了，其它页面没去除）。
 *
 * <p>官方包 8.0.0.7029501 主布局（res/UG.xml）结构：
 * 根 ConstraintLayout 带背景色 gamer_color_c03；GamerBottomTabLayout
 * （home_bottom_tab，56dp）贴底；BanScrollViewPager 高度 0、上贴顶、
 * 下约束到栏上沿；栏上方还有一条 0.5dp 分隔线 View（默认 gone）。
 * 所以 Dock 后面那条底色不是栏自己（栏已藏且写回被吞），是根容器背景
 * 从 ViewPager 没盖住的底部那截露出来；各页 fragment 还可能给原生栏
 * 预留了下内边距/贴底色带。首页内容铺满看不见，其它页就露出来。
 * 切页时原生栏 visibility 不变，统一机制的清底色不会重跑——这就是
 * 「首页干净、其它页不干净」的原因。
 *
 * <p>本家做法（只动腾讯先锋）：选中格变化（切页）后有界 24 帧复查——
 * 清根容器背景并登记拦截宿主写回、清栏的贴底兄弟色带（含分隔线）、
 * 重新实测把 ViewPager 铺到屏底、清当前页根的下内边距和页内贴底色带。
 * 只看栏的父层、直接兄弟和 ViewPager 当前页的直接子，不扫页面。
 * 每页实测一行日志（根背景/Pager底/页底/清了几层），说真话。
 * 原值都记在 UnifiedDock 账上，拆除时统一还原。
 */
public final class TxfBaseColor {

    private TxfBaseColor() {}

    private static final class State {
        int generation;
        int lastLoggedTab = -1;
        int cleared;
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
            // 导航栏底色切页回来（用户真机：首页干净、切页后导航栏底色在、
            // 回首页也有）：上一版复查只清根背景/Pager，没重压导航栏，
            // 宿主切页写回的导航栏色/对比度保护没人压。切页后逐帧重压。
            UnifiedDock.reapplyTransparentNavExternal(bar);
            Object po = bar.getParent();
            if (!(po instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) po;
            float density = bar.getResources().getDisplayMetrics().density;
            int barH = (int) (56 * density);

            // 根容器背景：Pager 没盖住的底部那截露的就是它。
            if (root.getBackground() != null
                    && UnifiedDock.clearBgExternal(bar, root)) {
                state.cleared++;
            }

            // 栏的直接兄弟：贴底色带/分隔线清背景（gone 的也清，
            // 宿主切页把它显示出来时已经没色了；大块内容层不动）。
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
                if (c.getBackground() == null) continue;
                if (root.getWidth() > 0 && c.getWidth() < root.getWidth() * 0.8f) {
                    continue;
                }
                if (c.getHeight() > barH * 1.5f) continue;
                if (UnifiedDock.clearBgExternal(bar, c)) state.cleared++;
            }

            // 切页后内容层可能换了：重新实测铺到屏底。
            UnifiedDock.forcePullContent(bar);

            // 当前页：清给原生栏预留的下内边距和页内贴底色带。
            if (pager instanceof ViewGroup) {
                View page = currentPage((ViewGroup) pager, decor);
                if (page != null) {
                    if (UnifiedDock.clearBottomPaddingExternal(
                            bar, page, (int) (96 * density))) {
                        state.cleared++;
                    }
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
                            if (c.getBackground() == null) continue;
                            if (pg.getWidth() > 0
                                    && c.getWidth() < pg.getWidth() * 0.8f) continue;
                            if (c.getHeight() > barH * 1.5f) continue;
                            // 只清贴着页底的那条，不碰页面中间的分隔线。
                            int[] loc = new int[2];
                            c.getLocationInWindow(loc);
                            int[] dloc = new int[2];
                            decor.getLocationInWindow(dloc);
                            int bottom = loc[1] - dloc[1] + c.getHeight();
                            if (decor.getHeight() - bottom > barH) continue;
                            if (UnifiedDock.clearBgExternal(bar, c)) state.cleared++;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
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

    /** 每页实测一行：只报量到的数，底色没去净就明说。 */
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
            int pagerBottom = -1;
            int pageBottom = -1;
            int pagePad = -1;
            if (pager != null) {
                int[] loc = new int[2];
                pager.getLocationInWindow(loc);
                int[] dloc = new int[2];
                decor.getLocationInWindow(dloc);
                pagerBottom = loc[1] - dloc[1] + pager.getHeight();
                if (pager instanceof ViewGroup) {
                    View page = currentPage((ViewGroup) pager, decor);
                    if (page != null) {
                        int[] ploc = new int[2];
                        page.getLocationInWindow(ploc);
                        pageBottom = ploc[1] - dloc[1] + page.getHeight();
                        pagePad = page.getPaddingBottom();
                    }
                }
            }
            boolean rootClear = root.getBackground() == null;
            boolean paved = pagerBottom >= screenH - 2;
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            boolean navClear = nav == Color.TRANSPARENT;
            String detail = "格=" + selected
                    + " 根背景=" + (rootClear ? "已清" : "还在")
                    + " Pager底=" + pagerBottom + "/" + screenH
                    + " 页底=" + pageBottom
                    + " 页下内边距=" + pagePad
                    + " 导航栏=" + (navClear ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")")
                    + " 本次清=" + state.cleared + "层";
            if (rootClear && paved && navClear) {
                Glass.log("腾讯先锋:底色复查通过 " + detail);
            } else {
                Glass.warn("腾讯先锋:底色复查没去净 " + detail);
            }
            state.lastLoggedTab = selected;
        } catch (Throwable ignored) {}
    }
}
