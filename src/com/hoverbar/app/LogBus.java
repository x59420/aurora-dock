package com.hoverbar.app;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * 微信进程里的运行日志 -> 模块设置页。
 *
 * 为什么要有这一层：模块跑在微信进程里，日志只能进 LSPosed 的日志页，
 * 用户在手机上根本看不到。设置页跑在模块自己的进程，和微信的数据目录是两个 UID，
 * 读不到对方的文件，所以这里用一条**显式广播**（setPackage 指到模块自己）
 * 把日志送过去，模块进程收到后落盘，设置页里就能看、能导出、能清空。
 *
 * 约束：
 *   - 只在有日志时才有动作，1.2 秒合并一次，绝不按行发广播；
 *   - 缓冲区有上限，微信长时间在前台也不会把内存吃掉；
 *   - 任何一步失败都静默 —— 日志通道不能用影响宿主。
 */
public final class LogBus {

    /** 模块进程里的接收端。 */
    static final String ACTION = "com.hoverbar.app.LOG";

    static final String EXTRA_LINES = "lines";

    /** 一次最多带多少行、一行最长多少字符。 */
    // 待发1000行/单行900字（旧300/500）：诊断行拼页面状态时
    // 500字把控件明细截没了，300行缓冲一刷就丢最旧的宿主片段。
    private static final int MAX_PENDING = 1000;
    private static final int MAX_LINE = 900;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<String> PENDING = new ArrayList<String>();

    private static volatile boolean scheduled;
    private static volatile Context app;
    /**
     * 默认是「关」。只有在宿主进程里读过设置、确认用户打开了「记录日志」，
     * 才会被 setEnabled(true) 打开 —— 这样设置里没开的时候一条日志都不会被收集。
     */
    private static volatile boolean disabled = true;
    private static volatile int failures;

    private LogBus() {
    }

    /**
     * 长行分行不截断（2026-12-27 山口日志：160 行在 900 字被截，
     * 认栏明细最后一格看不全）。超过上限的行按上限切成多行，
     * 每行带「(续i/n)」标记，拼回就是原文，一字不丢。
     * 首行保留原级别前缀，续行同前缀，接收端按行落盘不受影响。
     */
    private static List<String> splitLine(String line) {
        List<String> out = new ArrayList<String>();
        if (line == null) return out;
        if (line.length() <= MAX_LINE) {
            out.add(line);
            return out;
        }
        // 级别前缀如 "I "/"W "/"E "，续行也要带，allCritical 才判得准。
        String prefix = line.length() > 2 && line.charAt(1) == ' '
                ? line.substring(0, 2) : "";
        String body = line.substring(prefix.length());
        int room = MAX_LINE - prefix.length() - 12; // 留「(续99/99) 」位置
        int parts = (body.length() + room - 1) / room;
        for (int i = 0; i < parts; i++) {
            int from = i * room;
            int to = Math.min(body.length(), from + room);
            out.add(prefix + "(续" + (i + 1) + "/" + parts + ") "
                    + body.substring(from, to));
        }
        return out;
    }

    /** 设置里的「记录日志」开关：关掉后连待发送的缓冲一起清掉。 */
    static void setEnabled(boolean enabled) {
        disabled = !enabled;
        if (!enabled) {
            synchronized (PENDING) { PENDING.clear(); }
            MAIN.removeCallbacks(FLUSH);
            scheduled = false;
        }
    }

    /**
     * 入口心跳（0.2.14）：绕过本地开关直接发一条。
     *
     * 宿主读不到日志开关时（文件/Provider 都失败），普通日志一条都发不出来，
     * 设置页看着就是「这家没日志」，分不清是模块没装载还是通道断了。
     * 心跳不绕过用户的开关：接收端 LogReceiver 仍按开关决定落不落盘——
     * 开关关着时这条会被直接丢掉，不记录任何东西；开关开着时它能告诉我们
     * 入口到底走到了哪一步。
     */
    public static void writeAlways(String line) {
        if (line == null) return;
        try {
            Context ctx = context();
            if (ctx == null) return;
            StringBuilder sb = new StringBuilder();
            for (String part : splitLine("I " + line)) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(part);
            }
            Intent intent = new Intent(ACTION);
            intent.setClassName(Glass.PKG, Glass.PKG + ".LogReceiver");
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            intent.putExtra(EXTRA_LINES, sb.toString());
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 警告 / 错误专用（2026-12-23 用户定：详细日志关掉时，W/E 也要进上传日志）。
     *
     * <p>和 {@link #write} 的唯一区别是不看「记录详细日志」开关：
     * 详细日志管的是 I 级流水（每拍诊断），关掉它不该把真正的错误一起吞掉。
     */
    public static void writeCritical(String line) {
        if (line == null) return;
        synchronized (PENDING) {
            for (String part : splitLine(line)) {
                if (PENDING.size() >= MAX_PENDING) PENDING.remove(0);
                PENDING.add(part);
            }
        }
        if (scheduled) return;
        scheduled = true;
        try {
            MAIN.postDelayed(FLUSH, 1200L);
        } catch (Throwable t) {
            scheduled = false;
        }
    }

    /** 这一批是不是全是警告 / 错误行：接收端据此决定关掉详细日志时要不要落盘。 */
    static boolean allCritical(String lines) {
        if (lines == null || lines.length() == 0) return false;
        int start = 0;
        while (start < lines.length()) {
            int end = lines.indexOf('\n', start);
            if (end < 0) end = lines.length();
            String one = lines.substring(start, end);
            if (!(one.startsWith("W ") || one.startsWith("E "))) return false;
            start = end + 1;
        }
        return true;
    }

    /** 日志统一入口：普通流程、警告、错误都从这里进。 */
    static void write(String line) {
        if (disabled || line == null) return;
        synchronized (PENDING) {
            for (String part : splitLine(line)) {
                if (PENDING.size() >= MAX_PENDING) PENDING.remove(0);
                PENDING.add(part);
            }
        }
        if (scheduled) return;
        scheduled = true;
        try {
            MAIN.postDelayed(FLUSH, 1200L);
        } catch (Throwable t) {
            scheduled = false;
        }
    }

    /**
     * 热重载：旧代把排队中的日志和主线程泵停掉。
     * 不清理的话，旧代的 FLUSH 还会在换代码之后继续往模块进程发日志，
     * 新代再排一份，日志里同一行会重复出现两次（双份挂载的日志版）。
     */
    static void resetForReload() {
        try {
            MAIN.removeCallbacks(FLUSH);
        } catch (Throwable ignored) {
        }
        synchronized (PENDING) {
            PENDING.clear();
        }
        scheduled = false;
    }

    private static final Runnable FLUSH = new Runnable() {
        @Override
        public void run() {
            scheduled = false;
            flush();
        }
    };

    private static void flush() {
        String[] lines;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) return;
            lines = PENDING.toArray(new String[0]);
            PENDING.clear();
        }
        Context ctx = context();
        if (ctx == null) {
            // 入口早期 Application 还没建好拿不到 Context：别永久关掉，
            // 把这批塞回缓冲，下一批日志触发时再发。
            synchronized (PENDING) {
                for (int i = lines.length - 1; i >= 0; i--) {
                    if (PENDING.size() < MAX_PENDING) PENDING.add(0, lines[i]);
                }
            }
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (String line : lines) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(line);
            }
            Intent intent = new Intent(ACTION);
            // 必须写成显式广播：Android 8 以后，给「别的应用的清单接收器」发隐式广播会被直接丢掉，
            // 表现就是设置页日志永远是空的。
            intent.setClassName(Glass.PKG, Glass.PKG + ".LogReceiver");
            // 模块应用万一处于 stopped 状态（刚更新完还没打开过设置页），
            // 不带这个标记广播会被系统直接丢掉，日志就永远送不到。
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            intent.putExtra(EXTRA_LINES, sb.toString());
            ctx.sendBroadcast(intent);
        } catch (Throwable t) {
            // 失败不永久关掉：旧版模块进程没注册接收器时这里会失败，
            // 一旦永久关闭，用户升级模块后也永远收不到日志了。宁可下一轮再试。
            failures++;
            if (failures == 3) {
                Glass.warn("日志广播送不出去（接收端可能没注册）：" + t);
            }
        }
    }

    /** 微信进程里拿 Context：优先缓存，其次问 ActivityThread。 */
    private static Context context() {
        Context cached = app;
        if (cached != null) return cached;
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object application = thread.getMethod("currentApplication").invoke(null);
            if (application instanceof Context) {
                Context ctx = (Context) application;
                app = ctx;
                return ctx;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
