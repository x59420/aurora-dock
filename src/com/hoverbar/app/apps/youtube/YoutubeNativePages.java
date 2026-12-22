package com.hoverbar.app.apps.youtube;

import android.app.Activity;
import android.os.SystemClock;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * com.google.android.youtube 主页面信号（类名来自官方包类型表，未混淆；报告见 docs/anchors/youtube.md）。
 *
 * <p>锚点：com.google.android.apps.youtube.app.watchwhile.MainActivity
 *
 * <p>底栏锚点（下一批替换认栏用）：{@code com.google.android.libraries.youtube.rendering.ui.pivotbar.PivotBar}

 * <p>只发信号，不改宿主一个像素；类名对不上就退回原来的扫描，不会崩。
 */
public final class YoutubeNativePages {

    public static final String[] MAINS = {
            "com.google.android.apps.youtube.app.watchwhile.MainActivity"
    };
    public static final String MAIN = MAINS[0];

    private static final String[] ENTER = {"onCreate", "onStart", "onResume"};
    private static final String[] LEAVE = {"onPause", "onStop", "onDestroy"};
    private static final long TTL = 8000L;

    private static volatile boolean hooked;
    private static volatile boolean resolved;
    private static volatile long mainAt;
    private static volatile long commentAt;

    private YoutubeNativePages() {
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        int n = 0;
        for (String m : MAINS) n += hookActivity(cl, m);
        int frag = hookCommentFragments(cl);
        resolved = n > 0;
        Glass.log("YouTube:原生页面钩子 " + (resolved ? "挂上" : "没挂上，退回扫描")
                + " (" + MAIN + ", " + n + " 个方法) 评论面板信号="
                + (frag > 0 ? ("挂上/" + frag) : "没挂上，退回扫描"));
    }

    /** 该类名是否就是主页面 Activity（完全相等）。 */
    public static boolean isMainClass(Activity act) {
        if (act == null) return false;
        String n = act.getClass().getName();
        for (String m : MAINS) {
            if (m.equals(n)) return true;
        }
        return false;
    }

    /** 主页面类名在宿主里确认存在过。 */
    public static boolean mainResolved() {
        return resolved;
    }

    /** 主页面是否在前台（TTL 内）。 */
    public static boolean mainForeground() {
        return mainAt > 0 && SystemClock.uptimeMillis() - mainAt < TTL;
    }

    /** 评论 / 弹层类 Fragment 是否在前台（1.5 秒内 resume 过）。 */
    public static boolean commentPanelForeground() {
        return commentAt > 0 && SystemClock.uptimeMillis() - commentAt < 1500L;
    }

    private static int hookCommentFragments(ClassLoader cl) {
        int n = 0;
        for (String cn : new String[]{"androidx.fragment.app.Fragment",
                "android.app.Fragment", "android.support.v4.app.Fragment"}) {
            Class<?> cls;
            try {
                cls = Hooks.clsOrNull(cn, cl);
            } catch (Throwable t) {
                continue;
            }
            if (cls == null) continue;
            for (final Method m : cls.getDeclaredMethods()) {
                if (!"performResume".equals(m.getName())) continue;
                try {
                    Hooks.hook(m).intercept(chain -> {
                        try {
                            Object self = chain.getThisObject();
                            if (self != null && self.getClass().getName()
                                    .toLowerCase(java.util.Locale.ROOT).contains("comment")) {
                                commentAt = SystemClock.uptimeMillis();
                            }
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed(chain.getArgs().toArray());
                    });
                    n++;
                } catch (Throwable ignored) {
                }
            }
        }
        return n;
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
