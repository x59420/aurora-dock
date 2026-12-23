package com.hoverbar.app.apps.wechat;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * 微信角标信号钩子（0.2.91 挂上 3 个写入点，0.2.95 补齐到 10 个）。
 *
 * 宿主改原生角标（数字 / 红点 / 文字 / 图片）时，改的都是底栏格子里那几个 View：
 * TextView 换字（setText 三个重载）、显隐（setVisibility）、图片角标
 * （ImageView setImageDrawable / setImageResource）、以及角标 View 本身被
 * addView / removeView / removeViewAt 动态挂上或摘下来。这 10 个写入点全挂上，
 * 命中底栏格子子树（或传入的 View 落在这棵子树里）就通知控制器当帧刷新一次
 * 角标 —— 出现 / 变化（含 99+）/ 消失和原生同一帧，不等 200ms 轮询那一拍。
 *
 * 0.2.97：除上面 10 个通用写入点外，再从官方包（8.0.81 android3240）里
 * 反汇编核对出底栏类 com.tencent.mm.ui.LauncherUIBottomTabView 的 6 个角标
 * 写入方法，逐个挂上宿主级精确钩子（格对应关系见每个调用的注释）：
 *   k(I) 数字·微信格   j(I) 数字·通讯录格   i(I) 数字·发现格   l(I) 数字·我格
 *   f(Z) 红点·通讯录格  h(Z) 红点·我格
 * 方法名是官方包里的原样（该包未把底栏类混淆成短名之外的其它形态），
 * 类名找不到就只退回上面 10 个通用写入点，不硬猜。
 *
 * 只读事件：不改任何 View 属性、不改返回值，异常全部吞掉。
 */
public final class WxBadgeSignal {

    private static volatile boolean installed = false;

    private WxBadgeSignal() {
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
        int host = 0;
        Class<?> tv = Hooks.clsOrNull("com.tencent.mm.ui.LauncherUIBottomTabView", cl);
        if (tv != null) {
            host += hookHost(tv, "k", int.class, "格0·微信 数字");
            host += hookHost(tv, "j", int.class, "格1·通讯录 数字");
            host += hookHost(tv, "i", int.class, "格2·发现 数字");
            host += hookHost(tv, "l", int.class, "格3·我 数字");
            host += hookHost(tv, "f", boolean.class, "格1·通讯录 红点");
            host += hookHost(tv, "h", boolean.class, "格3·我 红点");
        }
        Glass.log("微信角标信号钩子 挂上 " + n + "/10 宿主精确钩子 " + host + "/6");
    }

    /** 宿主底栏类上的角标写入方法：返回后当帧通知控制器刷新，不等轮询。 */
    private static int hookHost(Class<?> cls, String name, Class<?> arg, String tab) {
        try {
            Method m = Hooks.method(cls, name, arg);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    WxDockController.onNativeBadgePulse("LauncherUIBottomTabView." + name + "(" + tab + ")");
                } catch (Throwable ignored) {
                }
                return r;
            });
            return 1;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int hook(Class<?> cls, String name, Class<?>... args) {
        try {
            Method m = Hooks.method(cls, name, args);
            Hooks.hook(m).intercept(chain -> {
                Object r = chain.proceed(chain.getArgs().toArray());
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        WxDockController.onNativeBadgeChanged((View) self);
                    }
                    Object[] a = chain.getArgs().toArray();
                    if (a.length > 0 && a[0] instanceof View) {
                        WxDockController.onNativeBadgeChanged((View) a[0]);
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
