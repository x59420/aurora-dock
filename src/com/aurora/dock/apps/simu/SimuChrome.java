package com.aurora.dock.apps.simu;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.TextView;

import com.aurora.dock.DockPrefs;
import com.aurora.dock.Glass;

import java.util.ArrayDeque;
import java.util.WeakHashMap;

/**
 * 丝目页面规则（2026-12-16 用户三条：我的页像视频区、系统导航栏
 * 底色没去除、卡片底进 Dock 后点不到；2026-12-17 用户：之前只是
 * 系统导航栏底色没去除，现在多了一大块底色，问是不是首页抬高
 * 的原因）。
 *
 * 是抬高的原因：上一版把 container 下边距从原生 55dp 抬到 Dock
 * 上方 4dp（距屏底约 76dp），内容底边是露出来了，但 container
 * 下方空出整整一条，透出 rootView/窗口底色，Dock 正后方就是
 * 一大块纯色带——比原来导航栏那一条大得多。
 *
 * 官方包 5.18.0 activity_main.xml 实证结构：rootView FrameLayout 里
 * container（match_parent、下边距 55dp）+ layoutTabs（55dp、底
 * mainTabBg #1f1f2f）。
 *
 * 改法与各家一致：内容铺到屏底、Dock 后面透真内容，可点性靠
 * 内边距补偿，不靠外边距让位。例外是首页（2026-12-17 用户：
 * 首页那里还是需要抬高）：首页是整屏卡片，卡片底必须固定停在
 * Dock 上方 4dp，内边距补偿压不住卡片——首页保留 container
 * 下边距抬高，但把 rootView 背景刷成页面同色，抬高空出的带与
 * 页面背景同色、不成块，Dock 玻璃采样到的也是页面色。
 * ① container 下边距归零，内容延伸到 Dock 后面，玻璃采样到
 *    真像素，不再有空带底色。
 * ② container 里的纵向滚动容器（列表/ScrollView）加
 *    paddingBottom = Dock 顶边距屏底 + 4dp 并放开 clipToPadding：
 *    滚动时条目照样从 Dock 后面过，滚到底最后一项停在 Dock
 *    上方 4dp，卡片底/列表末项点得到。横向 pager 不算滚动
 *    容器，往里找各页自己的列表；找到一层就不再往它里面找，
 *    防内外两层重复补偿。
 * ③ 没有滚动容器的静态页（我的页那类）：paddingBottom 加在
 *    container 的可见大子 View（页面根）上——页面根背景仍铺满
 *    到屏底（Dock 后是页面自己的底色，和页面同色，不成块），
 *    子内容被内边距顶到 Dock 上方。
 * ④ 系统导航栏透明兜底：导航栏色/分隔线透明、关对比度保护。
 *    原生底栏底那一条由 stripGuard 逐帧清（SimuSweep 已开）。
 *
 * container 认法不认 id：底栏的兄弟里整宽、够高的最大一块
 * （跳过自家玻璃层）。边距/内边距只在值不对时写，记账原值，
 * 宿主改写成新原值时采纳、不拿旧账顶回去，也不逐轮改布局。
 */
public final class SimuChrome {

    private SimuChrome() {}

    /** 已补偿内边距的 View → 原 paddingBottom px。 */
    private static final WeakHashMap<View, Integer> PADDED =
            new WeakHashMap<View, Integer>();
    /** 已打过诊断行的 container → 上次边距 px，防日志刷屏。 */
    private static final WeakHashMap<View, Integer> LOGGED =
            new WeakHashMap<View, Integer>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        try {
            fillContainer(act, bar);
        } catch (Throwable ignored) {
        }
        try {
            clearNavBar(act);
        } catch (Throwable ignored) {
        }
    }

    private static void fillContainer(Activity act, ViewGroup bar) {
        ViewParent p = bar.getParent();
        if (!(p instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) p;
        int rootW = parent.getWidth();
        int rootH = parent.getHeight();
        if (rootW <= 0 || rootH <= 0) return;
        View best = null;
        int bestArea = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null || c == bar) continue;
            if (c.getVisibility() != View.VISIBLE) continue;
            String cls = c.getClass().getName();
            if (cls.contains("IsoOverlay") || cls.contains("offlineglass")) continue;
            if (!(c.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) continue;
            int w = c.getWidth();
            int h = c.getHeight();
            if (w < rootW * 0.9f || h < rootH * 0.5f) continue;
            int area = w * h;
            if (area > bestArea) {
                bestArea = area;
                best = c;
            }
        }
        if (best == null) return;
        float d = act.getResources().getDisplayMetrics().density;
        int reserve = (int) ((DockPrefs.BOTTOM_GAP_DP + DockPrefs.HEIGHT_DP + 4) * d);
        ViewGroup.MarginLayoutParams mlp =
                (ViewGroup.MarginLayoutParams) best.getLayoutParams();
        if (isHomePage(best)) {
            // 首页整屏卡片：保留抬高，container 下边距 = Dock 顶边
            // 距屏底 + 4dp，卡片底固定停 Dock 上方；空出的带刷页面
            // 同色，不留底色块。不再叠内边距补偿，防双重抬高。
            if (mlp.bottomMargin != reserve) {
                int was = mlp.bottomMargin;
                mlp.bottomMargin = reserve;
                best.setLayoutParams(mlp);
                Integer logged = LOGGED.get(best);
                if (logged == null || logged.intValue() != was) {
                    LOGGED.put(best, was);
                    Glass.log("Dock:丝目首页抬高 下边距 " + was + "→" + reserve
                            + "px（卡片底停 Dock 上方 4dp）");
                }
            }
            paintRootLikePage(parent, best, rootW, rootH);
            return;
        }
        // ① 内容铺到屏底：下边距归零（原生 55dp / 上一版约 76dp
        //    都在 Dock 后留空带透底色）。
        if (mlp.bottomMargin != 0) {
            int was = mlp.bottomMargin;
            mlp.bottomMargin = 0;
            best.setLayoutParams(mlp);
            Integer logged = LOGGED.get(best);
            if (logged == null || logged.intValue() != was) {
                LOGGED.put(best, was);
                Glass.log("Dock:丝目内容下边距 " + was
                        + "→0px（内容铺到 Dock 后，不留底色带）");
            }
        }
        // ②③ 内边距补偿：Dock 顶边距屏底 + 4dp，末项停在 Dock 上方。
        int padded = 0;
        if (best instanceof ViewGroup) {
            padded = padScrollables((ViewGroup) best, rootW, rootH, reserve);
            if (padded == 0) {
                // 静态页：补在页面根上，背景铺满、子内容让位。
                View pageRoot = largestVisibleChild((ViewGroup) best, rootW, rootH);
                if (pageRoot != null && padOne(pageRoot, reserve)) padded = 1;
            }
        }
        if (padded > 0) {
            Glass.log("Dock:丝目底部内边距补偿 " + padded + " 处 reserve="
                    + reserve + "px（末项停 Dock 上方 4dp）");
        }
    }

    /** 首页判据：顶部 匹配/附近/新人 三段文字凑齐两段（整屏卡片页独有）。 */
    private static boolean isHomePage(View root) {
        int hits = 0;
        int budget = 3000;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof TextView) {
                CharSequence t = ((TextView) v).getText();
                if (t != null) {
                    String text = t.toString().trim();
                    if (text.equals("匹配") || text.equals("附近")
                            || text.equals("新人")) {
                        if (++hits >= 2) return true;
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        return false;
    }

    /**
     * 首页抬高空出的带刷页面同色：取 container/页面根的实色背景，
     * 读不到用整家深色 #100e1c（官方包 colors 实证）。同色不成块。
     */
    private static void paintRootLikePage(ViewGroup parent, View container,
                                          int rootW, int rootH) {
        int color = solidBg(container);
        if (color == 0 && container instanceof ViewGroup) {
            View pageRoot = largestVisibleChild((ViewGroup) container, rootW, rootH);
            if (pageRoot != null) color = solidBg(pageRoot);
        }
        if (color == 0) color = 0xFF100E1C;
        if (solidBg(parent) != color) parent.setBackgroundColor(color);
    }

    private static int solidBg(View v) {
        Drawable bg = v.getBackground();
        if (bg instanceof ColorDrawable) {
            int c = ((ColorDrawable) bg).getColor();
            if (Color.alpha(c) > 200) return c;
        }
        return 0;
    }

    /**
     * BFS 找纵向滚动容器并补偿。找到一层不再往里找（防嵌套重复
     * 补偿）；横向 pager 不是纵向滚动容器，继续往里找各页列表。
     * 只认整宽、够高的（页面级列表），小嵌套列表不碰。
     */
    private static int padScrollables(ViewGroup root, int rootW, int rootH, int reserve) {
        int padded = 0;
        int budget = 4000;
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            if (v != root && isVerticalScrollable(v)
                    && v.getWidth() >= rootW * 0.8f
                    && v.getHeight() >= rootH * 0.4f) {
                if (padOne(v, reserve)) padded++;
                continue; // 不再往这一层里面找
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
        return padded;
    }

    private static boolean isVerticalScrollable(View v) {
        String cls = v.getClass().getName();
        if (cls.contains("RecyclerView") || cls.contains("ListView")
                || cls.contains("ScrollView")) {
            return true;
        }
        try {
            return v.canScrollVertically(1) || v.canScrollVertically(-1);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static View largestVisibleChild(ViewGroup parent, int rootW, int rootH) {
        View best = null;
        int bestArea = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            String cls = c.getClass().getName();
            if (cls.contains("IsoOverlay") || cls.contains("offlineglass")) continue;
            int w = c.getWidth();
            int h = c.getHeight();
            if (w < rootW * 0.8f || h < rootH * 0.5f) continue;
            int area = w * h;
            if (area > bestArea) {
                bestArea = area;
                best = c;
            }
        }
        return best;
    }

    /** paddingBottom = 原值 + reserve，记账原值；已是目标值不写。 */
    private static boolean padOne(View v, int reserve) {
        Integer orig = PADDED.get(v);
        int cur = v.getPaddingBottom();
        if (orig == null) {
            orig = cur;
            PADDED.put(v, orig);
        } else if (cur != orig.intValue() + reserve && cur != orig.intValue()) {
            // 宿主改写了原值（换内容/规格）：采纳新原值，不顶旧账。
            orig = cur;
            PADDED.put(v, orig);
        }
        boolean changed = false;
        int want = orig.intValue() + reserve;
        if (cur != want) {
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                    v.getPaddingRight(), want);
            changed = true;
        }
        if (v instanceof ViewGroup && ((ViewGroup) v).getClipToPadding()) {
            ((ViewGroup) v).setClipToPadding(false);
            changed = true;
        }
        return changed;
    }

    private static void clearNavBar(Activity act) {
        Window w = act.getWindow();
        if (w == null) return;
        if (w.getNavigationBarColor() != Color.TRANSPARENT) {
            w.setNavigationBarColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 28
                && w.getNavigationBarDividerColor() != Color.TRANSPARENT) {
            w.setNavigationBarDividerColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 29 && w.isNavigationBarContrastEnforced()) {
            w.setNavigationBarContrastEnforced(false);
        }
    }
}
