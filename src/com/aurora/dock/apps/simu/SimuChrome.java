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
import com.aurora.dock.LayoutGuard;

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
 * 内边距补偿，不靠外边距让位。首页（2026-12-17 用户：首页
 * 那里还是需要抬高）是整屏卡片，卡片底必须固定停在 Dock
 * 上方 4dp：第一版用 container 下边距抬高、空带刷猜测的页面
 * 纯色，用户 03:46 反馈还是有底色——日志（0.2.33，03:46 上传）
 * 显示抬高/铺底两态来回翻、采样恒纯色。刷纯色永远对不准
 * 页面真实背景（渐变/照片），改抬高走页面根 paddingBottom：
 * container 下边距归零、页面根背景自然铺到 Dock 后，子内容
 * （卡片）被内边距顶到 Dock 上方，不再刷色。首页判据改选中
 * 格下标优先（首页=0），文字探针只兜底，防两态翻转。原生
 * 底栏底 mainTabBg #1f1f2f 在自家规则里显式摘，不只靠平台
 * stripGuard。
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
    /** 上次模式（1=首页抬高 0=铺底），模式变化才打诊断行。 */
    private static int lastMode = -1;
    /** 上次选中格，逐格打几何诊断（2026-12-17 用户：除我的外都有
     *  底色；日志 17:31 上传无丝目段，逐格几何下轮对证哪格短一截）。 */
    private static int lastSel = Integer.MIN_VALUE;
    /** 自家导航 inset 监听器（认身份，宿主顶掉就重装）。 */
    private static View.OnApplyWindowInsetsListener navInsetListener;

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        // 2026-12-17 12:47 日志（0.2.36）：内容链停在 2707、屏高 2772，
        // 底下 65px 导航条那截宿主一个像素都不画，透的是窗口底——
        // 上一版拿子树最大实色块去刷窗口色，用户报「把页面背景色改了」
        // 且底色仍在（刷的色和页面真背景对不上）。改走阿里云盘已验证
        // 的路：窗口链拉伸 + 导航 inset 归零，宿主自己的内容/背景铺到
        // 物理屏底，不再刷任何颜色（syncWindowBg 整段删除）。
        com.aurora.dock.apps.generic.GenericChrome.apply(act, bar);
        if (act == null || bar == null) return;
        try {
            // GenericChrome 的拉伸只走底栏祖先（不含 rootView 本身，
            // 底栏父层就是 rootView 时一层都拉不到），inset 监听器只
            // 装一次、宿主之后 set 自己的就被顶掉——2026-12-17 用户
            // 0.2.37 反馈除我的外都有底色：浅色页内容链短一截，透出
            // 深色窗口底；我的页深色与窗口同色看不见。自家补两条：
            // 祖先链（含 rootView/content）拉满到父层底、inset 监听
            // 器逐轮认身份防顶掉。不刷任何颜色。
            stretchWindowChain(act, bar);
            ensureNavInsetZero(act);
        } catch (Throwable ignored) {
        }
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
        // 原生底栏底 mainTabBg #1f1f2f 显式摘：它正躺在 Dock
        // 正后方。走 SelfMask 登记（不是直接 setBackground(null)）：
        // 宿主重刷底色时逐帧守卫在绘制前再摘，漏不了一帧。
        // 日志（0.2.34，04:13）里整宽 View 1280x156 被反复摘，
        // 说明宿主确实在重刷这一层；底栏里整宽的薄子层一并登记。
        // 2026-12-17 11:58 日志：首页时底栏层没底色、切到选中格=2
        // 同秒整宽 View 1280x156 才被轮询摘——clearBackground 当下
        // 无底色不登记，宿主切 tab 后写上的底色逐帧守卫压不住，
        // 用户看到「没有底色、立马又出来」。改 guardBackground：
        // 底栏整棵子树（不看可见性/尺寸，当下 GONE 的层之后显示
        // 也带底色）全部预登记，宿主写回绘制前同帧摘掉。
        guardBarTree(bar);
        // 旧版刷过 rootView 纯色：还原，免得盖住页面真背景。
        if (parent.getBackground() instanceof ColorDrawable
                && solidBg(parent) == 0xFF100E1C) {
            parent.setBackground(null);
        }
        // ① 内容铺到屏底：下边距恒归零（原生 55dp / 上一版首页
        //    约 76dp 都在 Dock 后留空带透底色）。抬高全走内边距。
        // 守卫登记（第7项）：宿主切 tab 写回下边距在分发点改回，不等轮询。
        LayoutGuard.ownBottomMargin(best, mlp.bottomMargin, 0);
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
        // container 本身短一截（高度写死/被父层顶住）：拉满父层，
        // 页面背景才铺得到 Dock 后。只在确短时写，守卫防写回。
        if (best.getTop() + best.getHeight() < rootH - 2
                && mlp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
            LayoutGuard.ownHeight(best, mlp.height,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            mlp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            best.setLayoutParams(mlp);
            Glass.log("Dock:丝目container拉满 底="
                    + (best.getTop() + best.getHeight()) + "/" + rootH);
        }
        int sel = selectedTab(bar);
        if (sel != lastSel) {
            lastSel = sel;
            View pageRoot = best instanceof ViewGroup
                    ? largestVisibleChild((ViewGroup) best, rootW, rootH) : null;
            Glass.log("Dock:丝目逐格 选中格=" + sel
                    + " container底=" + (best.getTop() + best.getHeight())
                    + "/" + rootH
                    + " containerBg=" + bgDesc(best)
                    + " 页面根=" + (pageRoot == null ? "无"
                            : pageRoot.getClass().getSimpleName()
                                    + " 底=" + (pageRoot.getTop()
                                            + pageRoot.getHeight())
                                    + " bg=" + bgDesc(pageRoot))
                    + " rootBg=" + bgDesc(parent)
                    + " decorBg=" + decorBgDesc(act));
        }
        boolean home = sel >= 0 ? sel == 0 : isHomePage(best);
        if (home) {
            // 首页整屏卡片保留抬高：paddingBottom 加在页面根上，
            // 页面根背景铺满到 Dock 后（真背景，不刷猜测纯色），
            // 卡片被内边距顶到 Dock 上方 4dp。
            View pageRoot = best instanceof ViewGroup
                    ? largestVisibleChild((ViewGroup) best, rootW, rootH) : null;
            boolean padded = pageRoot != null && padOne(pageRoot, reserve);
            if (lastMode != 1) {
                lastMode = 1;
                Glass.log("Dock:丝目首页抬高 选中格=" + sel + " 页面根="
                        + (pageRoot == null ? "无"
                                : pageRoot.getClass().getSimpleName()
                                        + " bg=" + bgDesc(pageRoot))
                        + " containerBg=" + bgDesc(best)
                        + " rootBg=" + bgDesc(parent)
                        + " 补内边距=" + padded + " reserve=" + reserve + "px"
                        + " container底=" + (best.getTop() + best.getHeight())
                        + "/" + rootH + " decorBg=" + decorBgDesc(act));
            }
            return;
        }
        if (lastMode != 0) {
            lastMode = 0;
            Glass.log("Dock:丝目铺底 选中格=" + sel
                    + " containerBg=" + bgDesc(best)
                    + " rootBg=" + bgDesc(parent)
                    + " container底=" + (best.getTop() + best.getHeight())
                    + "/" + rootH + " decorBg=" + decorBgDesc(act));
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

    /** 选中格下标（底栏子格 isSelected，含一层子 View）；读不到 -1。 */
    private static int selectedTab(ViewGroup bar) {
        for (int i = 0; i < bar.getChildCount(); i++) {
            View c = bar.getChildAt(i);
            if (c == null) continue;
            if (c.isSelected()) return i;
            if (c instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) c;
                for (int j = 0; j < g.getChildCount(); j++) {
                    View s = g.getChildAt(j);
                    if (s != null && s.isSelected()) return i;
                }
            }
        }
        return -1;
    }

    private static String decorBgDesc(Activity act) {
        try {
            Drawable bg = act.getWindow().getDecorView().getBackground();
            if (bg instanceof ColorDrawable) {
                return "#" + Integer.toHexString(((ColorDrawable) bg).getColor());
            }
            return bg == null ? "无" : bg.getClass().getSimpleName();
        } catch (Throwable t) {
            return "?";
        }
    }

    private static String bgDesc(View v) {
        Drawable bg = v.getBackground();
        if (bg == null) return "无";
        if (bg instanceof ColorDrawable) {
            return "#" + Integer.toHexString(((ColorDrawable) bg).getColor());
        }
        return bg.getClass().getSimpleName();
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
        // 守卫登记（第7项）：目标=原值+reserve；宿主写回原值在分发点改回。
        // 代价：宿主换内容改原值的「采纳」分支在守卫下走不到（值恒为目标），
        // 与平台 padSaved 同口径，页面复用换规格时靠切页还原/重认。
        LayoutGuard.ownPaddingBottom(v, orig.intValue(), want);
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

    /** 底栏整棵子树预登记逐帧守卫（见 fillContainer 处注释）。 */
    private static void guardBarTree(View root) {
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 300;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null) continue;
            com.aurora.dock.SelfMask.guardBackground(v);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
    }

    /**
     * 底栏祖先链拉满：rootView/content 等高过父层大半、底边却短
     * 一截的层，paddingBottom/下边距归零、高度 MATCH_PARENT，
     * 宿主自己的内容/背景铺到物理屏底。守卫登记防宿主写回。
     * 只动几何不刷色；已拉满的层零写入，不逐轮改布局。
     */
    private static void stretchWindowChain(Activity act, ViewGroup bar) {
        View decor = act.getWindow() == null ? null
                : act.getWindow().getDecorView();
        ViewParent p = bar.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != decor && hops++ < 8) {
            ViewGroup a = (ViewGroup) p;
            ViewParent pp = a.getParent();
            if (pp instanceof View) {
                int parentH = ((View) pp).getHeight();
                int bottom = a.getTop() + a.getHeight();
                if (parentH > 0 && a.getHeight() > parentH * 0.5f
                        && bottom < parentH - 2) {
                    if (a.getPaddingBottom() > 0) {
                        LayoutGuard.ownPaddingBottom(a, a.getPaddingBottom(), 0);
                        a.setPadding(a.getPaddingLeft(), a.getPaddingTop(),
                                a.getPaddingRight(), 0);
                    }
                    ViewGroup.LayoutParams lp = a.getLayoutParams();
                    if (lp != null) {
                        boolean change = false;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams mlp =
                                    (ViewGroup.MarginLayoutParams) lp;
                            LayoutGuard.ownBottomMargin(a, mlp.bottomMargin, 0);
                            if (mlp.bottomMargin != 0) {
                                mlp.bottomMargin = 0;
                                change = true;
                            }
                        }
                        LayoutGuard.ownHeight(a, lp.height,
                                ViewGroup.LayoutParams.MATCH_PARENT);
                        if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            change = true;
                        }
                        if (change) {
                            a.setLayoutParams(lp);
                            Glass.log("Dock:丝目窗口链拉满 "
                                    + a.getClass().getSimpleName()
                                    + " 底=" + bottom + "/" + parentH);
                        }
                    }
                }
            }
            p = pp;
        }
    }

    /**
     * 导航 inset 归零防顶掉：GenericChrome 只装一次，宿主之后给
     * content set 自己的监听器就失效、内容又短一截。逐轮反射认
     * 身份（mListenerInfo.mOnApplyWindowInsetsListener），不是
     * 自家的就重装并 requestApplyInsets。只归零 navigationBars
     * 底，状态栏/刘海/输入法不动。
     */
    private static void ensureNavInsetZero(Activity act) {
        View content = act.findViewById(android.R.id.content);
        if (content == null) return;
        if (navInsetListener == null) {
            navInsetListener = new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(
                        View v, android.view.WindowInsets insets) {
                    try {
                        if (Build.VERSION.SDK_INT >= 30) {
                            int nav = android.view.WindowInsets.Type
                                    .navigationBars();
                            android.graphics.Insets in = insets.getInsets(nav);
                            android.graphics.Insets zero =
                                    android.graphics.Insets.of(
                                            in.left, in.top, in.right, 0);
                            return new android.view.WindowInsets.Builder(insets)
                                    .setInsets(nav, zero)
                                    .setInsetsIgnoringVisibility(nav, zero)
                                    .build();
                        }
                    } catch (Throwable ignored) {
                    }
                    return insets;
                }
            };
        }
        Object current = null;
        try {
            java.lang.reflect.Field li = View.class
                    .getDeclaredField("mListenerInfo");
            li.setAccessible(true);
            Object info = li.get(content);
            if (info != null) {
                java.lang.reflect.Field f = info.getClass()
                        .getDeclaredField("mOnApplyWindowInsetsListener");
                f.setAccessible(true);
                current = f.get(info);
            }
        } catch (Throwable ignored) {
            return; // 反射读不到就不盲装，GenericChrome 那份还在
        }
        if (current != navInsetListener) {
            content.setOnApplyWindowInsetsListener(navInsetListener);
            content.requestApplyInsets();
            Glass.log("Dock:丝目导航inset归零重装（原监听器="
                    + (current == null ? "无"
                            : current.getClass().getSimpleName()) + "）");
        }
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
