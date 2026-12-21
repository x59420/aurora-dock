package com.hoverbar.app;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * 模块进程（设置页那一侧）读写「远程配置」。
 *
 * <p>libxposed API 102 起，配置不再靠「模块 APK 的 prefs 文件 + 自己写个 Provider/广播通道」
 * 在进程间搬：框架自己提供了一个远程配置仓库，两边都是它：
 * <ul>
 *   <li>模块进程（设置页）：经 {@link XposedService#getRemotePreferences(String)}
 *       写进去，由框架持久化；</li>
 *   <li>宿主进程（被注入的那个 App）：经
 *       {@link io.github.libxposed.api.XposedInterface#getRemotePreferences(String)}
 *       读同一份（只读快照）。</li>
 * </ul>
 *
 * <p>所以旧的 {@code XSharedPreferences} 读文件、{@code SettingsProvider} 只读通道、
 * {@code SettingsSync} 双向广播三条路都不需要了，全部删掉；权限、冷启动读不到、
 * 广播丢了不生效这些老问题跟着一起消失。
 *
 * <p>服务怎么连上：模块 APK 里声明了框架的
 * {@code io.github.libxposed.service.XposedProvider}（service 库自带，manifest 合并进来），
 * 框架把 binder 通过它交过来，这里注册监听收下。
 */
public final class ModulePrefs {

    private static volatile XposedService service;
    private static volatile SharedPreferences prefs;
    private static volatile boolean registered;

    private ModulePrefs() {
    }

    /** 模块进程启动时调一次：连上框架服务后就能读写远程配置。 */
    static void bind(Context context) {
        if (context == null || registered) return;
        registered = true;
        try {
            XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
                @Override
                public void onServiceBind(XposedService bound) {
                    service = bound;
                    prefs = null;
                    Glass.log("设置:已连上 " + safeName(bound) + " 服务，配置走远程仓库");
                }

                @Override
                public void onServiceDied(XposedService dead) {
                    if (service == dead) {
                        service = null;
                        prefs = null;
                    }
                    Glass.warn("设置:框架服务断开，配置暂时只读");
                }
            });
        } catch (Throwable t) {
            Glass.warn("设置:注册框架服务失败 " + t);
        }
    }

    private static String safeName(XposedService s) {
        try {
            return s.getFrameworkName();
        } catch (Throwable t) {
            return "LSPosed";
        }
    }

    /** 框架服务（状态卡要问作用域 / 运行目标）。可能为 null。 */
    public static XposedService service() {
        return service;
    }

    /**
     * 模块进程里的配置。
     *
     * <p>服务还没连上时退回本地 prefs（只在极端情况下发生：框架没起、或者不是 LSPosed），
     * 这时设置页照样能改，只是宿主读不到 —— 不会崩、不会白屏。
     */
    static SharedPreferences get(Context context) {
        // 谁先用到谁负责连：设置页、日志接收端、上传器都跑在模块进程里，
        // 不一定都会走 SettingsActivity，这里懒连一次，避免写进本地 prefs 宿主读不到。
        if (!registered) bind(context);
        SharedPreferences remote = prefs;
        if (remote != null) return remote;
        XposedService s = service;
        if (s != null) {
            try {
                remote = s.getRemotePreferences(DockPrefs.NAME);
                prefs = remote;
                return remote;
            } catch (Throwable t) {
                Glass.warn("设置:读远程配置失败，退回本地 " + t);
            }
        }
        return context.getApplicationContext()
                .getSharedPreferences(DockPrefs.NAME, Context.MODE_PRIVATE);
    }
}
