/*
 * 电信极小门入口（2026-12-22 电信闪退最小化/延迟修，只动电信一家）。
 *
 * 证据链（STATUS 电信记录）：电信 0.2.50 能开、0.2.52 起点开闪退；
 * 整份 device-log 零行、连装载心跳都没有；0.2.57 只装载不挂钩子还闪；
 * 关作用域不闪。指向爱加密壳在初始化窗口内检测到模块注入后主动杀进程，
 * 崩在 Application 建好之前，所以任何日志都来不及落盘。
 *
 * 改前电信进程在 onPackageReady（类加载器就绪、Application 还没实例化，
 * 正落在壳 attachBaseContext 解密/自检窗口里）同步做了全部动作：
 * 读远程配置（Binder）、Glass.ver() 解析模块 APK、LogBus 广播心跳、
 * Hosts.installOwnHooks 连带装载 HostRegistry 的 21 家 Adapter、
 * 约 25 个框架方法挂钩（Application/Activity/View/PhoneWindow/
 * PopupWindow/Dialog 全重载），外加 HoverBarModule.onModuleLoaded
 * 先碰 IsoDock。每一件都是壳自检时能看见的痕迹。
 *
 * 本类只做一件事：装载期只挂两个框架方法等宿主自己跑完启动——
 * Instrumentation.callApplicationOnCreate（框架调宿主 Application.
 * onCreate 的必经之路，壳代理 Application 不调 super 也绕不过；
 * proceed 返回 = 宿主 onCreate 全部跑完、壳初始化已结束、首个
 * Activity 还没创建），外加 Activity.onResume 兜底（万一前者没等到）。
 * 到那时才反射装载 TelecomEntryImpl 跑原来的全部钩子/心跳/同步。
 * 本类不直接引用 Impl/Glass/DockPrefs/Hosts/LogBus/IsoDock/控制器，
 * 类验证不连带装载它们；装载期不发广播、不读配置、不反射宿主。
 *
 * 判读（下轮真机）：能开且日志有「入口心跳(延迟段)」= 壳自检窗口内
 * 的痕迹就是触发点，延迟修成立；还闪且仍零行 = 壳扫的是注入本身
 * （模块 dex/类加载器在 maps 与 ClassLinker 链表里的存在，装载期
 * 代码再少也藏不掉），模块侧无可落地修法，只能系统层隐藏
 * （Shamiko/HMA 类）或电信不勾作用域——那时不要再试新版猜。
 */
package com.hoverbar.app.apps.telecom;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;

import com.hoverbar.app.Hooks;

public final class TelecomEntry {

    private static volatile boolean gateHooked = false;
    private static volatile boolean deferredInstalled = false;
    private static volatile String pendingPkg;
    private static volatile ClassLoader pendingCl;

    private TelecomEntry() {
    }

    /** 由 HoverBarModule 按字面量包名最先分发进来（装载期，壳自检窗口内）。 */
    public static void install(String pkg, ClassLoader cl) {
        // 只处理主进程：子进程连门钩子都不挂（与改前口径一致）。
        try {
            String proc = Hooks.processName();
            if (proc != null && proc.length() > 0 && !proc.equals(pkg)) return;
        } catch (Throwable ignored) {
        }
        pendingPkg = pkg;
        pendingCl = cl;
        if (gateHooked) return;
        gateHooked = true;
        try {
            Hooks.hook(Hooks.method(Instrumentation.class,
                    "callApplicationOnCreate", Application.class)).intercept(chain -> {
                Object result = chain.proceed(chain.getArgs().toArray());
                // 宿主 Application.onCreate 已全部跑完（壳初始化结束），
                // 现在才装延迟段；仍在首个 Activity 创建之前，Dock 不迟到。
                installDeferred();
                return result;
            });
        } catch (Throwable ignored) {
            // 挂不上就靠下面 onResume 兜底，绝不拖崩宿主。
        }
        try {
            Hooks.hook(Hooks.method(Activity.class, "onResume")).intercept(chain -> {
                Object result = chain.proceed(chain.getArgs().toArray());
                if (!deferredInstalled) installDeferred();
                return result;
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * 热重载专用：宿主早已跑完 Application.onCreate、壳初始化早已过去，
     * 不等门触发，直接装延迟段（由 HoverBarModule.onHotReloaded 分发）。
     */
    public static void installNow(String pkg, ClassLoader cl) {
        pendingPkg = pkg;
        pendingCl = cl;
        installDeferred();
    }

    /** 反射装载延迟段实现，整个进程只装一次。 */
    private static void installDeferred() {
        if (deferredInstalled) return;
        synchronized (TelecomEntry.class) {
            if (deferredInstalled) return;
            deferredInstalled = true;
        }
        try {
            Class<?> impl = Class.forName(
                    "com.hoverbar.app.apps.telecom.TelecomEntryImpl",
                    true, TelecomEntry.class.getClassLoader());
            impl.getMethod("install", String.class, ClassLoader.class)
                    .invoke(null, pendingPkg, pendingCl);
        } catch (Throwable ignored) {
            // 延迟段装载失败只丢 Dock，不拖崩宿主；下次 onResume 不重试
            // （deferredInstalled 已置位，避免每帧反射失败刷屏）。
        }
    }
}
