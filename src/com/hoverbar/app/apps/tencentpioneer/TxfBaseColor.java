package com.hoverbar.app.apps.tencentpioneer;

import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.UnifiedDock;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 腾讯先锋底色：恢复中间+截图那会儿同时成立的老办法，不发明新办法。
 *
 * 当时两件同时好：底色不在、内容恢复原生。旧扫描证据
 * （aurora-dock apps/tencentpioneer/TxfDock + TxfDockController）：
 * 1) takeOverBand55 让位：父层竖向 LinearLayout 时原生栏负上边距
 *    一栏高，内容权重区伸到屏底，栏本身尺寸不变只透明
 *    （zeroBarHeight=false）；负边距走不通时内容层负下边距伸到
 *    栏下面，清下内边距、打开 clip，滚动层下内边距清零
 *    （bleedContent）。内容原生位置靠负边距让位保持，不靠补
 *    56dp 内边距、不靠祖先/Pager/页拉伸 MATCH_PARENT。
 * 2) clearBarTwin 摘孪生层：全树找与底栏同宽（差≤8px）、高≤1.8
 *    栏高、纵向重叠≥60% 栏高、带背景、不是内容卡的那层纯色层
 *    （实测 1280x191@2516，栏@2581），清背景并登记拦写回。
 * 3) growContentToBottom：全宽容器短一截到不了屏底时显式高度
 *    长到屏底，顶部控件被顶走就停长那层。
 *
 * 后来弄丢的正是这套：干净重写删了让位/孪生层/长高，只清栏背景；
 * 再恢复时只恢复了拉伸+补内边距的形，没恢复负边距让位和全树
 * 孪生层判据，所以底色和内容位置总有一件不对。本文件按上面
 * 三件原样恢复，删掉祖先拉伸/Pager 拉伸/页补 56dp 那套。
 * 中间+弹层不填充。日志在动作当刻记层名/位置/颜色/父链，
 * 清完再读验真（UnifiedDock 底色动作行），本文件复查行记
 * Pager/页底、孪生层是否还在、让位边距实测。
 */
public final class TxfBaseColor {
    private TxfBaseColor() {}

    private static final class State {
        int generation;
        int frames;
        boolean applying;
        boolean listenerOn;
        final Map<View, Integer> topBad =
                Collections.synchronizedMap(new WeakHashMap<View, Integer>());
        final Map<View, Integer> topBaseline =
                Collections.synchronizedMap(new WeakHashMap<View, Integer>());
        final Map<View, Integer> lastGap =
                Collections.synchronizedMap(new WeakHashMap<View, Integer>());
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
        if (st.applying) return;
        st.applying = true;
        st.frames++;
        try {
            if (st.frames == 1 || st.frames % 30 == 0) {
                UnifiedDock.reapplyTransparentNavExternal(bar);
            }
            if (!(bar.getParent() instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) bar.getParent();
            float density = bar.getResources().getDisplayMetrics().density;
            int barH = bar.getHeight() > 0 ? bar.getHeight()
                    : (int) (56 * density);
            watchLayout(bar, decor, root, st);
            UnifiedDock.pressTransparentExternal(bar, root);
            boolean yielded = false;
            if (root instanceof LinearLayout
                    && ((LinearLayout) root).getOrientation()
                            == LinearLayout.VERTICAL) {
                yielded = UnifiedDock.yieldBarTopMarginExternal(bar, barH);
            }
            View pager = pagerOf(bar, decor);
            if (!yielded && pager != null) {
                yielded = UnifiedDock.yieldContentBottomMarginExternal(
                        bar, pager, barH);
            }
            if (pager instanceof ViewGroup) {
                View page = currentPage((ViewGroup) pager, decor);
                if (page != null) bleed(bar, page, barH, new int[]{300});
            }
            clearBarTwin(bar, decor, barH);
            growContentToBottom(bar, decor, barH, st);
        } catch (Throwable ignored) {
        } finally {
            st.applying = false;
        }
    }

    /** 宿主写回布局时再跑一遍老办法（旧版布局守卫的等价物，有界）。 */
    private static void watchLayout(final View bar, final ViewGroup decor,
                                    ViewGroup root, final State st) {
        if (st.listenerOn) return;
        st.listenerOn = true;
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (st.applying || !bar.isAttachedToWindow()) return;
            if (STATES.get(bar) != st) return;
            decor.post(() -> {
                if (STATES.get(bar) == st && bar.isAttachedToWindow()) {
                    apply(bar, decor, st);
                }
            });
        });
    }

    private static void bleed(View bar, View v, int barH, int[] budget) {
        if (v == null || budget[0]-- <= 0) return;
        if ((v.canScrollVertically(1) || v.canScrollVertically(-1))
                && v.getHeight() > barH * 3) {
            UnifiedDock.clearScrollBottomPaddingExternal(bar, v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                bleed(bar, g.getChildAt(i), barH, budget);
            }
        }
    }

    private static Rect windowRect(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return new Rect(loc[0], loc[1],
                loc[0] + v.getWidth(), loc[1] + v.getHeight());
    }

    private static void clearBarTwin(View bar, ViewGroup decor, int barH) {
        Rect br = windowRect(bar);
        if (br.width() <= 0 || br.height() <= 0) return;
        ArrayDeque<View> q = new ArrayDeque<>();
        q.add(decor);
        int budget = 4000;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar) continue;
            if (v.getVisibility() == View.VISIBLE && v.getBackground() != null
                    && !isAncestorOf(v, bar)) {
                Rect r = windowRect(v);
                int overlap = Math.max(0,
                        Math.min(r.bottom, br.bottom) - Math.max(r.top, br.top));
                boolean sameBand = Math.abs(r.width() - br.width()) <= 8
                        && r.height() > 0
                        && r.height() <= (int) (br.height() * 1.8f)
                        && overlap >= br.height() * 0.6f;
                if (sameBand && !isContentCard(v, bar)) {
                    UnifiedDock.pressTransparentExternal(bar, v);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
    }

    private static boolean isAncestorOf(View a, View v) {
        Object p = v.getParent();
        while (p instanceof View) {
            if (p == a) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    /** 内容卡片：高过 72dp、带文字/图标/可点子项、非底栏祖先。 */
    private static boolean isContentCard(View v, View bar) {
        float d = v.getResources().getDisplayMetrics().density;
        if (!(v instanceof ViewGroup) || v.getHeight() <= 72f * d) return false;
        if (isAncestorOf(v, bar)) return false;
        ArrayDeque<View> q = new ArrayDeque<>();
        q.add(v);
        int budget = 160;
        while (!q.isEmpty() && budget-- > 0) {
            View c = q.poll();
            if (c != v && (c instanceof TextView
                    || c instanceof android.widget.ImageView
                    || c.isClickable())) return true;
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return false;
    }

    private static void growContentToBottom(View bar, ViewGroup decor,
                                            int barH, State st) {
        int screenH = decor.getHeight();
        int screenW = decor.getWidth();
        if (screenH <= 0 || screenW <= 0) return;
        float density = bar.getResources().getDisplayMetrics().density;
        int nav = Math.max(0, screenH - bottomInDecor(bar, decor));
        int maxGap = barH + nav + (int) (28 * density);
        ArrayDeque<View> q = new ArrayDeque<>();
        q.add(decor);
        int budget = 2000;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || v == bar || v == decor) {
                if (v instanceof ViewGroup) pushKids(q, (ViewGroup) v);
                continue;
            }
            if (v.getVisibility() == View.VISIBLE
                    && v.getWidth() >= screenW * 0.8f
                    && v.getHeight() >= screenH * 0.55f) {
                int bottom = bottomInDecor(v, decor);
                int gap = screenH - bottom;
                Integer bad = st.topBad.get(v);
                Integer prevGap = st.lastGap.get(v);
                if (gap > 2 && gap <= maxGap && (bad == null || bad < 2)
                        && (prevGap == null || Math.abs(prevGap - gap) > 2)
                        && !isAncestorOf(v, bar)) {
                    st.lastGap.put(v, gap);
                    int topBefore = topInDecor(v, decor);
                    Integer base = st.topBaseline.get(v);
                    if (base == null) st.topBaseline.put(v, topBefore);
                    if (UnifiedDock.growHeightToScreenExternal(bar, v, screenH)) {
                        final View grown = v;
                        final int baseTop = base == null ? topBefore : base;
                        decor.postDelayed(() -> {
                            int topAfter = topInDecor(grown, decor);
                            if (Math.abs(topAfter - baseTop) > 4) {
                                Integer n = st.topBad.get(grown);
                                st.topBad.put(grown, n == null ? 1 : n + 1);
                                Glass.warn("腾讯先锋:老办法长高顶走顶部 层="
                                        + grown.getClass().getName()
                                        + " 顶=" + baseTop + ">" + topAfter
                                        + "，这一层停长");
                            }
                        }, 140L);
                    }
                }
            }
            if (v instanceof ViewGroup) pushKids(q, (ViewGroup) v);
        }
    }

    private static void pushKids(ArrayDeque<View> q, ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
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
        View best = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c != null && c != bar && c.getVisibility() == View.VISIBLE
                    && c.getHeight() > decor.getHeight() * 0.25f
                    && c.getWidth() > decor.getWidth() * 0.5f) {
                if (best == null || c.getHeight() > best.getHeight()) best = c;
            }
        }
        return best;
    }

    private static int bottomInDecor(View v, ViewGroup decor) {
        if (v == null) return -1;
        int[] loc = new int[2]; v.getLocationInWindow(loc);
        int[] dloc = new int[2]; decor.getLocationInWindow(dloc);
        return loc[1] - dloc[1] + v.getHeight();
    }

    private static int topInDecor(View v, ViewGroup decor) {
        int[] loc = new int[2]; v.getLocationInWindow(loc);
        int[] dloc = new int[2]; decor.getLocationInWindow(dloc);
        return loc[1] - dloc[1];
    }

    private static String nameOf(View v) {
        if (v == null) return "null";
        String id = null;
        try {
            if (v.getId() != View.NO_ID) {
                id = v.getResources().getResourceEntryName(v.getId());
            }
        } catch (Throwable ignored) {}
        return v.getClass().getName() + (id == null ? "" : "#" + id)
                + " " + v.getWidth() + "x" + v.getHeight();
    }

    private static void logTruth(View bar, ViewGroup decor, int selected, State st) {
        try {
            View pager = pagerOf(bar, decor);
            int screenH = decor.getHeight();
            int pagerBottom = bottomInDecor(pager, decor);
            View curPage = pager instanceof ViewGroup
                    ? currentPage((ViewGroup) pager, decor) : null;
            int pageBottom = bottomInDecor(curPage, decor);
            int exposed = Math.max(0, screenH - pageBottom);
            int nav = UnifiedDock.reapplyTransparentNavExternal(bar);
            View root = bar.getParent() instanceof View
                    ? (View) bar.getParent() : null;
            int topMargin = bar.getLayoutParams()
                    instanceof ViewGroup.MarginLayoutParams
                    ? ((ViewGroup.MarginLayoutParams) bar.getLayoutParams()).topMargin
                    : 0;
            int pagerBg = drawableColor(pager);
            String detail = "格=" + selected + " 办法=老让位+孪生层+长高"
                    + " 栏=" + nameOf(bar) + " topMargin=" + topMargin
                    + " 根=" + nameOf(root)
                    + " 根背景=" + (root == null || root.getBackground() == null
                            ? "无" : root.getBackground().getClass().getName())
                    + " Pager=" + nameOf(pager)
                    + " Pager底=" + pagerBottom + "/" + screenH
                    + " 页=" + nameOf(curPage)
                    + " 页底=" + pageBottom + "/" + screenH
                    + " 露出底条=" + exposed + "px"
                    + " 页下内边距=" + (curPage == null ? -1
                            : curPage.getPaddingBottom()) + "px"
                    + " Pager背景=" + (pagerBg == 0 ? "无"
                            : "0x" + Integer.toHexString(pagerBg))
                    + " 导航栏=" + (nav == Color.TRANSPARENT
                            ? "透明" : "未透明0x" + Integer.toHexString(nav))
                    + UnifiedDock.ancestorWindowTruthExternal(bar);
            if (exposed <= 2 && nav == Color.TRANSPARENT
                    && (root == null || root.getBackground() == null)) {
                Glass.log("腾讯先锋:底色复查实测 " + detail);
            } else {
                Glass.warn("腾讯先锋:底色复查没去净 " + detail
                        + " 卡在哪:露出底条=" + exposed + "px"
                        + "（逐层名见底色动作行）");
            }
        } catch (Throwable ignored) {}
    }

    private static int drawableColor(View v) {
        if (v == null) return 0;
        Drawable d = v.getBackground();
        if (d instanceof ColorDrawable) return ((ColorDrawable) d).getColor();
        return d == null ? 0 : 1;
    }
}
