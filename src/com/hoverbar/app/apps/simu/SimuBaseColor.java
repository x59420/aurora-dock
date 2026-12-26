package com.hoverbar.app.apps.simu;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 丝目底色恢复老办法（山口 2026-12-26：压透明不行，用以前老办法）。
 *
 * 老办法证据：0.2.158 恢复记录——导航 inset/祖先链拉满到 decor、
 * container 下边距归零伸物理屏底、下内边距补原生栏高 55dp 保
 * 页面/首页卡片原生位置、背景只认实测来源延伸到 Dock 后面；
 * 再往前旧扫描时期 SimuChrome/SimuWindowChain 也是窗口链拉伸 +
 * container 铺底，背景只同步宿主整页纯色、取不到不刷猜测色
 * （0.2.40 日志：涂窗口底色 0xff100e1c 就是那条底色，不再涂）。
 * 0.2.165-0.2.171 压透明整套删除：不再压祖先链/decor/窗口背景，
 * 不再装窗口背景写回钩子，Spec 不再开 pressTransparentBase。
 * 首页卡片原生位置靠下内边距补 55dp 保持，不单独抬卡片；
 * 采样垫色只垫实测页面纯色，认不到不垫。其它宿主不动。
 */
public final class SimuBaseColor {
    private SimuBaseColor() {}

    private static final class State {
        int generation;
        int frames;
        String bgSource = "未认到";
        int bgColor;
    }

    private static final Map<View, State> STATES =
            Collections.synchronizedMap(new WeakHashMap<View, State>());

    public static void onSelectedChanged(View bar, ViewGroup decor, int selected) {
        if (bar == null || decor == null) return;
        State st = STATES.get(bar);
        if (st == null) { st = new State(); STATES.put(bar, st); }
        st.frames = 0;
        st.bgColor = 0;
        st.bgSource = "未认到";
        recheck(bar, decor, selected, st, ++st.generation, 60);
    }

    public static void onTeardown(View bar) {
        State st = STATES.remove(bar);
        if (st != null) st.generation++;
        UnifiedDock.setBackdropSuppressedExternal(bar, false);
        UnifiedDock.setPaintFillExternal(bar, 0);
    }

    private static void recheck(View bar, ViewGroup decor, int selected,
                                State st, int gen, int left) {
        if (gen != st.generation || !bar.isAttachedToWindow()) return;
        apply(bar, decor, selected, st);
        if (left <= 1) { logTruth(bar, decor, selected, st); return; }
        decor.postOnAnimation(() -> recheck(bar, decor, selected, st, gen, left - 1));
    }

    private static void apply(View bar, ViewGroup decor, int selected, State st) {
        st.frames++;
        try {
            if (st.frames == 1 || st.frames % 30 == 0) {
                UnifiedDock.reapplyTransparentNavExternal(bar);
                UnifiedDock.setBackdropSuppressedExternal(bar, false);
            }
            // 旧窗口链：祖先（含 rootView）拉满到 decor。
            Object cur = bar.getParent();
            int hops = 0;
            while (cur instanceof View && hops++ < 8) {
                View a = (View) cur;
                if (a == decor) break;
                UnifiedDock.stretchToParentBottomExternal(bar, a);
                cur = a.getParent();
            }
            View container = containerOf(bar);
            if (container != null) {
                float density = bar.getResources().getDisplayMetrics().density;
                int barH = (int) (55 * density);
                int color = pageColor(container, st);
                // 老铺底：下边距归零伸屏底 + 下内边距补 55dp 保卡片/页面原生 + 实测背景延伸。
                UnifiedDock.paveContentWithPaddingExternal(bar, container, barH, color);
                if (st.frames == 1 || st.frames % 30 == 0) {
                    UnifiedDock.setPaintFillExternal(bar, color);
                }
            }
        } catch (Throwable ignored) {}
    }

    /**
     * 背景只认整页实测纯色。20:14 真机：container 已伸到屏底 2772，
     * 但页根只到 2594、背景来源未认到没刷，2594 以下 container
     * 填充区没涂色，透出窗口层就是那条底色；旧复查只看 container
     * 底/内边距就判通过，是判错层。真层是页根以下的填充区，
     * 必须把页根实测色刷到 container 并复查实测背景。
     * 页根背景常不是 ColorDrawable（shape/渐变/图层 drawable），
     * 只认 ColorDrawable 永远认不到；这里逐层拆 drawable、再看
     * 页根子树里整宽大层背景、最后认主题 colorBackground 实测。
     */
    private static int pageColor(View container, State st) {
        View pageRoot = pageRootOf(container);
        int c = drawableColor(pageRoot);
        if (c != 0) { st.bgSource = "页根背景"; st.bgColor = c; return c; }
        c = largestSolidIn(pageRoot, container.getWidth());
        if (c != 0) { st.bgSource = "页根整宽大层"; st.bgColor = c; return c; }
        c = drawableColor(container);
        if (c != 0 && c != st.bgColor) {
            st.bgSource = "container原背景"; st.bgColor = c; return c;
        }
        c = themeBackground(container);
        if (c != 0) { st.bgSource = "主题colorBackground"; st.bgColor = c; return c; }
        if (st.bgColor != 0) return st.bgColor;
        st.bgSource = "未认到(填充区没涂色)";
        return 0;
    }

    private static int drawableColor(View v) {
        if (v == null) return 0;
        int c = drawableColor(v.getBackground());
        if (c != 0) return c;
        ColorStateList tint = v.getBackgroundTintList();
        if (tint != null && Color.alpha(tint.getDefaultColor()) > 0) {
            return tint.getDefaultColor();
        }
        return 0;
    }

    private static int drawableColor(Drawable d) {
        if (d == null) return 0;
        if (d instanceof ColorDrawable) {
            int c = ((ColorDrawable) d).getColor();
            return Color.alpha(c) > 0 ? c : 0;
        }
        if (d instanceof GradientDrawable) {
            ColorStateList cs = ((GradientDrawable) d).getColor();
            if (cs != null && Color.alpha(cs.getDefaultColor()) > 0) {
                return cs.getDefaultColor();
            }
            return 0;
        }
        if (d instanceof LayerDrawable) {
            LayerDrawable l = (LayerDrawable) d;
            for (int i = 0; i < l.getNumberOfLayers(); i++) {
                int c = drawableColor(l.getDrawable(i));
                if (c != 0) return c;
            }
            return 0;
        }
        if (d instanceof InsetDrawable) {
            return drawableColor(((InsetDrawable) d).getDrawable());
        }
        if (d instanceof RippleDrawable) {
            RippleDrawable r = (RippleDrawable) d;
            for (int i = 0; i < r.getNumberOfLayers(); i++) {
                int c = drawableColor(r.getDrawable(i));
                if (c != 0) return c;
            }
            return 0;
        }
        if (d instanceof StateListDrawable) {
            return drawableColor(((StateListDrawable) d).getCurrent());
        }
        return 0;
    }

    /** 页根子树里整宽大层的实测背景色（面积最大者），有界遍历。 */
    private static int largestSolidIn(View root, int width) {
        if (root == null || width <= 0) return 0;
        int[] best = new int[2];
        largestSolidIn(root, width, 0, new int[]{400}, best);
        return best[1];
    }

    private static void largestSolidIn(View v, int width, int depth,
                                       int[] budget, int[] best) {
        if (v == null || depth > 6 || budget[0]-- <= 0) return;
        if (v.getVisibility() == View.VISIBLE
                && v.getWidth() >= width * 0.9f && v.getHeight() >= 200) {
            int c = drawableColor(v);
            int area = v.getWidth() * Math.min(v.getHeight(), 4000);
            if (c != 0 && area > best[0]) { best[0] = area; best[1] = c; }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                largestSolidIn(g.getChildAt(i), width, depth + 1, budget, best);
            }
        }
    }

    private static int themeBackground(View v) {
        try {
            TypedValue tv = new TypedValue();
            if (v.getContext().getTheme().resolveAttribute(
                    android.R.attr.colorBackground, tv, true)
                    && tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && tv.type <= TypedValue.TYPE_LAST_COLOR_INT
                    && Color.alpha(tv.data) > 0) {
                return tv.data;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private static View containerOf(View bar) {
        if (!(bar.getParent() instanceof ViewGroup)) return null;
        ViewGroup root = (ViewGroup) bar.getParent();
        View best = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c == null || c == bar || c.getVisibility() != View.VISIBLE) continue;
            if (best == null || c.getHeight() > best.getHeight()) best = c;
        }
        return best;
    }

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
        return lp instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : -1;
    }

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
        int[] loc = new int[2]; v.getLocationInWindow(loc);
        int[] dloc = new int[2]; decor.getLocationInWindow(dloc);
        return loc[1] - dloc[1] + v.getHeight();
    }

    private static void logTruth(View bar, ViewGroup decor, int selected, State st) {
        try {
            View container = containerOf(bar);
            View pageRoot = pageRootOf(container);
            float density = bar.getResources().getDisplayMetrics().density;
            int screenH = decor.getHeight();
            int containerBottom = bottomInDecor(container, decor);
            int pad = container == null ? -1 : container.getPaddingBottom();
            int margin = container == null ? -1 : bottomMargin(container);
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            boolean paved = containerBottom >= screenH - 2;
            boolean padOk = Math.abs(pad - (int) (55 * density)) <= 2;
            // 真层复查：页根以下填充区必须实测涂上页色，只看
            // container 底到屏底不算去净（20:14 假通过根因）。
            int containerBg = drawableColor(container);
            boolean fillPainted = st.bgColor != 0 && containerBg == st.bgColor;
            String label = cellLabel(bar, selected);
            String detail = "格=" + selected + " 标签=" + (label.isEmpty() ? "?" : label)
                    + " 办法=老铺底"
                    + " container底=" + containerBottom + "/" + screenH
                    + " 页根底=" + bottomInDecor(pageRoot, decor)
                    + " 下边距=" + Math.round(margin / density) + "dp"
                    + " 下内边距=" + Math.round(pad / density) + "dp(补55保卡片原生)"
                    + " 背景来源=" + st.bgSource
                    + " 背景色=" + (st.bgColor == 0 ? "未刷" : "0x" + Integer.toHexString(st.bgColor))
                    + " container背景实测=" + (containerBg == 0 ? "无"
                            : "0x" + Integer.toHexString(containerBg))
                    + " 填充区涂色=" + fillPainted
                    + " 采样垫色=" + (st.bgColor == 0 ? "不垫" : "实测页色")
                    + " 导航栏=" + (nav == Color.TRANSPARENT ? "透明" : "未透明");
            if (paved && padOk && margin == 0 && fillPainted
                    && nav == Color.TRANSPARENT) {
                Glass.log("丝目:底色复查通过(老铺底) " + detail);
            } else {
                Glass.warn("丝目:底色复查没去净(老铺底) " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
