package com.hoverbar.app.apps.instagram;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * Instagram角标信号钩子（0.2.91 挂上 3 个写入点，0.2.95 补齐到 10 个）。
 *
 * 宿主改原生角标（数字 / 红点 / 文字 / 图片）时，改的都是底栏格子里那几个 View：
 * TextView 换字（setText 三个重载）、显隐（setVisibility）、图片角标
 * （ImageView setImageDrawable / setImageResource）、以及角标 View 本身被
 * addView / removeView / removeViewAt 动态挂上或摘下来。这 10 个写入点全挂上，
 * 命中底栏格子子树（或传入的 View 落在这棵子树里）就通知控制器当帧刷新一次
 * 角标 —— 出现 / 变化（含 99+）/ 消失和原生同一帧，不等 200ms 轮询那一拍。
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
        n += hook(TextView.class, "setText", CharSequence.class, TextView.BufferType.class);
        n += hook(View.class, "setVisibility", int.class);
        n += hook(ImageView.class, "setImageDrawable", Drawable.class);
        n += hook(ImageView.class, "setImageResource", int.class);
        n += hook(ViewGroup.class, "addView", View.class);
        n += hook(ViewGroup.class, "addView", View.class, int.class, ViewGroup.LayoutParams.class);
        n += hook(ViewGroup.class, "removeView", View.class);
        n += hook(ViewGroup.class, "removeViewAt", int.class);
        Glass.log("Instagram角标信号钩子 挂上 " + n + "/10");
    }

    private static int hook(Class<?> cls, String name, Class<?>... args) {
        try {
            Method m = Hooks.method(cls, name, args);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        InstagramDockController.onNativeBadgeChanged((View) self);
                    }
                    Object[] a = chain.getArgs().toArray();
                    if (a.length > 0 && a[0] instanceof View) {
                        InstagramDockController.onNativeBadgeChanged((View) a[0]);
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
