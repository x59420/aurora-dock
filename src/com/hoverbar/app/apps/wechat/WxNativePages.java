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
    /** 聊天容器 View（8.0.81 实证；LiquidTab 同名锚点）。 */
    private static final String CHAT_CONTAINER = "com.tencent.mm.ui.tools.TestTimeForChatting";
    /** 微信原生「关聊天」方法：类名 + 方法名，唯一参数是 boolean（needAnim）。 */
    private static final String[][] NATIVE_CLOSE = {
            {"com.tencent.mm.ui.LauncherUI", "closeChatting"},
            {"com.tencent.mm.ui.NewChattingTabUI", "f"},
            {"com.tencent.mm.ui.conversation.BaseConversationUI", "closeChatting"},
    };

    private static final int KIND_CHAT = 1;
    private static final int KIND_THIRD_PARTY = 2;

    private static volatile boolean hooked;
    /** 挂上的锚点数（5 = 聊天 Activity / 两个小程序页 / 聊天容器 / 关聊天方法全挂上）。 */
    private static volatile int hookedCount;

    private WxNativePages() {
    }

    /**
     * 这一层钩子是不是已经全挂上了。
     *
     * <p>2026-12-23 用户定「换完一层删一层，不许钩子与扫描长期并行」：
     * 全挂上之后，控制器那侧的布局探针（每 16ms 扫一次树找聊天节点）和
     * 轮询里「按聊天输入框推聊天页」的老判据就可以真撤掉，只留类名快判兜底；
     * 没全挂上（宿主版本变了、类名失效）时返回 false，旧兜底照常生效。
     */
    public static boolean signalsActive() {
        return hookedCount >= 5;
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        int ok = 0;
        ok += hookActivity(cl, CHAT_ACTIVITY, KIND_CHAT) ? 1 : 0;
        ok += hookActivity(cl, APP_BRAND_UI, KIND_THIRD_PARTY) ? 1 : 0;
        ok += hookActivity(cl, APP_BRAND_LAUNCHER, KIND_THIRD_PARTY) ? 1 : 0;
        ok += hookChatContainer(cl) ? 1 : 0;
        ok += hookNativeClose(cl);
        hookedCount = ok;
        Glass.log("原生页面:精确钩子 " + ok + "/5 类挂上（聊天=" + CHAT_ACTIVITY
                + " 容器=" + CHAT_CONTAINER + " 小程序=" + APP_BRAND_UI + "," + APP_BRAND_LAUNCHER + "）");
    }

    /**
     * 聊天容器 View：{@code com.tencent.mm.ui.tools.TestTimeForChatting}（8.0.81 实证存在）。
     * 它自己不重写 setVisibility，所以钩在 View 上按「类名完全相等」过滤 ——
     * 容器被 GONE/INVISIBLE 就是聊天页真收起来了，比等 8 档延迟扫描确认快一整段。
     * 做法照 LiquidTab 的 WeChatChatTransitionHooks（同一类名、同一过滤方式）。
     */
    private static boolean hookChatContainer(ClassLoader cl) {
        final Class<?> container;
        try {
            container = Hooks.clsOrNull(CHAT_CONTAINER, cl);
        } catch (Throwable t) {
            return false;
        }
        if (container == null) return false;
        try {
            Method m = android.view.View.class.getDeclaredMethod("setVisibility", int.class);
            m.setAccessible(true);
            Hooks.hook(m).intercept(chain -> {
                try {
                    Object self = chain.getThisObject();
                    Object[] args = chain.getArgs().toArray();
                    if (self != null && self.getClass() == container && args.length == 1
                            && args[0] instanceof Integer) {
                        int vis = (Integer) args[0];
                        if (vis == android.view.View.GONE || vis == android.view.View.INVISIBLE) {
                            Activity act = activityOfView((android.view.View) self);
                            if (act != null) {
                                WxDockController.onChatFragmentLeave(act,
                                        "container:setVisibility=" + vis);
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

    /**
     * 微信自己的「关聊天」方法（LiquidTab 逐方法核过，8.0.81 类名仍在）：
     * {@code LauncherUI.closeChatting(boolean)}、{@code NewChattingTabUI.f(boolean)}、
     * {@code BaseConversationUI.closeChatting(boolean)}。
     * 这是退出聊天最靠前的原生信号——方法一进就发退场，不用等容器隐藏/8 档扫描。
     */
    private static int hookNativeClose(ClassLoader cl) {
        int hooked = 0;
        for (String[] pair : NATIVE_CLOSE) {
            try {
                Class<?> cls = Hooks.clsOrNull(pair[0], cl);
                if (cls == null) continue;
                for (final Method m : cls.getDeclaredMethods()) {
                    if (!m.getName().equals(pair[1])) continue;
                    if (!java.util.Arrays.equals(m.getParameterTypes(),
                            new Class<?>[]{boolean.class})) continue;
                    Hooks.hook(m).intercept(chain -> {
                        try {
                            Object self = chain.getThisObject();
                            Activity act = self instanceof Activity ? (Activity) self : null;
                            if (act == null) act = activityFromFields(self);
                            if (act != null) {
                                WxDockController.onChatFragmentLeave(act,
                                        "native:" + m.getName());
                            }
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed(chain.getArgs().toArray());
                    });
                    hooked++;
                }
            } catch (Throwable ignored) {
            }
        }
        return hooked;
    }

    private static Activity activityOfView(android.view.View view) {
        try {
            android.content.Context c = view.getContext();
            while (c instanceof android.content.ContextWrapper && !(c instanceof Activity)) {
                c = ((android.content.ContextWrapper) c).getBaseContext();
            }
            if (c instanceof Activity) return (Activity) c;
            Object tag = view.getTag();
            return tag instanceof Activity ? (Activity) tag : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 关闭方法挂在非 Activity 对象上时（NewChattingTabUI），从字段里捞宿主 Activity。 */
    private static Activity activityFromFields(Object owner) {
        if (owner == null) return null;
        try {
            for (java.lang.reflect.Field f : owner.getClass().getDeclaredFields()) {
                if (!Activity.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(owner);
                    if (v instanceof Activity) return (Activity) v;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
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
