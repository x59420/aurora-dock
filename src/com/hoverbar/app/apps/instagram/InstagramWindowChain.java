package com.hoverbar.app.apps.instagram;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;

import java.util.WeakHashMap;

/**
 * Instagram自家的窗口链拉伸（2026-12-17 用户定：不要通用代码，逐家拆）。
 *
 * 此前六家共用一份实现，现搬回本家文件夹、逻辑逐行不变：
 * 沿底栏祖先链把比屏底短一截的容器拉满（paddingBottom/bottomMargin 归零、
 * height=MATCH_PARENT，只在几何签名变化时做一次，写回由 LayoutGuard 守），
 * 底栏上方内容容器高度补到屏底（本家不开 zeroNavInset，不碰宿主 insets 监听器）。
 * 改Instagram只动这个文件，不再牵连别家。
 */
public final class InstagramWindowChain {

    private InstagramWindowChain() {}

    private static final class InstagramState {
        long sig = Long.MIN_VALUE;
        boolean insetsHooked;
        int passes;
        long lastLogAt;
        /** 拉伸动过的层（Reels 保留原生时按原值还原）。 */
        final java.util.List<java.lang.ref.WeakReference<View>> touched =
                new java.util.ArrayList<java.lang.ref.WeakReference<View>>();
        boolean restored;
    }

    private static final WeakHashMap<Activity, InstagramState> STATES =
            new WeakHashMap<Activity, InstagramState>();

    public static void apply(Activity act, ViewGroup bar) {
        if (act == null || bar == null) return;
        InstagramState st = STATES.get(act);
        if (st == null) {
            st = new InstagramState();
            STATES.put(act, st);
        }
        st.restored = false;
        stretchChain(act, bar, st);
    }

    /**
     * Reels 保留原生还原（用户 2026-12-19：Reels 盖住一点点画面）：
     * 窗口链拉伸此前只在非 Reels 页 apply、进 Reels 只是停跑，首页
     * 拉满的祖先链（height=MATCH_PARENT/paddingBottom 归零/内容容器
     * 补高）与 LayoutGuard 强制登记一直留着，Reels 画面被拉高一截
     * 沉到 Dock/导航带后面，底边被盖住一点。进 Reels 按原值还原
     * 全部动过的层并注销守卫；离开 Reels apply 重新拉伸（sig 清掉
     * 强制重跑）。只还原一次，重复调用无操作。
     */
    public static void restore(Activity act, ViewGroup bar) {
        if (act == null || bar == null) return;
        InstagramState st = STATES.get(act);
        if (st == null || st.restored) return;
        st.restored = true;
        st.sig = Long.MIN_VALUE;
        int n = 0;
        for (java.lang.ref.WeakReference<View> ref : st.touched) {
            View v = ref.get();
            if (v != null && InstagramLayoutGuard.restoreOrig(v)) n++;
        }
        st.touched.clear();
        if (n > 0) {
            Glass.log("Dock:Instagram 窗口链已还原（Reels 保留原生，" + n + " 层）");
        }
    }

    private static void touch(InstagramState st, View v) {
        for (java.lang.ref.WeakReference<View> ref : st.touched) {
            if (ref.get() == v) return;
        }
        st.touched.add(new java.lang.ref.WeakReference<View>(v));
    }


    /**
     * 沿底栏的祖先链把窗口拉到屏底。
     *
     * 关键在「只在几何签名变化时做一次」：宿主滚动 / 切主题时会重新写一遍
     * 底栏布局，如果每帧都在改 margin/height，就等于一直喂它重排，玻璃会
     * 上下跳、页面会闪。这里同一个尺寸只做一次结构改动；宿主之后写回
     * margin/height/padding 由 LayoutGuard 分发点钩子改回（第7项）。
     */
    private static void stretchChain(Activity act, ViewGroup bar, InstagramState st) {
        View rootView = bar.getRootView();
        if (!(rootView instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) rootView;
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw <= 0 || rh <= 0) return;
        int[] loc = new int[2];
        bar.getLocationInWindow(loc);
        long sig = (((long) rw * 31L + rh) * 31L + bar.getWidth()) * 31L
                + bar.getHeight() * 7L + loc[1];
        if (sig == st.sig) return;
        st.sig = sig;
        st.passes++;
        boolean dirty = false;
        // ① 祖先链：比屏底短一截又高过整屏大半的，就是「留了导航栏占位」的那几层。
        ViewParent p = bar.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != root && hops++ < 6) {
            ViewGroup a = (ViewGroup) p;
            int hgt = a.getHeight();
            if (hgt > rh * 0.35f && hgt < rh - 20) {
                touch(st, a);
                try {
                    if (a.getPaddingBottom() > 40) {
                        InstagramLayoutGuard.ownPaddingBottom(a, a.getPaddingBottom(), 0);
                        a.setPadding(a.getPaddingLeft(), a.getPaddingTop(), a.getPaddingRight(), 0);
                        dirty = true;
                    }
                    ViewGroup.LayoutParams lp = a.getLayoutParams();
                    if (lp != null) {
                        boolean change = false;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                            InstagramLayoutGuard.ownBottomMargin(a, mlp.bottomMargin, 0);
                            if (mlp.bottomMargin != 0) {
                                mlp.bottomMargin = 0;
                                change = true;
                            }
                        }
                        InstagramLayoutGuard.ownHeight(a, lp.height,
                                ViewGroup.LayoutParams.MATCH_PARENT);
                        if (lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            change = true;
                        }
                        if (change) {
                            a.setLayoutParams(lp);
                            dirty = true;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            p = a.getParent();
        }
        if (root.getPaddingBottom() > 40) {
            touch(st, root);
            InstagramLayoutGuard.ownPaddingBottom(root, root.getPaddingBottom(), 0);
            root.setPadding(root.getPaddingLeft(), root.getPaddingTop(),
                    root.getPaddingRight(), 0);
            dirty = true;
        }
        // ② 底栏上面那个内容容器：高度补到屏底。只动它（它下面没有兄弟），
        //    顶部的搜索框 / 标题栏不会被挤走。
        View scope = prevSibling(bar);
        if (scope != null && scope.getLayoutParams() != null) {
            try {
                int[] sl = new int[2];
                scope.getLocationInWindow(sl);
                int bottom = sl[1] + scope.getHeight();
                if (bottom > 0 && bottom < rh - 8) {
                    ViewGroup.LayoutParams lp = scope.getLayoutParams();
                    int want = rh - Math.max(0, sl[1]);
                    int cur = lp.height;
                    boolean growable = cur == ViewGroup.LayoutParams.MATCH_PARENT
                            || cur == ViewGroup.LayoutParams.WRAP_CONTENT
                            || cur == 0
                            || (cur > 0 && cur < want);
                    if (growable && want > 0) {
                        touch(st, scope);
                        InstagramLayoutGuard.ownHeight(scope, cur, Math.max(cur, want));
                        lp.height = Math.max(cur, want);
                        scope.setLayoutParams(lp);
                        dirty = true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (dirty && System.currentTimeMillis() - st.lastLogAt > 3000L) {
            st.lastLogAt = System.currentTimeMillis();
            Glass.log("Dock:窗口链拉到屏底（第 " + st.passes + " 次，"
                    + act.getPackageName() + "）");
        }
    }

    /** 底栏上面那个兄弟（内容那一支）。 */
    private static View prevSibling(View v) {
        try {
            ViewParent p = v == null ? null : v.getParent();
            if (!(p instanceof ViewGroup)) return null;
            ViewGroup g = (ViewGroup) p;
            int idx = g.indexOfChild(v);
            for (int i = idx - 1; i >= 0; i--) {
                View c = g.getChildAt(i);
                if (c != null && c.getVisibility() != View.GONE && c.getWidth() > 0) return c;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
