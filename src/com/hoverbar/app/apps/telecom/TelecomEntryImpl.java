/*
 * 电信入口实现（2026-12-21 从 TelecomEntry 拆出）：全部钩子/心跳/
 * 框架接线都在这里，极小入口 TelecomEntry 只写装载标记就返回，
 * 本类不被直接引用、类验证不连带装载。电信能打开后再逐段反射
 * 装载本类加回钩子定位崩点。
 */
package com.hoverbar.app.apps.telecom;

import com.hoverbar.app.Hooks;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hosts;
import com.hoverbar.app.IsoDock;
import com.hoverbar.app.LogBus;

import android.app.Activity;
import android.app.Application;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import java.lang.reflect.Method;


/**
 * 宿主入口：微信 / QQ 以外的那些 App（Instagram / YouTube 等）。
 *
 * 这些 App 的底栏各写各的，所以识别交给 TelecomDockController 走几何 + 结构；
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
public final class TelecomEntryImpl {

    // 类装载标记由极小入口 TelecomEntry 静态初始化打，本类被反射装载时不再重复。


    private static volatile boolean appHooksDone = false;
    private static volatile Thread.UncaughtExceptionHandler CRASH_HANDLER;
    private static volatile String PROCESS_NAME = "?";
    /** 装载时 Application 还没建、LogBus 广播拿不到 Context，心跳先排队，
     *  attachToApplication 时补发——2026-12-20 13:58 电信点开闪退，日志
     *  13:58:32 上传整份无电信段：入口心跳和崩溃栈都走 writeAlways 广播，
     *  Context 为空就静默丢弃，普通日志还有 1.2 秒缓冲，点开就崩全丢。 */
    private static final java.util.List<String> PENDING_ALWAYS =
            new java.util.ArrayList<String>();
    private static volatile boolean appMilestoneSent = false;
    private static volatile boolean activityMilestoneSent = false;

    /**
     * 心跳直发（2026-12-20 20:44 电信还是闪退，最新日志 20:42:03 上传
     * 整份电信零行）：fdde848 的排队补发要等 attachToApplication，崩在
     * Application 建好之前（构造/attachBaseContext/静态初始化）队列随
     * 进程一起没，心跳和栈都进不了 device-log.txt。现在装载当刻就借
     * ActivityThread 的 system context 把广播先送进系统队列——发送方
     * uid 仍是宿主进程的，接收端 ReceiverGuard 按 uid 认宿主照常放行；
     * 广播入队后宿主进程马上死也不丢。system context 拿不到/发失败
     * 才退回排队等 Application 建好补发。
     */
    /** 二分标记：LSPosed 日志 + 借 system context 直发 device-log
     *  双写，不依赖 Glass/LogBus/Application，进程马上死广播也已入队。 */
    private static void bisectMark(String what, String process) {
        try {
            String proc = process;
            if (proc == null) {
                try {
                    proc = String.valueOf(Class.forName("android.app.ActivityThread")
                            .getMethod("currentProcessName").invoke(null));
                } catch (Throwable ignored) {
                    proc = "?";
                }
            }
            String line = "[电信] Dock:" + what + " 进程=" + proc;
            try {
                Glass.log(line);
            } catch (Throwable ignored) {
            }
            sendDirect(systemContext(), line);
        } catch (Throwable ignored) {
        }
    }

    private static void always(String line) {
        try {
            Object app = currentApplication();
            if (app != null) {
                flushPendingAlways();
                LogBus.writeAlways(line);
                return;
            }
            if (sendDirect(systemContext(), line)) return;
            synchronized (PENDING_ALWAYS) {
                if (PENDING_ALWAYS.size() < 20) PENDING_ALWAYS.add(line);
            }
        } catch (Throwable ignored) {
        }
    }

    /** ActivityThread 的 system context：Application 还没建时也存在。 */
    private static android.content.Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread == null) return null;
            Object ctx = at.getMethod("getSystemContext").invoke(thread);
            return ctx instanceof android.content.Context
                    ? (android.content.Context) ctx : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 与 LogBus.writeAlways 同一条显式广播，只是 Context 由调用方给。 */
    private static boolean sendDirect(android.content.Context ctx, String line) {
        if (ctx == null || line == null) return false;
        try {
            String text = line.length() > 500 ? line.substring(0, 500) : line;
            android.content.Intent intent =
                    new android.content.Intent("com.hoverbar.app.LOG");
            intent.setClassName("com.hoverbar.app", "com.hoverbar.app.LogReceiver");
            intent.addFlags(android.content.Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            intent.putExtra("lines", "I " + text);
            ctx.sendBroadcast(intent);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void flushPendingAlways() {
        flushPendingAlways(null);
    }

    private static void flushPendingAlways(android.content.Context hint) {
        java.util.List<String> pending;
        synchronized (PENDING_ALWAYS) {
            if (PENDING_ALWAYS.isEmpty()) return;
            pending = new java.util.ArrayList<String>(PENDING_ALWAYS);
            PENDING_ALWAYS.clear();
        }
        for (String line : pending) {
            try {
                if (hint != null && sendDirect(hint, line)) continue;
                LogBus.writeAlways(line);
            } catch (Throwable ignored) { }
        }
    }

    private static volatile boolean attachHooked = false;
    private static volatile boolean attachMilestoneSent = false;

    /**
     * Application.attach 钩子：宿主 attachBaseContext 和 onCreate 之前
     * 就能拿到宿主 base context。排队心跳在这里补发、打 attach 里程碑，
     * 崩在 attachBaseContext/onCreate 里日志也能看出崩在哪一步之后；
     * 崩溃 handler 也在这里再包一次（宿主静态初始化后装的 handler
     * 覆盖装载时那份时，这里补回来）。
     */
    private static void hookApplicationAttach() {
        if (attachHooked) return;
        attachHooked = true;
        try {
            Hooks.hook(Hooks.method(Application.class, "attach", android.content.Context.class)).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (args == null || args.length < 1
                                || !(args[0]
                                        instanceof android.content.Context)) {
                            break Before;
                        }
                        android.content.Context base =
                                (android.content.Context) args[0];
                        if (!TelecomAssets.PKG.equals(base.getPackageName())) {
                            break Before;
                        }
                        installCrashLogger();
                        flushPendingAlways(base);
                        if (!attachMilestoneSent) {
                            attachMilestoneSent = true;
                            sendDirect(base, "[电信] Dock:入口心跳"
                                    + " Application attach 进程=" + PROCESS_NAME);
                            try {
                                Glass.log("[电信] Dock:入口心跳"
                                        + " Application attach 进程="
                                        + PROCESS_NAME);
                            } catch (Throwable ignored2) {
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            });
        } catch (Throwable t) {
            attachHooked = false;
            Glass.warn("Dock:挂 Application.attach 失败 " + t);
        }
    }

    /**
     * 崩溃栈捕获（2026-12-20 用户报电信直接闪退，日志 01:23 上传末条
     * 01:20 贴吧、无电信段未覆盖，无栈没法判根因）：未捕获异常先把栈
     * 分段写进日志再原样交回原 handler，不吞不改宿主崩溃行为。
     * 装载时装一次，Application 建好后再装一次——宿主自家 handler
     * 后装会覆盖装载时那份（微信同坑实证），当前默认不是我们的就包起来。
     * 子进程也装（在子进程 return 之前调用），闪退在哪个进程都留栈。
     */
    private static void installCrashLogger() {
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
                                if (e != null) e.printStackTrace(new java.io.PrintWriter(sw));
                                String stack = "[电信] 电信进程崩溃 process=" + PROCESS_NAME
                                        + " thread=" + (t == null ? "?" : t.getName())
                                        + "\n" + sw;
                                // LSPosed 日志同步落盘，进程马上被原 handler
                                // 杀掉时广播可能还没送出，这条不丢。
                                try { Glass.log(stack); } catch (Throwable ignored2) { }
                                int chunks = 0;
                                for (int i = 0; i < stack.length() && chunks < 6;
                                        i += 450, chunks++) {
                                    always(stack.substring(i,
                                            Math.min(stack.length(), i + 450)));
                                }
                            } catch (Throwable ignored) {
                            }
                            try {
                                if (prev != null) {
                                    prev.uncaughtException(t, e);
                                } else {
                                    // 无原 handler 时按系统默认行为结束进程，
                                    // 只记日志不结束会留僵尸进程像假死。
                                    android.os.Process.killProcess(
                                            android.os.Process.myPid());
                                    System.exit(10);
                                }
                            } catch (Throwable ignored2) {
                                try {
                                    android.os.Process.killProcess(
                                            android.os.Process.myPid());
                                } catch (Throwable ignored3) {
                                }
                            }
                        }
                    };
            CRASH_HANDLER = handler;
            Thread.setDefaultUncaughtExceptionHandler(handler);
        } catch (Throwable ignored) {
        }
    }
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

    private TelecomEntryImpl() {
    }



    /**
     * 由 WxEntry 按包名分发进来。
     *
     * 入口最早期加固（2026-12-21 用户问电信怎么办：0.2.50 能开、
     * 0.2.52 首报闪退，日志整份零行连心跳都没有，崩点在
     * Application 建好之前或模块没装载；位图用户打开过、排除）：
     * 装载第一行先写 LSPosed 日志（不依赖 Context/广播/文件开关，
     * 同步落盘），下份日志能分清「没装载」还是「装载后崩」；
     * 整个 install 全包 try，模块任何异常都不许拖崩宿主——
     * 之前 install 本体没包，某个钩子安装抛错会一路冒泡到
     * 分发层，宿主进程跟着死、且后面的钩子全跳过。
     */
    public static void install(PackageReadyParam lp) {
        // 二分定位（2026-12-21 02:08 用户同意）：电信关作用域不闪、
        // 开着闪，0.2.56 LSPosed 日志无装载行，崩在装载日志之前。
        // 本版入口只装载写这一行 LSPosed 日志就返回：不挂任何钩子、
        // 不跑崩溃 handler/心跳直发/文件开关/专属 hook/框架钩子，
        // 电信 Dock 本版不挂（installInner 原样保留待逐个加回）。
        // 能开 = 崩在钩子段，下版逐个加回定位；还闪且无此行 =
        // 崩在装载本身/类加载（WxEntry 分发或本类静态初始化之前）。
        bisectMark("二分装载（只装载不挂钩子）",
                lp == null ? null : Hooks.processName());
    }

    /** 单个钩子安装隔离：一处失败不跳过其余钩子、不冒泡。 */
    private static void safeInstall(String name, Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            try {
                Glass.log("[电信] Dock:挂钩失败 " + name + " " + t);
            } catch (Throwable ignored) {
            }
        }
    }

    static void installInner(PackageReadyParam lp) {
        try { PROCESS_NAME = Hooks.processName(); } catch (Throwable ignored) { }
        installCrashLogger();
        // 0.1.156：先把日志开关按模块进程那份配置对一次。
        //
        // 联通 / 电信这种宿主从来没收到过设置广播，宿主进程里那份配置永远是「关」，
        // 于是装上也一行日志都没有 —— 用户连「它到底走到哪一步」都拿不到。
        // 这里直接读一次模块自己的配置：用户开着日志，就从第一行进日志。
        try {
            if (!Glass.verbose() && DockPrefs.logEnabled()) Glass.setVerbose(true);
        } catch (Throwable ignored) {
        }
        try {
            Glass.log("入口已加载：HoverBar " + Glass.ver()
                    + "（进程 " + Hooks.processName() + " · 日志 "
                    + (Glass.verbose() ? "开" : "关") + "）");
        } catch (Throwable ignored) {
        }
        // 0.2.14 入口心跳：开关读不到时普通日志全被吞，设置页分不清
        // 「模块没装载」和「通道断了」。心跳绕过本地开关、接收端仍按开关
        // 落盘，开关开着时能看到入口走到了哪一步。
        try {
            always("[电信] Dock:入口心跳 进程="
                    + Hooks.processName() + " 文件开关=" + (Glass.verbose() ? "开" : "关/读不到"));
            // 同步写 LSPosed 日志（2026-12-21 最新日志 01:15:43 上传、
            // 内容只到 00:44，电信整份零行无栈）：广播这条路若被拒收/
            // 进程死太快，LSPosed 日志里至少能证明模块装载进电信进程没有。
            try {
                Glass.log("[电信] Dock:入口心跳 进程=" + Hooks.processName());
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }

        // 只处理主进程：底栏只在主进程里，子进程挂了也白挂（还多一份开销）。
        try {
            if (Hooks.processName() != null && !Hooks.processName().equals(lp.getPackageName())) {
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
            Hosts.installOwnHooks(lp.getPackageName(), lp.getClassLoader());
        } catch (Throwable t) {
            Glass.warnOnce("own-hooks-early", "Dock:专属 hook 提前挂载失败 " + t);
        }

        safeInstall("Application.attach", TelecomEntryImpl::hookApplicationAttach);
        safeInstall("Application.onCreate", TelecomEntryImpl::hookApplicationCreate);
        safeInstall("Activity生命周期", TelecomEntryImpl::hookActivities);
        safeInstall("内容信号", TelecomEntryImpl::hookContentSignals);
        safeInstall("触摸", TelecomEntryImpl::hookFeedTouch);
        safeInstall("startActivity", TelecomEntryImpl::hookStarts);
        safeInstall("窗口颜色", TelecomEntryImpl::hookWindowColors);
        safeInstall("弹层", TelecomEntryImpl::hookPopups);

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
            Hooks.hook(Hooks.method(Application.class, "onCreate")).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        Object self = chain.getThisObject();
                        if (!(self instanceof Application)) break After;
                        Application app = (Application) self;
                        if (!Hosts.isHost(app.getPackageName())) break After;
                        attachToApplication(app);
                    } catch (Throwable t) {
                        Glass.warn("Dock:Application.onCreate 处理失败 " + t);
                    }
                    
                }
                return res[0];
            });
            Glass.log("Dock:已挂上 Application.onCreate");
        } catch (Throwable t) {
            Glass.warn("Dock:挂 Application.onCreate 失败 " + t);
        }
    }

    /** 设置同步通道 + 系统生命周期回调，整个进程只挂一次。整体全包：
     *  本方法在宿主 Application.onCreate 钩子后跑，异常冒泡会崩宿主。 */
    private static void attachToApplication(final Application app) {
        try {
            attachToApplicationInner(app);
        } catch (Throwable t) {
            try {
                Glass.log("[电信] Dock:Application挂载异常已吞 " + t);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void attachToApplicationInner(final Application app) {
        // Application 已建、Context 有了：补发装载时排队的心跳，并打里程碑，
        // 下次点开闪退能从日志看出崩在 Application 之前还是之后。
        flushPendingAlways();
        if (!appMilestoneSent) {
            appMilestoneSent = true;
            always("[电信] Dock:入口心跳 Application已建 进程=" + PROCESS_NAME);
        }
        // 宿主 Application.onCreate 里后装的自家崩溃 handler 会覆盖装载时
        // 那份，这里再包一次（已是我们的则 installCrashLogger 内直接返回）。
        installCrashLogger();
        // 各家专属 hook 再补一次（换页面 / 换实例时不丢）。
        try {
            Hosts.installOwnHooks(app.getPackageName(), app.getClassLoader());
        } catch (Throwable t) {
            Glass.warnOnce("own-hooks-entry", "Dock:专属 hook 挂载失败 " + t);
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

        if (lifecycleHooked) return;
        lifecycleHooked = true;
        try {
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity a, Bundle b) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        TelecomDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-create", "Dock:onCreate 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityStarted(Activity a) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        // 聊天 / 群聊这类页面一起来就先收 Dock，不等它们 onResume。
                        TelecomDockController.onPageStarted(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-start", "Dock:onStart 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityResumed(Activity a) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        if (!activityMilestoneSent) {
                            activityMilestoneSent = true;
                            always("[电信] Dock:入口心跳 首个Activity "
                                    + a.getClass().getName());
                        }
                        TOP = new java.lang.ref.WeakReference<Activity>(a);
                        TelecomDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-lifecycle-resume", "Dock:onResume 处理失败 " + t);
                    }
                }

                @Override
                public void onActivityPaused(Activity a) {
                    try {
                        if (!Hosts.isHost(a.getPackageName())) return;
                        TelecomDockController.pause(a);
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
                        TelecomDockController.detach(a);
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
            Hooks.hook(Hooks.method(Activity.class, "onResume")).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        Activity a = (Activity) chain.getThisObject();
                        if (a == null || !Hosts.isHost(a.getPackageName())) break After;
                        String name = a.getClass().getName();
                        if (name.contains("Splash")) Glass.log("Dock:Activity resume " + name);
                        TOP = new java.lang.ref.WeakReference<Activity>(a);
                        TelecomDockController.attach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-resume", "Dock:onResume 钩子失败 " + t);
                    }
                    
                }
                return res[0];
            });
            Hooks.hook(Hooks.method(Activity.class, "onStart")).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        Activity a = (Activity) chain.getThisObject();
                        if (a == null || !Hosts.isHost(a.getPackageName())) break After;
                        TelecomDockController.onPageStarted(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-start", "Dock:onStart 钩子失败 " + t);
                    }
                    
                }
                return res[0];
            });
            Hooks.hook(Hooks.method(Activity.class, "onPause")).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        Activity a = (Activity) chain.getThisObject();
                        if (a == null || !Hosts.isHost(a.getPackageName())) break Before;
                        TelecomDockController.pause(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-pause", "Dock:onPause 钩子失败 " + t);
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            });
            Hooks.hook(Hooks.method(Activity.class, "onDestroy")).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        Activity a = (Activity) chain.getThisObject();
                        if (a == null || !Hosts.isHost(a.getPackageName())) break Before;
                        TelecomDockController.detach(a);
                    } catch (Throwable t) {
                        Glass.warnOnce("qq-hook-destroy", "Dock:onDestroy 钩子失败 " + t);
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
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
     * 只挂框架类 Activity（宿主改版改不到），覆盖走 TelecomEntry 的
     * 19 家（微信/QQ 专用入口不走这里），平台无包名分支。信号只是
     * 「现在值得看一眼」：真正的认栏/显隐判据全在 TelecomDockController，
     * 二级页信号在那边按 isHomeFor 闸掉，不会把 Dock 装到二级页。
     * setContentView/addContentView/onContentChanged 三路互相冗余
     * （宿主重写其一不调 super 时另两路 + decor layout 监听仍在），
     * 重复信号在控制器侧 coalesced，风暴不连扫。
     */
    private static boolean contentSignalsHooked;

    private static void hookContentSignals() {
        if (contentSignalsHooked) return;
        contentSignalsHooked = true;
        XposedInterface.Hooker signal = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            res[0] = chain.proceed(args);
            After: {
                
                try {
                    if (!(chain.getThisObject() instanceof Activity)) break After;
                    Activity a = (Activity) chain.getThisObject();
                    if (!Hosts.isHost(a.getPackageName())) break After;
                    TelecomDockController.onFrameworkSignal(a);
                } catch (Throwable ignored) {
                }
                
            }
            return res[0];
        };
        try {
            Hooks.hook(Hooks.method(Activity.class, "setContentView", int.class)).intercept(signal);
            Hooks.hook(Hooks.method(Activity.class, "setContentView", View.class)).intercept(signal);
            Hooks.hook(Hooks.method(Activity.class, "setContentView", View.class, android.view.ViewGroup.LayoutParams.class)).intercept(signal);
            Hooks.hook(Hooks.method(Activity.class, "addContentView", View.class, android.view.ViewGroup.LayoutParams.class)).intercept(signal);
            Hooks.hook(Hooks.method(Activity.class, "onContentChanged")).intercept(signal);
            // 窗口焦点回来（弹层/抽屉关掉、从别的窗口返回）：立刻 tick
            // 复核显隐，不等轮询。只认拿到焦点这一边。
            Hooks.hook(Hooks.method(Activity.class, "onWindowFocusChanged", boolean.class)).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                res[0] = chain.proceed(args);
                After: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof Activity)) break After;
                        if (args == null || args.length < 1
                                || !Boolean.TRUE.equals(args[0])) break After;
                        Activity a = (Activity) chain.getThisObject();
                        if (!Hosts.isHost(a.getPackageName())) break After;
                        TOP = new java.lang.ref.WeakReference<Activity>(a);
                        TelecomDockController.onFrameworkSignal(a);
                    } catch (Throwable ignored) {
                    }
                    
                }
                return res[0];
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
            Hooks.hook(Hooks.method(Activity.class, "dispatchTouchEvent", android.view.MotionEvent.class)).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        Activity a = (Activity) chain.getThisObject();
                        if (a == null || args == null || args.length == 0) break Before;
                        if (!(args[0] instanceof android.view.MotionEvent)) break Before;
                        TelecomDockController.onHostTouch(a,
                                (android.view.MotionEvent) args[0]);
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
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
     * 只收不锁：万一这个 Intent 最后没起来，TelecomDockController 那边有兜底会把玻璃放回来。
     */
    private static void hookStarts() {
        XposedInterface.Hooker hook = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            Before: {
                
                try {
                    Object self = chain.getThisObject();
                    if (!(self instanceof Activity)) break Before;
                    Activity a = (Activity) self;
                    if (!Hosts.isHost(a.getPackageName())) break Before;
                    TelecomDockController.onLeaving(a);
                } catch (Throwable ignored) {
                }
                
            }
            if (!skip[0]) res[0] = chain.proceed(args);
            return res[0];
        };
        try {
            Hooks.hook(Hooks.method(Activity.class, "startActivity", android.content.Intent.class)).intercept(hook);
            Hooks.hook(Hooks.method(Activity.class, "startActivityForResult", android.content.Intent.class, int.class)).intercept(hook);
            Hooks.hook(Hooks.method(Activity.class, "startActivity", android.content.Intent.class, Bundle.class)).intercept(hook);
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
        XposedInterface.Hooker shown = chain -> {
            Object[] args = chain.getArgs().toArray();
            Object[] res = new Object[1];
            boolean[] skip = new boolean[1];
            res[0] = chain.proceed(args);
            After: {
                
                try {
                    final Object self = chain.getThisObject();
                    final Activity a = activityOfParam(chain);
                    if (a == null || !Hosts.isHost(a.getPackageName())) break After;
                    // 弹层在 show 之后还没量出尺寸，等一帧再看：小菜单、长按气泡不该收 Dock，
                    // 头像侧栏 / 个人中心这种整页的才收。
                    // 0.1.36：以前「刚 show 还量不到尺寸」就直接记账 —— 那是最大的一个误报源。
                    // YouTube 有一堆小气泡（工具条提示、投屏小窗、迷你播放器菜单）在 show 的
                    // 那一帧 content 还是 null，全都被记成「弹层在前台」，Dock 就一路收起。
                    // 现在量不到就等两帧再量；还量不到就算了，不记账。
                    final View v = contentOf(self);
                    final Runnable measure = new Runnable() {
                        @Override
                        public void run() {
                            try {
                                View c = contentOf(self);
                                if (c == null) return;
                                android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
                                int w = c.getWidth() > 0 ? c.getWidth()
                                        : c.getLayoutParams() == null ? 0 : c.getLayoutParams().width;
                                int hh = c.getHeight() > 0 ? c.getHeight()
                                        : c.getLayoutParams() == null ? 0 : c.getLayoutParams().height;
                                // 只有「像一页 / 一整块面板」的才收 Dock：
                                //   ① 整宽 + 够高（底部弹层），② 或者又宽又高（对话框）。
                                boolean sheet = w >= dm.widthPixels * 0.80f
                                        && hh >= dm.heightPixels * 0.22f;
                                boolean dialog = w >= dm.widthPixels * 0.40f
                                        && hh >= dm.heightPixels * 0.40f;
                                if (sheet || dialog) countPopup(self, a);
                            } catch (Throwable ignored) {
                            }
                        }
                    };
                    if (v != null) {
                        v.post(measure);
                    } else {
                        new android.os.Handler(android.os.Looper.getMainLooper())
                                .postDelayed(measure, 48L);
                        new android.os.Handler(android.os.Looper.getMainLooper())
                                .postDelayed(measure, 160L);
                    }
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
                    boolean counted;
                    synchronized (COUNTED) { counted = COUNTED.remove(self) != null; }
                    if (!counted) break After;
                    Activity a = activityOfParam(chain);
                    if (a == null) break After;
                    TelecomDockController.onPopupDismissed(a);
                } catch (Throwable ignored) {
                }
                
            }
            return res[0];
        };
        try {
            Class<?> pw = android.widget.PopupWindow.class;
            for (String m : new String[]{"showAtLocation", "showAsDropDown"}) {
                for (java.lang.reflect.Method hb$291 : pw.getDeclaredMethods()) { if (!hb$291.getName().equals(m)) continue; Hooks.hook(hb$291).intercept(shown); };
            }
            for (java.lang.reflect.Method hb$292 : pw.getDeclaredMethods()) { if (!hb$292.getName().equals("dismiss")) continue; Hooks.hook(hb$292).intercept(gone); };
            Class<?> dlg = android.app.Dialog.class;
            for (java.lang.reflect.Method hb$293 : dlg.getDeclaredMethods()) { if (!hb$293.getName().equals("show")) continue; Hooks.hook(hb$293).intercept(shown); };
            for (java.lang.reflect.Method hb$294 : dlg.getDeclaredMethods()) { if (!hb$294.getName().equals("dismiss")) continue; Hooks.hook(hb$294).intercept(gone); };
            for (java.lang.reflect.Method hb$295 : dlg.getDeclaredMethods()) { if (!hb$295.getName().equals("hide")) continue; Hooks.hook(hb$295).intercept(gone); };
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
        TelecomDockController.onPopupShown(a);
    }

    /** 从 PopupWindow / Dialog 的参数里找出它挂在哪个页面上。 */
    private static Activity activityOfParam(XposedInterface.Chain param) {
        try {
            Object self = param.getThisObject();
            if (self instanceof android.app.Dialog) {
                return TelecomDockController.activityOf(((android.app.Dialog) self).getContext());
            }
            if (self instanceof android.widget.PopupWindow && param.getArgs() != null) {
                for (int i = 0; i < param.getArgs().size(); i++) {
                    if (param.getArgs().get(i) instanceof View) {
                        Activity a = TelecomDockController.activityOf(
                                ((View) param.getArgs().get(i)).getContext());
                        if (a != null) return a;
                    }
                }
                try {
                    View content = ((android.widget.PopupWindow) self).getContentView();
                    if (content != null) {
                        return TelecomDockController.activityOf(content.getContext());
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
            for (java.lang.reflect.Method hb$296 : phone.getDeclaredMethods()) { if (!hb$296.getName().equals("setNavigationBarColor")) continue; Hooks.hook(hb$296).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof Window)) break Before;
                        Window w = (Window) chain.getThisObject();
                        if (TelecomDockController.wantsTransparentNav(w)) {
                            args[0] = Color.TRANSPARENT;
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            for (java.lang.reflect.Method hb$297 : phone.getDeclaredMethods()) { if (!hb$297.getName().equals("setNavigationBarDividerColor")) continue; Hooks.hook(hb$297).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof Window)) break Before;
                        Window w = (Window) chain.getThisObject();
                        if (TelecomDockController.wantsTransparentNav(w)) {
                            args[0] = Color.TRANSPARENT;
                        }
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            // 导航栏「背景一下出现一下消失」的根在半空：宿主每次换页都会把
            // SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION 清掉，清掉之后窗口不再画到导航栏下面，
            // 系统就拿窗口底色把那一条补上 —— 看起来就是底下闪出一条色带，
            // 同时底栏几何量到的高度跟着变，Dock 也跟着一闪一闪。
            // 我们每 200ms 轮询补一次 flag，永远补不过宿主自己那一帧，所以直接在它写之前改掉。
            for (java.lang.reflect.Method hb$298 : android.view.View.class.getDeclaredMethods()) { if (!hb$298.getName().equals("setSystemUiVisibility")) continue; Hooks.hook(hb$298).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                Object[] res = new Object[1];
                boolean[] skip = new boolean[1];
                Before: {
                    
                    try {
                        if (!(chain.getThisObject() instanceof android.view.View)) break Before;
                        if (args == null || args.length != 1
                                || !(args[0] instanceof Integer)) break Before;
                        android.view.View v = (android.view.View) chain.getThisObject();
                        Activity act = TelecomDockController.activityOf(v.getContext());
                        if (act == null) break Before;
                        Window w = act.getWindow();
                        if (w == null || w.getDecorView() != v) break Before;
                        if (!TelecomDockController.wantsTransparentNav(w)) break Before;
                        int flags = (Integer) args[0];
                        int want = flags
                                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                        if (want != flags) args[0] = want;
                    } catch (Throwable ignored) {
                    }
                    
                }
                if (!skip[0]) res[0] = chain.proceed(args);
                return res[0];
            }); };
            // 系统的「导航栏对比度保护」会给透明导航栏垫一层半透明灰，看着就是没透，
            // 而且它会在宿主每次设颜色时又被打开。这里一并按住。
            if (Build.VERSION.SDK_INT >= 29) {
                for (java.lang.reflect.Method hb$299 : phone.getDeclaredMethods()) { if (!hb$299.getName().equals("setNavigationBarContrastEnforced")) continue; Hooks.hook(hb$299).intercept(chain -> {
                    Object[] args = chain.getArgs().toArray();
                    Object[] res = new Object[1];
                    boolean[] skip = new boolean[1];
                    Before: {
                        
                        try {
                            if (!(chain.getThisObject() instanceof Window)) break Before;
                            Window w = (Window) chain.getThisObject();
                            if (TelecomDockController.wantsTransparentNav(w)) {
                                args[0] = false;
                            }
                        } catch (Throwable ignored) {
                        }
                        
                    }
                    if (!skip[0]) res[0] = chain.proceed(args);
                    return res[0];
                }); };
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
