package com.hoverbar.app.apps.qq;

import android.os.SystemClock;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * QQ「页面信号」精确钩子（类名写死，证据来自官方包 9.5.0 的类型表，未混淆）。
 *
 * <p>拆包实证：
 * <ul>
 *   <li>联系人整页：{@code com.tencent.mobileqq.activity.contacts.base.Contacts}</li>
 *   <li>四格主界面：{@code com.tencent.mobileqq.activity.SplashActivity}</li>
 * </ul>
 *
 * <p>为什么要有这个文件：联系人页以前靠 {@code currentTab(bar)}（反射
 * {@code getCurrentTab} / 读选中子格）猜，猜错的后果是铺底延高把整页往上拽 ——
 * 用户看到的就是「联系人滚动时内容盖住顶栏、顶到状态栏、顶栏消失」。
 * 这里给出一个当拍就准的信号：{@code Contacts} 的
 * onCreateView/onViewCreated/onStart/onResume 进入，onPause/onStop/onDestroyView 离开。
 *
 * <p>只发信号，不改宿主一个像素。所有钩子挂不上也只会退化成旧的猜法，不会崩。
 */
public final class QqNativePages {

    /** 联系人整页（9.5.0 实证存在）。 */
    public static final String CONTACTS = "com.tencent.mobileqq.activity.contacts.base.Contacts";
    /** 四格主界面。 */
    public static final String SPLASH = "com.tencent.mobileqq.activity.SplashActivity";

    private static final String[] ENTER = {"onCreateView", "onViewCreated", "onStart", "onResume"};
    private static final String[] LEAVE = {"onPause", "onStop", "onDestroyView", "onDestroy"};
    /** onHiddenChanged(boolean)：hidden=false 进、true 出（Fragment 切 tab 只走这条）。 */
    private static final String HIDDEN = "onHiddenChanged";
    /** 旧版 Fragment 可见性回调：setUserVisibleHint(boolean)，true=可见。 */
    private static final String VISIBLE_HINT = "setUserVisibleHint";

    private static volatile boolean hooked;
    private static volatile boolean contactsOn;
    private static volatile long contactsStamp;
    /** 信号时效：切格时 onPause 没来也不会长时间把别的格当联系人页。 */
    private static final long TTL = 1500L;
    private static volatile String contactsSource = "无";

    private QqNativePages() {
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        int n = 0;
        n += hookLifecycle(cl, CONTACTS, true);
        Glass.log("QQ:原生页面钩子 " + n + " 类挂上（联系人=" + CONTACTS + "）");
    }

    /** 联系人页是否在前台（4 秒时效，防止离开信号丢失后一直当真）。 */
    public static boolean contactsForeground() {
        if (!contactsOn) return false;
        return SystemClock.uptimeMillis() - contactsStamp < TTL;
    }

    /** 联系人页前台信号来源，日志用。 */
    public static String contactsSource() {
        return contactsSource;
    }

    private static int hookLifecycle(ClassLoader cl, String className, boolean contacts) {
        Class<?> cls;
        try {
            cls = Hooks.clsOrNull(className, cl);
        } catch (Throwable t) {
            cls = null;
        }
        if (cls == null) return 0;
        int n = 0;
        for (final Method m : cls.getDeclaredMethods()) {
            final String name = m.getName();
            final boolean enter;
            if (contains(ENTER, name)) {
                enter = true;
            } else if (contains(LEAVE, name)) {
                enter = false;
            } else if (HIDDEN.equals(name) || VISIBLE_HINT.equals(name)) {
                // 带 boolean 参数由入参决定进/出，见下面链里再判。
                enter = false;
            } else {
                continue;
            }
            try {
                Hooks.hook(m).intercept(chain -> {
                    try {
                        boolean going;
                        Object[] args = chain.getArgs().toArray();
                        if (HIDDEN.equals(name) || VISIBLE_HINT.equals(name)) {
                            boolean truthy = args.length == 1 && args[0] instanceof Boolean
                                    && (Boolean) args[0];
                            // onHiddenChanged(true)=隐藏 → 算离开；setUserVisibleHint(true)=可见 → 算进入。
                            going = HIDDEN.equals(name) ? !truthy : truthy;
                        } else {
                            going = enter;
                        }
                        mark(contacts, going, name);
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

    private static void mark(boolean contacts, boolean entering, String source) {
        if (!contacts) return;
        boolean before = contactsOn;
        contactsOn = entering;
        if (entering) contactsStamp = SystemClock.uptimeMillis();
        contactsSource = source;
        if (before != entering) {
            Glass.log("QQ:联系人页信号 " + (entering ? "进入" : "离开") + " source=" + source);
        }
    }

    private static boolean contains(String[] arr, String s) {
        for (String a : arr) {
            if (a.equals(s)) return true;
        }
        return false;
    }
}
