package com.aurora.dock.apps.simu;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;

import com.aurora.dock.DockPrefs;
import com.aurora.dock.Glass;

import java.util.WeakHashMap;

/**
 * 丝目页面规则（2026-12-16 用户三条：我的页像视频区、系统导航栏
 * 底色没去除、卡片底进 Dock 后点不到）。
 *
 * 官方包 5.18.0 activity_main.xml 实证结构：rootView FrameLayout 里
 * container（match_parent、下边距 55dp）+ layoutTabs（55dp、底
 * mainTabBg #1f1f2f）。Dock 高 64dp + 底距，顶边比原生底栏上沿
 * 高约 17dp，container 底边（卡片底/列表末项）正好沉进 Dock 带，
 * 被玻璃挡板盖住点不到。
 *
 * 这里只做两件幂等的事（applyChrome 每约 400ms 一轮）：
 * ① container 下边距抬到 Dock 上方 4dp（Dock 高 + 底距 + 4dp，
 *    跟随用户设置）：内容底边完整露在 Dock 上方，卡片/列表末项
 *    都能点；不走通用内容铺底——铺到屏底只会沉得更深。
 * ② 系统导航栏透明兜底：导航栏色/分隔线透明、关对比度保护。
 *    平台 applyNavBar 每拍也在做，但只在 Dock 可见时；宿主按页
 *    写回（主题 navigationBarColor=@color/window #100e1c）时，
 *    这里同轮再压一次。原生底栏底那一条由 stripGuard 逐帧清
 *    （SimuSweep 已开）。
 *
 * container 认法不认 id：底栏的兄弟里整宽、够高的最大一块
 * （跳过自家玻璃层）。边距只在值不对时写，不逐轮改布局。
 */
public final class SimuChrome {

    private SimuChrome() {}

    /** 已打过诊断行的 container → 上次边距 px，防日志刷屏。 */
    private static final WeakHashMap<View, Integer> LOGGED =
            new WeakHashMap<View, Integer>();

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        try {
            liftContainer(act, bar);
        } catch (Throwable ignored) {
        }
        try {
            clearNavBar(act);
        } catch (Throwable ignored) {
        }
    }

    private static void liftContainer(Activity act, ViewGroup bar) {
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
        // Dock 顶边距 root 底 = 底距 + Dock 高；内容底边再留 4dp 间隙，
        // 与各家控件抬高口径一致（Dock 上方 4dp、固定高度）。
        int want = (int) ((DockPrefs.BOTTOM_GAP_DP + DockPrefs.HEIGHT_DP + 4) * d);
        ViewGroup.MarginLayoutParams mlp =
                (ViewGroup.MarginLayoutParams) best.getLayoutParams();
        if (mlp.bottomMargin == want) return;
        int was = mlp.bottomMargin;
        mlp.bottomMargin = want;
        best.setLayoutParams(mlp);
        Integer logged = LOGGED.get(best);
        if (logged == null || logged.intValue() != want) {
            LOGGED.put(best, want);
            Glass.log("Dock:丝目内容下边距 " + was + "→" + want
                    + "px（卡片底抬到 Dock 上方 4dp）");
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
