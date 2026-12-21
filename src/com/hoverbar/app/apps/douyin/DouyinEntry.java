package com.hoverbar.app.apps.douyin;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.IsoDock;
import com.hoverbar.app.LogBus;
import com.hoverbar.app.SettingsSync;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.lang.ref.WeakReference;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 抖音入口最小接线：主进程闸、模块路径、设置同步、生命周期
 * attach/pause/destroy。自家无播放器钩子，启动不阻塞封面。
 */
public final class DouyinEntry {

    private static boolean appHooksDone;
    private static boolean lifecycleHooked;
    private static boolean appAttached;
    private static WeakReference<Activity> TOP;

    private DouyinEntry() {
    }

    public static Activity topActivity() {
        return TOP == null ? null : TOP.get();
    }

    /** 由 WxEntry 按包名分发进来。 */
    public static void install(XC_LoadPackage.LoadPackageParam lp) {
        try {
            if (!Glass.verbose() && DockPrefs.moduleLogEnabled()) Glass.setVerbose(true);
        } catch (Throwable ignored) {
        }
        try {
            Glass.log("入口已加载：HoverBar " + Glass.ver()
                    + "（进程 " + lp.processName + " · 日志 "
                    + (Glass.verbose() ? "开" : "关") + "）");
            alwaysDirect("[" + Glass.procTag() + "] Dock:入口心跳 进程="
                    + lp.processName + " 文件开关=" + (Glass.verbose() ? "开" : "关/读不到"));
        } catch (Throwable ignored) {
        }
        try {
            if (lp.processName != null && !lp.processName.equals(lp.packageName)) {
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field field = lp.getClass().getField("modulePath");
            Object value = field.get(lp);
            if (value instanceof String
                    && ((String) value).toLowerCase().endsWith(".apk")) {
                IsoDock.setModulePath((String) value);
                Glass.log("Dock:模块路径 " + value);
            }
        } catch (Throwable ignored) {
        }
        long hookT0 = SystemClock.uptimeMillis();
        Glass.log("抖音:自家入口装钩耗时="
                + (SystemClock.uptimeMillis() - hookT0) + "ms（无播放器钩子）");
        hookApplicationCreate();
        hookTouch();
        try {
            Object app = currentApplication();
            if (app instanceof Application) attachToApplication((Application) app);
        } catch (Throwable t) {
            Glass.warn("抖音:补挂 Application 失败 " + t);
        }
    }


    /**
     * 心跳直发（2026-12-21 最新日志 01:15:43 上传、内容只到 00:44，
     * 抖音整份只有一行非主页活动、无入口心跳/主页 attach/认栏/抖音树）：
     * 装载时 Application 还没建，LogBus.writeAlways 拿不到 Context
     * 静默丢弃——电信 0.2.55 已改借 system context 直发，抖音入口
     * 还走旧路。照电信口径：system context 直发进系统队列，
     * 拿不到/发失败才退回 writeAlways。只动 apps/douyin。
     */
    private static void alwaysDirect(String line) {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            Object ctx = thread == null ? null
                    : at.getMethod("getSystemContext").invoke(thread);
            if (ctx instanceof android.content.Context) {
                String text = line.length() > 500 ? line.substring(0, 500) : line;
                android.content.Intent intent =
                        new android.content.Intent("com.hoverbar.app.LOG");
                intent.setClassName(Glass.PKG, Glass.PKG + ".LogReceiver");
                intent.addFlags(android.content.Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                intent.putExtra("lines", "I " + text);
                ((android.content.Context) ctx).sendBroadcast(intent);
                return;
            }
        } catch (Throwable ignored) {
        }
        LogBus.writeAlways(line);
    }

    private static Object currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            return at.getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean touchHooked;

    /** 触摸旁观：视频上滑收起/回滑展开，只看不拦。 */
    private static void hookTouch() {
        if (touchHooked) return;
        touchHooked = true;
        try {
            XposedHelpers.findAndHookMethod(Activity.class,
                    "dispatchTouchEvent", android.view.MotionEvent.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(
                                MethodHookParam param) {
                            try {
                                if (param.thisObject instanceof Activity
                                        && param.args.length > 0
                                        && param.args[0] instanceof
                                        android.view.MotionEvent) {
                                    DouyinDockController.onHostTouch(
                                            (Activity) param.thisObject,
                                            (android.view.MotionEvent)
                                                    param.args[0]);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
        } catch (Throwable t) {
            Glass.warn("抖音:挂触摸旁观失败 " + t);
        }
    }

    private static void hookApplicationCreate() {
        if (appHooksDone) return;
        appHooksDone = true;
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object self = param.thisObject;
                                if (self instanceof Application) {
                                    attachToApplication((Application) self);
                                }
                            } catch (Throwable t) {
                                Glass.warn("抖音:Application.onCreate 处理失败 " + t);
                            }
                        }
                    });
        } catch (Throwable t) {
            Glass.warn("抖音:挂 Application.onCreate 失败 " + t);
        }
    }

    /** 设置同步通道 + 生命周期回调，整个进程只挂一次。 */
    private static void attachToApplication(final Application app) {
        // 2026-12-20 真机日志：入口心跳/设置已同步在 20 秒内重复 7 次，
        // 抖音插件框架反复建 Application、onCreate 钩子反复进这里，
        // 每次都多注册一个设置接收器+发一轮设置请求，广播洪水拖主线程、
        // 认栏重试链被饿。进程内只全量挂一次，后续只补挂当前活动。
        if (appAttached) {
            try {
                Activity current = currentActivity();
                if (current != null) {
                    TOP = new WeakReference<>(current);
                    DouyinDockController.attach(current);
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        appAttached = true;
        try {
            SettingsSync.register(app);
        } catch (Throwable t) {
            Glass.warn("抖音:设置同步通道挂载失败 " + t);
        }
        try {
            boolean synced = DockPrefs.syncFromModule(app);
            Glass.setVerbose(DockPrefs.logEnabled(app));
            Glass.log("Dock:设置已同步（日志 " + (Glass.verbose() ? "开" : "关") + "）");
            LogBus.writeAlways("[" + Glass.procTag() + "] Dock:入口心跳 设置同步="
                    + (synced ? "有更新" : "无更新/读不到")
                    + " 日志=" + (Glass.verbose() ? "开" : "关"));
        } catch (Throwable t) {
            Glass.warn("抖音:设置同步失败 " + t);
        }
        try {
            SettingsSync.requestSettings(app);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    SettingsSync.requestSettings(app);
                } catch (Throwable ignored) {
                }
            }, 3000L);
        } catch (Throwable ignored) {
        }
        if (lifecycleHooked) return;
        lifecycleHooked = true;
        try {
            app.registerActivityLifecycleCallbacks(
                    new Application.ActivityLifecycleCallbacks() {
                        @Override
                        public void onActivityCreated(Activity a, Bundle b) {
                            DouyinDockController.attach(a);
                        }

                        @Override
                        public void onActivityStarted(Activity a) {
                            DouyinDockController.attach(a);
                        }

                        @Override
                        public void onActivityResumed(Activity a) {
                            TOP = new WeakReference<>(a);
                            DouyinDockController.attach(a);
                        }

                        @Override
                        public void onActivityPaused(Activity a) {
                            DouyinDockController.onPause(a);
                        }

                        @Override
                        public void onActivityStopped(Activity a) {
                        }

                        @Override
                        public void onActivitySaveInstanceState(Activity a, Bundle b) {
                        }

                        @Override
                        public void onActivityDestroyed(Activity a) {
                            DouyinDockController.onDestroy(a);
                        }
                    });
        } catch (Throwable t) {
            lifecycleHooked = false;
            Glass.warn("抖音:注册生命周期回调失败 " + t);
        }
        // 生命周期回调注册时主页可能已经 resumed（冷启动时序竞态），
        // 那样 created/resumed 都不会再来、Dock 永远不挂。补挂当前活动。
        try {
            Activity current = currentActivity();
            if (current != null) {
                TOP = new WeakReference<>(current);
                DouyinDockController.attach(current);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 反射 ActivityThread 取当前 resumed 活动（补挂用，失败返回 null）。 */
    private static Activity currentActivity() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            java.lang.reflect.Field f = at.getDeclaredField("mActivities");
            f.setAccessible(true);
            java.util.Map<?, ?> activities = (java.util.Map<?, ?>) f.get(thread);
            for (Object record : activities.values()) {
                java.lang.reflect.Field paused = record.getClass().getDeclaredField("paused");
                paused.setAccessible(true);
                if (paused.getBoolean(record)) continue;
                java.lang.reflect.Field actField =
                        record.getClass().getDeclaredField("activity");
                actField.setAccessible(true);
                Object act = actField.get(record);
                if (act instanceof Activity) return (Activity) act;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
