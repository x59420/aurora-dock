package com.hoverbar.app.apps.simu;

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
 * 丝目底栏底色/卡片位置/采样（2026-12-26 用户真机三条）：
 * 导航栏底色没去除；首页卡片回原生位置；动态和我的被当视频区采样。
 *
 * <p>官方包 5.18.0 主布局（activity_main.xml）结构：根 FrameLayout#rootView
 * 无背景；内容 FrameLayout#container 全屏但 layout_marginBottom=55dp
 * （给原生栏留位）；原生栏 LinearLayout#layoutTabs 55dp、背景
 * @color/mainTabBg 贴底。统一机制铺底会把 container 下边距改成负值
 * 拉到物理屏底，首页卡片被拉伸/下移，不在原生位置；导航栏透明只在
 * 挂载时压一次，宿主切页写回后没人复查；动态/我的页有视频面，
 * painter 采样把视频面画成黑块，玻璃像视频区采样一样发黑。
 *
 * <p>本家做法（只动丝目）：选中格变化（切页）后有界 24 帧复查——
 * 内容层下边距/下内边距还原原生并禁止再铺底拉伸（卡片回原生位置）；
 * 清根容器背景并登记拦截写回；重压导航栏透明；当前格是动态/我的
 * 就停玻璃采样（玻璃留半透明材质透出真画面），其它格恢复采样。
 * 只看栏的父层、直接兄弟和格子标签，不扫页面。
 * 每页实测一行日志（格/标签/导航栏色/内容下边距/停采），说真话。
 */
public final class SimuBaseColor {

    private SimuBaseColor() {}

    private static final class State {
        int generation;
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
        if (st != null) st.generation++;
        UnifiedDock.setBackdropSuppressedExternal(bar, false);
        UnifiedDock.setPaintFillExternal(bar, 0);
    }

    private static void recheck(View bar, ViewGroup decor, int selected,
                                State state, int gen, int framesLeft) {
        if (gen != state.generation || !bar.isAttachedToWindow()) return;
        apply(bar, selected);
        if (framesLeft <= 1) {
            logTruth(bar, decor, selected);
            return;
        }
        decor.postOnAnimation(() ->
                recheck(bar, decor, selected, state, gen, framesLeft - 1));
    }

    private static void apply(View bar, int selected) {
        try {
            float density = bar.getResources().getDisplayMetrics().density;
            int barH = (int) (55 * density);
            View container = containerOf(bar);
            int pageBg = pageBgColor(bar, container);
            // 首页卡片回原生位置 + 其它页底色不回来：内容层伸到屏底，
            // 下内边距补回 55dp，子页面高度不变卡片不移；内容层背景设页面
            // 底色，Dock 后面是页面底色延伸。上一版把下边距还原 55dp，
            // 底部那条露窗口底，其它页底色就回来了。
            if (container != null) {
                UnifiedDock.paveContentWithPaddingExternal(bar, container, barH, pageBg);
            }
            Object po = bar.getParent();
            if (po instanceof ViewGroup) {
                ViewGroup root = (ViewGroup) po;
                if (root.getBackground() != null) {
                    UnifiedDock.clearBgExternal(bar, root);
                }
            }
            UnifiedDock.reapplyTransparentNavExternal(bar);
            // 模糊不能停：上一版动态/我的停采，玻璃没模糊透出画面、
            // 白线原生图标也看不见。改采样垫页面底色：视频面画不进
            // 采样层的黑洞先垫底色，玻璃照常模糊、不发黑、不透底。
            UnifiedDock.setBackdropSuppressedExternal(bar, false);
            UnifiedDock.setPaintFillExternal(bar, pageBg);
        } catch (Throwable ignored) {}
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

    /** 页面底色：当前页根/内容层的纯色背景，取不到按深浅模式兜底。 */
    private static int pageBgColor(View bar, View container) {
        try {
            if (container instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) container;
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    View c = g.getChildAt(i);
                    if (c == null || c.getVisibility() != View.VISIBLE) continue;
                    int col = solidBg(c);
                    if (col != 0) return col;
                }
                int col = solidBg(container);
                if (col != 0) return col;
            }
        } catch (Throwable ignored) {}
        boolean dark = (bar.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        return dark ? 0xFF101010 : 0xFFFFFFFF;
    }

    private static int solidBg(View v) {
        android.graphics.drawable.Drawable bg = v.getBackground();
        if (bg instanceof android.graphics.drawable.ColorDrawable) {
            int c = ((android.graphics.drawable.ColorDrawable) bg).getColor();
            if (Color.alpha(c) > 200) return c;
        }
        return 0;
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

    /** 内容层（container）：栏的最大直接兄弟的下边距实测。 */
    private static int containerBottomMargin(View bar) {
        Object po = bar.getParent();
        if (!(po instanceof ViewGroup)) return -1;
        ViewGroup root = (ViewGroup) po;
        View best = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c == null || c == bar || c.getVisibility() != View.VISIBLE) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        if (best == null) return -1;
        ViewGroup.LayoutParams lp = best.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            return ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
        }
        return -1;
    }

    /** 每页实测一行：只报量到的数，导航栏没透明就明说。 */
    private static void logTruth(View bar, ViewGroup decor, int selected) {
        try {
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            String label = cellLabel(bar, selected);
            int margin = containerBottomMargin(bar);
            View container = containerOf(bar);
            int pad = container == null ? -1 : container.getPaddingBottom();
            int fill = pageBgColor(bar, container);
            float density = bar.getResources().getDisplayMetrics().density;
            String detail = "格=" + selected
                    + " 标签=" + (label.isEmpty() ? "?" : label)
                    + " 导航栏=" + (nav == Color.TRANSPARENT ? "透明"
                            : "未透明(0x" + Integer.toHexString(nav) + ")")
                    + " 内容下边距=" + Math.round(margin / density) + "dp"
                    + " 内容下内边距=" + Math.round(pad / density) + "dp"
                    + " 采样垫色=0x" + Integer.toHexString(fill)
                    + " 停采=否";
            if (nav == Color.TRANSPARENT) {
                Glass.log("丝目:底色复查 " + detail);
            } else {
                Glass.warn("丝目:底色复查导航栏没去净 " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
