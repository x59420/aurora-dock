package com.aurora.dock.apps.pdd;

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
 * 拼多多 的页面规则（0.2.0：从 LiquidTabHosts 拆出来的一家一份）。
 *
 * 只跟这一家的页面结构有关：底色留在哪一层、宿主把底栏高度当成什么占位、
 * 哪一页该把内容铺到屏底。玻璃怎么画、dock 长什么样、手势和点击转发都不在这里。
 * 改这家只动这个文件。
 */
public final class PddChrome {

    private PddChrome() {}

    // ------------------------------------------------------------------ ① 拼多多

    /** 拼多多的工作台：主内容容器 + 它原来的高度 / 下边距（用来还原）。 */
    private static final class PddState {
        View mainContent;
        int originalHeight;
        int originalBottomMargin;
        boolean insetRemoved;
        long lastLog;
        /** 这一页要不要回收底栏占位（连续两轮确认，防换页那两帧来回改布局 = 闪）。 */
        boolean wantInset;
        int wantHits;
    }

    private static final WeakHashMap<Activity, PddState> PDD = new WeakHashMap<Activity, PddState>();
    private static final int PDD_HOME = 0;
    private static final int PDD_PROMOTION = 2;
    private static final int PDD_CHAT = 3;

    /**
     * 拼多多的底栏（PddTabView）外面是 MainFrameContainerView：
     *  - 底栏正上方有一条 1~2dp 的整宽 View，那是分隔线，也是「那条色带」的一部分 → 压掉；
     *  - 兄弟里整宽、占七成高以上的是主内容 → 聊天页 / 点我领券页把它的高度和下边距还给屏底。
     *
     * LiquidTab 的原注释写得很清楚：只在「聊天 / 领券」这两个页签去占位，别的页签原样还回去，
     * 不然每页都改一次布局，宿主就一直重排 —— 用户看到的「点我领券一直闪」就是这么来的。
     */
    public static void apply(Activity act, ViewGroup bar) {
        if (!bar.getClass().getName().endsWith(".PddTabView")) return;
        ViewParent pp = bar.getParent();
        if (!(pp instanceof ViewGroup)) return;
        ViewGroup frame = (ViewGroup) pp;
        if (!frame.getClass().getName().endsWith(".MainFrameContainerView")) return;

        PddState st = PDD.get(act);
        if (st == null) {
            st = new PddState();
            PDD.put(act, st);
        }
        // 主内容被宿主换掉了（换页重建）→ 记账全部作废，重新认。
        if (st.mainContent != null
                && (!st.mainContent.isAttachedToWindow() || st.mainContent.getParent() != frame)) {
            st.mainContent = null;
            st.originalHeight = 0;
            st.originalBottomMargin = 0;
            st.insetRemoved = false;
        }

        // 0.1.79：照 LiquidTab `PddNavigationState.suppressNativeChrome` 的第一步 ——
        // 底栏这棵子树（PddTabView）自己 alpha 归零、背景 / tint / 前景全摘。
        // 我们以前只摘了它的 background，alpha 还留着，壳上那层底色照样画出来。
        suppressPddChrome(frame, bar);

        float d = act.getResources().getDisplayMetrics().density;
        int dividerMax = Math.max(1, (int) (2f * d));
        int fullW = (int) (frame.getWidth() * 0.95f);

        for (int i = 0; i < frame.getChildCount(); i++) {
            View sib = frame.getChildAt(i);
            if (sib == null || sib == bar) continue;
            boolean sibFull = sib.getWidth() > 0 && sib.getWidth() >= fullW;
            if (!sibFull) continue;

            // 分隔线：裸 View、1~2dp、正好在底栏上沿那一段 → 直接压掉（只压这一层，不碰内容）。
            if (sib.getClass() == View.class
                    && sib.getHeight() >= 1 && sib.getHeight() <= dividerMax
                    && sib.getTop() >= bar.getTop() - sib.getHeight()
                    && sib.getTop() <= bar.getBottom()) {
                if (sib.getAlpha() != 0f) sib.setAlpha(0f);
                continue;
            }
            // 主内容：整宽、占七成高以上的 FrameLayout。
            if (st.mainContent == null && sib instanceof FrameLayout
                    && sib.getHeight() >= frame.getHeight() * 0.70f) {
                st.mainContent = sib;
                try {
                    ViewGroup.LayoutParams lp = sib.getLayoutParams();
                    if (lp != null && lp.height > 0) st.originalHeight = lp.height;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        st.originalBottomMargin = ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        View content = st.mainContent;
        if (content == null) return;

        // 0.1.72（用户第 6 条）：这一段「内容让位」整体停用。
        //
        // LiquidTab 的 pdd 适配（PddNavigationState）里没有改内容高度 / 边距这一步 ——
        // 它只压原生 chrome、抬顶部浮标。我们以前按页签改 MainFrameContainerView 的
        // 高度和边距，而拼多多每页成批重建实例，改一次就重排一次：
        // 「点我领券」「错过等一年」那两页的闪就是这么来的。
        // 现在只保留「压分隔线 + 抬顶部按钮」，内容布局一个像素都不动。
        int sel = selectedIndex(bar);
        String selText = selectedLabelText(bar);
        boolean want = false;
        if (false) {
            boolean chatLike = sel == PDD_CHAT
                    || (selText != null && (selText.contains("聊天") || selText.contains("消息")));
            boolean promoLike = sel == PDD_PROMOTION
                    || (selText != null && (selText.contains("领券") || selText.contains("等一年")));
            boolean profileLike = sel == 4 || (selText != null
                    && (selText.contains("个人中心") || selText.contains("我的")));
            want = chatLike || promoLike || profileLike;
        }
        if (want != st.wantInset) {
            if (++st.wantHits < 2) {
                liftPddTopAction(act, bar);
                return;
            }
            st.wantHits = 0;
            st.wantInset = want;
        }
        boolean removeInset = st.wantInset;
        if (removeInset && !st.insetRemoved) {
            try {
                ViewGroup.LayoutParams lp = content.getLayoutParams();
                if (lp != null) {
                    if (st.originalHeight <= 0 && lp.height > 0) st.originalHeight = lp.height;
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
                    }
                    content.setLayoutParams(lp);
                    content.requestLayout();
                    frame.requestLayout();
                    st.insetRemoved = true;
                }
            } catch (Throwable ignored) {
            }
        } else if (!removeInset && st.insetRemoved) {
            try {
                ViewGroup.LayoutParams lp = content.getLayoutParams();
                if (lp != null) {
                    if (st.originalHeight > 0) lp.height = st.originalHeight;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) lp).bottomMargin = st.originalBottomMargin;
                    }
                    content.setLayoutParams(lp);
                    content.requestLayout();
                    frame.requestLayout();
                    st.insetRemoved = false;
                }
            } catch (Throwable ignored) {
            }
        }

        // 顶部的「返回顶部」浮标：LiquidTab 的 adjustFloatingActions，抬到玻璃上沿上方 10dp。
        // 跟页签无关，每一轮都跟着玻璃位置走。
        liftPddTopAction(act, bar);
    }

    /**
     * 拼多多底栏外壳压制（0.1.79）。
     *
     * 照 LiquidTab `PddNavigationState.suppressNativeChrome`：`PddTabView` 整棵 alpha 归零、
     * background / backgroundTintList / foreground 全摘；它外面那层 `MainFrameContainerView`
     * 和再上一层（宿主画「底栏这一条底色」的位置）的背景一起摘掉。
     *
     * 只摘像素（alpha / 背景），不动子 View、不动布局 —— 图标和点击都还是原生的。
     * 每一步只在第一次真正改动时打一条日志，下次看 log 就知道底色到底住在哪一层。
     */
    /** 0.1.85：外壳背景只说明一次，不再反复摘。 */
    private static boolean PDD_SHELL_STRIPPED = false;

    private static void suppressPddChrome(ViewGroup frame, ViewGroup bar) {
        try {
            if (bar.getAlpha() != 0f) {
                bar.setAlpha(0f);
                Glass.log("Dock:拼多多底栏 alpha 归零 " + bar.getClass().getSimpleName());
            }
            if (bar.getBackground() != null) {
                bar.setBackground(null);
                Glass.log("Dock:拼多多底栏背景已摘 " + bar.getClass().getSimpleName());
            }
            try {
                if (bar.getBackgroundTintList() != null) bar.setBackgroundTintList(null);
            } catch (Throwable ignored) {
            }
            try {
                if (bar.getForeground() != null) bar.setForeground(null);
            } catch (Throwable ignored) {
            }
            // 0.1.85（日志：`拼多多底栏外壳背景已摘 MainFrameContainerView` 每 1~3 秒重来一次）：
            // 外壳那两层不再动。
            //
            // 它是整页的大容器，宿主每隔一两秒就把自己的背景（#ff1a1a1a）写回来一次；
            // 我们一摘，这一层就 invalidate，整页跟着重绘 —— 用户看到的就是「一直在闪」，
            // 而且摘掉之后露出来的是页面白底，「底色」还会随宿主写回 / 我们摘掉来回变。
            // 这两层在玻璃背后，留着它反而是稳定的深色；压住底栏自己（alpha / 背景）就够了。
            if (!PDD_SHELL_STRIPPED) {
                PDD_SHELL_STRIPPED = true;
                Glass.log("Dock:拼多多外壳背景不再摘（改为保留，避免整页重绘）");
            }
        } catch (Throwable ignored) {
        }
    }

    private static final WeakHashMap<Activity, WeakReference<View>> PDD_TOP =
            new WeakHashMap<Activity, WeakReference<View>>();
    private static final WeakHashMap<View, Float> PDD_TOP_BASE = new WeakHashMap<View, Float>();
    private static final WeakHashMap<Activity, Long> PDD_TOP_PROBE = new WeakHashMap<Activity, Long>();

    /**
     * 拼多多首页那个「返回顶部」小圆钮：原生位置在底栏上方，玻璃一出来就压在它身上。
     * LiquidTab 的做法是把它沿 y 轴抬到「玻璃上沿 − 10dp」，其他一律不动
     * （只在找不到时才按几何兜底：右下角、可点、34~112dp 的方块）。
     */
    private static void liftPddTopAction(Activity act, ViewGroup bar) {
        if (!bar.isAttachedToWindow()) return;
        long now = android.os.SystemClock.uptimeMillis();
        View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        View target = null;
        WeakReference<View> ref = PDD_TOP.get(act);
        if (ref != null) {
            View v = ref.get();
            if (v != null && v.isAttachedToWindow() && v.isShown()) target = v;
        }
        if (target == null) {
            Long probe = PDD_TOP_PROBE.get(act);
            if (probe != null && now - probe < 500L) return;
            PDD_TOP_PROBE.put(act, now);
            target = findPddTopAction((ViewGroup) decor, bar);
            if (target == null) return;
            PDD_TOP.put(act, new WeakReference<View>(target));
        }

        float d = act.getResources().getDisplayMetrics().density;
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barTop = barLoc[1];
        if (barTop <= 0) return;
        int desiredBottom = barTop - (int) (10f * d);

        Float base = PDD_TOP_BASE.get(target);
        if (base == null) {
            base = target.getTranslationY();
            PDD_TOP_BASE.put(target, base);
        }
        int[] loc = new int[2];
        target.getLocationInWindow(loc);
        int currentBottom = loc[1] + target.getHeight();
        float wanted = base - Math.max(0, currentBottom - desiredBottom);
        if (Math.abs(target.getTranslationY() - wanted) > 0.5f) {
            target.setTranslationY(wanted);
        }
    }

    private static View findPddTopAction(ViewGroup root, ViewGroup bar) {
        float d = root.getResources().getDisplayMetrics().density;
        int minSize = (int) (34f * d);
        int maxSize = (int) (112f * d);
        int[] barLoc = new int[2];
        bar.getLocationInWindow(barLoc);
        int barTop = barLoc[1];

        View labelled = null;
        View fallback = null;
        float fallbackScore = Float.MAX_VALUE;

        ArrayList<View> stack = new ArrayList<View>();
        stack.add(root);
        int visited = 0;
        while (!stack.isEmpty() && visited++ < 2500) {
            View v = stack.remove(stack.size() - 1);
            if (v == null || v == bar) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
            if (!v.isShown() || v.getAlpha() <= 0.02f) continue;

            String label = v instanceof TextView ? String.valueOf(((TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            String idName = "";
            try {
                idName = nameOf(v).toLowerCase(java.util.Locale.US);
            } catch (Throwable ignored) {
            }
            boolean isTop = label.contains("顶部") || label.contains("回顶部")
                    || idName.contains("back_top") || idName.contains("backtop")
                    || idName.contains("to_top");
            if (isTop) {
                View cur = v;
                View best = v;
                int hops = 0;
                while (cur != null && hops++ < 7) {
                    if (cur.getWidth() >= minSize && cur.getWidth() <= maxSize
                            && cur.getHeight() >= minSize && cur.getHeight() <= maxSize) {
                        best = cur;
                        if (cur.isClickable()) labelled = cur;
                    }
                    ViewParent up = cur.getParent();
                    cur = up instanceof View ? (View) up : null;
                }
                if (labelled == null) labelled = best;
            }
            if (v.getWidth() >= minSize && v.getWidth() <= maxSize
                    && v.getHeight() >= minSize && v.getHeight() <= maxSize && v.isClickable()) {
                int[] loc = new int[2];
                v.getLocationInWindow(loc);
                int bottom = loc[1] + v.getHeight();
                if (loc[0] + v.getWidth() * 0.5f >= root.getWidth() * 0.72f
                        && bottom > barTop && loc[1] < barTop + bar.getHeight()) {
                    float score = Math.abs(v.getWidth() - v.getHeight())
                            + Math.abs(bottom - barTop) * 0.1f;
                    if (score < fallbackScore) {
                        fallbackScore = score;
                        fallback = v;
                    }
                }
            }
        }
        return labelled != null ? labelled : fallback;
    }

}
