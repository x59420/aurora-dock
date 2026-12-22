package com.hoverbar.app.apps.wechat;

import android.app.Activity;

import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;

import java.lang.reflect.Method;

/**
 * 微信「页面信号」精确钩子（类名写死，证据来自官方包 8.0.81 android3240 的类型表，未混淆）。
 *
 * <p>拆包实证（classes*.dex 类型表）：
 * <ul>
 *   <li>聊天页 Activity：{@code com.tencent.mm.ui.chatting.ChattingUI}</li>
 *   <li>聊天页 Fragment：{@code com.tencent.mm.ui.chatting.ChattingUIFragment}
 *       / 基类 {@code BaseChattingUIFragment} —— 已由 {@link WxChatFragment}
 *       的 perform* / 事务钩子覆盖，这里不重复挂。</li>
 *   <li>小程序：{@code com.tencent.mm.plugin.appbrand.ui.AppBrandUI}（小程序运行时宿主）、
 *       {@code AppBrandLauncherUI}（小程序列表整页）。</li>
 * </ul>
 *
 * <p>为什么要有这个文件：聊天页在 8.0.8x 里两种形态并存（LauncherUI 内的 Fragment
 * 与独立 Activity）。以前只挂了 Fragment，Activity 形态只能靠 200ms 一轮的轮询
 * {@code isBlockedPage} 认出来 —— 那就是用户看到的「点进聊天 Dock 慢一拍」。
 * 小程序页以前一个信号都没有，采样还在跑，玻璃里就拍到小程序的窗口。
 *
 * <p>只发信号，不改宿主一个像素：进入 = onCreate/onStart/onResume，离开 =
 * onPause/onStop/onDestroy，交给 {@link WxDockController} 去收/摆。
 */
public final class WxNativePages {

    /** 聊天页 Activity（8.0.81 实证存在）。 */
    private static final String CHAT_ACTIVITY = "com.tencent.mm.ui.chatting.ChattingUI";
    /** 小程序运行时宿主。 */
    private static final String APP_BRAND_UI = "com.tencent.mm.plugin.appbrand.ui.AppBrandUI";
    /** 小程序列表整页。 */
    private static final String APP_BRAND_LAUNCHER = "com.tencent.mm.plugin.appbrand.ui.AppBrandLauncherUI";

    private static final int KIND_CHAT = 1;
    private static final int KIND_THIRD_PARTY = 2;

    private static volatile boolean hooked;

    private WxNativePages() {
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        int ok = 0;
        ok += hookActivity(cl, CHAT_ACTIVITY, KIND_CHAT) ? 1 : 0;
        ok += hookActivity(cl, APP_BRAND_UI, KIND_THIRD_PARTY) ? 1 : 0;
        ok += hookActivity(cl, APP_BRAND_LAUNCHER, KIND_THIRD_PARTY) ? 1 : 0;
        Glass.log("原生页面:精确钩子 " + ok + "/3 类挂上（聊天=" + CHAT_ACTIVITY
                + " 小程序=" + APP_BRAND_UI + "," + APP_BRAND_LAUNCHER + "）");
    }

    private static boolean hookActivity(ClassLoader cl, String className, int kind) {
        Class<?> cls;
        try {
            cls = Hooks.clsOrNull(className, cl);
        } catch (Throwable t) {
            cls = null;
        }
        if (cls == null || !Activity.class.isAssignableFrom(cls)) return false;
        String[] enter = {"onCreate", "onStart", "onResume"};
        String[] leave = {"onPause", "onStop", "onDestroy"};
        int n = 0;
        for (String name : enter) n += hookOne(cls, name, kind, true) ? 1 : 0;
        for (String name : leave) n += hookOne(cls, name, kind, false) ? 1 : 0;
        return n > 0;
    }

    private static boolean hookOne(final Class<?> cls, final String name, final int kind,
            final boolean entering) {
        boolean any = false;
        for (final Method m : cls.getDeclaredMethods()) {
            if (!m.getName().equals(name)) continue;
            try {
                Hooks.hook(m).intercept(chain -> {
                    try {
                        Object self = chain.getThisObject();
                        if (self instanceof Activity) {
                            Activity act = (Activity) self;
                            String source = "activity:" + name;
                            if (kind == KIND_CHAT) {
                                if (entering) {
                                    WxDockController.onChatFragmentEnter(act, source);
                                } else {
                                    WxDockController.onChatFragmentLeave(act, source);
                                }
                            } else {
                                if (entering) {
                                    WxDockController.onThirdPartyPageEnter(act,
                                            cls.getSimpleName() + ":" + name);
                                } else {
                                    WxDockController.onThirdPartyPageLeave(act,
                                            cls.getSimpleName() + ":" + name);
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    return chain.proceed(chain.getArgs().toArray());
                });
                any = true;
            } catch (Throwable ignored) {
            }
        }
        return any;
    }
}
