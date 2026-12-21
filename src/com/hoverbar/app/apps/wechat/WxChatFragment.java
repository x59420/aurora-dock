package com.hoverbar.app.apps.wechat;

import com.hoverbar.app.Hooks;
import android.app.Activity;

import java.lang.reflect.Method;

import com.hoverbar.app.Glass;

/**
 * 微信 8.0.5x 的聊天页不是 Activity，而是 LauncherUI 里的 Fragment。
 * 只 hook Activity 生命周期永远看不到“进入聊天”，Dock 就收不起来。
 * 这里直接 hook Fragment 生命周期，按 Fragment 类名判断聊天页：
 * 原生底栏在点击处理那一帧就让位（事务提交、转场还没画），只等 onStart
 * 必然慢一拍 —— 用户 2026-12-17 反馈「比以前快一点，但还没做到像原生」。
 * 所以信号提前到最早处：事务 add/replace/show/attach 构建那一刻
 * （还在点击处理里、转场第一帧之前）就收。事务与生命周期都不能只挂
 * 抽象基类：具体事务类（BackStackRecord）重写 add/replace/show、聊天
 * Fragment 子类重写 onAttach/onCreateView 且未必先调 super，挂基类会被
 * 虚分发绕过——日志里聊天进入行缺席、只剩布局探针兜底就是这一段。
 * 现同时挂具体事务类与 Fragment.perform* 分发点（框架必经、与子类
 * 是否调 super 无关），onAttach/onStart 等只作兜底。重复信号由控制器去重。
 * 事务构建了却没提交的误收，靠布局监听的返回检查摆回，不会长期藏着。
 * performPause/performDestroyView 与事务 hide/remove/detach 触发返回检查。
 */
public final class WxChatFragment {

    private static volatile boolean hooked;

    private WxChatFragment() {
    }

    public static void hook(ClassLoader cl) {
        if (hooked) return;
        hooked = true;
        hookOne(cl, "androidx.fragment.app.Fragment");
        hookOne(cl, "android.app.Fragment");
        hookTransaction(cl, "androidx.fragment.app.FragmentTransaction");
        hookTransaction(cl, "androidx.fragment.app.BackStackRecord");
        hookTransaction(cl, "android.app.FragmentTransaction");
        hookTransaction(cl, "android.app.BackStackRecord");
        Glass.log("聊天Fragment:已挂上");
    }

    private static void hookOne(ClassLoader cl, String className) {
        try {
            Class<?> cls = Hooks.clsOrNull(className, cl);
            if (cls == null) return;
            // perform* 是 FragmentManager 的分发点，子类重写 onAttach/
            // onCreateView 且不调 super 时基类钩子会被绕过，perform* 不会。
            String[] enter = {"performAttach", "performCreateView", "performViewCreated",
                    "performStart", "performResume",
                    "onAttach", "onCreateView", "onViewCreated", "onStart", "onResume"};
            for (final String method : enter) {
                try {
                    for (java.lang.reflect.Method hb$213 : cls.getDeclaredMethods()) { if (!hb$213.getName().equals(method)) continue; Hooks.hook(hb$213).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        Object[] res = new Object[1];
                        boolean[] skip = new boolean[1];
                        Before: {
                            
                            try {
                                if (!isChat(chain.getThisObject()) && !isAddFriend(chain.getThisObject())) {
                                    if (method.equals("performAttach")
                                            || method.equals("performStart")) {
                                        Activity host = activityOf(chain.getThisObject());
                                        if (host != null) {
                                            com.hoverbar.app.apps.wechat.WxDockController
                                                    .onFrameworkSignal(host, "fragment", false);
                                        }
                                    }
                                    break Before;
                                }
                                Activity act = activityOf(chain.getThisObject());
                                if (act == null && args != null) {
                                    for (Object a : args) {
                                        if (a instanceof Activity) { act = (Activity) a; break; }
                                    }
                                }
                                com.hoverbar.app.apps.wechat.WxDockController
                                        .onChatFragmentEnter(act, method + ":"
                                                + chain.getThisObject().getClass().getSimpleName());
                            } catch (Throwable ignored) {
                            }
                            
                        }
                        if (!skip[0]) res[0] = chain.proceed(args);
                        return res[0];
                    }); };
                } catch (Throwable ignored) {
                }
            }
            String[] leave = {"performPause", "performDestroyView",
                    "onPause", "onDestroyView"};
            for (final String method : leave) {
                try {
                    for (java.lang.reflect.Method hb$214 : cls.getDeclaredMethods()) { if (!hb$214.getName().equals(method)) continue; Hooks.hook(hb$214).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        Object[] res = new Object[1];
                        boolean[] skip = new boolean[1];
                        Before: {
                            
                            try {
                                if (!isChat(chain.getThisObject())
                                        && !isAddFriend(chain.getThisObject())) break Before;
                                Activity act = activityOf(chain.getThisObject());
                                com.hoverbar.app.apps.wechat.WxDockController
                                        .onChatFragmentLeave(act, method + ":"
                                                + chain.getThisObject().getClass().getSimpleName());
                            } catch (Throwable ignored) {
                            }
                            
                        }
                        if (!skip[0]) res[0] = chain.proceed(args);
                        return res[0];
                    }); };
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Glass.warn("聊天Fragment:挂 " + className + " 失败: " + t);
        }
    }

    /**
     * 事务构建即收：add/replace/show/attach 的参数里出现聊天 Fragment，
     * 说明点击处理正在把聊天页推上来 —— 这一刻还在转场第一帧之前，
     * 与原生底栏让位同帧。commit 是异步的，等它执行/onStart 就晚了。
     */
    private static void hookTransaction(ClassLoader cl, String className) {
        try {
            Class<?> cls = Hooks.clsOrNull(className, cl);
            if (cls == null) return;
            String[] enter = {"add", "replace", "show", "attach"};
            for (final String method : enter) {
                try {
                    for (java.lang.reflect.Method hb$215 : cls.getDeclaredMethods()) { if (!hb$215.getName().equals(method)) continue; Hooks.hook(hb$215).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        Object[] res = new Object[1];
                        boolean[] skip = new boolean[1];
                        Before: {
                            
                            try {
                                if (args == null) break Before;
                                for (Object a : args) {
                                    if (a == null || (!isChat(a) && !isAddFriend(a))) continue;
                                    com.hoverbar.app.apps.wechat.WxDockController
                                            .onChatFragmentEnter(activityOf(a),
                                                    "transaction-" + method + ":"
                                                            + a.getClass().getSimpleName());
                                    break Before;
                                }
                            } catch (Throwable ignored) {
                            }
                            
                        }
                        if (!skip[0]) res[0] = chain.proceed(args);
                        return res[0];
                    }); };
                } catch (Throwable ignored) {
                }
            }
            String[] leave = {"hide", "remove", "detach"};
            for (final String method : leave) {
                try {
                    for (java.lang.reflect.Method hb$216 : cls.getDeclaredMethods()) { if (!hb$216.getName().equals(method)) continue; Hooks.hook(hb$216).intercept(chain -> {
                        Object[] args = chain.getArgs().toArray();
                        Object[] res = new Object[1];
                        boolean[] skip = new boolean[1];
                        Before: {
                            
                            try {
                                if (args == null) break Before;
                                for (Object a : args) {
                                    if (a == null || (!isChat(a) && !isAddFriend(a))) continue;
                                    com.hoverbar.app.apps.wechat.WxDockController
                                            .onChatFragmentLeave(activityOf(a),
                                                    "transaction-" + method + ":"
                                                            + a.getClass().getSimpleName());
                                    break Before;
                                }
                            } catch (Throwable ignored) {
                            }
                            
                        }
                        if (!skip[0]) res[0] = chain.proceed(args);
                        return res[0];
                    }); };
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Glass.warn("聊天Fragment:挂事务 " + className + " 失败: " + t);
        }
    }

    /**
     * 添加朋友页 Fragment（LauncherUI 内整页替换时没有 Activity 生命周期，
     * 只能靠 Fragment 类名当帧收 Dock；独立 Activity 形态走
     * WxDockController.isBlockedPage 的同名类名判据）。
     * 进/退复用聊天通道：进入 suppress 收起，退场走返回确认摆回
     * （tryShowAfterChat 会再查添加朋友页判据，不会提前摆）。
     */
    private static boolean isAddFriend(Object fragment) {
        if (fragment == null) return false;
        String name = fragment.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        return name.contains("addfriend") || name.contains("addcontact")
                || name.contains("findmorefriends")
                || name.contains("addmorefriends");
    }

    private static boolean isChat(Object fragment) {
        if (fragment == null) return false;
        String name = fragment.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        return name.contains("chatting") || name.contains("chatroom")
                || name.contains("chatfooter") || name.contains("bizchat");
    }

    private static Activity activityOf(Object fragment) {
        try {
            Method m = fragment.getClass().getMethod("getActivity");
            Object value = m.invoke(fragment);
            return value instanceof Activity ? (Activity) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
