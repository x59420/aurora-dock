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
    public static void apply(Activity act, ViewGroup bar, int origBarH) {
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
        // 不能用 ChromeKit.selectedIndex：它只收集 isSelected 的 View 再排序，
        // 只有一个选中格时恒返回 0，聊天（3）/领券（2）/个人中心（4）永远认不出来。
        // 目前 sel 只喂下面停用的让位分支（want 恒 false，行为不变），
        // 但判定先修对，免得日后重开让位时又踩恒 0。
        int sel = pddSelectedIndex(bar);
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
                liftPddFloatingActions(act, bar, origBarH);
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
        liftPddFloatingActions(act, bar, origBarH);
    }

    /**
     * 拼多多当前选中格（首页 0 / 多多视频 1 / 点我领券 2 / 聊天 3 / 个人中心 4，
     * 认不出来返回 -1）。先按选中格文字认，读不到再按选中 View 中心
     * 在底栏宽度里的位置算格号（五格等宽）。
     */
    private static int pddSelectedIndex(ViewGroup bar) {
        try {
            String label = selectedLabelText(bar);
            if (label != null) {
                if (label.contains("领券") || label.contains("等一年")) return PDD_PROMOTION;
                if (label.contains("聊天") || label.contains("消息")) return PDD_CHAT;
                if (label.contains("个人中心") || label.contains("我的")) return 4;
                if (label.contains("多多视频") || label.contains("视频")) return 1;
                if (label.contains("首页")) return PDD_HOME;
            }
            ArrayList<View> hits = new ArrayList<View>();
            collectSelected(bar, hits, 0);
            if (hits.isEmpty() || bar.getWidth() <= 0) return -1;
            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            ArrayList<Integer> centers = new ArrayList<Integer>();
            for (int i = 0; i < hits.size(); i++) {
                View hit = hits.get(i);
                // 整条底栏自己也可能带 isSelected，中心恒在正中，必须排除；
                // 一格约占栏宽五分之一，宽过两格的容器同样不算格子证据。
                if (hit == bar || hit.getWidth() > bar.getWidth() * 2 / 5) continue;
                int[] loc = new int[2];
                hit.getLocationInWindow(loc);
                centers.add(loc[0] + hit.getWidth() / 2);
            }
            if (centers.isEmpty()) return -1;
            java.util.Collections.sort(centers);
            int center = centers.get(centers.size() / 2);
            int idx = (center - barLoc[0]) * 5 / bar.getWidth();
            if (idx < 0) idx = 0;
            if (idx > 4) idx = 4;
            return idx;
        } catch (Throwable ignored) {
            return -1;
        }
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

    // ---------------------------------------------------------- 悬浮按钮上抬

    /**
     * 右下角悬浮按钮上抬（首页「返回顶部」+ 个人中心右下角红色搜索钮，用户截图
     * 7989_8_gpgp：搜索钮被 Dock 盖住一半点不到）。
     *
     * 旧实现只缓存一个目标（先认到的返回顶部钮），切到个人中心后缓存还占着，
     * 搜索钮永远轮不到；且抬升目标是原生栏上沿，Dock 64dp 比原生栏高，
     * 抬完仍压在 Dock 上半截。改同陌陌逻辑：几何扫描全部悬浮按钮，
     * translationY 抬到 Dock 上沿上方 4dp，触摸跟随、不动原生布局；
     * 布局监听同帧扫描（切 tab 新按钮出现即抬，不先沉后跳）；
     * 不再命中的还原。滚动容器里的按钮是列表项，不碰。
     */
    private static final class FabState {
        final WeakHashMap<View, Float> lifted = new WeakHashMap<View, Float>();
        boolean layoutHooked;
        long diagSig = Long.MIN_VALUE;
    }

    private static final WeakHashMap<Activity, FabState> PDD_FAB =
            new WeakHashMap<Activity, FabState>();

    private static void liftPddFloatingActions(final Activity act, final ViewGroup bar,
                                               final int origBarH) {
        if (!bar.isAttachedToWindow()) return;
        FabState st = PDD_FAB.get(act);
        if (st == null) {
            st = new FabState();
            PDD_FAB.put(act, st);
        }
        scanPddFabs(act, bar, origBarH, st);
        if (!st.layoutHooked) {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (decor != null) {
                st.layoutHooked = true;
                final FabState fst = st;
                try {
                    decor.getViewTreeObserver().addOnGlobalLayoutListener(
                            new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                                @Override public void onGlobalLayout() {
                                    scanPddFabs(act, bar, origBarH, fst);
                                }
                            });
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void scanPddFabs(Activity act, ViewGroup bar, int origBarH, FabState st) {
        try {
            View decor = act.getWindow() == null ? null : act.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup) || !bar.isAttachedToWindow()) return;
            ViewGroup root = (ViewGroup) decor;
            int rootW = root.getWidth();
            int rootH = root.getHeight();
            if (rootW <= 0 || rootH <= 0) return;
            float d = act.getResources().getDisplayMetrics().density;

            int[] barLoc = new int[2];
            bar.getLocationInWindow(barLoc);
            int barTop = barLoc[1];
            int barH = origBarH > 0 ? origBarH : bar.getHeight();
            if (barTop <= 0 || barH <= 0) return;
            // Dock 64dp 高、与原生底栏同中心（IsoOverlay 同公式）。
            int dockTop = barTop + (barH - (int) (64f * d)) / 2;
            int targetBottom = dockTop - (int) (4f * d);
            int maxLift = (int) (120f * d);

            java.util.ArrayDeque<View> stack = new java.util.ArrayDeque<View>();
            stack.add(root);
            java.util.HashSet<View> matched = new java.util.HashSet<View>();
            int visited = 0;
            while (!stack.isEmpty() && visited++ < 4000) {
                View v = stack.poll();
                if (v == null || v == bar) continue;
                if (isPddFab(v, root, rootW, rootH, dockTop, d, st)) {
                    int[] loc = new int[2];
                    v.getLocationInWindow(loc);
                    // loc 含已生效的 translationY；折回未抬底边再算，幂等。
                    Float prev = st.lifted.get(v);
                    float curLift = prev == null ? 0f : prev.floatValue();
                    int rawBottom = loc[1] + v.getHeight() + (int) curLift;
                    int lift = rawBottom - targetBottom;
                    if (lift > maxLift) lift = maxLift;
                    if (lift >= (int) (4f * d)) {
                        if (v.getTranslationY() != -lift) v.setTranslationY(-lift);
                        st.lifted.put(v, (float) lift);
                        matched.add(v);
                        continue; // 最外层已抬，子树不再入栈防双重上抬
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
                }
            }
            // 不再命中的还原；宿主自己写过 translationY 的不碰。
            for (View v : new ArrayList<View>(st.lifted.keySet())) {
                if (v == null || matched.contains(v)) continue;
                Float lift = st.lifted.remove(v);
                if (lift != null && v.getTranslationY() == -lift.floatValue()) {
                    v.setTranslationY(0f);
                }
            }
            if (matched.size() != st.diagSig) {
                st.diagSig = matched.size();
                Glass.log("Dock:拼多多悬浮按钮上抬=" + matched.size()
                        + " dockTop=" + dockTop);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 右下悬浮按钮几何判据（返回顶部圆钮 / 个人中心红色搜索钮同量级）。 */
    private static boolean isPddFab(View v, ViewGroup root, int rootW, int rootH,
                                    int dockTop, float d, FabState st) {
        if (!v.isShown() || v.getAlpha() <= 0.02f) return false;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w < 32f * d || w > 120f * d) return false;
        if (h < 32f * d || h > 96f * d) return false;
        // 可点击，或自带搜索/回顶部语义（RN 触摸层 clickable 标记不一定可靠）。
        if (!v.isClickable() && !hasFabLabel(v)) return false;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        Float prev = st.lifted.get(v);
        int rawBottom = loc[1] + h + (prev == null ? 0 : (int) prev.floatValue());
        int rawTop = rawBottom - h;
        // 右下角：中心在右四分之一、左界过半屏、右缘不探出太多
        // （截图里搜索钮右缘离屏边还有一截，不要求贴边）。
        if (loc[0] + w * 0.5f < rootW * 0.72f) return false;
        if (loc[0] < rootW * 0.5f) return false;
        if (loc[0] + w > rootW + 24f * d) return false;
        // 底边落进 Dock 带、顶边在屏幕下部。
        if (rawBottom <= dockTop + 4f * d) return false;
        if (rawBottom > rootH + 24f * d) return false;
        if (rawTop < rootH * 0.68f) return false;
        // 宿主自己在用 translationY 做动画的别打架（我们抬过的值除外）。
        float ty = v.getTranslationY();
        if (ty != 0f && (prev == null || ty != -prev.floatValue())) return false;
        // 滚动容器里的按钮是列表项，抬了会跟着列表走，不碰。
        ViewParent p = v.getParent();
        int hops = 0;
        while (p instanceof View && p != root && hops++ < 16) {
            String cn = p.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ScrollView")
                    || cn.contains("ListView")) {
                return false;
            }
            p = ((View) p).getParent();
        }
        return true;
    }

    private static boolean hasFabLabel(View v) {
        try {
            String label = v instanceof TextView ? String.valueOf(((TextView) v).getText()) : "";
            CharSequence desc = v.getContentDescription();
            if (desc != null) label = label + "|" + desc;
            String idName = nameOf(v).toLowerCase(java.util.Locale.US);
            return label.contains("搜索") || label.contains("顶部")
                    || idName.contains("search") || idName.contains("back_top")
                    || idName.contains("backtop") || idName.contains("to_top");
        } catch (Throwable ignored) {
            return false;
        }
    }
}
