package com.hoverbar.app.apps.instagram;

import android.view.View;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * Instagram角标信号钩子（0.2.91）。
 *
 * 宿主改原生角标（数字 / 红点 / 文字）时，永远是去改底栏格子里那几个 View：
 * TextView 换字（setText）、或者显隐（setVisibility）。这里只挂这三个写入点，
 * 命中底栏格子子树就通知控制器当帧刷新一次角标 —— 角标的出现 / 变化（含 99+）/
 * 消失和原生同一帧，不再等 200ms 轮询那一拍。
 *
 * 只读事件：不改任何 View 属性、不改返回值，异常全部吞掉。
 */
public final class InstagramBadgeSignal {

    private static volatile boolean installed = false;

    private InstagramBadgeSignal() {
    }

    public static void install(ClassLoader cl) {
        if (installed) return;
        installed = true;
        int n = 0;
        n += hook(TextView.class, "setText", CharSequence.class);
        n += hook(TextView.class, "setText", int.class);
        n += hook(View.class, "setVisibility", int.class);
        Glass.log("Instagram角标信号钩子 挂上 " + n + "/3");
    }

    private static int hook(Class<?> cls, String name, Class<?> arg) {
        try {
            Method m = Hooks.method(cls, name, arg);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        InstagramDockController.onNativeBadgeChanged((View) self);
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
