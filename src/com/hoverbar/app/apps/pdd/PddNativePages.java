package com.hoverbar.app.apps.pdd;

import android.app.Activity;
import android.os.SystemClock;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * com.xunmeng.pinduoduo 主页面信号（类名来自官方包的类型表，未混淆；拆包报告见 docs/anchors/pdd.md）。
 *
 * <p>锚点：{@code com.xunmeng.pinduoduo.ui.activity.HomeActivity}
 *
 * <p>为什么要有这个文件：现在「是不是主页面 / 是不是二级页」这一步在各控制器里
 * 靠扫描文案与几何猜，猜错就是 Dock 慢一拍或误隐藏。这里把宿主的
 * onCreate/onStart/onResume 与 onPause/onStop/onDestroy 直接当信号用，
 * 当拍就到，不用等扫描。
 *
 * <p>只发信号，不改宿主一个像素；类名对不上就退化成原来的扫描，不会崩。
 */
public final class PddNativePages {

    /** 主页面 Activity（官方包实证；拼多多有主框架与首页两个候选，都认）。 */
    public static final String[] MAINS = {
            "com.xunmeng.pinduoduo.ui.activity.MainFrameActivity",
            "com.xunmeng.pinduoduo.ui.activity.HomeActivity"
    };
    public static final String MAIN = MAINS[0];

    private static final String[] ENTER = {"onCreate", "onStart", "onResume"};
    private static final String[] LEAVE = {"onPause", "onStop", "onDestroy"};
    /** 信号时效：离开回调丢了也不许一直当真。 */
    private static final long TTL = 8000L;

    private static volatile boolean hooked;
    private static volatile boolean resolved;
    private static volatile long commentAt;
    private static volatile long mainAt;

    private PddNativePages() {
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        int n = 0;
        for (String m : MAINS) n += hookActivity(cl, m);
        int frag = hookCommentFragments(cl);
        resolved = n > 0;
        Glass.log("拼多多:原生页面钩子 " + (n > 0 ? "挂上" : "没挂上，退回扫描") + " ("
                + MAIN + ", " + n + " 个生命周期方法) 评论面板信号="
                + (frag > 0 ? ("挂上/" + frag) : "没挂上，退回扫描"));
    }

    /** 评论/面板类 Fragment 是否在前台（1.5 秒内 resume 过）。 */
    public static boolean commentPanelForeground() {
        return commentAt > 0 && SystemClock.uptimeMillis() - commentAt < 1500L;
    }

    /**
     * 评论 / 弹层信号：钩 Fragment.performResume（框架调用、子类不重写），
     * 只认类名里带 comment 的 Fragment。以前这类面板靠扫输入框与标题文字判，
     * 面板一翻动节点就换、判据漏一拍，Dock 就冒出来。
     */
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

    /** 该类名是否就是主页面 Activity（官方包实证的类名，完全相等）。 */
    public static boolean isMainClass(Activity act) {
        if (act == null) return false;
        String n = act.getClass().getName();
        for (String m : MAINS) {
            if (m.equals(n)) return true;
        }
        return false;
    }

    /** 主页面类名在宿主里确认存在过（hook 挂上了）。没确认就不许拿它否掉别的页。 */
    public static boolean mainResolved() {
        return resolved;
    }

    /** 主页面是否在前台（TTL 内）。 */
    public static boolean mainForeground() {
        return mainAt > 0 && SystemClock.uptimeMillis() - mainAt < TTL;
    }

    /** 诊断用：主页面剩余有效毫秒数，0=不在前台。 */
    public static long mainAgeMs() {
        return mainAt == 0 ? 0L : SystemClock.uptimeMillis() - mainAt;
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
