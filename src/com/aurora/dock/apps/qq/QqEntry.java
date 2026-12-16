package com.aurora.dock.apps.qq;

import android.app.Activity;
import android.app.Application;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import java.lang.reflect.Method;

import com.aurora.dock.Glass;
import com.aurora.dock.IsoDock;
import com.aurora.dock.SettingsSync;
import com.aurora.dock.DockPrefs;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * QQ 入口：只做底部 Dock，页面识别与适配在 QqDockController。
 *
 * 注入这件事的坑都在这儿：
 *   1. LSPosed 只有把 QQ 勾进作用域（scope.list / 推荐应用）才会加载本模块进 QQ 进程 ——
 *      没勾的话这个类根本不会被执行，日志里一行都不会有；
 *   2. Application.onCreate 的钩子有可能装晚（QQ 的 Application 已经建好），
 *      那就收不到回调 —— 所以这里额外用 ActivityThread.currentApplication() 反射补一次，
 *      并且在每个 Activity.onCreate 里再兜一次，保证设置同步通道一定挂上；
 *   3. 只 hook 帧类（Activity / Application），QQ 改版改不到系统类，类名对不上顶多是不接管，
 *      不会把宿主弄崩。
 */
public final class QqEntry {

    public static final String HOST = "com.tencent.mobileqq";

    /** 最近 resumed 的 Activity：用来判断"上面是不是又压了一页"（QQ 的头像侧栏就是这种）。 */
    private static volatile java.lang.ref.WeakReference<Activity> TOP =
            new java.lang.ref.WeakReference<Activity>(null);

    private static volatile boolean appHooksDone = false;
    private static volatile boolean lifecycleHooked = false;

    private QqEntry() {
    }

    public static void install(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Glass.log("QQ 入口已加载：Aurora Dock " + Glass.ver()
                    + "（进程 " + lp.processName + "）");
        } catch (Throwable ignored) {
        }

        // 只处理主进程。QQ 有 :qzone / :MSF 等一堆子进程，没必要全挂一遍。
        try {
            // 只处理主进程：底栏只在主进程里，子进程（:MSF / :qzone / :video ...）挂了也白挂。
            if (lp.processName != null && !HOST.equals(lp.processName)) {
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
                Glass.log("QQ:模块路径 " + value);
            }
        } catch (Throwable ignored) {
        }

        hookApplicationCreate();
        hookActivities();
        hookStarts();
        hookWindowColors();
        hookPopups();
        hookCoverLayers();

        // 模块可能加载得比 Application 建好还晚：直接补挂一次。
        try {
            Object app = currentApplication();
            if (app instanceof Application) {
                attachToApplication((Application) app);
            }
        } catch (Throwable t) {
            Glass.warn("QQ:补挂 Application 失败 " + t);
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
                        if (!HOST.equals(app.getPackageName())) return;
                        attachToApplication(app);
                    } catch (Throwable t) {
                        Glass.warn("QQ:Application.onCreate 处理失败 " + t);
                    }
                }
            });
            Glass.log("QQ:已挂上 Application.onCreate");
        } catch (Throwable t) {
            Glass.warn("QQ:挂 Application.onCreate 失败 " + t);
        }
    }

    /** 设置同步通道 + 系统生命周期回调，整个进程只挂一次。 */
    private static void attachToApplication(final Application app) {
        try {
            SettingsSync.register(app);
            // 0.2.12：Provider 通道补一次设置同步，冷启动就有日志开关。
            DockPrefs.syncFromModule(app);
            Glass.setVerbose(DockPrefs.logEnabled(app));
        } catch (Throwable t) {
            Glass.warn("QQ:设置同步通道挂载失败 " + t);
        }
        if (lifecycleHooked) return;
        lifecycleHooked = true;
        try {
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity a, Bundle b) {
                    try {
                        if (!HOST.equals(a.getPackageName())) return;
                        QqDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-create", "QQ:onCreate 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityStarted(Activity a) {
                    try {
                        if (!HOST.equals(a.getPackageName())) return;
                        // 聊天 / 群聊这类页面一起来就先收 Dock，不等它们 onResume。
                        QqDockController.onPageStarted(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-start", "QQ:onStart 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityResumed(Activity a) {
                    try {
                        if (!HOST.equals(a.getPackageName())) return;
                        noteResumed(a);
                        QqDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-resume", "QQ:onResume 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityPaused(Activity a) {
                    try {
                        if (!HOST.equals(a.getPackageName())) return;
                        QqDockController.pause(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-pause", "QQ:onPause 处理失败 " + t);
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
                        if (!HOST.equals(a.getPackageName())) return;
                        QqDockController.detach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-destroy", "QQ:onDestroy 处理失败 " + t);
                    }
                }
            });
            Glass.log("QQ:已挂上系统生命周期回调");
        } catch (Throwable t) {
            lifecycleHooked = false;
            Glass.warn("QQ:注册生命周期回调失败 " + t);
        }
    }

    static void noteResumed(Activity a) {
        if (a == null) return;
        TOP = new java.lang.ref.WeakReference<Activity>(a);
    }

    /** 当前最上面那一页（可能为 null）。 */
    public static Activity topActivity() {
        java.lang.ref.WeakReference<Activity> ref = TOP;
        return ref == null ? null : ref.get();
    }

    /**
     * 直接 hook Activity 的几个生命周期方法。
     *
     * 生命周期回调是主通道；这里再挂一层是因为 QQ 有些页面（尤其别名 Activity）在部分机型上
     * 不走 registerActivityLifecycleCallbacks 的顺序，多一条腿更稳，两次 attach 是幂等的。
     */
    private static void hookActivities() {
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !HOST.equals(a.getPackageName())) return;
                        String name = a.getClass().getName();
                        if (name.contains("Splash")) Glass.log("QQ:Activity resume " + name);
                        noteResumed(a);
                        QqDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-resume", "QQ:onResume 钩子失败 " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(Activity.class, "onStart", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !HOST.equals(a.getPackageName())) return;
                        QqDockController.onPageStarted(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-start", "QQ:onStart 钩子失败 " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(Activity.class, "onPause", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !HOST.equals(a.getPackageName())) return;
                        QqDockController.pause(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-pause", "QQ:onPause 钩子失败 " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(Activity.class, "onDestroy", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Activity a = (Activity) param.thisObject;
                        if (a == null || !HOST.equals(a.getPackageName())) return;
                        QqDockController.detach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-destroy", "QQ:onDestroy 钩子失败 " + t);
                    }
                }
            });
            Glass.log("QQ:已挂上 Activity 生命周期钩子");
        } catch (Throwable t) {
            Glass.warn("QQ:挂 Activity 钩子失败 " + t);
        }
    }

    /**
     * 「发车那一刻就先收」。
     *
     * 点会话进聊天页时，QQ 先 startActivity，再走页面栈、再转场；等新页面的 onStart 回调
     * 已经是几百毫秒之后了，那段时间 Dock 一直挂在主界面上（用户报的"进聊天收得不及时"）。
     * 这里在 startActivity 的入口就把主界面的 Dock 收掉，转场开始时玻璃已经不在画面里。
     *
     * 只收不锁：万一这个 Intent 最后没起来，QqDockController 那边有兜底会把玻璃放回来。
     */
    private static void hookStarts() {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object self = param.thisObject;
                    if (!(self instanceof Activity)) return;
                    Activity a = (Activity) self;
                    if (!HOST.equals(a.getPackageName())) return;
                    QqDockController.onLeaving(a);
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
            Glass.log("QQ:已挂上 startActivity 钩子");
        } catch (Throwable t) {
            Glass.warn("QQ:挂 startActivity 钩子失败 " + t);
        }
    }

    /**
     * 弹层 / 对话框：掀起来就收 Dock，关掉再放回来。
     *
     * 为什么非挂不可：QQ 的头像侧栏、个人中心这些界面在很多版本里是**独立 window**
     * （PopupWindow / Dialog / 自己 addView 的窗口），主界面视图树里根本没有它们 ——
     * 采样、类名、几何全看不见，"点了头像 Dock 不收起"怎么改采样都修不掉。
     * 这两个类都是系统类，QQ 改版改不到，挂上去就一直有效。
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
                    if (a == null || !HOST.equals(a.getPackageName())) return;
                    // 弹层在 show 之后还没量出尺寸，等一帧再看：小菜单、长按气泡不该收 Dock，
                    // 头像侧栏 / 个人中心这种整页的才收。
                    View v = contentOf(self);
                    if (v == null) {
                        countPopup(self, a);
                        return;
                    }
                    v.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                View c = contentOf(self);
                                if (c == null) return;
                                android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
                                if (c.getWidth() >= dm.widthPixels * 0.40f
                                        || c.getHeight() >= dm.heightPixels * 0.30f) {
                                    countPopup(self, a);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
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
                    QqDockController.onPopupDismissed(a);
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
            Glass.log("QQ:已挂上弹层 / 对话框监听");
        } catch (Throwable t) {
            Glass.warn("QQ:挂弹层监听失败 " + t);
        }
    }

    /**
     * 头像侧栏 / 抽屉这类「主界面里的一层 View」。
     *
     * 很多 QQ 版本不用 PopupWindow，也不换 Activity：侧栏就是主界面上一个
     * 带 SettingMe / Drawer 特征的 View，点一下 setVisibility(VISIBLE) 推出来。
     * 等几何采样认到要 200ms + 两轮去抖，用户看到的就是「点了头像 Dock 还在」。
     * 这里直接盯 setVisibility：它一显示就收，一隐藏就放回来。
     */
    private static final java.util.WeakHashMap<Class<?>, Boolean> COVER_CLASS =
            new java.util.WeakHashMap<Class<?>, Boolean>();

    private static void hookCoverLayers() {
        try {
            XposedBridge.hookAllMethods(View.class, "setVisibility", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object self = param.thisObject;
                        if (!(self instanceof View)) return;
                        if (param.args == null || param.args.length < 1) return;
                        Object arg = param.args[0];
                        if (!(arg instanceof Integer)) return;
                        View v = (View) self;
                        Class<?> cls = v.getClass();
                        Boolean cached;
                        synchronized (COVER_CLASS) { cached = COVER_CLASS.get(cls); }
                        if (cached == null) {
                            String cn = cls.getName().toLowerCase(java.util.Locale.ROOT);
                            cached = cn.contains("settingme") || cn.contains("drawer")
                                    || cn.contains("sidebar") || cn.contains("slidepanel")
                                    || cn.contains("slidingmenu") || cn.contains("sidepanel")
                                    || cn.contains("sideslip") || cn.contains("leftpanel")
                                    || cn.contains("personalcenter");
                            synchronized (COVER_CLASS) { COVER_CLASS.put(cls, cached); }
                        }
                        if (!cached) return;
                        Activity a = activityOf(v);
                        if (a == null || !HOST.equals(a.getPackageName())) return;
                        QqDockController.onCoverLayer(a, v, ((Integer) arg) == View.VISIBLE);
                    } catch (Throwable ignored) {
                    }
                }
            });
            hookDrawerLayout();
            Glass.log("QQ:已挂上侧栏 / 抽屉层监听");
        } catch (Throwable t) {
            Glass.warn("QQ:挂侧栏层监听失败 " + t);
        }
    }

    /**
     * 标准 DrawerLayout 的 openDrawer / closeDrawer。
     *
     * 用户报的那一页（点头像、消息列表右滑）在 QQ 的新版本里就是一个抽屉，
     * 但它压在底栏下面，几何采样摸不到；可见性事件又会被打开动画刷好几次。
     * openDrawer 是宿主自己说「我把抽屉打开了」，这一条最干脆：打开就收，关掉才放。
     */
    private static void hookDrawerLayout() {
        String[] names = {
                "androidx.drawerlayout.widget.DrawerLayout",
                "android.support.v4.widget.DrawerLayout",
        };
        for (String name : names) {
            Class<?> c;
            try {
                c = Class.forName(name);
            } catch (Throwable ignored) {
                continue;
            }
            XC_MethodHook opened = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View)) return;
                        Activity a = activityOf((View) param.thisObject);
                        if (a == null || !HOST.equals(a.getPackageName())) return;
                        QqDockController.onDrawerState(a, true);
                    } catch (Throwable ignored) {
                    }
                }
            };
            XC_MethodHook closed = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View)) return;
                        Activity a = activityOf((View) param.thisObject);
                        if (a == null || !HOST.equals(a.getPackageName())) return;
                        QqDockController.onDrawerState(a, false);
                    } catch (Throwable ignored) {
                    }
                }
            };
            try {
                XposedBridge.hookAllMethods(c, "openDrawer", opened);
                XposedBridge.hookAllMethods(c, "closeDrawer", closed);
                XposedBridge.hookAllMethods(c, "closeDrawers", closed);
            } catch (Throwable ignored) {
            }
        }
    }

    private static Activity activityOf(View view) {
        try {
            android.content.Context c = view.getContext();
            while (c instanceof android.content.ContextWrapper) {
                if (c instanceof Activity) return (Activity) c;
                c = ((android.content.ContextWrapper) c).getBaseContext();
            }
            if (c instanceof Activity) return (Activity) c;
        } catch (Throwable ignored) {
        }
        return null;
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
        QqDockController.onPopupShown(a);
    }

    /** 从 PopupWindow / Dialog 的参数里找出它挂在哪个页面上。 */
    private static Activity activityOfParam(XC_MethodHook.MethodHookParam param) {
        try {
            Object self = param.thisObject;
            if (self instanceof android.app.Dialog) {
                return QqDockController.activityOf(((android.app.Dialog) self).getContext());
            }
            if (self instanceof android.widget.PopupWindow && param.args != null) {
                for (int i = 0; i < param.args.length; i++) {
                    if (param.args[i] instanceof View) {
                        Activity a = QqDockController.activityOf(
                                ((View) param.args[i]).getContext());
                        if (a != null) return a;
                    }
                }
                try {
                    View content = ((android.widget.PopupWindow) self).getContentView();
                    if (content != null) {
                        return QqDockController.activityOf(content.getContext());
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
                        if (QqDockController.wantsTransparentNav(w)) {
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
                        if (QqDockController.wantsTransparentNav(w)) {
                            param.args[0] = Color.TRANSPARENT;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            // 通用层早就有的两道钩子，QQ 专属入口一直没补（用户 02:10 又报动态/联系人
            // 导航栏底色、频道底色）：宿主换页时把 LAYOUT_HIDE_NAVIGATION 清掉，窗口就
            // 不再画到导航栏下面，系统拿窗口底色补那一条；对比度保护被重新打开时，
            // 透明导航栏上又垫一层半透明灰。轮询 applyNavBar 每 200ms 补一次永远慢
            // 宿主一帧，直接在它写之前改掉，和通用层同口径。
            XposedBridge.hookAllMethods(View.class, "setSystemUiVisibility",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (!(param.thisObject instanceof View)) return;
                                if (param.args == null || param.args.length != 1
                                        || !(param.args[0] instanceof Integer)) return;
                                View v = (View) param.thisObject;
                                Activity act = QqDockController.activityOf(v.getContext());
                                if (act == null) return;
                                Window w = act.getWindow();
                                if (w == null || w.getDecorView() != v) return;
                                if (!QqDockController.wantsTransparentNav(w)) return;
                                int flags = (Integer) param.args[0];
                                int want = flags
                                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                                if (want != flags) param.args[0] = want;
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                XposedBridge.hookAllMethods(phone, "setNavigationBarContrastEnforced",
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                try {
                                    if (!(param.thisObject instanceof Window)) return;
                                    Window w = (Window) param.thisObject;
                                    if (QqDockController.wantsTransparentNav(w)) {
                                        param.args[0] = false;
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
            }
            Glass.log("QQ:已接管窗口导航栏颜色");
        } catch (Throwable t) {
            Glass.warn("QQ:挂导航栏颜色失败 " + t);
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
