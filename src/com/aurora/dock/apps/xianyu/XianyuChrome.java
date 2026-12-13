package com.aurora.dock.apps.xianyu;

import android.app.Activity;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.aurora.dock.Glass;
import com.aurora.dock.SelfMask;
import com.aurora.dock.apps.ChromeKit;

import com.aurora.dock.apps.aliyun.AliyunAdapter;
import com.aurora.dock.apps.douyin.DouyinAdapter;
import com.aurora.dock.apps.fanqie.FanqieAdapter;
import com.aurora.dock.apps.momo.MomoAdapter;
import com.aurora.dock.apps.pdd.PddAdapter;
import com.aurora.dock.apps.taobao.TaobaoAdapter;
import com.aurora.dock.apps.telecom.TelecomAdapter;
import com.aurora.dock.apps.tieba.TiebaAdapter;
import com.aurora.dock.apps.unicom.UnicomAdapter;
import com.aurora.dock.apps.xhs.XhsAdapter;
import com.aurora.dock.apps.xianyu.XianyuAdapter;
import com.aurora.dock.apps.youtube.YoutubeAdapter;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

import static com.aurora.dock.apps.ChromeKit.*;

/**
 * 闲鱼 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class XianyuChrome {

    private XianyuChrome() {}

    // ------------------------------------------------------------------ ② 闲鱼

    private static final class XyState {
        ViewGroup pager;
        View nativeRow;
        View shell;
        int homeContainerId = View.NO_ID;
        int homeRefreshId = View.NO_ID;
        int lastReserve;
        long lastPass;
    }

    private static final WeakHashMap<Activity, XyState> XY = new WeakHashMap<Activity, XyState>();

    /**
     * 闲鱼：底栏是 id 为 indicator_item_container 的那一层，真正的页面容器是它的
     * 兄弟 id_pager（MainNavigateTabViewPager）。页面根把「底栏高度」当成下边距 / 下内边距
     * 留着 → 玻璃底下永远是空的，透出来就是自己那层底。
     *
     * LiquidTab 的做法（XianyuPageChrome）：
     *  - 页面根的下边距等于 reserve 的 → 归零；
     *  - 页面根的下内边距等于 reserve 的 → 归零；
     *  - 消息页是 Flutter，页面里没有 Android 底色可摘，只能把 Flutter 页面的视口往下拉
     *    一个底栏高度（bottomMargin = -底栏高），让那截占位跑到屏幕外面去；
     *  - 首页的列表边界顺着系统导航栏那一段再往下延一点（只在系统栏高度以内）。
     */
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        long now = android.os.SystemClock.uptimeMillis();
        XyState st = XY.get(act);
        if (st == null) {
            st = new XyState();
            XY.put(act, st);
        }
        // 每 300ms 跑一遍就够，页面根本身是有状态的，跑太勤只会让它重排。
        if (now - st.lastPass < 300L) return;
        st.lastPass = now;

        // 先把整个壳压掉（LiquidTab `XianyuAdapter.suppressNativeBottomChrome`）：
        // 闲鱼那条底色不是内层画的，是外面的壳（id_indicator / MainNavigateTabIndicator）画的，
        // 壳上还挂着背景图。只压内层 alpha / 摘内层背景，那一层壳的像素永远还在。
        suppressXianyuShell(bar);

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        View shellV = act.findViewById(android.R.id.content);
        if (!(shellV instanceof ViewGroup)) return;
        ViewGroup shell = (ViewGroup) shellV;

        if (st.shell != shell) {
            st.shell = shell;
            try {
                Resources r = act.getResources();
                st.homeContainerId = r.getIdentifier("home_container", "id", "com.taobao.idlefish");
                st.homeRefreshId = r.getIdentifier("home_swipe_refresh", "id", "com.taobao.idlefish");
            } catch (Throwable ignored) {
            }
            st.pager = null;
            st.nativeRow = null;
        }
        if (st.nativeRow == null) st.nativeRow = findByIdName(shell, "indicator_item_container", 0);
        if (st.pager == null) {
            ViewParent sp = shell.getParent();
            if (sp instanceof ViewGroup) {
                View p = findByIdName((ViewGroup) sp, "id_pager", 0);
                if (p instanceof ViewGroup) st.pager = (ViewGroup) p;
            }
        }
        ViewGroup pager = st.pager;
        if (pager == null) return;
        int reserve = (st.nativeRow != null && st.nativeRow.getHeight() > 0)
                ? st.nativeRow.getHeight() : bar.getHeight();
        // 0.1.77（用户第 2 条：消息 / 我的 tab 的底色又回来了）：
        // 0.1.76 把闲鱼放回「底栏高度归零 + 内容铺底」的让位路线（Hosts.zeroBarHeight），
        // 于是 applyZeroBar 每轮把底栏的布局高度写成 0 —— nativeRow 和 bar 都量出 0，
        // 以前这里直接 return，下面 releaseXy 一整套（消息页 Flutter 视口 / 我的页
        // 页根 padding / 首页列表边界）一次都不跑，那两页的底色就再也去不掉。
        // 0.1.69 能去掉，是因为那一版底栏还有真实高度。归零前的原值在 barOrigH 里，
        // 拿它兜底即可，既保留 0.1.76 的位置，又回到 0.1.69 的去底色效果。
        if (reserve <= 0) reserve = origBarH;
        if (reserve <= 0) {
            try {
                reserve = Math.round(56f * act.getResources().getDisplayMetrics().density);
            } catch (Throwable ignored) {
            }
        }
        if (reserve <= 0) return;
        if (st.lastReserve != reserve) {
            st.lastReserve = reserve;
            Glass.log("Dock:闲鱼占位高度=" + reserve + "px（原生底栏 " + bar.getHeight()
                    + " / 归零前 " + origBarH + "）");
        }

        View root = pager.getRootView();
        int[] rootLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        int screenBottom = rootLoc[1] + root.getHeight();
        int gestureReserve = 0;
        try {
            android.view.WindowInsets wi = pager.getRootWindowInsets();
            if (wi != null && android.os.Build.VERSION.SDK_INT >= 30) {
                gestureReserve = wi.getInsetsIgnoringVisibility(
                        android.view.WindowInsets.Type.navigationBars()).bottom;
            }
        } catch (Throwable ignored) {
        }
        final int shellH = st.shell.getHeight();
        final int fc = gestureReserve;
        releaseXy(pager, 0, reserve, shellH, screenBottom, fc, st);
    }

    private static void releaseXy(View view, int depth, int reserve, int shellH,
                                  int screenBottom, int gestureReserve, XyState st) {
        if (view == null) return;
        ViewGroup.LayoutParams lp0 = view.getLayoutParams();
        ViewGroup.MarginLayoutParams lp = lp0 instanceof ViewGroup.MarginLayoutParams
                ? (ViewGroup.MarginLayoutParams) lp0 : null;

        // 消息页：Flutter 的页面视口整体往下拉一个底栏高度（它把占位画在 texture 里，
        // 没有 Android 底色可以摘）。
        if (depth == 1 && shellH > 0 && lp != null
                && view.getClass().getName().equals("io.flutter.embedding.android.FlutterSplashView")
                && lp.height == ViewGroup.LayoutParams.MATCH_PARENT) {
            if (lp.bottomMargin != -shellH) {
                lp.bottomMargin = -shellH;
                view.setLayoutParams(lp);
            }
        }
        // 个人中心这类：把 reserve 当下内边距留在页面根上。
        if (depth == 1 && Math.abs(view.getPaddingBottom() - reserve) <= 2) {
            ViewParent par = view.getParent();
            if (par instanceof View && ((View) par).getWidth() > 0
                    && view.getWidth() >= ((View) par).getWidth() * 0.9f) {
                view.setPadding(view.getPaddingLeft(), view.getPaddingTop(),
                        view.getPaddingRight(), 0);
            }
        }
        if (depth > 0 && lp != null && lp.height == ViewGroup.LayoutParams.MATCH_PARENT
                && Math.abs(lp.bottomMargin - reserve) <= 2) {
            ViewParent par = view.getParent();
            if (par instanceof View && ((View) par).getWidth() > 0
                    && view.getWidth() >= ((View) par).getWidth() * 0.9f) {
                lp.bottomMargin = 0;
                view.setLayoutParams(lp);
            }
        }
        // 首页：列表边界顺着系统导航栏那段再往下延（只在系统栏高度以内）。
        boolean homeBoundary = (st.homeContainerId != View.NO_ID && view.getId() == st.homeContainerId)
                || (st.homeRefreshId != View.NO_ID && view.getId() == st.homeRefreshId);
        ViewParent homeParent = view.getParent();
        boolean homeFullWidth = homeParent instanceof View
                && ((View) homeParent).getWidth() > 0
                && view.getWidth() >= ((View) homeParent).getWidth() * 0.9f;
        if (homeBoundary && homeFullWidth && lp != null && gestureReserve > 0 && view.isLaidOut()
                && lp.height == ViewGroup.LayoutParams.MATCH_PARENT) {
            int[] loc = new int[2];
            view.getLocationInWindow(loc);
            int baseBottom = loc[1] + view.getHeight() + lp.bottomMargin;
            int gap = screenBottom - baseBottom;
            if (gap >= 1 && gap <= gestureReserve && lp.bottomMargin != -gap) {
                lp.bottomMargin = -gap;
                view.setLayoutParams(lp);
            }
        }
        if (view instanceof ViewGroup && depth < 3) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                releaseXy(g.getChildAt(i), depth + 1, reserve, shellH, screenBottom, gestureReserve, st);
            }
        }
    }

    /**
     * 闲鱼的壳：从底栏往上找 `id_indicator` 或 `MainNavigateTabIndicator` 那一层，
     * 整层 alpha 归零（记原值，退出时还原）、elevation / translationZ 归零，
     * 再把几个具名的导航表面（`home_indicator_root` / `indicator_item_container` /
     * `indicator_bg` / `indicator_itmes`）的背景和前景摘掉。
     *
     * LiquidTab 的原注释：「壳上带背景图、分隔线和发布按钮，只压它的像素，图标和点击全部保留」。
     */
    private static void suppressXianyuShell(ViewGroup bar) {
        try {
            ViewGroup shell = null;
            View cur = bar;
            int guard = 0;
            while (cur != null && guard++ < 16) {
                if (cur instanceof ViewGroup) {
                    String n = nameOf(cur);
                    String cls = cur.getClass().getName();
                    if ("id_indicator".equals(n)
                            || cls.equals("com.taobao.idlefish.maincontainer.MainNavigateTabIndicator")) {
                        shell = (ViewGroup) cur;
                        break;
                    }
                }
                ViewParent up = cur.getParent();
                cur = up instanceof View ? (View) up : null;
            }
            if (shell == null) return;
            if (shell.getAlpha() != 0f) SelfMask.mask(shell);
            if (shell.getElevation() != 0f) shell.setElevation(0f);
            if (shell.getTranslationZ() != 0f) shell.setTranslationZ(0f);
            String[] ids = new String[]{"home_indicator_root", "indicator_item_container",
                    "indicator_bg", "indicator_itmes"};
            for (int i = 0; i < ids.length; i++) {
                View v = findByIdName(shell, ids[i], 0);
                if (v != null && (v.getBackground() != null || v.getForeground() != null)) {
                    SelfMask.clearBackground(v);
                }
            }
        } catch (Throwable ignored) {
        }
    }

}
