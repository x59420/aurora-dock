/*
 * Instagram专属入口（2026-12-17 平台层一家一家拆：Instagram）。
 *
 * 由拆分时点的平台 HostEntry 逐行复制（只改包名/类名与控制器引用
 * GlassDockController->InstagramDockController），钩子与时序与拆分前等价；
 * WxEntry 按包名把Instagram分发到这里，平台 HostEntry 不再处理Instagram。
 */
package com.hoverbar.app.apps.instagram;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hosts;
import com.hoverbar.app.IsoDock;
import com.hoverbar.app.LogBus;
import com.hoverbar.app.SettingsSync;

import android.app.Activity;
import android.app.Application;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 宿主入口：微信 / QQ 以外的那些 App（Instagram / YouTube 等）。
 *
 * 这些 App 的底栏各写各的，所以识别交给 InstagramDockController 走几何 + 结构；
 * 这里只负责把框架级的钩子挂上：Application.onCreate、Activity 生命周期、弹层、导航栏颜色。
 *
 * 注入这件事的坑都在这儿：
 *   1. LSPosed 只有把宿主勾进作用域才会加载本模块进它的进程 —— 没勾这个类根本不会被执行，
 *      日志里一行都不会有；
 *   2. Application.onCreate 的钩子有可能装晚（宿主的 Application 已经建好），
 *      那就收不到回调 —— 所以这里额外用 ActivityThread.currentApplication() 反射补一次，
 *      并且在每个 Activity.onCreate 里再兜一次，保证设置同步通道一定挂上；
 *   3. 只 hook 框架类（Activity / Application / PopupWindow / Dialog），宿主改版改不到系统类，
 *      类名对不上顶多是不接管，不会把宿主弄崩。
 */
public final class InstagramEntry {


    private static volatile boolean appHooksDone = false;
    private static volatile boolean lifecycleHooked = false;

    /** 系统记的「最上面那一页」：判断是不是有别的 Activity 压上来了。 */
    private static volatile java.lang.ref.WeakReference<Activity> TOP =
            new java.lang.ref.WeakReference<Activity>(null);

    static Activity topActivity() {
        java.lang.ref.WeakReference<Activity> ref = TOP;
        Activity top = ref == null ? null : ref.get();
        // 主界面还拿着焦点：那它就是前台，不用再去问系统（每 200ms 反射一次太费）。
        if (top != null) {
            try {
                if (top.hasWindowFocus() && !top.isFinishing()) return top;
            } catch (Throwable ignored) {
            }
        }
        // 失焦 / 还没记账：问一次 ActivityThread 现在 resumed 的是哪一个。
        // 抖音「进别人主页」就是这种：用户明明进了新页面，不这么做 Dock 就一直不收。
        Activity resumed = resumedFromActivityThread();
        if (resumed != null) return resumed;
        return top;
    }

    /** 反射 ActivityThread.mActivities，找 resumed=true 的那个。拿不到就返回 null。 */
    private static Activity resumedFromActivityThread() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method current = at.getMethod("currentActivityThread");
            Object thread = current.invoke(null);
            if (thread == null) return null;
            java.lang.reflect.Field mapField = at.getDeclaredField("mActivities");
            mapField.setAccessible(true);
            Object map = mapField.get(thread);
            if (!(map instanceof java.util.Map)) return null;
            for (Object record : ((java.util.Map<?, ?>) map).values()) {
                if (record == null) continue;
                java.lang.reflect.Field resumedField =
                        record.getClass().getDeclaredField("resumed");
                resumedField.setAccessible(true);
                if (!Boolean.TRUE.equals(resumedField.get(record))) continue;
                java.lang.reflect.Field actField = record.getClass().getDeclaredField("activity");
                actField.setAccessible(true);
                Object act = actField.get(record);
                if (act instanceof Activity) return (Activity) act;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private InstagramEntry() {
    }



    /** 由 WxEntry 按包名分发进来。 */
    public static void install(XC_LoadPackage.LoadPackageParam lp) {
        // 0.1.156：先把日志开关按模块进程那份配置对一次。
        //
        // 联通 / 电信这种宿主从来没收到过设置广播，宿主进程里那份配置永远是「关」，
        // 于是装上也一行日志都没有 —— 用户连「它到底走到哪一步」都拿不到。
        // 这里直接读一次模块自己的配置：用户开着日志，就从第一行进日志。
        try {
            if (!Glass.verbose() && DockPrefs.moduleLogEnabled()) Glass.setVerbose(true);
        } catch (Throwable ignored) {
        }
        try {
            Glass.log("入口已加载：HoverBar " + Glass.ver()
                    + "（进程 " + lp.processName + " · 日志 "
                    + (Glass.verbose() ? "开" : "关") + "）");
        } catch (Throwable ignored) {
        }
        // 0.2.14 入口心跳：开关读不到时普通日志全被吞，设置页分不清
        // 「模块没装载」和「通道断了」。心跳绕过本地开关、接收端仍按开关
        // 落盘，开关开着时能看到入口走到了哪一步。
        try {
            LogBus.writeAlways("[" + Glass.procTag() + "] Dock:入口心跳 进程="
                    + lp.processName + " 文件开关=" + (Glass.verbose() ? "开" : "关/读不到"));
        } catch (Throwable ignored) {
        }

        // 只处理主进程：底栏只在主进程里，子进程挂了也白挂（还多一份开销）。
        try {
            if (lp.processName != null && !lp.processName.equals(lp.packageName)) {
                return;
            }
        } catch (Throwable ignored) {
        }

        // 玻璃渲染器跑在隔离类加载器里，需要知道模块 APK 在哪。
        // WxEntry 里那段是在微信分支里做的，QQ 分支走不到，这里补一份。
        try {
            java.lang.reflect.Field field = lp.getClass().getField("modulePath");
            Object value = field.get(lp);
            if (value instanceof String && ((String) value).toLowerCase().endsWith(".apk")) {
                IsoDock.setModulePath((String) value);
                Glass.log("Dock:模块路径 " + value);
            }
        } catch (Throwable ignored) {
        }

        // 各家专属 hook（贴吧发布键交给右上角的实验开关）：这里先拿宿主真正的
        // ClassLoader 挂一次，Application 建好之后 attachToApplication 里还会再补一次。
        try {
            Hosts.installOwnHooks(lp.packageName, lp.classLoader);
        } catch (Throwable t) {
            Glass.warnOnce("own-hooks-early", "Dock:专属 hook 提前挂载失败 " + t);
        }

        hookApplicationCreate();
        hookActivities();
        hookContentSignals();
        hookFeedTouch();
        hookClickBackSignals();
        hookStarts();
        hookWindowColors();
        hookPopups();

        // 模块可能加载得比 Application 建好还晚：直接补挂一次。
        try {
            Object app = currentApplication();
            if (app instanceof Application) {
                attachToApplication((Application) app);
            }
        } catch (Throwable t) {
            Glass.warn("Dock:补挂 Application 失败 " + t);
        }

    }

    private static void hookApplicationCreate() {
        if (appHooksDone) return;
        appHooksDone = true;
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object self = param.thisObject;
                        if (!(self instanceof Application)) return;
                        Application app = (Application) self;
                        if (!Hosts.isHost(app.getPackageName())) return;
                        attachToApplication(app);
                    } catch (Throwable t) {
                        Glass.warn("Dock:Application.onCreate 处理失败 " + t);
                    }
                }
            });
            Glass.log("Dock:已挂上 Application.onCreate");
        } catch (Throwable t) {
            Glass.warn("Dock:挂 Application.onCreate 失败 " + t);
        }
    }

    /** 设置同步通道 + 系统生命周期回调，整个进程只挂一次。 */
    private static void attachToApplication(final Application app) {
        // 各家专属 hook 再补一次（换页面 / 换实例时不丢）。
        try {
            Hosts.installOwnHooks(app.getPackageName(), app.getClassLoader());
        } catch (Throwable t) {
            Glass.warnOnce("own-hooks-entry", "Dock:专属 hook 挂载失败 " + t);
        }
        try {
            SettingsSync.register(app);
        } catch (Throwable t) {
            Glass.warn("Dock:设置同步通道挂载失败 " + t);
        }
        // 0.2.12：Application 起来后立刻通过 Provider 同步一次设置。
        // 入口阶段（handleLoadPackage）还没有 Context，日志开关只能靠文件读，
        // 读不到就整段没日志；这里用 Binder 通道补上，从第一页就有日志。
        try {
            boolean synced = DockPrefs.syncFromModule(app);
            Glass.setVerbose(DockPrefs.logEnabled(app));
            Glass.log("Dock:设置已同步（日志 " + (Glass.verbose() ? "开" : "关") + "）");
            // 0.2.14：同步结果也走心跳，Provider 读不到时日志里能直接看到。
            LogBus.writeAlways("[" + Glass.procTag() + "] Dock:入口心跳 设置同步="
                    + (synced ? "有更新" : "无更新/读不到")
                    + " 日志=" + (Glass.verbose() ? "开" : "关"));
        } catch (Throwable t) {
            Glass.warn("Dock:设置同步失败 " + t);
            try {
                LogBus.writeAlways("[" + Glass.procTag() + "] Dock:入口心跳 设置同步异常="
                        + t.getClass().getSimpleName());
            } catch (Throwable ignored) {
            }
        }
        // 广播请求通道兜底：部分宿主冷启动时 Provider 与文件两条路都读不到设置，
        // 向模块进程发显式广播请求回推；3 秒后再补发一次，覆盖模块进程
        // 冷启动竞态。回推走 SettingsSync.apply，重复到达幂等。
        try {
            SettingsSync.requestSettings(app);
            LogBus.writeAlways("[" + Glass.procTag() + "] Dock:入口心跳 设置请求=已发");
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                    new Runnable() {
                        @Override public void run() {
                            try {
                                SettingsSync.requestSettings(app);
                            } catch (Throwable ignored) {
                            }
                        }
                    }, 3000L);
        } catch (Throwable ignored) {
        }
        if (lifecycleHooked) return;
        lifecycleHooked = true;
        try {
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity a, Bundle b) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        InstagramDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-create", "Dock:onCreate 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityStarted(Activity a) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        // 聊天 / 群聊这类页面一起来就先收 Dock，不等它们 onResume。
                        InstagramDockController.onPageStarted(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-start", "Dock:onStart 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityResumed(Activity a) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        TOP = new java.lang.ref.WeakReference<Activity>(a);
                        InstagramDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-resume", "Dock:onResume 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityPaused(Activity a) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        InstagramDockController.pause(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-pause", "Dock:onPause 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityStopped(Activity a) {
                }

                @Override
                public void onActivitySaveInstanceState(Activity a, Bundle b) {
                }

                @Override
                public void onActivityDestroyed(Activity a) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        InstagramDockController.detach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-destroy", "Dock:onDestroy 处理失败 " + t);
                    }
                }
            });
            Glass.log("Dock:已挂上系统生命周期回调");
        } catch (Throwable t) {
            lifecycleHooked = false;
            Glass.warn("Dock:注册生命周期回调失败 " + t);
        }
    }

    /**
     * 直接 hook Activity 的几个生命周期方法。
     *
     * 生命周期回调是主通道；这里再挂一层是因为 宿主有些页面（尤其别名 Activity）在部分机型上
     * 不走 registerActivityLifecycleCallbacks 的顺序，多一条腿更稳，两次 attach 是幂等的。
     */
    private static void hookActivities() {
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !Hosts.isHost(a.getPackageName())) return;
                        String name = a.getClass().getName();
                        if (name.contains("Splash")) Glass.log("Dock:Activity resume " + name);
                        TOP = new java.lang.ref.WeakReference<Activity>(a);
                        InstagramDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-resume", "Dock:onResume 钩子失败 " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(Activity.class, "onStart", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !Hosts.isHost(a.getPackageName())) return;
                        InstagramDockController.onPageStarted(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-start", "Dock:onStart 钩子失败 " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(Activity.class, "onPause", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !Hosts.isHost(a.getPackageName())) return;
                        InstagramDockController.pause(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-pause", "Dock:onPause 钩子失败 " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(Activity.class, "onDestroy", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !Hosts.isHost(a.getPackageName())) return;
                        InstagramDockController.detach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-destroy", "Dock:onDestroy 钩子失败 " + t);
                    }
                }
            });
            Glass.log("Dock:已挂上 Activity 生命周期钩子");
        } catch (Throwable t) {
            Glass.warn("Dock:挂 Activity 钩子失败 " + t);
        }
    }

    /**
     * 框架信号认栏：content 换装 / 窗口焦点回来即时触发 coalesced
     * discovery/tick，不等 200ms 轮询、首次 attempt 不固定等 250ms。
     *
     * 只挂框架类 Activity（宿主改版改不到），覆盖走 InstagramEntry 的
     * 19 家（微信/QQ 专用入口不走这里），平台无包名分支。信号只是
     * 「现在值得看一眼」：真正的认栏/显隐判据全在 InstagramDockController，
     * 二级页信号在那边按 isHomeFor 闸掉，不会把 Dock 装到二级页。
     * setContentView/addContentView/onContentChanged 三路互相冗余
     * （宿主重写其一不调 super 时另两路 + decor layout 监听仍在），
     * 重复信号在控制器侧 coalesced，风暴不连扫。
     */
    private static boolean contentSignalsHooked;

    private static void hookContentSignals() {
        if (contentSignalsHooked) return;
        contentSignalsHooked = true;
        XC_MethodHook signal = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (!(param.thisObject instanceof Activity)) return;
                    Activity a = (Activity) param.thisObject;
                    if (!Hosts.isHost(a.getPackageName())) return;
                    InstagramDockController.onFrameworkSignal(a);
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "setContentView",
                    int.class, signal);
            XposedHelpers.findAndHookMethod(Activity.class, "setContentView",
                    View.class, signal);
            XposedHelpers.findAndHookMethod(Activity.class, "setContentView",
                    View.class, android.view.ViewGroup.LayoutParams.class, signal);
            XposedHelpers.findAndHookMethod(Activity.class, "addContentView",
                    View.class, android.view.ViewGroup.LayoutParams.class, signal);
            XposedHelpers.findAndHookMethod(Activity.class, "onContentChanged", signal);
            // 窗口焦点回来（弹层/抽屉关掉、从别的窗口返回）：立刻 tick
            // 复核显隐，不等轮询。只认拿到焦点这一边。
            XposedHelpers.findAndHookMethod(Activity.class, "onWindowFocusChanged",
                    boolean.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                if (!(param.thisObject instanceof Activity)) return;
                                if (param.args == null || param.args.length < 1
                                        || !Boolean.TRUE.equals(param.args[0])) return;
                                Activity a = (Activity) param.thisObject;
                                if (!Hosts.isHost(a.getPackageName())) return;
                                TOP = new java.lang.ref.WeakReference<Activity>(a);
                                InstagramDockController.onFrameworkSignal(a);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            Glass.log("Dock:已挂上框架信号（setContentView/addContentView/焦点）");
        } catch (Throwable t) {
            contentSignalsHooked = false;
            Glass.warn("Dock:挂框架信号失败 " + t);
        }
    }

    /**
     * 视频流收起的触摸旁观：只看不拦，事件原样交给宿主。
     * 只对声明了直接全屏视频流界面的六家生效（判据在控制器里）。
     */
    private static boolean feedTouchHooked;

    private static void hookFeedTouch() {
        if (feedTouchHooked) return;
        feedTouchHooked = true;
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "dispatchTouchEvent",
                    android.view.MotionEvent.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Activity a = (Activity) param.thisObject;
                                if (a == null || param.args == null || param.args.length == 0) return;
                                if (!(param.args[0] instanceof android.view.MotionEvent)) return;
                                InstagramDockController.onHostTouch(a,
                                        (android.view.MotionEvent) param.args[0]);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            Glass.log("Dock:已挂上视频流触摸旁观");
        } catch (Throwable t) {
            feedTouchHooked = false;
            Glass.warn("Dock:挂视频流触摸旁观失败 " + t);
        }
    }

    /**
     * 「发车那一刻就先收」。
     *
     * 点会话进聊天页时，QQ 先 startActivity，再走页面栈、再转场；等新页面的 onStart 回调
     * 已经是几百毫秒之后了，那段时间 Dock 一直挂在主界面上（用户报的"进聊天收得不及时"）。
     * 这里在 startActivity 的入口就把主界面的 Dock 收掉，转场开始时玻璃已经不在画面里。
     *
     * 只收不锁：万一这个 Intent 最后没起来，InstagramDockController 那边有兜底会把玻璃放回来。
     */
    /**
     * 点击/返回同帧显隐信号（同微信口径）：performClick before 在宿主
     * 监听器与转场第一帧之前触发，顶栏＋/爱心/收藏/分享评论更多当刻
     * 收 Dock、左上角返回箭头当刻摆回；返回键按下当刻摆回。不等
     * 200ms 轮询判据认出来——那正是慢一拍/首页＋没收的根。判据与
     * 排除全在控制器 onHostClick/onHostBackKey。
     */
    private static void hookClickBackSignals() {
        try {
            XposedBridge.hookAllMethods(View.class, "performClick",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (!(param.thisObject instanceof View)) return;
                                View view = (View) param.thisObject;
                                Activity a = InstagramDockController
                                        .activityOf(view.getContext());
                                if (a == null || !Hosts.isHost(a.getPackageName())) return;
                                InstagramDockController.onHostClick(a, view);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XC_MethodHook keyHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof Activity)) return;
                        Activity a = (Activity) param.thisObject;
                        if (!Hosts.isHost(a.getPackageName())) return;
                        if (param.args == null || param.args.length < 1
                                || !(param.args[0] instanceof android.view.KeyEvent)) return;
                        android.view.KeyEvent event =
                                (android.view.KeyEvent) param.args[0];
                        if (event.getKeyCode() != android.view.KeyEvent.KEYCODE_BACK
                                || event.getAction() != android.view.KeyEvent.ACTION_DOWN
                                || event.getRepeatCount() != 0) return;
                        InstagramDockController.onHostBackKey(a);
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(Activity.class, "dispatchKeyEvent", keyHook);
            XposedBridge.hookAllMethods(Activity.class, "onBackPressed",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (!(param.thisObject instanceof Activity)) return;
                                Activity a = (Activity) param.thisObject;
                                if (!Hosts.isHost(a.getPackageName())) return;
                                InstagramDockController.onHostBackKey(a);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            Glass.log("Dock:已挂上点击/返回同帧显隐信号");
        } catch (Throwable t) {
            Glass.warnOnce("ig-click-hook", "挂点击/返回显隐信号失败: " + t);
        }
    }

    private static void hookStarts() {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object self = param.thisObject;
                    if (!(self instanceof Activity)) return;
                    Activity a = (Activity) self;
                    if (!Hosts.isHost(a.getPackageName())) return;
                    InstagramDockController.onLeaving(a);
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "startActivity",
                    android.content.Intent.class, hook);
            XposedHelpers.findAndHookMethod(Activity.class, "startActivityForResult",
                    android.content.Intent.class, int.class, hook);
            XposedHelpers.findAndHookMethod(Activity.class, "startActivity",
                    android.content.Intent.class, Bundle.class, hook);
            Glass.log("Dock:已挂上 startActivity 钩子");
        } catch (Throwable t) {
            Glass.warn("Dock:挂 startActivity 钩子失败 " + t);
        }
    }

    /**
     * 弹层 / 对话框：掀起来就收 Dock，关掉再放回来。
     *
     * 为什么非挂不可：宿主的头像侧栏、个人中心这些界面在很多版本里是**独立 window**
     * （PopupWindow / Dialog / 自己 addView 的窗口），主界面视图树里根本没有它们 ——
     * 采样、类名、几何全看不见，"点了头像 Dock 不收起"怎么改采样都修不掉。
     * 这两个类都是系统类，宿主改版改不到，挂上去就一直有效。
     *
     * 只认"够大的"弹层：输入法候选、小气泡、长按菜单这类不该把 Dock 收掉。
     */
    private static final java.util.WeakHashMap<Object, Boolean> COUNTED = new java.util.WeakHashMap<>();

    private static void hookPopups() {
        XC_MethodHook shown = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(final MethodHookParam param) {
                try {
                    final Object self = param.thisObject;
                    final Activity a = activityOfParam(param);
                    if (a == null || !Hosts.isHost(a.getPackageName())) return;
                    // 弹层在 show 之后还没量出尺寸，等一帧再看：小菜单、长按气泡不该收 Dock，
                    // 头像侧栏 / 个人中心这种整页的才收。
                    // 0.1.36：以前「刚 show 还量不到尺寸」就直接记账 —— 那是最大的一个误报源。
                    // YouTube 有一堆小气泡（工具条提示、投屏小窗、迷你播放器菜单）在 show 的
                    // 那一帧 content 还是 null，全都被记成「弹层在前台」，Dock 就一路收起。
                    // 现在量不到就等两帧再量；还量不到就算了，不记账。
                    final View v = contentOf(self);
                    // 量测重试（用户 2026-12-19 05:37 头像页左上角「＋」/
                    // 搜索页右上角收藏也这样）：锚定下拉菜单 show 后第一帧
                    // content 常还没量出尺寸（WRAP_CONTENT / 展开动画中），
                    // 以前只量一次，量到 0/小尺寸就整条漏记账、Dock 不收；
                    // 后来尺寸对了也没人再量。现在 0/48/160ms 各量一次，
                    // COUNTED 去重，近失只在最后一量打，避免刷屏。
                    final int[] attempt = new int[1];
                    final Runnable measure = new Runnable() {
                        @Override
                        public void run() {
                            attempt[0]++;
                            try {
                                synchronized (COUNTED) {
                                    if (COUNTED.containsKey(self)) return;
                                }
                                View c = contentOf(self);
                                if (c == null) return;
                                android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
                                int w = c.getWidth() > 0 ? c.getWidth()
                                        : c.getLayoutParams() == null ? 0 : c.getLayoutParams().width;
                                int hh = c.getHeight() > 0 ? c.getHeight()
                                        : c.getLayoutParams() == null ? 0 : c.getLayoutParams().height;
                                // 只有「像一页 / 一整块面板」的才收 Dock：
                                //   ① 整宽 + 够高（底部弹层），② 或者又宽又高（对话框）。
                                // 高度线 22%→14%：首页「＋」创建面板/「≡」更多
                                // 面板只有四五条选项，不到屏高四分之一，以前整条
                                // 被过滤掉、Dock 不收（用户 2026-12-19 05:33/05:35）。
                                boolean sheet = w >= dm.widthPixels * 0.80f
                                        && hh >= dm.heightPixels * 0.14f;
                                boolean dialog = w >= dm.widthPixels * 0.40f
                                        && hh >= dm.heightPixels * 0.40f;
                                // 锚定下拉菜单（头像页「＋」创建菜单、搜索页
                                // 右上角收藏菜单一类）：宽不到整屏、高不到
                                // 对话框线，上面两闸都过不了。菜单形态闸：
                                // 宽 ≥45% 屏宽、高 ≥12% 屏高，且内容里至少
                                // 3 行可见文字/可点行——小气泡/工具提示只有
                                // 一行文字，不会误记。
                                boolean menu = !sheet && !dialog
                                        && w >= dm.widthPixels * 0.45f
                                        && hh >= dm.heightPixels * 0.12f
                                        && menuRows(c) >= 3;
                                if (sheet || dialog || menu) {
                                    Glass.log("Dock:Instagram 弹层记账 "
                                            + w + "x" + hh + " 屏=" + dm.widthPixels
                                            + "x" + dm.heightPixels
                                            + (menu ? "（锚定菜单）" : ""));
                                    countPopup(self, a);
                                } else if (attempt[0] >= 3
                                        && w >= dm.widthPixels * 0.5f
                                        && hh >= dm.heightPixels * 0.08f) {
                                    Glass.log("Dock:Instagram 弹层近失未记账 "
                                            + w + "x" + hh + " 屏=" + dm.widthPixels
                                            + "x" + dm.heightPixels);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    };
                    if (v != null) v.post(measure);
                    android.os.Handler mh =
                            new android.os.Handler(android.os.Looper.getMainLooper());
                    mh.postDelayed(measure, 48L);
                    mh.postDelayed(measure, 160L);
                } catch (Throwable ignored) {
                }
            }
        };
        XC_MethodHook gone = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object self = param.thisObject;
                    boolean counted;
                    synchronized (COUNTED) { counted = COUNTED.remove(self) != null; }
                    if (!counted) return;
                    Activity a = activityOfParam(param);
                    if (a == null) return;
                    InstagramDockController.onPopupDismissed(a);
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            Class<?> pw = android.widget.PopupWindow.class;
            for (String m : new String[]{"showAtLocation", "showAsDropDown"}) {
                XposedBridge.hookAllMethods(pw, m, shown);
            }
            XposedBridge.hookAllMethods(pw, "dismiss", gone);
            Class<?> dlg = android.app.Dialog.class;
            XposedBridge.hookAllMethods(dlg, "show", shown);
            XposedBridge.hookAllMethods(dlg, "dismiss", gone);
            XposedBridge.hookAllMethods(dlg, "hide", gone);
            Glass.log("Dock:已挂上弹层 / 对话框监听");
        } catch (Throwable t) {
            Glass.warn("Dock:挂弹层监听失败 " + t);
        }
    }

    /** 弹层的内容 View（PopupWindow / Dialog 都走这里）。 */
    private static View contentOf(Object self) {
        try {
            if (self instanceof android.widget.PopupWindow) {
                return ((android.widget.PopupWindow) self).getContentView();
            }
            if (self instanceof android.app.Dialog) {
                Window w = ((android.app.Dialog) self).getWindow();
                return w == null ? null : w.getDecorView();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void countPopup(Object self, Activity a) {
        if (self == null || a == null) return;
        synchronized (COUNTED) {
            if (COUNTED.containsKey(self)) return;
            COUNTED.put(self, Boolean.TRUE);
        }
        InstagramDockController.onPopupShown(a, contentOf(self));
    }

    /** 锚定菜单形态：内容里可见文字行数（创建/收藏菜单四五行选项；
     *  小气泡/工具提示只有一行）。预算封顶，数到 3 就够判。 */
    private static int menuRows(View root) {
        int rows = 0;
        try {
            java.util.ArrayDeque<View> q = new java.util.ArrayDeque<View>();
            q.add(root);
            int budget = 300;
            while (!q.isEmpty() && budget-- > 0 && rows < 3) {
                View v = q.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v instanceof android.widget.TextView) {
                    CharSequence t = ((android.widget.TextView) v).getText();
                    if (t != null && t.length() > 0
                            && v.getWidth() > 0 && v.getHeight() > 0) {
                        rows++;
                    }
                }
                if (v instanceof android.view.ViewGroup) {
                    android.view.ViewGroup g = (android.view.ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        q.add(g.getChildAt(i));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return rows;
    }

    /** 从 PopupWindow / Dialog 的参数里找出它挂在哪个页面上。 */
    private static Activity activityOfParam(XC_MethodHook.MethodHookParam param) {
        try {
            Object self = param.thisObject;
            if (self instanceof android.app.Dialog) {
                return InstagramDockController.activityOf(((android.app.Dialog) self).getContext());
            }
            if (self instanceof android.widget.PopupWindow && param.args != null) {
                for (int i = 0; i < param.args.length; i++) {
                    if (param.args[i] instanceof View) {
                        Activity a = InstagramDockController.activityOf(
                                ((View) param.args[i]).getContext());
                        if (a != null) return a;
                    }
                }
                try {
                    View content = ((android.widget.PopupWindow) self).getContentView();
                    if (content != null) {
                        return InstagramDockController.activityOf(content.getContext());
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 把窗口的导航栏颜色截下来。
     *
     * QQ 切到联系人 / 动态这两个 tab 时会自己调 setNavigationBarColor 把不透明底色写回去，
     * 我们靠轮询每 200ms 再压回透明，中间那一段就是用户看到的"导航栏还挂着一条背景"。
     * 这里在它写进去之前改成透明：宿主写多少次都无所谓，窗口上永远是透的。
     */
    private static void hookWindowColors() {
        try {
            Class<?> phone = Class.forName("com.android.internal.policy.PhoneWindow");
            XposedBridge.hookAllMethods(phone, "setNavigationBarColor", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof Window)) return;
                        Window w = (Window) param.thisObject;
                        if (InstagramDockController.wantsTransparentNav(w)) {
                            param.args[0] = Color.TRANSPARENT;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedBridge.hookAllMethods(phone, "setNavigationBarDividerColor", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof Window)) return;
                        Window w = (Window) param.thisObject;
                        if (InstagramDockController.wantsTransparentNav(w)) {
                            param.args[0] = Color.TRANSPARENT;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            // 导航栏「背景一下出现一下消失」的根在半空：宿主每次换页都会把
            // SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION 清掉，清掉之后窗口不再画到导航栏下面，
            // 系统就拿窗口底色把那一条补上 —— 看起来就是底下闪出一条色带，
            // 同时底栏几何量到的高度跟着变，Dock 也跟着一闪一闪。
            // 我们每 200ms 轮询补一次 flag，永远补不过宿主自己那一帧，所以直接在它写之前改掉。
            XposedBridge.hookAllMethods(android.view.View.class, "setSystemUiVisibility",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (!(param.thisObject instanceof android.view.View)) return;
                                if (param.args == null || param.args.length != 1
                                        || !(param.args[0] instanceof Integer)) return;
                                android.view.View v = (android.view.View) param.thisObject;
                                Activity act = InstagramDockController.activityOf(v.getContext());
                                if (act == null) return;
                                Window w = act.getWindow();
                                if (w == null || w.getDecorView() != v) return;
                                if (!InstagramDockController.wantsTransparentNav(w)) return;
                                int flags = (Integer) param.args[0];
                                int want = flags
                                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                                if (want != flags) param.args[0] = want;
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            // 系统的「导航栏对比度保护」会给透明导航栏垫一层半透明灰，看着就是没透，
            // 而且它会在宿主每次设颜色时又被打开。这里一并按住。
            if (Build.VERSION.SDK_INT >= 29) {
                XposedBridge.hookAllMethods(phone, "setNavigationBarContrastEnforced",
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                try {
                                    if (!(param.thisObject instanceof Window)) return;
                                    Window w = (Window) param.thisObject;
                                    if (InstagramDockController.wantsTransparentNav(w)) {
                                        param.args[0] = false;
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
            }
            Glass.log("Dock:已接管窗口导航栏颜色");
        } catch (Throwable t) {
            Glass.warn("Dock:挂导航栏颜色失败 " + t);
        }
    }

    private static Object currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            return m.invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }
}
