package com.hoverbar.app.apps.muse;

import android.app.Activity;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.Evidence;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Muse（com.facebook.aura）底栏探针 —— **钩子方式**，不遍历视图树。
 *
 * Muse 是整屏 Compose 宿主，底栏不是 View（没有类名#资源 id 可认，视图树里也找不到），
 * 所以认栏改成钩住底栏的 composable：
 *
 *   1. 底栏单格：com.facebook.aura.tabs 的固定底栏（testTag=hatch-fixed-nav-bar），
 *      21.0.0.28.138 混淆后是 X/1Fu->A05（参数里带 AuraTabRootNavKey）。
 *   2. 底栏宿主：AuraTabBarHostKt.AuraTabBarHost() 混淆后是 X/19G->A00，
 *      一格一次调用，参数里同样带 AuraTabRootNavKey。
 *
 * 两个签名里都有没混淆的 com.facebook.aura.navigation.AuraTabRootNavKey，
 * 所以找法 = 「在锚点类里找参数列表带 AuraTabRootNavKey 的方法」，不硬拼混淆后的方法名。
 * 版本更新后类名变了：重新拆包改下面两个常量（见 docs/anchors/muse.md）。
 *
 * 本版只做探针 + 记信号（不压原生栏、不动布局）：
 *   · 钩子真命中了记一行详细日志 + Evidence「认栏」；
 *   · 没挂上 / 没命中记警告（详细日志关着也进上传日志），不静默；
 *   · 记下最后一次命中时刻，给下一步接 Dock 用。
 */
public final class MuseBarHook {

    private MuseBarHook() {}

    /** 21.0.0.28.138 实测（拆包）：底栏宿主 composable 所在类。 */
    private static final String CLS_BAR_HOST = "X.19G";
    /** 21.0.0.28.138 实测（拆包）：固定底栏单格 composable 所在类。 */
    private static final String CLS_TAB_ITEM = "X.1Fu";

    private static final String KEY_PARAM = "AuraTabRootNavKey";

    private static final AtomicInteger HOST_HITS = new AtomicInteger();
    private static final AtomicInteger ITEM_HITS = new AtomicInteger();

    private static volatile long lastHostHitAt = 0L;
    private static volatile long lastItemHitAt = 0L;
    private static volatile String lastKeyClass = "";

    private static volatile boolean installed = false;
    private static volatile int hooked = 0;

    /** 装钩子（一个进程一次）。返回挂上了几条。 */
    public static synchronized int install(ClassLoader cl) {
        if (installed) return hooked;
        installed = true;
        int n = 0;
        n += hookByKeyParam(cl, CLS_BAR_HOST, "底栏宿主", HOST_HITS, true);
        n += hookByKeyParam(cl, CLS_TAB_ITEM, "底栏单格", ITEM_HITS, false);
        hooked = n;
        Glass.log("Muse:底栏钩子 挂上 " + n + "/2（钩子方式探针·不遍历视图树） 锚点="
                + CLS_BAR_HOST + "#" + CLS_TAB_ITEM);
        if (n == 0) {
            Glass.warnOnce("muse-bar-hook-miss",
                    "Muse:底栏钩子 挂上 0/2 锚点类没找到（版本可能变了） 包=" + MuseAssets.PKG);
            Evidence.fail("认栏", 0L, "钩子", "锚点类没找到 " + CLS_BAR_HOST + "/" + CLS_TAB_ITEM);
        }
        return n;
    }

    public static boolean installed() { return installed && hooked > 0; }

    /** 底栏最近一次被 compose 的间隔（毫秒）。没命中过返回 Long.MAX_VALUE。 */
    public static long sinceLastBarMs() {
        long t = Math.max(lastHostHitAt, lastItemHitAt);
        if (t == 0L) return Long.MAX_VALUE;
        return SystemClock.uptimeMillis() - t;
    }

    public static String lastKeyClass() { return lastKeyClass; }

    /**
     * 在锚点类里找「参数列表带 AuraTabRootNavKey」的方法并拦。
     * 方法签名（21.0.0.28.138）：
     *   X/19G->A00(LX/3FT;LX/3du;Lcom/facebook/aura/navigation/AuraTabRootNavKey;LX/194;IIZ)V
     *   X/1Fu->A05(LX/3FT;LX/3du;Lcom/facebook/aura/navigation/AuraTabRootNavKey;Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;FFFII)V
     */
    private static int hookByKeyParam(final ClassLoader cl, String clsName, final String label,
                                      final AtomicInteger counter, final boolean isHost) {
        try {
            Class<?> c = Class.forName(clsName, false, cl);
            Method target = null;
            for (Method m : c.getDeclaredMethods()) {
                String desc = m.toString();
                if (!desc.contains(KEY_PARAM)) continue;
                // 只认 composable：参数里带 Compose 的 Composer（看方法参数个数 > 5 同形）。
                if (m.getParameterCount() < 6) continue;
                target = m;
                break;
            }
            if (target == null) {
                Glass.warnOnce("muse-hook-nomethod|" + clsName,
                        "Muse:" + label + "钩子 找不到带 " + KEY_PARAM + " 的方法 类=" + clsName);
                return 0;
            }
            target.setAccessible(true);
            final String sig = clsName + "#" + target.getName() + "(" + target.getParameterCount() + "参)";
            Hooks.hook(target).intercept(chain -> {
                try {
                    Object[] args = chain.getArgs().toArray();
                    int hit = counter.incrementAndGet();
                    if (!isHost) {
                        // 底栏单格：把 key / 点击回调记给控制器；Dock 活着时这一格不画（藏原生栏）。
                        MuseDockController.noteItem(args);
                    }
                    long now = SystemClock.uptimeMillis();
                    if (isHost) lastHostHitAt = now; else lastItemHitAt = now;
                    // 第 3 个参数是 AuraTabRootNavKey 那一格的 key
                    if (args != null && args.length > 2 && args[2] != null) {
                        lastKeyClass = args[2].getClass().getName();
                    }
                    if (isHost && hit <= 5) {
                        Glass.log("Muse:底栏探针 " + label + " 命中#" + hit + " 来源=钩子/" + sig
                                + " key=" + lastKeyClass + " 来源注=" + probeWindow());
                    }
                    if (isHost && hit == 1) {
                        Evidence.ok("认栏", 0L, "钩子/" + sig, label + " " + lastKeyClass);
                    }
                    if (!isHost && (hit == 1 || hit == 5 || hit == 10)) {
                        Glass.log("Muse:底栏探针 " + label + " 命中#" + hit + " 来源=钩子/" + sig
                                + " key=" + lastKeyClass);
                    }
                } catch (Throwable ignored) {
                }
                if (!isHost && MuseDockController.suppressNative()) {
                    // Dock 已挂上：原生底栏单格不画（等同藏原生栏），由玻璃层接替。
                    return null;
                }
                return chain.proceed(chain.getArgs().toArray());
            });
            return 1;
        } catch (Throwable t) {
            Glass.warnOnce("muse-hook-fail|" + clsName,
                    "Muse:" + label + "钩子 挂不上 类=" + clsName + " " + t);
            return 0;
        }
    }

    /** 窗口侧线索：一眼能看出 ComposeView 是不是整屏一块、大小多少。 */
    private static String probeWindow() {
        try {
            Activity a = Glass.topActivity();
            if (a == null) return "Activity=null";
            View decor = a.getWindow() == null ? null : a.getWindow().getDecorView();
            if (decor == null) return "Activity=" + a.getClass().getName() + " decor=null";
            String compose = "无";
            try {
                ViewGroup g = (decor instanceof ViewGroup) ? (ViewGroup) decor : null;
                if (g != null) {
                    java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
                    q.add(g);
                    int budget = 800;
                    while (!q.isEmpty() && budget-- > 0) {
                        View v = q.poll();
                        if (v == null) continue;
                        String cn = v.getClass().getName();
                        if (cn.contains("AndroidComposeView")) {
                            compose = cn + " " + v.getWidth() + "x" + v.getHeight();
                            break;
                        }
                        if (v instanceof ViewGroup) {
                            ViewGroup vg = (ViewGroup) v;
                            for (int i = 0; i < vg.getChildCount(); i++) q.add(vg.getChildAt(i));
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return "Activity=" + a.getClass().getName() + " decor=" + decor.getClass().getName()
                    + " " + decor.getWidth() + "x" + decor.getHeight() + " ComposeView=" + compose;
        } catch (Throwable t) {
            return "探针窗口失败 " + t;
        }
    }
}
