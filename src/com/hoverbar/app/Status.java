package com.hoverbar.app;

import android.content.Context;

import java.util.List;

import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.XposedService;

/**
 * 设置页状态卡的数据源：直接问框架，不再靠「宿主心跳」猜。
 *
 * <p>迁移前那张卡是靠宿主进程往模块进程打判活戳（Provider / 广播两条通道）来推断
 * 「模块是不是在跑」。API 102 提供了 {@link XposedService}，可以直接问三件真事：
 * <ul>
 *   <li>框架连上没有（{@link ModulePrefs#service()} 非空）；</li>
 *   <li>作用域勾了几家（{@link XposedService#getScope()}）；</li>
 *   <li>现在有哪些进程正跑着这一代模块（{@link XposedService#getRunningTargets()}）。</li>
 * </ul>
 *
 * <p>口径（跟迁移前那条一致，只是来源换真了）：卡上看的是「最近有没有宿主在用模块」，
 * 不是 LSPosed 的开关本身 —— 拨开关不产生目标进程，启用后打开任意宿主才会翻成已激活。
 * 目标进程被杀后 20 秒内翻回未激活（留一点宽限，避免切页/被杀重启时卡片闪）。
 */
public final class Status {

    /** 最近一次看到「有宿主在用模块」的时刻；0 = 从未看到。 */
    private static volatile long lastActiveAt;
    /** 卡上显示的宽限窗口。 */
    private static final long FRESH_MS = 20_000L;

    private Status() {
    }

    /** 模块进程启动时调一次（把框架服务连上）。 */
    static void bind(Context context) {
        ModulePrefs.bind(context);
    }

    /** 现在有没有宿主进程在跑这一代模块。 */
    public static boolean running() {
        XposedService service = ModulePrefs.service();
        if (service == null) return false;
        try {
            List<HookedTarget> targets = service.getRunningTargets();
            if (targets == null) return false;
            for (HookedTarget target : targets) {
                if (target == null) continue;
                HookedTarget.State state = target.getState();
                // UP_TO_DATE / STALE 都是「进程里跑着模块」，只有 RELOADING/FAILED 不算活着。
                if (state == HookedTarget.State.UP_TO_DATE || state == HookedTarget.State.STALE) {
                    lastActiveAt = System.currentTimeMillis();
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // 框架服务暂时不可用：按未激活算，不抛给 UI。
        }
        return false;
    }

    /** 状态卡口径：正在跑，或者刚跑过（20 秒内）。 */
    public static boolean fresh() {
        if (running()) return true;
        long at = lastActiveAt;
        return at > 0L && System.currentTimeMillis() - at < FRESH_MS;
    }

    /** 最近一次看到的时刻（日志页排序用）。 */
    public static long lastActiveMs() {
        return lastActiveAt;
    }

    /** 作用域里勾了几家（框架读不到时退回模块自己的清单）。 */
    public static int scopeCount() {
        XposedService service = ModulePrefs.service();
        if (service != null) {
            try {
                List<String> scope = service.getScope();
                if (scope != null && !scope.isEmpty()) return scope.size();
            } catch (Throwable ignored) {
            }
        }
        return Hosts.count();
    }

    /** 框架名（LSPosed / 其它实现），没连上返回空串。 */
    public static String frameworkName() {
        XposedService service = ModulePrefs.service();
        if (service == null) return "";
        try {
            return service.getFrameworkName();
        } catch (Throwable t) {
            return "";
        }
    }

    /** 框架版本，没连上返回空串。 */
    public static String frameworkVersion() {
        XposedService service = ModulePrefs.service();
        if (service == null) return "";
        try {
            return service.getFrameworkVersion();
        } catch (Throwable t) {
            return "";
        }
    }
}
