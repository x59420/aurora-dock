package com.hoverbar.app.apps.tencentpioneer;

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
 * 腾讯先锋底色恢复老办法（山口 2026-12-26：压透明不行，用以前老办法）。
 *
 * 老办法证据：0.2.157 恢复记录——清根容器背景 +
 * paveContentWithPaddingExternal：Pager 下边距归零伸到屏底、
 * 下内边距补回原生栏高 56dp 保页底/滑到底原生位置、Pager 背景
 * 设页面底色；再往前旧扫描时期 takeOverBand/growContentToBottom
 * 也是内容延伸铺底。0.2.165-0.2.171 压透明整套删除：不再压
 * 祖先链/decor/窗口背景，不再装窗口背景写回钩子，Spec 不再开
 * pressTransparentBase（原生栏高归零、统一内容铺底恢复）。
 * 祖先链拉满到 decor 是旧窗口链铺底的一部分，防根容器停在
 * 导航栏内边距上沿、Pager 底到不了屏底（0.2.163 日志 Pager
 * 底 2644/2772）。内容原生位置靠下内边距补 56dp 保持；
 * 中间加号弹层不填充、高亮/文字色不动、其它宿主不动。
 */
public final class TxfBaseColor {
    private TxfBaseColor() {}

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
        recheck(bar, decor, selected, st, ++st.generation, 60);
    }

    public static void onTeardown(View bar) {
        State st = STATES.remove(bar);
        if (st != null) st.generation++;
    }

    private static void recheck(View bar, ViewGroup decor, int selected,
                                State st, int gen, int left) {
        if (gen != st.generation || !bar.isAttachedToWindow()) return;
        apply(bar, decor, st);
        if (left <= 1) { logTruth(bar, decor, selected, st); return; }
        decor.postOnAnimation(() -> recheck(bar, decor, selected, st, gen, left - 1));
    }

    private static void apply(View bar, ViewGroup decor, State st) {
        st.frames++;
        try {
            if (st.frames == 1 || st.frames % 30 == 0) {
                UnifiedDock.reapplyTransparentNavExternal(bar);
            }
            if (!(bar.getParent() instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) bar.getParent();
            float density = bar.getResources().getDisplayMetrics().density;
            int barH = (int) (56 * density);
            // 老办法：清根容器背景（登记拦截写回，拆除还原）。
            if (root.getBackground() != null) UnifiedDock.clearBgExternal(bar, root);
            View pager = null;
            for (int i = 0; i < root.getChildCount(); i++) {
                View c = root.getChildAt(i);
                if (c == null || c == bar) continue;
                if (c.getHeight() > decor.getHeight() * 0.25f
                        && c.getWidth() > decor.getWidth() * 0.5f) { pager = c; continue; }
                if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 0) continue;
                if (c instanceof TextView && ((TextView) c).getText() != null
                        && ((TextView) c).getText().length() > 0) continue;
                if (root.getWidth() > 0 && c.getWidth() < root.getWidth() * 0.8f) continue;
                if (c.getHeight() > barH * 1.5f) continue;
                if (c.getBackground() != null) UnifiedDock.clearBgExternal(bar, c);
            }
            // 旧窗口链：祖先拉满到 decor，内容才铺得到物理屏底。
            Object cur = root;
            int hops = 0;
            while (cur instanceof View && hops++ < 8) {
                View a = (View) cur;
                if (a == decor) break;
                UnifiedDock.stretchToParentBottomExternal(bar, a);
                cur = a.getParent();
            }
            if (pager != null) {
                // 20:14 真机 Pager 底 2644/2772 差 128px：只归零下边距
                // 不改高度，Pager 固定高时伸不到屏底。先把 Pager 本身
                // 拉满父层底（高度 MATCH_PARENT），再铺底补内边距。
                UnifiedDock.stretchToParentBottomExternal(bar, pager);
                int color = pageColor(pager, decor, st);
                // 老铺底：下边距归零伸屏底 + 下内边距补 56dp 保页底原生 + 背景页面底色。
                UnifiedDock.paveContentWithPaddingExternal(bar, pager, barH, color);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * 页面底色只认实测。20:14 真机背景来源未认到没刷：页根背景
     * 不是 ColorDrawable 时旧代码永远认不到，Pager 填充区没涂色
     * 就是那条底色。逐层拆 drawable、看当前页整宽大层、最后认
     * 主题 colorBackground；认不到照样不刷猜测色，日志说真话。
     */
    private static int pageColor(View pager, ViewGroup decor, State st) {
        if (pager instanceof ViewGroup) {
            View page = currentPage((ViewGroup) pager, decor);
            int c = drawableColor(page);
            if (c != 0) { st.bgSource = "当前页根背景"; st.bgColor = c; return c; }
            c = largestSolidIn(page, pager.getWidth());
            if (c != 0) { st.bgSource = "当前页整宽大层"; st.bgColor = c; return c; }
        }
        int c = drawableColor(pager);
        if (c != 0 && c != st.bgColor) {
            st.bgSource = "Pager原背景"; st.bgColor = c; return c;
        }
        c = themeBackground(pager);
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

    private static View currentPage(ViewGroup pager, ViewGroup decor) {
        int center = decor.getWidth() / 2;
        View best = null;
        for (int i = 0; i < pager.getChildCount(); i++) {
            View c = pager.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            int[] loc = new int[2]; c.getLocationInWindow(loc);
            int[] dloc = new int[2]; decor.getLocationInWindow(dloc);
            int left = loc[0] - dloc[0];
            if (left <= center && left + c.getWidth() >= center) return c;
            if (best == null) best = c;
        }
        return best;
    }

    private static View pagerOf(View bar, ViewGroup decor) {
        if (!(bar.getParent() instanceof ViewGroup)) return null;
        ViewGroup root = (ViewGroup) bar.getParent();
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c != null && c != bar
                    && c.getHeight() > decor.getHeight() * 0.25f
                    && c.getWidth() > decor.getWidth() * 0.5f) return c;
        }
        return null;
    }

    private static int bottomInDecor(View v, ViewGroup decor) {
        if (v == null) return -1;
        int[] loc = new int[2]; v.getLocationInWindow(loc);
        int[] dloc = new int[2]; decor.getLocationInWindow(dloc);
        return loc[1] - dloc[1] + v.getHeight();
    }

    private static void logTruth(View bar, ViewGroup decor, int selected, State st) {
        try {
            View pager = pagerOf(bar, decor);
            int screenH = decor.getHeight();
            int pagerBottom = bottomInDecor(pager, decor);
            int pageBottom = -1;
            if (pager instanceof ViewGroup) {
                pageBottom = bottomInDecor(currentPage((ViewGroup) pager, decor), decor);
            }
            float density = bar.getResources().getDisplayMetrics().density;
            int pad = pager == null ? -1 : pager.getPaddingBottom();
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            boolean paved = pagerBottom >= screenH - 2;
            boolean padOk = Math.abs(pad - (int) (56 * density)) <= 2;
            int pagerBg = drawableColor(pager);
            boolean fillPainted = st.bgColor != 0 && pagerBg == st.bgColor;
            View root = bar.getParent() instanceof View
                    ? (View) bar.getParent() : null;
            String detail = "格=" + selected + " 办法=老铺底"
                    + " Pager底=" + pagerBottom + "/" + screenH
                    + " 页底=" + pageBottom
                    + " Pager下内边距=" + Math.round(pad / density) + "dp(补56保内容原生)"
                    + " 背景来源=" + st.bgSource
                    + " 背景色=" + (st.bgColor == 0 ? "未刷" : "0x" + Integer.toHexString(st.bgColor))
                    + " Pager背景实测=" + (pagerBg == 0 ? "无"
                            : "0x" + Integer.toHexString(pagerBg))
                    + " 填充区涂色=" + fillPainted
                    + " 根底=" + bottomInDecor(root, decor)
                    + " 导航栏=" + (nav == Color.TRANSPARENT ? "透明" : "未透明");
            if (paved && padOk && fillPainted && nav == Color.TRANSPARENT) {
                Glass.log("腾讯先锋:底色复查通过(老铺底) " + detail);
            } else {
                Glass.warn("腾讯先锋:底色复查没去净(老铺底) " + detail);
            }
        } catch (Throwable ignored) {}
    }
}
