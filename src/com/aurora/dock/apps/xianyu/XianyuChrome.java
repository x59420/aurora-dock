package com.aurora.dock.apps.xianyu;

import android.app.Activity;
import android.os.SystemClock;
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


    // ------------------------------------------------------------------ 外壳压制与直发点击（0.2.5 从 GlassDockController 搬入）

    private static final android.os.Handler MAIN_HANDLER =
            new android.os.Handler(android.os.Looper.getMainLooper());

    /** 弹出格的真实点击目标：中间那颗「卖」的浮层 post_wrapper（平台层 tapRealCell 问这里）。 */
    public static View popupTarget(View bar) {
        return findByEntryName(bar, "post_wrapper");
    }

    /**
     * 闲鱼：找底栏的 chrome 外壳（0.1.73，照 LiquidTab 的 XianyuNavigationState.shell 搬）。
     *
     * 闲鱼的底色 / 分隔线 / 发布键都挂在 `id_indicator` 这一层外壳上，
     * 只压格子本身（navigation）根本压不到它。参照实现是直接把这层外壳整条 alpha 归零。
     * 类名兜底是 `com.taobao.idlefish.maincontainer.MainNavigateTabIndicator`。
     */
    private static ViewGroup shellOf(View bar) {
        if (bar == null) return null;
        View cur = bar;
        int guard = 0;
        while (cur != null && guard++ < 12) {
            try {
                if (cur.getId() != View.NO_ID
                        && "id_indicator".equals(
                        cur.getResources().getResourceEntryName(cur.getId()))
                        && cur instanceof ViewGroup) {
                    return (ViewGroup) cur;
                }
            } catch (Throwable ignored) {
            }
            if (cur instanceof ViewGroup
                    && "com.taobao.idlefish.maincontainer.MainNavigateTabIndicator"
                    .equals(cur.getClass().getName())) {
                return (ViewGroup) cur;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return bar instanceof ViewGroup ? (ViewGroup) bar : null;
    }

    /**
     * 闲鱼外壳像素压制（0.1.73）。
     *
     * 照参照实现的三步：外壳 alpha 归零、elevation / translationZ 归零、
     * 再把四个命名导航表面（home_indicator_root / indicator_item_container /
     * indicator_bg / indicator_itmes）的 background / foreground 摘掉。
     * 格子的图与点击监听一个都不动 —— 只压像素。
     */
    public static void suppressShellChrome(View bar, boolean virtual) {
        if (bar == null || virtual) return;
        ViewGroup shell = shellOf(bar);
        if (shell == null) return;
        try {
            if (shell != bar && SelfMask.effectiveAlpha(shell) > 0.01f) {
                SelfMask.mask(shell);
            }
            if (shell.getElevation() != 0f) shell.setElevation(0f);
            if (shell.getTranslationZ() != 0f) shell.setTranslationZ(0f);
        } catch (Throwable ignored) {
        }
        String[] names = {"home_indicator_root", "indicator_item_container",
                "indicator_bg", "indicator_itmes"};
        for (int i = 0; i < names.length; i++) {
            try {
                View v = findByEntryName(shell, names[i]);
                if (v == null) continue;
                if (v.getBackground() != null) SelfMask.clearBackground(v);
                if (v.getForeground() != null) {
                    try {
                        v.setForeground(null);
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * 闲鱼：直接点目标，**只点一次**（0.1.73，照参照实现的 dispatchNavigationTap 搬）。
     *
     * 中间那颗找 `post_wrapper`，其它格找 `indicator_itmes` 的第 index 个子 View，
     * 然后一次 performClick —— 不补点、不按比例兜底。
     * 用户第 1 条「卖还是会触发两次窗口，只保留第一次」的根就在补点上，
     * 这条路径把"只发一次"写死。
     */
    public static boolean tapDirect(View bar, int index, int barOrigH, int barZeroBottom) {
        if (bar == null) return false;
        ViewGroup shell = shellOf(bar);
        View target = null;
        try {
            if (index == 2) {
                // 0.1.77（用户第 3 条：中间那颗「卖」点不动了）：
                // 0.1.76 把闲鱼放回「底栏高度归零」之后，壳里的布局每轮被压扁，
                // 只在壳这棵子树里找 `post_wrapper` 很容易拿不到 —— 拿不到就整条路径
                // 返回 false，落到下面「按原生格子点中间那一格」，而发布键根本不在格子里。
                // 先在壳里找，找不到再从整棵窗口树里找（它是浮层，未必挂在壳下面）。
                if (shell != null) target = findByEntryName(shell, "post_wrapper");
                if (!usableTapTarget(target)) {
                    target = findByEntryName(bar.getRootView(), "post_wrapper");
                }
            } else if (shell != null) {
                View row = findByEntryName(shell, "indicator_itmes");
                if (row instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) row;
                    if (index >= 0 && index < g.getChildCount()) target = g.getChildAt(index);
                }
            }
        } catch (Throwable ignored) {
        }

        if (index == 2) {
            if (usableTapTarget(target)) {
                // 发布键有可能挂的是 OnTouchListener 而不是 OnClickListener（performClick 会返回 false）。
                boolean clicked = false;
                try {
                    clicked = target.performClick();
                } catch (Throwable ignored) {
                }
                if (!clicked) clicked = sendTapAt(target);
                if (clicked) {
                    Glass.log("Dock:闲鱼直发点击 post_wrapper "
                            + target.getClass().getSimpleName() + " " + target.getWidth()
                            + "x" + target.getHeight());
                    return true;
                }
            }
            // 最后一条兜底：按窗口坐标从根上发一次触摸，落在「卖」那一格的中心。
            // 浮层就压在那一格上，交给宿主自己的命中检测去接 —— 仍然只发一下。
            if (floatingTap(bar, barOrigH, barZeroBottom)) {
                Glass.log("Dock:闲鱼中间格按坐标直发（没认到 post_wrapper）");
                return true;
            }
            return false;
        }

        if (target == null) return false;
        try {
            target.performClick();
            Glass.log("Dock:闲鱼直发点击 第" + index + "格 "
                    + target.getClass().getSimpleName());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 这个 view 现在真的能被点（attached + 有尺寸；alpha 不影响 performClick / 触摸派发）。 */
    private static boolean usableTapTarget(View v) {
        return v != null && v.isAttachedToWindow() && v.getWidth() > 0 && v.getHeight() > 0;
    }

    /** 给一个 view 自己发一次按下 / 抬起（坐标用它的本地坐标）。 */
    private static boolean sendTapAt(View v) {
        if (v == null || v.getWidth() <= 0 || v.getHeight() <= 0) return false;
        long now = SystemClock.uptimeMillis();
        float x = v.getWidth() / 2f;
        float y = v.getHeight() / 2f;
        android.view.MotionEvent down = android.view.MotionEvent.obtain(
                now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        android.view.MotionEvent up = android.view.MotionEvent.obtain(
                now, now + 40, android.view.MotionEvent.ACTION_UP, x, y, 0);
        boolean handled = false;
        try {
            handled = v.dispatchTouchEvent(down);
            v.dispatchTouchEvent(up);
        } catch (Throwable ignored) {
        } finally {
            down.recycle();
            up.recycle();
        }
        return handled;
    }

    /**
     * 闲鱼中间那颗「卖」：从根视图往「底栏中间那一格的上方」送一次触摸。
     *
     * 只在认不到 `post_wrapper` 时用。格子中线是对的，浮层就压在那儿 ——
     * 派发走宿主自己的 `dispatchTouchEvent`，命中检测、选中态、发布页全按原生的走。
     */
    private static boolean floatingTap(View bar, int barOrigH, int barZeroBottom) {
        if (bar == null) return false;
        try {
            View cell = null;
            ViewGroup shell = shellOf(bar);
            if (shell != null) {
                View row = findByEntryName(shell, "indicator_itmes");
                if (row instanceof ViewGroup && ((ViewGroup) row).getChildCount() >= 3) {
                    cell = ((ViewGroup) row).getChildAt(2);
                }
            }
            View host = bar.getRootView();
            if (!(host instanceof ViewGroup)) return false;
            int[] hl = new int[2];
            int[] cl = new int[2];
            host.getLocationInWindow(hl);
            float x;
            float y;
            if (usableTapTarget(cell)) {
                cell.getLocationInWindow(cl);
                x = cl[0] - hl[0] + cell.getWidth() / 2f;
                y = cl[1] - hl[1] + cell.getHeight() / 2f;
            } else {
                // 底栏被压成 0 高时量不到格子：退回「底栏原位置的中线」，
                // 高度用归零前的原值兜底（barOrigH），再往上抬半格。
                int bh = barOrigH > 0 ? barOrigH : 0;
                int bottom = barZeroBottom != Integer.MIN_VALUE
                        ? barZeroBottom - hl[1] : host.getHeight();
                x = host.getWidth() / 2f;
                y = bottom - bh / 2f;
            }
            if (x <= 0 || y <= 0 || x >= host.getWidth() || y >= host.getHeight()) return false;
            final View hostView = host;
            final long now = SystemClock.uptimeMillis();
            final float fx = x;
            final float fy = y;
            final android.view.MotionEvent down = android.view.MotionEvent.obtain(
                    now, now, android.view.MotionEvent.ACTION_DOWN, fx, fy, 0);
            boolean downSent = false;
            try {
                downSent = hostView.dispatchTouchEvent(down);
            } finally {
                if (!downSent) down.recycle();
            }
            MAIN_HANDLER.postDelayed(new Runnable() {
                @Override
                public void run() {
                    android.view.MotionEvent up = null;
                    try {
                        up = android.view.MotionEvent.obtain(
                                now, SystemClock.uptimeMillis(),
                                android.view.MotionEvent.ACTION_UP, fx, fy, 0);
                        hostView.dispatchTouchEvent(up);
                    } catch (Throwable ignored) {
                    } finally {
                        if (up != null) up.recycle();
                        down.recycle();
                    }
                }
            }, 40L);
            return true;
        } catch (Throwable t) {
            Glass.warnOnce("dock-xianyu-tap", "Dock:闲鱼中间格派发失败 " + t);
            return false;
        }
    }

    /** 按资源 entry 名找视图（与平台层同名工具同一套 DFS 语义，搬家时原样带过来）。 */
    private static View findByEntryName(View root, String entry) {
        if (!(root instanceof ViewGroup)) return null;
        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2000) {
            View v = stack.remove(stack.size() - 1);
            if (v == null) continue;
            if (v.getId() != View.NO_ID) {
                try {
                    if (entry.equals(v.getResources().getResourceEntryName(v.getId()))) return v;
                } catch (Throwable ignored) {
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return null;
    }
}
