package com.hoverbar.app;

import android.app.Application;
import android.app.Application.ActivityLifecycleCallbacks;

import java.util.ArrayList;
import java.util.List;

/**
 * 热重载：运行时注册的 Activity 生命周期回调登记表。
 *
 * <p>为什么必须有这一层：热重载会换掉模块类加载器，旧代注册给
 * {@link Application#registerActivityLifecycleCallbacks} 的那个回调对象<b>仍然挂在宿主上</b>
 * （系统没有「按类加载器清理」的能力）。它继续跟新代一起收到 onCreate/onResume，
 * 于是同一页面上：旧回调 → 旧代控制器挂一个 Dock，新回调 → 新代控制器再挂一个 = 双份挂载。
 *
 * <p>所以入口统一走 {@link #register}，{@link Reload#runAll()} 换代前把所有旧代回调
 * {@link Application#unregisterActivityLifecycleCallbacks 摘掉}，再让新代重新注册。
 * 只多一次转发调用，不改任何一家的时序语义（注册成功/失败的处理与原实现一致）。
 */
public final class Lifecycles {

    private static final List<Reg> REGISTERED = new ArrayList<>();

    private static final class Reg {
        final Application app;
        final ActivityLifecycleCallbacks cb;

        Reg(Application app, ActivityLifecycleCallbacks cb) {
            this.app = app;
            this.cb = cb;
        }
    }

    private Lifecycles() {
    }

    /** 注册并记账（返回原回调，方便调用点按需要继续持有）。 */
    public static ActivityLifecycleCallbacks register(Application app,
                                                      ActivityLifecycleCallbacks cb) {
        if (app == null || cb == null) return cb;
        try {
            app.registerActivityLifecycleCallbacks(cb);
        } catch (Throwable t) {
            Glass.warn("Dock:注册生命周期回调失败 " + t);
        }
        synchronized (REGISTERED) {
            REGISTERED.add(new Reg(app, cb));
        }
        return cb;
    }

    /** 热重载：旧代注册过的回调全部摘掉（摘不掉也不影响新代，只记日志）。 */
    static void unregisterAll() {
        List<Reg> snapshot;
        synchronized (REGISTERED) {
            snapshot = new ArrayList<>(REGISTERED);
            REGISTERED.clear();
        }
        for (Reg reg : snapshot) {
            try {
                reg.app.unregisterActivityLifecycleCallbacks(reg.cb);
            } catch (Throwable t) {
                Glass.warn("Dock:热重载 摘生命周期回调失败 " + t);
            }
        }
    }
}
