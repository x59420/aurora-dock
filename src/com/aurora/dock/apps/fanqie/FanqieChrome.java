package com.aurora.dock.apps.fanqie;

import android.app.Activity;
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
 * 番茄小说 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class FanqieChrome {

    private FanqieChrome() {}

    // ------------------------------------------------------------------ ⑥ 番茄小说

    private static final class FqState {
        View page;
        int originalHeight;
        int originalBottomMargin;
        /** 页根原来的下内边距（Compose 页面常把 insets 落在这里）。 */
        int originalPaddingBottom = -1;
        boolean expanded;
        long lastPass;
    }

    private static final WeakHashMap<Activity, FqState> FQ = new WeakHashMap<Activity, FqState>();

    /**
     * 番茄小说「我的」那一页：底栏高度被它当成页面根的下边距 / 下内边距留着，
     * 底下那一截就是它自己的底色（用户报的「书城和赚钱去掉了，消息 / 我的没有」）。
     *
     * 做法跟闲鱼的 `XianyuPageChrome` 同一个思路：把**页面根**的高度还给屏底，
     * 底下的内容自己就盖上来了 —— 不清背景、不压 alpha，所以不会出现整页变透明。
     *
     * 只处理「我的」这一格（索引 3）；切到别的页签立刻还原。
     */
    public static void apply(Activity act, ViewGroup bar) {
        long now = android.os.SystemClock.uptimeMillis();
        FqState st = FQ.get(act);
        if (st == null) {
            st = new FqState();
            FQ.put(act, st);
        }
        // 0.1.71（用户第 8 条「番茄还是卡顿」）：这一趟要遍历整棵树，400ms 一轮太重。
        // 页根找到之后本来就很便宜，只有「还没找到」那几轮贵 —— 现在 800ms 一轮，
        // 节点上限 900 → 600。
        if (now - st.lastPass < 800L) return;
        st.lastPass = now;

        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) decor;

        // 0.1.72（用户第 2 条：「书架和我的底色还是没有去除」）：
        //
        // 这里不再拿「选中格 == 3 / 4」当门票。番茄的页面是 Compose 画的
        // （日志里那几棵 `SafeComposeHost / AndroidComposeView`），底栏的自绘选中态
        // 经常读不到（sel = -1、文字也读空），于是书架 / 我的两页一次都没扩过。
        //
        // 现在的判据只看几何：页根底边落在底栏上沿附近、且没到屏底 → 补到屏底。
        // 书城那几页本来就铺满（desired <= 当前高度），不会被改。
        int sel = selectedIndex(bar);
        String selText = selectedLabelText(bar);
        if (st.page != null && !st.page.isAttachedToWindow()) {
            st.page = null;
            st.expanded = false;
        }
        if (st.page == null) {
            float d = act.getResources().getDisplayMetrics().density;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barTop = barLoc[1];
            if (barTop <= 0) return;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            View best = null;
            int bestArea = 0;
            ArrayList<View> stack = new ArrayList<View>();
            stack.add(root);
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 600) {
                View v = stack.remove(stack.size() - 1);
                if (v == null || v == root || v == bar) continue;
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
                if (!v.isShown() || v.getWidth() < rootW * 0.9f) continue;
                if (v.getHeight() < rootH * 0.4f) continue;
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                // 底边落在「底栏上沿」附近（±24dp / 一个底栏高）才认，避免抓到大卡片。
                if (bottom < barTop - (int) (24f * d) || bottom > barTop + bar.getHeight()) continue;
                int area = v.getWidth() * v.getHeight();
                if (area > bestArea) {
                    bestArea = area;
                    best = v;
                }
            }
            if (best == null) return;
            st.page = best;
            try {
                ViewGroup.LayoutParams lp = best.getLayoutParams();
                if (lp != null && lp.height > 0) st.originalHeight = lp.height;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    st.originalBottomMargin = ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
                }
            } catch (Throwable ignored) {
            }
        }

        View page = st.page;
        if (page == null) return;
        if (!st.expanded) {
            try {
                int[] loc = new int[2];
                page.getLocationInWindow(loc);
                int desired = root.getHeight() - loc[1];
                ViewGroup.LayoutParams lp = page.getLayoutParams();
                if (lp != null && desired > page.getHeight()) {
                    lp.height = desired;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    page.setLayoutParams(lp);
                    // 0.1.72：番茄的页面是 Compose 画的，光把高度补到屏底还不够 ——
                    // 页根自己的 paddingBottom 常常就是「导航栏 / 底栏高度」那一截，
                    // 内容按 padding 缩在里面，底下照样是一条底色。这里一起归零。
                    if (st.originalPaddingBottom < 0) {
                        st.originalPaddingBottom = page.getPaddingBottom();
                        if (st.originalPaddingBottom > 0) {
                            page.setPadding(page.getPaddingLeft(), page.getPaddingTop(),
                                    page.getPaddingRight(), 0);
                        }
                    }
                    page.requestLayout();
                    st.expanded = true;
                }
            } catch (Throwable ignored) {
            }
            // 上面几层放开裁剪，多出来的那一段才画得出来。
            ViewParent up = page.getParent();
            int hops = 0;
            while (up instanceof ViewGroup && hops++ < 4) {
                ViewGroup g = (ViewGroup) up;
                try {
                    if (g.getClipChildren()) g.setClipChildren(false);
                    if (g.getClipToPadding()) g.setClipToPadding(false);
                } catch (Throwable ignored) {
                }
                up = g.getParent();
            }
        }
    }

    private static void restoreFq(FqState st) {
        if (st == null || !st.expanded || st.page == null) return;
        try {
            ViewGroup.LayoutParams lp = st.page.getLayoutParams();
            if (lp != null) {
                if (st.originalHeight > 0) lp.height = st.originalHeight;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = st.originalBottomMargin;
                }
                if (st.originalPaddingBottom > 0) {
                    st.page.setPadding(st.page.getPaddingLeft(), st.page.getPaddingTop(),
                            st.page.getPaddingRight(), st.originalPaddingBottom);
                }
                st.originalPaddingBottom = -1;
                st.page.setLayoutParams(lp);
                st.page.requestLayout();
            }
        } catch (Throwable ignored) {
        }
        st.expanded = false;
        st.page = null;
    }

}
