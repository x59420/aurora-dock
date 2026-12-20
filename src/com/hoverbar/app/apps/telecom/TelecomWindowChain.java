package com.hoverbar.app.apps.telecom;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.hoverbar.app.Glass;

import java.util.WeakHashMap;

/**
 * 电信自家的窗口链拉伸（2026-12-17 用户定：不要通用代码，逐家拆）。
 *
 * 此前六家共用一份实现，现搬回本家文件夹、逻辑逐行不变：
 * 沿底栏祖先链把比屏底短一截的容器拉满（paddingBottom/bottomMargin 归零、
 * height=MATCH_PARENT，只在几何签名变化时做一次，写回由 LayoutGuard 守），
 * 底栏上方内容容器高度补到屏底，并把 content 导航栏下内边距归零（本家 zeroNavInset）。
 * 改电信只动这个文件，不再牵连别家。
 */
public final class TelecomWindowChain {

    private TelecomWindowChain() {}

    private static final class TelecomState {
        long sig = Long.MIN_VALUE;
        boolean insetsHooked;
        int passes;
        long lastLogAt;
    }

    private static final WeakHashMap<Activity, TelecomState> STATES =
            new WeakHashMap<Activity, TelecomState>();

    public static void apply(Activity act, ViewGroup bar) {
        if (act == null || bar == null) return;
        TelecomState st = STATES.get(act);
        if (st == null) {
            st = new TelecomState();
            STATES.put(act, st);
        }
        stretchChain(act, bar, st);
        // 本家窗口比屏幕短一截：导航栏下内边距归零，宿主自己铺到物理屏底。
        zeroNavInsets(act, st);
    }

    /**
     * 把 content 的「导航栏」下内边距归零（本家 zeroNavInset=true）。
     *
     * 宿主算内容高度时会减掉导航栏那一条，于是屏幕最下面永远留着一条谁也
     * 画不到的带——玻璃透过去就是那条死色。归零之后宿主自己会把内容铺
     * 下去，不改任何页面 View。只动 navigationBars 这一种 inset：
     * 状态栏 / 刘海 / 输入法一个字节都不碰。只装一次；被宿主顶掉后的
     * 防顶掉重装在本家 Chrome 里。
     */
    private static void zeroNavInsets(Activity act, TelecomState st) {
        if (st.insetsHooked) return;
        View content = null;
        try {
            content = act.findViewById(android.R.id.content);
        } catch (Throwable ignored) {
        }
        if (content == null) return;
        try {
            content.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(View v,
                                                                     android.view.WindowInsets insets) {
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            int nav = android.view.WindowInsets.Type.navigationBars();
                            android.graphics.Insets in = insets.getInsets(nav);
                            android.graphics.Insets zero =
                                    android.graphics.Insets.of(in.left, in.top, in.right, 0);
                            return new android.view.WindowInsets.Builder(insets)
                                    .setInsets(nav, zero)
                                    .setInsetsIgnoringVisibility(nav, zero)
                                    .build();
                        }
                    } catch (Throwable ignored) {
                    }
                    return insets;
                }
            });
            content.requestApplyInsets();
            st.insetsHooked = true;
        } catch (Throwable ignored) {
        }
    }

    /**
     * 沿底栏的祖先链把窗口拉到屏底。
     *
     * 关键在「只在几何签名变化时做一次」：宿主滚动 / 切主题时会重新写一遍
     * 底栏布局，如果每帧都在改 margin/height，就等于一直喂它重排，玻璃会
     * 上下跳、页面会闪。这里同一个尺寸只做一次结构改动；宿主之后写回
     * margin/height/padding 由 LayoutGuard 分发点钩子改回（第7项）。
     */
    private static void stretchChain(Activity act, ViewGroup bar, TelecomState st) {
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
                try {
                    if (a.getPaddingBottom() > 40) {
                        TelecomLayoutGuard.ownPaddingBottom(a, a.getPaddingBottom(), 0);
                        a.setPadding(a.getPaddingLeft(), a.getPaddingTop(), a.getPaddingRight(), 0);
                        dirty = true;
                    }
                    ViewGroup.LayoutParams lp = a.getLayoutParams();
                    if (lp != null) {
                        boolean change = false;
                        if (lp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                            TelecomLayoutGuard.ownBottomMargin(a, mlp.bottomMargin, 0);
                            if (mlp.bottomMargin != 0) {
                                mlp.bottomMargin = 0;
                                change = true;
                            }
                        }
                        TelecomLayoutGuard.ownHeight(a, lp.height,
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
            TelecomLayoutGuard.ownPaddingBottom(root, root.getPaddingBottom(), 0);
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
                        TelecomLayoutGuard.ownHeight(scope, cur, Math.max(cur, want));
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
