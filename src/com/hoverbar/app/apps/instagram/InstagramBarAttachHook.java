package com.hoverbar.app.apps.instagram;

import android.view.View;

import java.lang.reflect.Method;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

/**
 * 底栏挂载钩子（本家一份）。2026-12-25 干净重写：平台层共用文件已删，钩子与判据回各自 apps/<app>/。
 *
 * <p>钩 {@link View#onAttachedToWindow()} / {@link View#onDetachedFromWindow()}：宿主把底栏挂到窗口的
 * 那一刻直接拿到实例，不遍历视图树。只服务本家。
 */
public final class InstagramBarAttachHook {

    /** 各家的底栏判据（类名#资源 id 由各家自己比）。 */
    public interface Sink {
        void onAttached(View v);

        void onDetached(View v);
    }

    private static volatile Sink sink;
    private static volatile boolean installed;
    private static volatile int hooked;

    private InstagramBarAttachHook() {
    }

    /** 挂上钩子（一个进程一次）。返回钩子挂上了几条。 */
    public static synchronized boolean install(ClassLoader cl, Sink s) {
        if (s != null) sink = s;
        if (installed) return hooked > 0;
        installed = true;
        int n = 0;
        n += hook("onAttachedToWindow");
        n += hook("onDetachedFromWindow");
        hooked = n;
        Glass.log("底栏挂载钩子 挂上 " + n + "/2（宿主把底栏挂上窗口那一刻直接拿实例）");
        return hooked > 0;
    }

    /** 钩子真的挂上了。没挂上的家仍按自己的路走。 */
    public static boolean installed() {
        return installed && hooked > 0;
    }

    private static int hook(final String name) {
        try {
            Method m = View.class.getDeclaredMethod(name);
            m.setAccessible(true);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Sink s = sink;
                    if (s != null) {
                        Object self = chain.getThisObject();
                        if (self instanceof View) {
                            if ("onAttachedToWindow".equals(name)) s.onAttached((View) self);
                            else s.onDetached((View) self);
                        }
                    }
                } catch (Throwable ignored) {
                }
                return r;
            });
            return 1;
        } catch (Throwable t) {
            return 0;
        }
    }
}
