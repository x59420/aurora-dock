package com.hoverbar.app.apps.wechat;
import com.hoverbar.app.Hooks;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
// 平台层拆分回归分类（2026-12-17）：微信入口逻辑回归本家分类，平台 WxEntry 只剩按包名分发。

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hosts;
import com.hoverbar.app.IsoDock;
import com.hoverbar.app.LogBus;
import com.hoverbar.app.LogStore;


/** 微信专属入口：弹层收 Dock 等微信钩子全在这里，WxEntry 按包名分发进来。 */
public final class WechatEntry {

    private static volatile boolean LIFECYCLE_REGISTERED = false;
    private static volatile String PROCESS_NAME;
    private static volatile boolean MAIN_PROCESS = true;
    private static volatile Context APP_CONTEXT;

    private WechatEntry() {}

    public static void install(PackageReadyParam lp) {
        Glass.log("HoverBar " + Glass.ver() + " 装载进微信（只替换底部导航栏）");

        // api-82 的桩里没有 modulePath，LSPosed 运行时才有 —— 反射读，读不到就算了
        // （IsoDock 自己还有三条兜底能翻出模块 APK 路径）。
        try {
            java.lang.reflect.Field field = lp.getClass().getField("modulePath");
            Object value = field.get(lp);
            if (value instanceof String && ((String) value).toLowerCase().endsWith(".apk")) {
                IsoDock.setModulePath((String) value);
            }
        } catch (Throwable ignored) {
        }

        // 钩子只挂主进程：appbrand/xweb/push 等子进程没有底栏，
        // 却要为每一次 View setter/addView 付钩子开销（0.2.37 起全进程挂，
        // 微信进聊天后主进程两次重启、无异常栈，先把子进程摘干净）。
        // 2026-12-18 公众号文章闪退：日志停在 xweb 子进程起来之后、无崩溃栈，
        // 子进程里还在跑的 Activity 生命周期/弹窗/页面启动/底栏创建/聊天
        // Fragment 钩子是嫌疑面 —— 子进程摘到只剩设置同步 + 崩溃捕获，
        // toast 也不再弹；崩溃捕获反过来扩到全部子进程，下次闪退能拿到栈。
        boolean mainProcess = Hooks.processName() == null
                || Hosts.WX.equals(Hooks.processName());
        PROCESS_NAME = Hooks.processName();
        MAIN_PROCESS = mainProcess;
        installCrashLogger(Hooks.processName());
        if (!mainProcess) {
            hookApplication(false);
            LogBus.writeAlways("微信:子进程只留设置同步+崩溃捕获 process="
                    + Hooks.processName());
            return;
        }
        // 布局守卫分发点钩子先挂：后面任何一次让位登记都靠它拦宿主写回。
        com.hoverbar.app.apps.wechat.WxLayoutGuard.installHooks();
        hookActivityCreate();
        hookContentSignals();
        hookBarAddRemove();
        hookActivityResume();
        hookActivityPause();
        hookActivityDestroy();
        hookWindowFocus();
        hookStarts();
        hookClickSignals();
        hookBackSignals(lp.getClassLoader());
        hookVisibilitySignals();
        hookPopups();
        hookApplication(true);
        registerToCurrentApplication();
        hookTabBarCreated(lp.getClassLoader());
        com.hoverbar.app.apps.wechat.WxChatFragment.hook(lp.getClassLoader());
        hookNonHostPages(lp.getClassLoader());

        // 装没装上，一眼就能看出来：进微信弹一条，省得再来回猜。
        Glass.toast(Glass.ver() + " 已加载");
    }

    private static volatile Thread.UncaughtExceptionHandler CRASH_HANDLER;

    /**
     * 崩溃栈捕获：日志里只有进程重启、没有异常栈时没法判读。
     * 主进程和全部子进程（xweb/appbrand/push 等）都装，栈里带进程名。
     *
     * 2026-12-19 0.2.42 仍无栈：装载时（handleLoadPackage）装的 handler
     * 会被微信 Application.onCreate 里后装的自家 handler 覆盖，崩了根本
     * 轮不到我们。所以 Application.onCreate 之后再装一次：当前默认
     * handler 不是我们的就把它包起来（记录后原样交还，绝不吞崩溃）。
     * 送达改同步有序广播等回执（每段最多等 400ms、最多 6 段）：
     * 普通广播在进程被杀时可能还没送到接收端就丢了。
     */
    private static void installCrashLogger(final String processName) {
        try {
            final Thread.UncaughtExceptionHandler prev =
                    Thread.getDefaultUncaughtExceptionHandler();
            if (prev != null && prev == CRASH_HANDLER) return;
            Thread.UncaughtExceptionHandler handler =
                    new Thread.UncaughtExceptionHandler() {
                        @Override
                        public void uncaughtException(Thread t, Throwable e) {
                            try {
                                java.io.StringWriter sw = new java.io.StringWriter();
                                e.printStackTrace(new java.io.PrintWriter(sw));
                                String stack = "微信进程崩溃 process="
                                        + processName + " thread="
                                        + (t == null ? "?" : t.getName()) + "\n" + sw;
                                int chunks = 0;
                                for (int i = 0; i < stack.length() && chunks < 6;
                                        i += 450, chunks++) {
                                    sendLogSync(stack.substring(i,
                                            Math.min(stack.length(), i + 450)));
                                }
                            } catch (Throwable ignored) {
                            }
                            if (prev != null) prev.uncaughtException(t, e);
                        }
                    };
            CRASH_HANDLER = handler;
            Thread.setDefaultUncaughtExceptionHandler(handler);
        } catch (Throwable ignored) {
        }
    }

    /** 同步送一条日志到模块进程：有序广播 + 等回执，进程马上要死也送得到。 */
    private static void sendLogSync(String line) {
        Context ctx = APP_CONTEXT;
        if (ctx == null) {
            LogBus.writeAlways(line);
            return;
        }
        try {
            final java.util.concurrent.CountDownLatch latch =
                    new java.util.concurrent.CountDownLatch(1);
            android.content.Intent intent =
                    new android.content.Intent("com.hoverbar.app.LOG");
            intent.setClassName(Glass.PKG, Glass.PKG + ".LogReceiver");
            intent.addFlags(android.content.Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            intent.putExtra("lines", "I " + line);
            ctx.sendOrderedBroadcast(intent, null,
                    new android.content.BroadcastReceiver() {
                        @Override
                        public void onReceive(Context c, android.content.Intent i) {
                            latch.countDown();
                        }
                    }, null, 0, null, null);
            latch.await(400L, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
            try { LogBus.writeAlways(line); } catch (Throwable ignored2) { }
        }
    }

    /**
     * 页面一创建就把系统生命周期回调挂上。
     *
     * 这是整套「页面切换」判断的地基：registerActivityLifecycleCallbacks 由系统直接回调，
     * 跟微信有没有在自己的 onResume 里调 super 完全无关。之前只靠 hook Activity.onResume，
     * 微信每个页面都重写且不一定调 super，结果就是「进了聊天页 Dock 还挂着」。
     */
    private static void hookActivityCreate() {
        try {
            for (java.lang.reflect.Method hb$181 : Activity.class.getDeclaredMethods()) { if (!hb$181.getName().equals("onCreate")) continue; Hooks.hook(hb$181).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof Activity)) break After;
                        Activity act = (Activity) chain.getThisObject();
                        // 公众号文章页诊断：点文章闪退时日志停在进页之前，
                        // 分不清崩在进文章页还是渲染中。文章/WebView 页一启动
                        // 就即时发一条（writeAlways 不走缓冲，紧接着崩也留得下；
                        // 接收端仍按「记录日志」开关决定落不落盘）。
                        String pageName = act.getClass().getName();
                        if (pageName.contains("BrandService")
                                || pageName.contains("ReaderAppUI")
                                || pageName.toLowerCase().contains("webview")) {
                            LogBus.writeAlways("微信:文章/WebView页启动 " + pageName);
                        }
                        registerLifecycle(act.getApplication());
                        com.hoverbar.app.apps.wechat.WxDockController.onAnyCreate(act);
                    } catch (Throwable t) {
                        Glass.warnOnce("create", "onCreate 处理失败: " + t);
                    }
                    
                }
                return res[0];
            }); };
            Glass.log("已挂上 Activity.onCreate（在这里补挂系统生命周期回调）");
        } catch (Throwable t) {
            Glass.warn("挂 Activity.onCreate 失败: " + t);
        }
    }

    /** 窗口焦点变化：首页被别的页面盖住时焦点会丢，Dock 立刻收起来。 */
    private static void hookWindowFocus() {
        try {
            for (java.lang.reflect.Method hb$182 : Activity.class.getDeclaredMethods()) { if (!hb$182.getName().equals("onWindowFocusChanged")) continue; Hooks.hook(hb$182).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof Activity)) break After;
                        if (args == null || args.length < 1) break After;
                        Object value = args[0];
                        if (!(value instanceof Boolean)) break After;
                        com.hoverbar.app.apps.wechat.WxDockController.onFocusChanged((Activity) chain.getThisObject(),
                                (Boolean) value);
                    } catch (Throwable t) {
                        Glass.warnOnce("focus", "onWindowFocusChanged 处理失败: " + t);
                    }
                    
                }
                return res[0];
            }); };
        } catch (Throwable t) {
            Glass.warn("挂 onWindowFocusChanged 失败: " + t);
        }
    }

    /** 每次有页面回到前台都问一次：是不是微信首页。 */
    private static void hookActivityResume() {
        try {
            for (java.lang.reflect.Method hb$183 : Activity.class.getDeclaredMethods()) { if (!hb$183.getName().equals("onResume")) continue; Hooks.hook(hb$183).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        Object self = chain.getThisObject();
                        if (!(self instanceof Activity)) break After;
                        final Activity act = (Activity) self;
                        Glass.setVerbose(DockPrefs.logEnabled(act));
                        LogStore.append(act, "微信 打开");
                        com.hoverbar.app.apps.wechat.WxDockController.onAnyResume(act);
                        View decor = act.getWindow() == null
                                ? null : act.getWindow().getDecorView();
                        if (decor != null) {
                            decor.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                }
                            }, 600L);
                        }
                    } catch (Throwable t) {
                        Glass.warnOnce("resume", "onResume 处理失败: " + t);
                    }
                    
                }
                return res[0];
            }); };
        } catch (Throwable t) {
            Glass.warn("挂 Activity.onResume 失败: " + t);
        }
    }

    /**
     * 页面一走开就立刻收 Dock。
     *
     * 这一条不依赖任何回调时序：聊天页 / 添加朋友页是另一个 Activity，它们要显示出来，
     * 首页一定先走 pause（或 stop）。哪怕系统生命周期回调没挂上、哪怕 TOP 没记上，
     * 这一钩子也一定跑得到，Dock 一定收得掉。
     */
    private static void hookActivityPause() {
        XposedInterface.Hooker hook = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            Before: {
                
                try {
                    Object self = chain.getThisObject();
                    if (!(self instanceof Activity)) break Before;
                    com.hoverbar.app.apps.wechat.WxDockController.onAnyPause((Activity) self);
                } catch (Throwable t) {
                    Glass.warnOnce("pause", "onPause 处理失败: " + t);
                }
                
            }
            if (!skip[0]) res[0] = chain.proceed(args);
            return res[0];
        };
        XposedInterface.Hooker stopHook = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            Before: {
                
                try {
                    Object self = chain.getThisObject();
                    if (!(self instanceof Activity)) break Before;
                    com.hoverbar.app.apps.wechat.WxDockController.onAnyStop((Activity) self);
                } catch (Throwable t) {
                    Glass.warnOnce("stop", "onStop 处理失败: " + t);
                }
                
            }
            if (!skip[0]) res[0] = chain.proceed(args);
            return res[0];
        };
        try {
            for (java.lang.reflect.Method hb$184 : Activity.class.getDeclaredMethods()) { if (!hb$184.getName().equals("onPause")) continue; Hooks.hook(hb$184).intercept(hook); };
            for (java.lang.reflect.Method hb$185 : Activity.class.getDeclaredMethods()) { if (!hb$185.getName().equals("onStop")) continue; Hooks.hook(hb$185).intercept(stopHook); };
        } catch (Throwable t) {
            Glass.warn("挂 Activity.onPause / onStop 失败: " + t);
        }
    }

    private static void hookActivityDestroy() {        try {
            for (java.lang.reflect.Method hb$186 : Activity.class.getDeclaredMethods()) { if (!hb$186.getName().equals("onDestroy")) continue; Hooks.hook(hb$186).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        Object self = chain.getThisObject();
                        if (!(self instanceof Activity)) break After;
                        com.hoverbar.app.apps.wechat.WxDockController.release((Activity) self);
                    } catch (Throwable t) {
                        Glass.warnOnce("destroy", "onDestroy 处理失败: " + t);
                    }
                    
                }
                return res[0];
            }); };
        } catch (Throwable t) {
            Glass.warn("挂 Activity.onDestroy 失败: " + t);
        }
    }

    /**
     * 「＋ → 添加朋友」这类：点下去的那一刻就把首页的 Dock 收掉。
     *
     * 添加朋友页要等它自己的 onCreate / onStart 才有人通知我们，中间这段时间
     * 正是转场 —— 用户看到 Dock 在页面上闪一下才消失。这里在 startActivity
     * 发车时先收，并且 500ms 内不许再显示（Intent 没起来轮询会自己放回来）。
     */
    private static void hookStarts() {
        XposedInterface.Hooker hook = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            Before: {
                
                try {
                    Object self = chain.getThisObject();
                    Activity act = self instanceof Activity ? (Activity) self
                            : self instanceof Context ? activityOfContext((Context) self)
                            : null;
                    if (act != null) {
                        com.hoverbar.app.apps.wechat.WxDockController.onLeaving(act);
                    }
                } catch (Throwable ignored) {
                }
                
            }
            if (!skip[0]) res[0] = chain.proceed(args);
            return res[0];
        };
        // 逐个挂、单个失败不拖垮其余：微信可能走带 Bundle 的重载、
        // startActivityFromChild/Fragment，或拿包装 Context 发车，
        // 只挂三个基础重载会漏掉发车那一帧（进聊天隐藏慢一拍的一段）。
        try {
            Hooks.hook(Hooks.method(Activity.class, "startActivity", android.content.Intent.class)).intercept(hook);
        } catch (Throwable ignored) {
        }
        try {
            Hooks.hook(Hooks.method(Activity.class, "startActivity", android.content.Intent.class, android.os.Bundle.class)).intercept(hook);
        } catch (Throwable ignored) {
        }
        try {
            Hooks.hook(Hooks.method(Activity.class, "startActivityForResult", android.content.Intent.class, int.class)).intercept(hook);
        } catch (Throwable ignored) {
        }
        try {
            Hooks.hook(Hooks.method(Activity.class, "startActivityForResult", android.content.Intent.class, int.class, android.os.Bundle.class)).intercept(hook);
        } catch (Throwable ignored) {
        }
        try {
            for (java.lang.reflect.Method hb$187 : Activity.class.getDeclaredMethods()) { if (!hb$187.getName().equals("startActivityFromChild")) continue; Hooks.hook(hb$187).intercept(hook); };
        } catch (Throwable ignored) {
        }
        try {
            for (java.lang.reflect.Method hb$188 : Activity.class.getDeclaredMethods()) { if (!hb$188.getName().equals("startActivityFromFragment")) continue; Hooks.hook(hb$188).intercept(hook); };
        } catch (Throwable ignored) {
        }
        try {
            Hooks.hook(Hooks.method(ContextWrapper.class, "startActivity", android.content.Intent.class)).intercept(hook);
        } catch (Throwable ignored) {
        }
        try {
            Hooks.hook(Hooks.method(ContextWrapper.class, "startActivity", android.content.Intent.class, android.os.Bundle.class)).intercept(hook);
        } catch (Throwable ignored) {
        }
        Glass.log("底栏:已挂上 startActivity 提前收起（含重载/包装 Context）");
    }

    /**
     * 点击分发同帧显隐：performClick/performItemClick 的 before 钩子在
     * 宿主监听器跑之前、转场第一帧之前触发，控制器据此同帧收/摆回
     * （判据与排除都在控制器 onHostClick）。点击是低频事件，热路径
     * 只做类名检查。聊天是独立 ChattingUI Activity（不在 LauncherUI
     * 里），旧过滤只放 LauncherUI，聊天页点返回箭头信号 0 次触发
     * （2026-12-19 审计）——isBlockedPage 的页面一并放行，控制器
     * 只认它的左上角返回箭头、resolveHost 摆回首页 Dock。文章/
     * WebView 页不在 isBlockedPage 里，不碰。
     */
    private static void hookClickSignals() {
        try {
            for (java.lang.reflect.Method hb$189 : View.class.getDeclaredMethods()) { if (!hb$189.getName().equals("performClick")) continue; Hooks.hook(hb$189).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof View)) break Before;
                        View view = (View) chain.getThisObject();
                        Activity act = activityOf(view);
                        if (act == null
                                || (!act.getClass().getName().endsWith("LauncherUI")
                                && !com.hoverbar.app.apps.wechat.WxDockController
                                        .isBlockedPage(act))) break Before;
                        com.hoverbar.app.apps.wechat.WxDockController.onHostClick(
                                act, view, "performClick:"
                                        + view.getClass().getSimpleName());
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            for (java.lang.reflect.Method hb$190 : android.widget.AdapterView.class.getDeclaredMethods()) { if (!hb$190.getName().equals("performItemClick")) continue; Hooks.hook(hb$190).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (args == null || args.length < 1
                                || !(args[0] instanceof View)) break Before;
                        View view = (View) args[0];
                        Activity act = activityOf(view);
                        if (act == null
                                || (!act.getClass().getName()
                                        .endsWith("LauncherUI")
                                && !com.hoverbar.app.apps.wechat.WxDockController
                                        .isBlockedPage(act))) break Before;
                        com.hoverbar.app.apps.wechat.WxDockController
                                .onHostClick(act, view, "performItemClick:"
                                        + view.getClass().getSimpleName());
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            Glass.log("底栏:已挂上点击同帧显隐信号");
        } catch (Throwable t) {
            Glass.warnOnce("wx-click-hook", "挂点击显隐信号失败: " + t);
        }
    }

    /**
     * 返回同帧摆回：返回键按下那一刻（dispatchKeyEvent/onBackPressed
     * 的 before，页面还没退场）就摆。基类、LauncherUI 与聊天页
     * （ChattingUI 等独立 Activity）自家重写都挂，子类重写不调
     * super 时基类钩子会被虚分发绕过。旧过滤只放 LauncherUI，
     * 聊天页按返回信号 0 次触发（2026-12-19 审计 hiddenMs 中位
     * 1062ms 全靠 900ms 自愈+轮询）。重复触发由控制器去重。
     */
    private static void hookBackSignals(ClassLoader cl) {
        XposedInterface.Hooker keyHook = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            Before: {
                
                try {
                    if (!(chain.getThisObject() instanceof Activity)) break Before;
                    Activity act = (Activity) chain.getThisObject();
                    if (!act.getClass().getName().endsWith("LauncherUI")
                            && !com.hoverbar.app.apps.wechat.WxDockController
                                    .isBlockedPage(act)) break Before;
                    if (args == null || args.length < 1
                            || !(args[0] instanceof android.view.KeyEvent)) break Before;
                    android.view.KeyEvent event =
                            (android.view.KeyEvent) args[0];
                    if (event.getKeyCode() != android.view.KeyEvent.KEYCODE_BACK
                            || event.getAction() != android.view.KeyEvent.ACTION_DOWN
                            || event.getRepeatCount() != 0) break Before;
                    com.hoverbar.app.apps.wechat.WxDockController.onHostBackKey(act);
                } catch (Throwable ignored) {
                }
                
            }
            if (!skip[0]) res[0] = chain.proceed(args);
            return res[0];
        };
        XposedInterface.Hooker backHook = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            Before: {
                
                try {
                    if (!(chain.getThisObject() instanceof Activity)) break Before;
                    Activity act = (Activity) chain.getThisObject();
                    if (!act.getClass().getName().endsWith("LauncherUI")
                            && !com.hoverbar.app.apps.wechat.WxDockController
                                    .isBlockedPage(act)) break Before;
                    com.hoverbar.app.apps.wechat.WxDockController.onHostBackKey(act);
                } catch (Throwable ignored) {
                }
                
            }
            if (!skip[0]) res[0] = chain.proceed(args);
            return res[0];
        };
        try {
            for (java.lang.reflect.Method hb$191 : Activity.class.getDeclaredMethods()) { if (!hb$191.getName().equals("dispatchKeyEvent")) continue; Hooks.hook(hb$191).intercept(keyHook); };
        } catch (Throwable ignored) {
        }
        try {
            for (java.lang.reflect.Method hb$192 : Activity.class.getDeclaredMethods()) { if (!hb$192.getName().equals("onBackPressed")) continue; Hooks.hook(hb$192).intercept(backHook); };
        } catch (Throwable ignored) {
        }
        String[] backPages = {
                "com.tencent.mm.ui.LauncherUI",
                "com.tencent.mm.ui.chatting.ChattingMainUI",
                "com.tencent.mm.ui.chatting.ChattingUI",
                "com.tencent.mm.ui.chatting.ChattingUIProxyUI",
                "com.tencent.mm.ui.FindMoreFriendsUI",
                "com.tencent.mm.ui.AddMoreFriendsUI",
        };
        for (String name : backPages) {
            try {
                Class<?> cls = Hooks.clsOrNull(name, cl);
                if (cls == null) continue;
                try {
                    for (java.lang.reflect.Method hb$193 : cls.getDeclaredMethods()) { if (!hb$193.getName().equals("dispatchKeyEvent")) continue; Hooks.hook(hb$193).intercept(keyHook); };
                } catch (Throwable ignored) {
                }
                try {
                    for (java.lang.reflect.Method hb$194 : cls.getDeclaredMethods()) { if (!hb$194.getName().equals("onBackPressed")) continue; Hooks.hook(hb$194).intercept(backHook); };
                } catch (Throwable ignored) {
                }
            } catch (Throwable ignored) {
            }
        }
        Glass.log("底栏:已挂上返回同帧摆回信号");
    }

    /** 聊天独有节点类：与控制器探针同一组名字，类级缓存过滤热路径。 */
    private static final java.util.concurrent.ConcurrentHashMap<Class<?>, Boolean> CHAT_NODE_CLASS =
            new java.util.concurrent.ConcurrentHashMap<Class<?>, Boolean>();

    private static volatile Class<?> lastChatNodeClass;
    private static volatile boolean lastChatNodeHit;

    private static boolean isChatNodeClass(Class<?> cls) {
        if (cls == lastChatNodeClass) return lastChatNodeHit;
        Boolean cached = CHAT_NODE_CLASS.get(cls);
        if (cached == null) {
            String name = cls.getName();
            cached = name.contains("ChattingFooter")
                    || name.contains("MMChattingListView")
                    || name.contains("ChattingAvatar")
                    || name.contains("chatting.viewitems");
            CHAT_NODE_CLASS.put(cls, cached);
        }
        lastChatNodeClass = cls;
        lastChatNodeHit = cached;
        return cached;
    }

    /**
     * 显隐信号：原生底栏被宿主藏起/摆回、聊天节点被摆出来，都是与原生
     * 同帧的硬信号，比布局探针（32ms 节流+树遍历）和轮询早。
     * 只认底栏类与聊天节点类，其余 View 一次类缓存查询即放行。
     */
    /** 显隐信号重入守卫：处理信号时我们自己改 Dock/挡板显隐会再进钩子。 */
    private static final ThreadLocal<Boolean> IN_VISIBILITY_SIGNAL =
            new ThreadLocal<Boolean>();
    private static final android.os.Handler VIS_MAIN =
            new android.os.Handler(android.os.Looper.getMainLooper());

    private static void hookVisibilitySignals() {
        try {
            for (java.lang.reflect.Method hb$195 : View.class.getDeclaredMethods()) { if (!hb$195.getName().equals("setVisibility")) continue; Hooks.hook(hb$195).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (Boolean.TRUE.equals(IN_VISIBILITY_SIGNAL.get())) break Before;
                    try {
                        if (args == null || args.length < 1
                                || !(args[0] instanceof Integer)
                                || !(chain.getThisObject() instanceof View)) break Before;
                        View v = (View) chain.getThisObject();
                        int visibility = (Integer) args[0];
                        if (v.getVisibility() == visibility) break Before;
                        final boolean bar = isBarClass(v.getClass());
                        final boolean chatNode = !bar && visibility == View.VISIBLE
                                && isChatNodeClass(v.getClass());
                        if (!bar && !chatNode) break Before;
                        final Activity act = activityOf(v);
                        if (act == null) break Before;
                        final String source = chatNode
                                ? "chat-node-visible:" + v.getClass().getSimpleName() : null;
                        Runnable signal = new Runnable() {
                            @Override public void run() {
                                IN_VISIBILITY_SIGNAL.set(Boolean.TRUE);
                                try {
                                    if (bar) {
                                        if (visibility != View.VISIBLE) {
                                            com.hoverbar.app.apps.wechat.WxDockController
                                                    .onNativeBarHidden(act);
                                        } else {
                                            com.hoverbar.app.apps.wechat.WxDockController
                                                    .onNativeBarShown(act);
                                        }
                                    } else {
                                        com.hoverbar.app.apps.wechat.WxDockController
                                                .onChatFragmentEnter(act, source);
                                    }
                                } catch (Throwable t) {
                                    Glass.warnOnce("wx-vis-signal",
                                            "显隐信号处理失败: " + t);
                                } finally {
                                    IN_VISIBILITY_SIGNAL.remove();
                                }
                            }
                        };
                        // 非主线程不直接碰 Dock View，转投主线程；主线程当帧跑保同帧。
                        if (android.os.Looper.myLooper()
                                == android.os.Looper.getMainLooper()) {
                            signal.run();
                        } else {
                            VIS_MAIN.post(signal);
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            Glass.log("底栏:已挂上底栏/聊天节点显隐信号");
        } catch (Throwable t) {
            Glass.warnOnce("wx-visibility-hook", "挂显隐信号失败: " + t);
        }
    }

    /**
     * 通用大弹层：出来就收 Dock，关掉再放回来。
     *
     * 只认「够大的」：长按菜单、输入法候选是小窗，不能因为它们把底栏收掉。
     * 右上角「＋」菜单按用户决定不隐藏 Dock：它若走 PopupWindow/Dialog
     * 且尺寸够大，会被这条通用判据误收，所以按菜单条目组合单独豁免；
     * 其它大弹层判据不变。
     */
    private static void hookPopups() {
        final java.util.WeakHashMap<Object, Boolean> counted =
                new java.util.WeakHashMap<Object, Boolean>();
        XposedInterface.Hooker shown = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            res[0] = chain.proceed(args);
            After: {
                
                try {
                    final Object self = chain.getThisObject();
                    final Activity a = popupActivity(chain);
                    if (a == null) break After;
                    View content = popupContent(self);
                    if (content == null) break After;
                    content.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                View c = popupContent(self);
                                if (c == null) return;
                                if (isPlusMenu(c)) return;
                                android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
                                if (c.getWidth() >= dm.widthPixels * 0.55f
                                        || c.getHeight() >= dm.heightPixels * 0.28f) {
                                    counted.put(self, Boolean.TRUE);
                                    com.hoverbar.app.apps.wechat.WxDockController.setCovered(a, true);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
                
            }
            return res[0];
        };
        XposedInterface.Hooker gone = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            res[0] = chain.proceed(args);
            After: {
                
                try {
                    Object self = chain.getThisObject();
                    if (counted.remove(self) == null) break After;
                    Activity a = popupActivity(chain);
                    if (a != null) com.hoverbar.app.apps.wechat.WxDockController.setCovered(a, false);
                } catch (Throwable ignored) {
                }
                
            }
            return res[0];
        };
        try {
            Class<?> pw = android.widget.PopupWindow.class;
            for (String m : new String[]{"showAtLocation", "showAsDropDown"}) {
                for (java.lang.reflect.Method hb$196 : pw.getDeclaredMethods()) { if (!hb$196.getName().equals(m)) continue; Hooks.hook(hb$196).intercept(shown); };
            }
            for (java.lang.reflect.Method hb$197 : pw.getDeclaredMethods()) { if (!hb$197.getName().equals("dismiss")) continue; Hooks.hook(hb$197).intercept(gone); };
            Class<?> dlg = android.app.Dialog.class;
            for (java.lang.reflect.Method hb$198 : dlg.getDeclaredMethods()) { if (!hb$198.getName().equals("show")) continue; Hooks.hook(hb$198).intercept(shown); };
            for (java.lang.reflect.Method hb$199 : dlg.getDeclaredMethods()) { if (!hb$199.getName().equals("dismiss")) continue; Hooks.hook(hb$199).intercept(gone); };
            for (java.lang.reflect.Method hb$200 : dlg.getDeclaredMethods()) { if (!hb$200.getName().equals("hide")) continue; Hooks.hook(hb$200).intercept(gone); };
            Glass.log("底栏:已挂上大弹层监听（＋菜单豁免）");
        } catch (Throwable t) {
            Glass.warn("底栏:挂弹层监听失败 " + t);
        }
    }

    /**
     * 右上角「＋」菜单的条目组合。只用于豁免通用大弹层判据，不参与
     * Dock 显隐：菜单打开时 Dock 保持显示，点进添加朋友等二级页仍由
     * 页面启动/标题判据收起。要求至少三条菜单独有组合，避免普通确认框
     * 偶然带一条同名文字就被豁免。
     */
    private static boolean isPlusMenu(View root) {
        if (root == null) return false;
        java.util.HashSet<String> hits = new java.util.HashSet<String>();
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
        q.add(root);
        int budget = 1200;
        while (!q.isEmpty() && budget-- > 0) {
            View v = q.poll();
            if (v == null || !v.isShown()) continue;
            if (v instanceof android.widget.TextView) {
                CharSequence cs = ((android.widget.TextView) v).getText();
                String t = cs == null ? "" : cs.toString().trim();
                if (t.equals("发起群聊") || t.equals("添加朋友")
                        || t.equals("扫一扫") || t.equals("收付款")
                        || t.equals("帮助与反馈")) {
                    hits.add(t);
                    if (hits.size() >= 3) return true;
                }
            }
            if (v instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View c = g.getChildAt(i);
                    if (c != null) q.add(c);
                }
            }
        }
        return false;
    }

    private static View popupContent(Object self) {
        try {
            if (self instanceof android.widget.PopupWindow) {
                return ((android.widget.PopupWindow) self).getContentView();
            }
            if (self instanceof android.app.Dialog) {
                android.view.Window w = ((android.app.Dialog) self).getWindow();
                return w == null ? null : w.getDecorView();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Activity popupActivity(XposedInterface.Chain param) {
        try {
            Object self = param.getThisObject();
            if (self instanceof android.app.Dialog) {
                return activityOf(((android.app.Dialog) self).getWindow() == null
                        ? null : ((android.app.Dialog) self).getWindow().getDecorView());
            }
            if (param.getArgs() != null) {
                for (int i = 0; i < param.getArgs().size(); i++) {
                    if (param.getArgs().get(i) instanceof View) {
                        Activity a = activityOf((View) param.getArgs().get(i));
                        if (a != null) return a;
                    }
                }
            }
            View c = popupContent(self);
            if (c != null) return activityOf(c);
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 设置界面的改动通过广播立刻同步进来；主进程顺便挂上系统生命周期回调。
     * 子进程只做设置同步：生命周期回调会把 Dock 控制器逻辑带进 xweb 等
     * 子进程，正是这次要摘掉的嫌疑面。
     */
    private static void hookApplication(final boolean mainProcess) {
        try {
            Hooks.hook(Hooks.method(Application.class, "onCreate")).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    Object self = chain.getThisObject();
                    if (!(self instanceof Application)) break After;
                    Application app = (Application) self;
                    APP_CONTEXT = app;
                    // 微信自家崩溃 handler 这时已经装好，把它包起来；
                    // 子进程诊断也等到现在发（装载时还没有 Application，
                    // writeAlways 拿不到 Context 直接丢了，0.2.42 日志
                    // 里子进程诊断行就是这么没的）。
                    installCrashLogger(PROCESS_NAME);
                    if (!mainProcess) {
                        LogBus.writeAlways("微信:子进程只留设置同步+崩溃捕获 process="
                                + PROCESS_NAME);
                    }
                    try {
                        // 0.2.12：先走 Provider 同步，文件读不到也有日志开关。
                        DockPrefs.syncFromModule(app);
                        Glass.setVerbose(DockPrefs.logEnabled(app));
                    } catch (Throwable t) {
                        Glass.warnOnce("settings-register",
                                "注册设置同步失败: " + t);
                    }
                    if (mainProcess) registerLifecycle(app);
                    
                }
                return res[0];
            });
        } catch (Throwable t) {
            Glass.warn("挂 Application.onCreate 失败: " + t);
        }
    }

    /**
     * 底栏一被创建就装 Dock。
     *
     * 这是最稳的一条触发路径：不依赖首页 Activity 叫什么、也不依赖 onResume 有没有被调，
     * 微信自己 new 出底栏的那一刻我们就拿到了那个 View，顺着它的 Context 找到 Activity。
     */
    private static void hookTabBarCreated(final ClassLoader cl) {
        try {
            Hooks.hook(Hooks.ctor(Hooks.cls("com.tencent.mm.ui.LauncherUIBottomTabView", cl), Context.class)).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (com.hoverbar.app.apps.wechat.WxDockController.DISABLED) break After;
                        if (!(chain.getThisObject() instanceof View)) break After;
                        // 先让位 + 登记守卫：从微信画出底栏到玻璃画出来
                        // 这段时间原生那条先藏起来，宿主写回 alpha 也
                        // 在分发点被拦。发现不再固定等 900ms：底栏创建
                        // 本身就是最硬的信号，即时 attempt，认不到靠
                        // attach/layout 信号提前重试。
                        final Activity act = activityOf((View) chain.getThisObject());
                        com.hoverbar.app.apps.wechat.WxDockController
                                .onTabBarCreated(act, (View) chain.getThisObject());
                    } catch (Throwable t) {
                        Glass.warnOnce("tabbar-created",
                                "底栏创建后处理失败: " + t);
                    }
                    
                }
                return res[0];
            });
            Glass.log("已挂上底栏创建回调");
        } catch (Throwable t) {
            Glass.warnOnce("tabbar-hook", "挂底栏创建回调失败: " + t);
        }
    }


    /**
     * 内容信号（LiquidTab 对齐第 5 项）：setContentView/addContentView
     * 是宿主把页面内容树挂上窗口的必经入口，Activity 和 PhoneWindow
     * 两层都挂（宿主绕过 Activity 直接调 Window 时靠后者），信号汇入
     * 控制器合并后即时 discovery/tick。只挂框架类，微信改版改不到。
     */
    private static void hookContentSignals() {
        XposedInterface.Hooker activityHook = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            res[0] = chain.proceed(args);
            After: {
                
                try {
                    if (!(chain.getThisObject() instanceof Activity)) break After;
                    com.hoverbar.app.apps.wechat.WxDockController.onFrameworkSignal(
                            (Activity) chain.getThisObject(), "setContentView", false);
                } catch (Throwable ignored) {
                }
                
            }
            return res[0];
        };
        try {
            for (java.lang.reflect.Method hb$201 : Activity.class.getDeclaredMethods()) { if (!hb$201.getName().equals("setContentView")) continue; Hooks.hook(hb$201).intercept(activityHook); };
            for (java.lang.reflect.Method hb$202 : Activity.class.getDeclaredMethods()) { if (!hb$202.getName().equals("addContentView")) continue; Hooks.hook(hb$202).intercept(activityHook); };
        } catch (Throwable t) {
            Glass.warnOnce("wx-content-hook", "挂 setContentView 信号失败: " + t);
        }
        try {
            Class<?> phone = Class.forName("com.android.internal.policy.PhoneWindow");
            XposedInterface.Hooker windowHook = chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof android.view.Window)) break After;
                        android.view.Window w = (android.view.Window) chain.getThisObject();
                        Activity act = activityOfContext(w.getContext());
                        if (act == null && w.getCallback() instanceof Activity) {
                            act = (Activity) w.getCallback();
                        }
                        if (act != null) {
                            com.hoverbar.app.apps.wechat.WxDockController
                                    .onFrameworkSignal(act, "window content", false);
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                return res[0];
            };
            for (java.lang.reflect.Method hb$203 : phone.getDeclaredMethods()) { if (!hb$203.getName().equals("setContentView")) continue; Hooks.hook(hb$203).intercept(windowHook); };
            for (java.lang.reflect.Method hb$204 : phone.getDeclaredMethods()) { if (!hb$204.getName().equals("addContentView")) continue; Hooks.hook(hb$204).intercept(windowHook); };
        } catch (Throwable t) {
            Glass.warnOnce("wx-window-content-hook", "挂 Window content 信号失败: " + t);
        }
    }

    private static Activity activityOfContext(Context c) {
        try {
            // 深度上限：个别包装 Context 的 base 可能指回自己，无上限就是
            // 主线程死循环（点击即卡死重启）。正常链最多几层。
            for (int depth = 0; depth < 20 && c instanceof ContextWrapper; depth++) {
                if (c instanceof Activity) return (Activity) c;
                Context base = ((ContextWrapper) c).getBaseContext();
                if (base == c) break;
                c = base;
            }
            if (c instanceof Activity) return (Activity) c;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** addView 子类是不是微信底栏：类级缓存，热路径只查弱表。 */
    private static final java.util.concurrent.ConcurrentHashMap<Class<?>, Boolean> BAR_CLASS =
            new java.util.concurrent.ConcurrentHashMap<Class<?>, Boolean>();

    private static volatile Class<?> lastBarClass;
    private static volatile boolean lastBarClassHit;

    private static boolean isBarClass(Class<?> cls) {
        if (cls == lastBarClass) return lastBarClassHit;
        Boolean cached = BAR_CLASS.get(cls);
        if (cached == null) {
            String name = cls.getName();
            cached = name.endsWith("LauncherUIBottomTabView")
                    || name.contains("BottomTabView");
            BAR_CLASS.put(cls, cached);
        }
        lastBarClass = cls;
        lastBarClassHit = cached;
        return cached;
    }

    /**
     * 底栏 add/remove 信号：底栏节点被挂进/摘出视图树的那一刻即时
     * 发现/复核。只挂 addView 的核心重载（其余重载都汇到它）和
     * removeView/removeViewAt；子 View 先按类缓存过滤，非底栏且
     * 未登记守卫的直接放行，热路径只有一次弱表查询。
     */
    private static void hookBarAddRemove() {
        try {
            // 聊天节点挂进树的那一刻（布局/绘制之前）就收 Dock，
            // 不等布局探针遍历到它。before 钩子保证先于第一帧。
            Hooks.hook(Hooks.method(android.view.ViewGroup.class, "addView", View.class, int.class, android.view.ViewGroup.LayoutParams.class)).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    if (Boolean.TRUE.equals(IN_VISIBILITY_SIGNAL.get())) break Before;
                    try {
                        if (args == null || args.length < 1
                                || !(args[0] instanceof View)) break Before;
                        View child = (View) args[0];
                        if (!isChatNodeClass(child.getClass())) break Before;
                        // 预加载进隐藏容器的聊天节点不算进入：
                        // 父容器已显示且节点本身可见才当早信号，
                        // 隐藏容器后来打开时靠显隐/底栏/探针信号。
                        if (child.getVisibility() != View.VISIBLE) break Before;
                        if (chain.getThisObject() instanceof View
                                && !((View) chain.getThisObject()).isShown()) break Before;
                        Activity act = activityOf(child);
                        if (act == null && chain.getThisObject() instanceof View) {
                            act = activityOf((View) chain.getThisObject());
                        }
                        if (act != null) {
                            IN_VISIBILITY_SIGNAL.set(Boolean.TRUE);
                            try {
                                com.hoverbar.app.apps.wechat.WxDockController
                                        .onChatFragmentEnter(act, "chat-node-addView:"
                                                + child.getClass().getSimpleName());
                            } finally {
                                IN_VISIBILITY_SIGNAL.remove();
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            });
            Hooks.hook(Hooks.method(android.view.ViewGroup.class, "addView", View.class, int.class, android.view.ViewGroup.LayoutParams.class)).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (args == null || args.length < 1
                                || !(args[0] instanceof View)) break After;
                        View child = (View) args[0];
                        if (!isBarClass(child.getClass())) break After;
                        Activity act = activityOf(child);
                        if (act == null && chain.getThisObject() instanceof View) {
                            act = activityOf((View) chain.getThisObject());
                        }
                        if (act != null) {
                            com.hoverbar.app.apps.wechat.WxDockController
                                    .onTabBarCreated(act, child);
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                return res[0];
            });
            XposedInterface.Hooker removed = chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        View child = null;
                        if (args != null && args.length >= 1
                                && args[0] instanceof View) {
                            child = (View) args[0];
                        } else if (args != null && args.length >= 1
                                && args[0] instanceof Integer
                                && chain.getThisObject() instanceof android.view.ViewGroup) {
                            child = ((android.view.ViewGroup) chain.getThisObject())
                                    .getChildAt((Integer) args[0]);
                        }
                        if (child == null) break Before;
                        if (!isBarClass(child.getClass())
                                && !com.hoverbar.app.apps.wechat.WxLayoutGuard
                                        .isRegistered(child)) {
                            break Before;
                        }
                        final Activity act = activityOf(child);
                        if (act == null) break Before;
                        // 摘掉之后再复核：post 到主线程下一拍，树已经更新完。
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            @Override
                            public void run() {
                                com.hoverbar.app.apps.wechat.WxDockController
                                        .onFrameworkSignal(act, "底栏removeView", true);
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            };
            for (java.lang.reflect.Method hb$205 : android.view.ViewGroup.class.getDeclaredMethods()) { if (!hb$205.getName().equals("removeView")) continue; Hooks.hook(hb$205).intercept(removed); };
            for (java.lang.reflect.Method hb$206 : android.view.ViewGroup.class.getDeclaredMethods()) { if (!hb$206.getName().equals("removeViewAt")) continue; Hooks.hook(hb$206).intercept(removed); };
            Glass.log("底栏:已挂上 content/addView/removeView 信号");
        } catch (Throwable t) {
            Glass.warnOnce("wx-bar-add-hook", "挂底栏 add/remove 信号失败: " + t);
        }
    }

    /**
     * 聊天 / 添加朋友这类页面一 resume，直接撤掉首页的 Dock 和顶栏。
     * 不再依赖 mResumedActivity、焦点、onPause 谁先谁后。
     */
    private static void hookNonHostPages(ClassLoader cl) {
        String[] pages = {
                "com.tencent.mm.ui.chatting.ChattingMainUI",
                "com.tencent.mm.ui.chatting.ChattingUI",
                "com.tencent.mm.ui.chatting.ChattingUIProxyUI",
                "com.tencent.mm.plugin.profile.ui.ContactInfoUI",
                "com.tencent.mm.ui.FindMoreFriendsUI",
                "com.tencent.mm.ui.AddMoreFriendsUI",
        };
        int count = 0;
        String[] early = {"onCreate", "onStart", "onResume"};
        for (String name : pages) {
            try {
                Class<?> cls = Class.forName(name, false, cl);
                // onCreate 最早：微信点开聊天页那一刻就收，转场里不会再有玻璃挂着；
                // onStart / onResume 一起挂上，哪个先跑到都算。
                for (String method : early) {
                    try {
                        for (java.lang.reflect.Method hb$207 : cls.getDeclaredMethods()) { if (!hb$207.getName().equals(method)) continue; Hooks.hook(hb$207).intercept(chain -> {
                            Object[] args = chain.getArgs().toArray();
                            Object[] res = new Object[1];
                            boolean[] skip = new boolean[1];
                            res[0] = chain.proceed(args);
                            After: {
                                
                                try {
                                    if (chain.getThisObject() instanceof Activity) {
                                        com.hoverbar.app.apps.wechat.WxDockController.onAnyStart((Activity) chain.getThisObject());
                                    }
                                    com.hoverbar.app.apps.wechat.WxDockController.suppress(true);
                                } catch (Throwable ignored) {
                                }
                                
                            }
                            return res[0];
                        }); };
                    } catch (Throwable ignored) {
                    }
                }
                count++;
            } catch (Throwable ignored) {
            }
        }
        Glass.log("非首页:已挂上 " + count + " 个页面，进页面立刻收 Dock");
    }

    /** 顺着 View 的 Context 往上找 Activity。 */
    private static Activity activityOf(View view) {
        try {
            Context c = view.getContext();
            for (int depth = 0; depth < 20 && c instanceof ContextWrapper; depth++) {
                if (c instanceof Activity) return (Activity) c;
                Context base = ((ContextWrapper) c).getBaseContext();
                if (base == c) break;
                c = base;
            }
            if (c instanceof Activity) return (Activity) c;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 模块加载时 Application 可能已经建好了，直接把回调补挂上去。
     * 多挂一次不会重复接管：WxDockController 自己有幂等判断。
     */
    private static void registerToCurrentApplication() {
        try {
            Class<?> activityThread = Hooks.cls("android.app.ActivityThread", null);
            Object app = Hooks.callStatic(activityThread, "currentApplication");
            if (app instanceof Application) registerLifecycle((Application) app);
        } catch (Throwable t) {
            Glass.warnOnce("lifecycle-current", "补挂生命周期回调失败: " + t);
        }
    }

    /**
     * 走系统自己发的 Activity 生命周期回调。
     *
     * 为什么不只 hook Activity.onResume：
     * 微信每个页面都重写了 onResume，只要中间任意一层没调 super，挂在
     * 框架 Activity.onResume 上的钩子就永远不会跑——表现就是「模块装了跟没装一样」。
     * registerActivityLifecycleCallbacks 由系统在 Activity 状态变化时直接回调，
     * 跟微信怎么写自己的 onResume 完全无关。
     */
    private static void registerLifecycle(final Application app) {
        if (app == null || LIFECYCLE_REGISTERED) return;
        LIFECYCLE_REGISTERED = true;
        try {
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                }

                @Override
                public void onActivityStarted(Activity activity) {
                    try {
                        com.hoverbar.app.apps.wechat.WxDockController.onAnyStart(activity);
                    } catch (Throwable t) {
                        Glass.warnOnce("lifecycle-start", "onActivityStarted 处理失败: " + t);
                    }
                }

                @Override
                public void onActivityResumed(Activity activity) {
                    try {
                        if (com.hoverbar.app.apps.wechat.WxDockController
                                .isArticlePage(activity)) {
                            LogBus.writeAlways("微信:文章页 resume "
                                    + activity.getClass().getName());
                        }
                        Glass.setVerbose(DockPrefs.logEnabled(activity));
                        com.hoverbar.app.apps.wechat.WxDockController.onAnyResume(activity);
                        final Activity page = activity;
                        View decor = activity.getWindow() == null
                                ? null : activity.getWindow().getDecorView();
                        if (decor != null) {
                            decor.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                }
                            }, 500L);
                        }
                    } catch (Throwable t) {
                        Glass.warnOnce("lifecycle-resume", "onActivityResumed 处理失败: " + t);
                    }
                }

                @Override
                public void onActivityPaused(Activity activity) {
                    try {
                        if (com.hoverbar.app.apps.wechat.WxDockController
                                .isArticlePage(activity)) {
                            LogBus.writeAlways("微信:文章页 pause "
                                    + activity.getClass().getName());
                        }
                        LogStore.append(activity, "微信 关闭");
                        com.hoverbar.app.apps.wechat.WxDockController.onAnyPause(activity);
                        // 页面切走就停止顶栏那一路的连续截图采样，回来再开。
                    } catch (Throwable t) {
                        Glass.warnOnce("lifecycle-pause", "onActivityPaused 处理失败: " + t);
                    }
                }

                @Override
                public void onActivityStopped(Activity activity) {
                }

                @Override
                public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
                }

                @Override
                public void onActivityDestroyed(Activity activity) {
                    try {
                        com.hoverbar.app.apps.wechat.WxDockController.release(activity);
                    } catch (Throwable t) {
                        Glass.warnOnce("lifecycle-destroy", "onActivityDestroyed 处理失败: " + t);
                    }
                }
            });
            Glass.log("已挂上系统生命周期回调（页面 resume 一定拿得到）");
        } catch (Throwable t) {
            LIFECYCLE_REGISTERED = false;
            Glass.warn("注册生命周期回调失败: " + t);
        }
    }
}
