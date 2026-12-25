package com.hoverbar.app.apps.muse;

import android.app.Activity;
import android.view.View;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

/**
 * Muse（com.facebook.aura）专属入口。
 *
 * 21.0.0.28.138：整屏 Compose 宿主，底栏不是 View。
 * 这一版只做「钩子方式探针底栏」：
 *   · 装 MuseBarHook（钩住 AuraTabBarHost / 固定底栏单格 composable），
 *     命中就记认栏探针，没挂上记警告；
 *   · 钩 Activity.onResume，第一眼把窗口/ComposeView 结构记一行，给下一步接 Dock 用。
 * 不压原生栏、不改布局、不起轮询。
 */
public final class MuseEntry {

    private static volatile boolean done = false;

    private MuseEntry() {}

    public static void install(String pkg, ClassLoader cl) {
        if (!MuseAssets.PKG.equals(pkg)) return;
        if (done) return;
        done = true;
        try {
            Glass.log("Muse:入口 装载 pkg=" + pkg + " 版本=" + Glass.ver());
        } catch (Throwable ignored) {
        }
        try {
            MuseBarHook.install(cl);
        } catch (Throwable t) {
            Glass.warn("Muse:底栏钩子安装失败 " + t);
        }
        try {
            hookResume();
        } catch (Throwable t) {
            Glass.warnOnce("muse-resume-hook", "Muse:onResume 钩子挂不上 " + t);
        }
    }

    /** 前台 Activity 第一眼：窗口结构 + ComposeView 位置尺寸，一行，每个类只记一次。 */
    private static void hookResume() {
        try {
            Hooks.hook(Hooks.method(Activity.class, "onResume")).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object r = chain.proceed(args);
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof Activity) { try { DockPrefs.syncFromModule((Activity) self); } catch (Throwable ignored) {} onResume((Activity) self); }
                } catch (Throwable ignored) {
                }
                return r;
            });
        } catch (Throwable t) {
            Glass.warnOnce("muse-resume-hook2", "Muse:onResume 钩子挂不上 " + t);
        }
    }

    private static final java.util.Set<String> SEEN = new java.util.HashSet<String>();

    private static void onResume(Activity a) {
        try {
            if (a == null || !MuseAssets.PKG.equals(a.getPackageName())) return;
            String name = a.getClass().getName();
            boolean first;
            synchronized (SEEN) {
                first = SEEN.add(name);
            }
            if (first && SEEN.size() <= 12) {
                View decor = a.getWindow() == null ? null : a.getWindow().getDecorView();
                Glass.log("Muse:Activity resume " + name
                        + " decor=" + (decor == null ? "null" : decor.getClass().getName())
                        + " " + (decor == null ? "0x0" : decor.getWidth() + "x" + decor.getHeight())
                        + " 钩子=" + (MuseBarHook.installed() ? "已挂" : "未挂"));
            }
            // 钩子探针已挂上 → 给前台页铺 Dock（钩子驱动的底栏替换）。
            if (MuseBarHook.installed()) MuseDockController.attach(a);
        } catch (Throwable ignored) {
        }
    }

    /** 热重载后重新挂回（本版没有 Dock 层：只重新确认钩子） */
    public static void attach(Activity a) {
        try {
            if (a != null && MuseAssets.PKG.equals(a.getPackageName())) onResume(a);
        } catch (Throwable ignored) {
        }
    }
}
