package com.hoverbar.app;

import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Predicate;

/**
 * 背景 / 透明度「写入钩子」（平台机制件，2026-12-24 / 0.2.86）。
 *
 * <p>换钩子的最后一层：宿主「把我们摘掉的底色又写回来」「把压成 0 的 alpha 又改回 1」
 * 这个动作，直接在宿主进程里钩住 —— 写的那一下就吞掉，根本落不到 View 上。
 *
 * <p>以前靠的是「轮询里反复清 + 每帧 preDraw 再压一遍」：宿主每帧刷回、我们每帧再摘，
 * 两边抢同一个属性 —— 番茄底栏背景层反复刷回、闪一下，根子就在这条。钩住之后写入不生效，
 * 逐帧/逐轮的重复清扫可以停掉（各家 enforceFrame 里背景那一轮改成钩子活着就跳过）。
 *
 * <p>各家自己管登记表（哪些层已经摘过 / 压过），这里只管按谓词拦，不含任何一家的判据。
 */
public final class BgWriteHook {

    /** 这一层是不是「已登记、宿主再写也不许生效」。各家自己实现。 */
    private static volatile Predicate<View> blocked;
    private static volatile boolean installed;
    private static volatile int hooked;
    private static final java.util.concurrent.atomic.AtomicInteger SKIPPED =
            new java.util.concurrent.atomic.AtomicInteger();

    private BgWriteHook() {
    }

    /** 钩子真的挂上了（至少一条）。各家拿它决定还要不要逐帧再压一遍。 */
    public static boolean installed() {
        return installed && hooked > 0;
    }

    /** 被吞掉的写入次数（诊断用）。 */
    public static int skipped() {
        return SKIPPED.get();
    }

    /**
     * 挂钩子（一个进程一次）。谓词用各家的登记表判断，本类不认任何一家。
     */
    public static synchronized void install(ClassLoader cl, Predicate<View> pred) {
        if (pred != null) blocked = pred;
        if (installed) return;
        installed = true;
        int n = 0;
        n += hook("setBackground", Drawable.class, 0) ? 1 : 0;
        n += hook("setBackgroundDrawable", Drawable.class, 0) ? 1 : 0;
        n += hook("setBackgroundColor", int.class, 0) ? 1 : 0;
        n += hook("setBackgroundResource", int.class, 0) ? 1 : 0;
        n += hook("setForeground", Drawable.class, 0) ? 1 : 0;
        n += hook("setAlpha", float.class, 1) ? 1 : 0;
        hooked = n;
        Glass.log("背景写入钩子 挂上 " + n + "/6（宿主写回的底色/透明度直接吞掉）");
    }

    /**
     * @param kind 0 = 背景/前景写入，一律吞；1 = setAlpha，只有把已压成 0 的层往上抬才吞
     */
    private static boolean hook(String name, Class<?> arg, int kind) {
        Method m;
        try {
            m = View.class.getDeclaredMethod(name, arg);
            m.setAccessible(true);
        } catch (Throwable t) {
            return false;
        }
        try {
            Hooks.hook(m).intercept(chain -> {
                try {
                    Predicate<View> p = blocked;
                    if (p != null) {
                        Object self = chain.getThisObject();
                        if (self instanceof View) {
                            boolean swallow = p.test((View) self);
                            if (swallow && kind == 1) {
                                List<Object> args = chain.getArgs();
                                if (args != null && !args.isEmpty()
                                        && args.get(0) instanceof Number) {
                                    swallow = ((Number) args.get(0)).floatValue() > 0.01f;
                                }
                            }
                            if (swallow) {
                                SKIPPED.incrementAndGet();
                                return null;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
                return chain.proceed(chain.getArgs().toArray());
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
