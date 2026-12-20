/*
 * 电信极小入口（2026-12-21 用户「电信闪退也是必须修好」）。
 *
 * 0.2.57 只装载不挂钩子电信还闪、关作用域不闪、LSPosed 无装载
 * 行：崩点在装载/类验证之前。旧 TelecomEntry 一个类里塞了全部
 * 钩子实现，引用 DockPrefs/Glass/IsoDock/Hosts/控制器等几十个
 * 类，ART 验证本类时连带装载被引用类，任一在电信进程里装载
 * 失败就崩在 install 第一行日志之前。
 *
 * 现在本类极小化：只引用 XposedBridge 与 android 框架类，
 * 静态初始化打类装载标记、install 打二分标记就返回，不挂任何
 * 钩子、电信 Dock 不挂。全部实现拆到 TelecomEntryImpl（同
 * 分类），本类不直接引用它，验证不连带。电信能打开后，下版
 * 反射装载 Impl 逐段加回钩子定位。
 *
 * 判读：类装载+二分两行都有且能开 = 崩在旧类验证/钩子段，
 * 已绕开；两行都有还闪 = install 已跑完、崩在宿主侧与模块
 * 装载共存；类装载行无 = 崩在本类之前（WxEntry 分发/装载）。
 */
package com.hoverbar.app.apps.telecom;

import android.app.Activity;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class TelecomEntry {

    static {
        bisectMark("类装载（静态初始化）", null);
    }

    private TelecomEntry() {
    }

    /** 由 WxEntry 按包名分发进来：只打标记，不挂钩子。 */
    public static void install(XC_LoadPackage.LoadPackageParam lp) {
        bisectMark("二分装载（只装载不挂钩子）",
                lp == null ? null : lp.processName);
    }

    /**
     * 控制器问顶层活动：反射转 Impl（不直接引用，防类验证连带
     * 装载）。Impl 没装载时返回 null，控制器走自己的兜底。
     */
    static Activity topActivity() {
        try {
            java.lang.reflect.Method m = Class.forName(
                    "com.hoverbar.app.apps.telecom.TelecomEntryImpl")
                    .getDeclaredMethod("topActivity");
            m.setAccessible(true);
            Object top = m.invoke(null);
            return top instanceof Activity ? (Activity) top : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 二分标记：LSPosed 日志 + 借 system context 直发 device-log
     *  双写，不依赖 Glass/LogBus/Application，进程马上死广播也已入队。 */
    private static void bisectMark(String what, String process) {
        try {
            String proc = process;
            if (proc == null) {
                try {
                    proc = String.valueOf(Class.forName("android.app.ActivityThread")
                            .getMethod("currentProcessName").invoke(null));
                } catch (Throwable ignored) {
                    proc = "?";
                }
            }
            String line = "[电信] Dock:" + what + " 进程=" + proc;
            try {
                XposedBridge.log(line);
            } catch (Throwable ignored) {
            }
            sendDirect(systemContext(), line);
        } catch (Throwable ignored) {
        }
    }

    private static android.content.Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread == null) return null;
            Object ctx = at.getMethod("getSystemContext").invoke(thread);
            return ctx instanceof android.content.Context
                    ? (android.content.Context) ctx : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean sendDirect(android.content.Context ctx, String line) {
        if (ctx == null || line == null) return false;
        try {
            String text = line.length() > 500 ? line.substring(0, 500) : line;
            android.content.Intent intent =
                    new android.content.Intent("com.hoverbar.app.LOG");
            intent.setClassName("com.hoverbar.app", "com.hoverbar.app.LogReceiver");
            intent.addFlags(android.content.Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            intent.putExtra("lines", "I " + text);
            ctx.sendBroadcast(intent);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
