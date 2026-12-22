package com.hoverbar.app.apps.tencentpioneer;

import android.app.Activity;
import android.os.SystemClock;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * 腾讯先锋主页面信号（类名来自官方包类型表，未混淆；见 docs/anchors/txf.md）。
 *
 * <p>锚点：{@code com.tencent.gamereva.home.UfoHomeActivity}
 *
 * <p>只发信号，不改宿主一个像素；类名对不上就退回原来的扫描，不会崩。
 */
public final class TxfNativePages {

    /** 主页面 Activity（官方包实证存在）。 */
    public static final String MAIN = "com.tencent.gamereva.home.UfoHomeActivity";

    private static final String[] ENTER = {"onCreate", "onStart", "onResume"};
    private static final String[] LEAVE = {"onPause", "onStop", "onDestroy"};
    private static final long TTL = 8000L;

    private static volatile boolean hooked;
    private static volatile boolean resolved;
    private static volatile long mainAt;

    private TxfNativePages() {
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        int n = hookActivity(cl, MAIN);
        resolved = n > 0;
        Glass.log("腾讯先锋:原生页面钩子 " + (resolved ? "挂上" : "没挂上，退回扫描")
                + " (" + MAIN + ", " + n + " 个生命周期方法)");
    }

    public static boolean isMainClass(Activity act) {
        return act != null && MAIN.equals(act.getClass().getName());
    }

    public static boolean mainResolved() {
        return resolved;
    }

    public static boolean mainForeground() {
        return mainAt > 0 && SystemClock.uptimeMillis() - mainAt < TTL;
    }

    private static int hookActivity(ClassLoader cl, String className) {
        Class<?> cls;
        try {
            cls = Hooks.clsOrNull(className, cl);
        } catch (Throwable t) {
            cls = null;
        }
        if (cls == null || !Activity.class.isAssignableFrom(cls)) return 0;
        int n = 0;
        for (final Method m : cls.getDeclaredMethods()) {
            final boolean enter = has(ENTER, m.getName());
            final boolean leave = has(LEAVE, m.getName());
            if (!enter && !leave) continue;
            try {
                Hooks.hook(m).intercept(chain -> {
                    try {
                        mainAt = enter ? SystemClock.uptimeMillis() : 0L;
                    } catch (Throwable ignored) {
                    }
                    return chain.proceed(chain.getArgs().toArray());
                });
                n++;
            } catch (Throwable ignored) {
            }
        }
        return n;
    }

    private static boolean has(String[] arr, String s) {
        for (String a : arr) {
            if (a.equals(s)) return true;
        }
        return false;
    }
}
