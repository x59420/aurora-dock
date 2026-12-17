package com.aurora.dock.apps.alipay;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.aurora.dock.Glass;
import com.aurora.dock.SelfMask;

import java.util.ArrayDeque;
import java.util.WeakHashMap;

/**
 * 支付宝页面规则：底色去除（壳层预登记守卫 + 内容铺到屏底）。
 *
 * 日志判读（0.2.37，2026-12-17 17:25 上传，含反馈时段）：
 * 原生底栏 TabWidget 1280x192 @0,2515，底边 2707，屏高 2772；
 * 伴生壳 FrameLayout 1280x257（高出底栏 65px，正好导航条那截）
 * 在 17:25:11 / 22 / 36 被反复「压掉」，底色摘掉只出现一次
 * （17:25:20），采样恒 luma 240 纯色。两条根子：
 *  ① 壳层子层多，逐帧 stripGuard 的容器判据（孩子 ≤4）放不进来，
 *     只能等 200ms 轮询压 alpha；切 tab 宿主重建/写回壳层，
 *     轮询到之前那条白带已经上屏——用户看到底色没去除。
 *     且 clearBackground 当下无底色不登记（丝目同病），宿主之后
 *     写上的底色逐帧守卫压不住。
 *  ② 内容停在底栏上沿、窗口比屏底短 65px，Dock 后面根本没有
 *     页面像素，壳摘干净了透出的还是窗口纯色（luma 240）。
 *
 * 修法（只动这一家）：底栏整棵子树 + 整宽薄壳祖先链全部
 * guardBackground 预登记（当下没底色也登记，宿主写回绘制前
 * 同帧摘掉）；导航 inset 归零让宿主内容自己铺到物理屏底
 * （阿里云盘/丝目已验证路子）；bandFill 由平台把死高度内容
 * 容器补到屏底。视频格保留原生由平台 videoKeepNative 门控
 * （守卫停、背景还原），这里不另判。
 */
public final class AlipayChrome {

    private AlipayChrome() {}

    private static final WeakHashMap<Activity, Boolean> INSETS_HOOKED =
            new WeakHashMap<Activity, Boolean>();
    private static long lastLogSig = Long.MIN_VALUE;

    public static void apply(Activity act, ViewGroup bar, int origBarH) {
        if (act == null || bar == null) return;
        try {
            zeroNavInsets(act);
            guardShell(bar, origBarH);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 底栏子树 + 整宽薄壳祖先预登记逐帧守卫。
     * 祖先只认「整宽（≥屏宽 90%）且高 ≤ 底栏高 1.7 倍」的壳层
     * （日志壳 257 / 栏 192 = 1.34 倍）；再往上的整屏容器一碰就停，
     * 不摘页面内容背景。
     */
    private static void guardShell(ViewGroup bar, int origBarH) {
        View root = bar.getRootView();
        int rootW = root == null ? 0 : root.getWidth();
        int barH = origBarH > 0 ? origBarH : bar.getHeight();
        guardTree(bar);
        int shells = 0;
        StringBuilder desc = new StringBuilder();
        ViewParent p = bar.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && hops++ < 5) {
            ViewGroup a = (ViewGroup) p;
            int w = a.getWidth();
            int h = a.getHeight();
            if (rootW <= 0 || barH <= 0) break;
            if (w < rootW * 0.9f || h <= 0 || h > barH * 1.7f) break;
            guardTree(a);
            shells++;
            if (desc.length() > 0) desc.append(' ');
            desc.append(a.getClass().getSimpleName()).append(' ')
                    .append(w).append('x').append(h)
                    .append(" 子=").append(a.getChildCount());
            p = a.getParent();
        }
        long sig = ((long) shells << 32) | (bar.getHeight() & 0xffffffffL);
        if (sig != lastLogSig) {
            lastLogSig = sig;
            Glass.log("Dock:支付宝壳层守卫 壳=" + shells + " [" + desc + "]"
                    + " 底栏=" + bar.getWidth() + "x" + bar.getHeight()
                    + " 窗口底=" + (root == null ? 0 : root.getHeight()));
        }
    }

    /** 整棵子树预登记（不看可见性/尺寸，当下没底色也登记）。 */
    private static void guardTree(View root) {
        ArrayDeque<View> queue = new ArrayDeque<View>();
        queue.add(root);
        int budget = 400;
        while (!queue.isEmpty() && budget-- > 0) {
            View v = queue.poll();
            if (v == null) continue;
            SelfMask.guardBackground(v);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    queue.add(g.getChildAt(i));
                }
            }
        }
    }

    /**
     * content 导航栏下内边距归零：宿主内容自己铺到物理屏底，
     * Dock 后透真内容。只动 navigationBars，状态栏/刘海/输入法不碰
     * （同 GenericChrome.zeroNavInsets，支付宝自家一份不串家）。
     */
    private static void zeroNavInsets(Activity act) {
        if (INSETS_HOOKED.containsKey(act)) return;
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
            INSETS_HOOKED.put(act, Boolean.TRUE);
            Glass.log("Dock:支付宝导航inset归零（内容铺到屏底）");
        } catch (Throwable ignored) {
        }
    }
}
