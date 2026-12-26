package com.hoverbar.app.apps.instagram;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import com.hoverbar.app.DockPrefs;
import com.hoverbar.app.Glass;
import com.hoverbar.app.Hooks;
import com.hoverbar.app.LogBus;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Instagram 专属日志获取通道（2026-12-26 用户真机：Instagram 段完全没有）。
 * 入口安装发生在 Application 建好之前、日志开关同步只在统一 Dock 认到
 * 原生栏后才跑，I 级流水又受「记录日志」总开关和「只记录这几家」按家
 * 名单过滤，安装行会被吞，手动上传里可能一段都没有，分不清是没进
 * 进程、开关没同步还是按家名单过滤。这里只补一条有界的关键行通道：
 * 入口心跳、原生栏实测。关键行走 writeAlways，绕过 I 级详细/按家
 * 过滤，但不绕过用户总开关——接收端 LogReceiver 仍按「记录日志」
 * 决定落不落盘。心跳行写清进程名、总开关、按家名单是否含
 * Instagram；10 秒内没实测到原生栏记警告，不许静默。
 */
final class InstagramLog {

    private InstagramLog() {}

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long[] HEARTBEAT_DELAYS = {0L, 300L, 1000L, 3000L, 10000L};
    private static final Set<String> SENT = ConcurrentHashMap.newKeySet();

    private static volatile boolean heartbeatSent;
    private static volatile boolean barSeen;
    private static volatile boolean noBarWarned;
    private static volatile long installAt;

    /** 入口安装后调用：Application 还没建好就有限重试，建好立刻发心跳。 */
    static void onEntryInstalled() {
        installAt = SystemClock.uptimeMillis();
        for (long delay : HEARTBEAT_DELAYS) {
            MAIN.postDelayed(() -> tryHeartbeat("入口重试"), delay);
        }
        MAIN.postDelayed(() -> {
            if (!barSeen && !noBarWarned) {
                noBarWarned = true;
                Glass.warn("Instagram:入口已进进程但10秒内没实测到原生底栏"
                        + " 进程=" + Hooks.processName()
                        + " 锚点=TouchInterceptorLinearLayout#tab_bar"
                        + "（Dock挂载行没来，先查锚点/作用域）");
            }
        }, 10000L);
    }

    /** 原生栏被统一 Dock 认到并回调选中格时调用：证明挂载链走到了栏。 */
    static void onBarSeen(View bar, ViewGroup decor, int selected) {
        barSeen = true;
        Context ctx = decor != null ? decor.getContext()
                : bar != null ? bar.getContext() : null;
        tryHeartbeat("原生栏实测");
        keyOnce("bar-seen", "Instagram:原生底栏已实测 选中格=" + selected
                + " 栏类=" + (bar == null ? "(无)" : bar.getClass().getName())
                + " 进程=" + Hooks.processName(), ctx);
    }

    /** 关键行：绕过 I 级详细/按家过滤，总开关仍由接收端把关。 */
    static boolean key(String message) {
        return key(message, null);
    }

    static boolean key(String message, Context ctx) {
        if (message == null) return false;
        Context c = ctx != null ? ctx : Glass.currentApplication();
        if (c == null) return false;
        syncSwitches(c);
        if (!DockPrefs.logEnabled(c)) return false;
        LogBus.writeAlways("[Instagram] " + message);
        return true;
    }

    /** 同一关键行只发一次，避免候选探针把上传日志刷爆。 */
    static boolean keyOnce(String dedupeKey, String message) {
        return keyOnce(dedupeKey, message, null);
    }

    static boolean keyOnce(String dedupeKey, String message, Context ctx) {
        if (dedupeKey != null && SENT.contains(dedupeKey)) return true;
        boolean sent = key(message, ctx);
        if (sent && dedupeKey != null) SENT.add(dedupeKey);
        return sent;
    }

    private static void tryHeartbeat(String source) {
        if (heartbeatSent) return;
        Context ctx = Glass.currentApplication();
        if (ctx == null) return;
        if (!InstagramSpec.PKG.equals(ctx.getPackageName())) return;
        syncSwitches(ctx);
        boolean master = DockPrefs.logEnabled(ctx);
        Set<String> apps = DockPrefs.logApps(ctx);
        String appFilter = apps == null || apps.isEmpty() ? "不限"
                : apps.contains(InstagramSpec.PKG) ? "含Instagram"
                : "不含Instagram(I级流水会被过滤，关键行走心跳通道)";
        if (master) heartbeatSent = true;
        // 总开关关着时接收端会丢掉这行，不擅自记录；开着时这一行
        // 证明入口进了 Instagram 进程且广播/落盘链至少通到接收端。
        LogBus.writeAlways("[Instagram] Instagram:入口心跳 来源=" + source
                + " 进程=" + Hooks.processName()
                + " 记录日志总开关=" + (master ? "开" : "关(接收端会丢弃)")
                + " 按家名单=" + appFilter
                + " 安装后毫秒=" + (installAt == 0L ? -1L
                        : SystemClock.uptimeMillis() - installAt));
    }

    /** 把总开关和按家名单同步进本进程，后续 I 级行不再靠认栏后才同步。 */
    private static void syncSwitches(Context ctx) {
        try {
            Glass.setVerbose(DockPrefs.logEnabled(ctx));
            Glass.setVerboseApps(DockPrefs.logApps(ctx));
        } catch (Throwable ignored) {
        }
    }
}
