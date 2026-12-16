package com.aurora.dock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

/**
 * 设置界面（模块进程）→ 抖音进程 的即时同步通道。
 *
 * 原来只靠 `XSharedPreferences` 去读模块那份 prefs 文件：写入用的是 apply()（异步落盘），
 * 文件又是「临时文件 + rename」换上去的，权限会跟着丢，宿主那边经常读到旧值甚至读不到 ——
 * 表现就是「设置里改了，开关不生效」。
 *
 * 现在两条腿走路：
 *   1. 写入改成同步 commit()，落盘后立刻把文件设成可读（DockPrefs.publish）；
 *   2. 设置界面每改一次，直接给抖音进程发一个广播，宿主收到就写进自己的 prefs 并马上应用。
 *      这条路不依赖文件权限，最快，也最稳。
 */
public final class SettingsSync {

    /**
     * 广播动作。
     *
     * 收端会按类型/范围逐个校验（所有值都走 DockPrefs 的 setter，本身就会 clamp），
     * 所以外来的伪造最多改个 Dock 尺寸，不会碰到任何别的状态。
     */
    public static final String ACTION = "com.aurora.dock.SETTINGS_CHANGED";

    /**
     * 宿主 → 模块的「把设置推给我」请求（0.2.15 前置）。
     *
     * 0.2.14 真机日志：Spotify / X / Threads 冷启动时 Provider 同步读不到
     * （入口心跳「设置同步=无更新/读不到 日志=关」），prefs 文件那条路也被
     * SELinux 挡住，于是这三家永远拿不到日志开关。广播这条路不依赖包可见性
     * 和文件权限：宿主发显式广播到模块包，模块进程的 SettingsRequestReceiver
     * 收到后按当前设置回推一遍 SETTINGS_CHANGED 到请求方包名。
     */
    public static final String REQUEST_ACTION = "com.aurora.dock.SETTINGS_REQUEST";

    private static BroadcastReceiver receiver;

    private SettingsSync() {
    }

    // ------------------------------------------------------------ 抖音进程侧

    /** 在宿主进程里挂上接收器（Application.onCreate 之后调用一次）。 */
    static void register(Context context) {
        if (context == null || receiver != null) return;
        try {
            final Context app = context.getApplicationContext();
            receiver = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent intent) {
                    try {
                        if (intent == null) return;
                        apply(app, intent);
                    } catch (Throwable t) {
                        Glass.warnOnce("settings-broadcast", "接收设置广播失败: " + t);
                    }
                }
            };
            IntentFilter filter = new IntentFilter(ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            Glass.log("设置:已挂上即时同步通道");
        } catch (Throwable t) {
            Glass.warnOnce("settings-register", "注册设置广播失败: " + t);
        }
    }

    /** 把广播里的值写进宿主自己的配置，然后立刻作用到正在跑的 Dock。 */
    private static void apply(Context context, Intent intent) {
        boolean changed = false;
        if (intent.hasExtra("enabled")) {
            DockPrefs.setEnabled(context, intent.getBooleanExtra("enabled", true));
            changed = true;
        }
        if (intent.hasExtra("show_plus")) {
            DockPrefs.setShowPlusButton(context, intent.getBooleanExtra("show_plus", true));
            changed = true;
        }
        if (intent.hasExtra("show_labels")) {
            DockPrefs.setShowLabels(context, intent.getBooleanExtra("show_labels", true));
            changed = true;
        }
        if (intent.hasExtra("verbose_log")) {
            boolean verbose = intent.getBooleanExtra("verbose_log", true);
            DockPrefs.setLogEnabled(context, verbose);
            Glass.setVerbose(verbose);
            changed = true;
        }
        if (intent.hasExtra("height")) {
            DockPrefs.setHeightDp(context, intent.getIntExtra("height", DockPrefs.DEF_HEIGHT));
            changed = true;
        }
        if (intent.hasExtra("tab_width")) {
            DockPrefs.setTabWidthDp(context, intent.getIntExtra("tab_width", DockPrefs.DEF_TAB_WIDTH));
            changed = true;
        }
        if (intent.hasExtra("side_margin")) {
            DockPrefs.setSideMarginDp(context, intent.getIntExtra("side_margin",
                    DockPrefs.DEF_SIDE_MARGIN));
            changed = true;
        }
        if (intent.hasExtra("side_margin_5")) {
            DockPrefs.setSideMargin5Dp(context, intent.getIntExtra("side_margin_5",
                    DockPrefs.DEF_SIDE_MARGIN_5));
            changed = true;
        }
        if (intent.hasExtra("bottom_gap")) {
            DockPrefs.setBottomGapDp(context, intent.getIntExtra("bottom_gap",
                    DockPrefs.DEF_BOTTOM_GAP));
            changed = true;
        }
        if (intent.hasExtra("theme_mode")) {
            DockPrefs.setThemeMode(context, intent.getIntExtra("theme_mode", 0));
            changed = true;
        }
        if (intent.hasExtra("glass_alpha")) {
            DockPrefs.setGlassAlpha(context, intent.getIntExtra("glass_alpha", 100));
            changed = true;
        }
        if (intent.hasExtra("hide_glass_background")) {
            DockPrefs.setHideGlassBackground(context,
                    intent.getBooleanExtra("hide_glass_background", false));
            changed = true;
        }
        if (intent.hasExtra("bottom_transparent")) {
            DockPrefs.setBottomTransparent(context,
                    intent.getBooleanExtra("bottom_transparent", true));
            changed = true;
        }
        if (intent.hasExtra("hosts")) {
            // 按行分隔的宿主包名：哪一格开着、哪一格关掉，一次带过来。
            String raw = intent.getStringExtra("hosts");
            java.util.Set<String> set = new java.util.LinkedHashSet<String>();
            if (raw != null) {
                for (String part : raw.split("\n")) {
                    String p = part.trim();
                    if (!p.isEmpty()) set.add(p);
                }
            }
            DockPrefs.setEnabledHosts(context, set);
            changed = true;
        }
        if (intent.hasExtra("video_tint")) {
            DockPrefs.setVideoTintFallback(context,
                    intent.getBooleanExtra("video_tint", true));
            changed = true;
        }
        if (!changed) return;
        Glass.log("设置:收到设置界面的改动，立刻应用");
        Hosts.applySettings(context.getPackageName());
        GlassDockController.applySettings();
    }

    // ------------------------------------------------------------ 宿主进程侧（请求）

    /**
     * 冷启动时向模块进程请求一次设置回推（0.2.15 前置）。
     * 显式广播带 FLAG_INCLUDE_STOPPED_PACKAGES：模块进程没在跑也会被拉起来回推。
     * 回推走既有的 apply()，重复请求是幂等的（同一份值再应用一次无副作用）。
     */
    static void requestSettings(Context context) {
        if (context == null) return;
        try {
            Context app = context.getApplicationContext();
            Intent intent = new Intent(REQUEST_ACTION);
            intent.setPackage(Glass.PKG);
            intent.putExtra("requester", app.getPackageName());
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            app.sendBroadcast(intent);
        } catch (Throwable t) {
            Glass.warnOnce("settings-request", "发送设置请求广播失败: " + t);
        }
    }

    // ------------------------------------------------------------ 模块进程侧

    /** 收到宿主的设置请求时：按模块当前设置回推给请求方一个包。 */
    static void pushCurrent(Context context, String pkg) {
        if (context == null || pkg == null) return;
        try {
            Intent intent = buildIntent(
                    DockPrefs.enabled(context),
                    DockPrefs.showPlusButton(context),
                    DockPrefs.showLabels(context),
                    DockPrefs.logEnabled(context),
                    DockPrefs.heightDp(context),
                    DockPrefs.tabWidthDp(context),
                    DockPrefs.sideMarginDp(context),
                    DockPrefs.sideMargin5Dp(context),
                    DockPrefs.bottomGapDp(context),
                    DockPrefs.bottomTransparent(context),
                    DockPrefs.videoTintFallback(context),
                    DockPrefs.themeMode(context),
                    DockPrefs.glassAlpha(context),
                    DockPrefs.hideGlassBackground(context),
                    DockPrefs.enabledHosts(context));
            intent.setPackage(pkg);
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            context.sendBroadcast(intent);
        } catch (Throwable t) {
            Glass.warnOnce("settings-push-current", "回推设置失败: " + t);
        }
    }

    private static Intent buildIntent(boolean enabled, boolean showPlus, boolean showLabels,
                                      boolean verboseLog, int height, int tabWidth,
                                      int sideMargin, int sideMargin5, int bottomGap,
                                      boolean bottomTransparent, boolean videoTint,
                                      int themeMode, int glassAlpha, boolean hideBackground,
                                      java.util.Set<String> hosts) {
        Intent intent = new Intent(ACTION);
        intent.putExtra("enabled", enabled);
        intent.putExtra("show_plus", showPlus);
        intent.putExtra("show_labels", showLabels);
        intent.putExtra("verbose_log", verboseLog);
        intent.putExtra("height", height);
        intent.putExtra("tab_width", tabWidth);
        intent.putExtra("side_margin", sideMargin);
        intent.putExtra("side_margin_5", sideMargin5);
        intent.putExtra("bottom_gap", bottomGap);
        intent.putExtra("bottom_transparent", bottomTransparent);
        intent.putExtra("video_tint", videoTint);
        intent.putExtra("theme_mode", themeMode);
        intent.putExtra("glass_alpha", glassAlpha);
        intent.putExtra("hide_glass_background", hideBackground);
        StringBuilder sb = new StringBuilder();
        if (hosts != null) {
            for (String p : hosts) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(p);
            }
        }
        intent.putExtra("hosts", sb.toString());
        return intent;
    }

    /** 设置界面每改一项就调一次：广播出去 + （兜底）把 prefs 文件设成可读。 */
    static void push(Context context, boolean enabled, boolean showPlus, boolean showLabels,
                     boolean verboseLog, int height, int tabWidth, int sideMargin, int sideMargin5,
                     int bottomGap,
                     boolean bottomTransparent, boolean videoTint,
                     int themeMode, int glassAlpha, boolean hideBackground,
                     java.util.Set<String> hosts) {
        if (context == null) return;
        try {
            // 外观三项（theme_mode / glass_alpha / hide_glass_background）也在
            // buildIntent 里：以前漏在广播外面只能等宿主一秒轮询兜底，
            // 用户在设置里拖透明度会「慢一拍」，看起来就像没生效。
            Intent intent = buildIntent(enabled, showPlus, showLabels, verboseLog,
                    height, tabWidth, sideMargin, sideMargin5, bottomGap,
                    bottomTransparent, videoTint, themeMode, glassAlpha,
                    hideBackground, hosts);
            // 逐个包发：各宿主在自己进程里收，不依赖谁先起来。
            for (String pkg : Hosts.all()) {
                try {
                    Intent one = new Intent(intent);
                    one.setPackage(pkg);
                    context.sendBroadcast(one);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Glass.warnOnce("settings-push", "发送设置广播失败: " + t);
        }
        // 兜底：宿主下次启动时还能从文件里读到同一份配置。
        DockPrefs.publish(context);
    }
}
