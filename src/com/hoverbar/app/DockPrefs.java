package com.hoverbar.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * HoverBar 自己的配置。
 *
 * 存在抖音进程里的私有 SharedPreferences 中：模块的代码本来就跑在宿主进程里，
 * 设置页（注入在抖音设置页里的那个入口）和 Dock 用的是进程里的同一份，
 * 不需要跨进程、也不需要读写模块 APK 所在目录。
 */
public final class DockPrefs {

    static final String NAME = "hoverbar_dock_settings";

    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_SHOW_PLUS = "show_plus";
    private static final String KEY_ENTRY_OFFSET = "entry_top_offset_dp";
    /** 日志开关：关掉之后只留警告/错误，LSPosed 里不再刷日常流程。 */
    private static final String KEY_LOG = "verbose_log";
    /** 日志自动上传用的 GitHub 令牌：只存模块自己的配置，不广播、不进 Provider。 */
    private static final String KEY_GH_TOKEN = "github_log_token";
    private static final String KEY_LOG_UPLOAD_AT = "log_upload_at";
    /** 宿主最近一次经 SettingsProvider 读设置的时刻（模块进程写，状态卡判活）。 */
    private static final String KEY_LAST_HOST_SEEN = "last_host_seen_ms";
    private static final String KEY_LOG_UPLOAD_STATUS = "log_upload_status";
    /** 启用着玻璃 Dock 的宿主包名（换行分隔）。 */
    private static final String KEY_HOSTS = "enabled_hosts";
    /**
     * 上一次写盘时「宿主清单」长什么样。
     *
     * 宿主清单变了（0.1.6 删了五个 Compose 宿主、加了小红书 / 闲鱼 / 淘宝 / 拼多多 / 得物），
     * 升级上来的手机上 KEY_HOSTS 里只有旧的那九个 —— 不在里面就等于没勾，新加的五个
     * 用户得自己去设置页点一遍。用户要的是「新加的自动勾上」，所以这里记一份旧清单，
     * 对不上的包按「新增」处理自动加进去；用户自己关掉的（旧清单里本来就有）不受影响。
     */
    private static final String KEY_HOSTS_REV = "enabled_hosts_rev";
    /** 设置页宿主分类里被收起的那些分类名（换 tab / 重开设置都要记住）。 */
    private static final String KEY_HOSTS_EXPANDED = "hosts_expanded_cats";
    private static final String KEY_THEME_MODE = "theme_mode";
    /** 设置页悬浮底栏：0=Miuix（默认），1=玻璃（HoverBar 自己的 Kyant 玻璃底栏）。只影响设置页自己，不同步宿主。 */
    private static final String KEY_FLOATING_BAR = "floating_bar_style";
    /** 设置页 Monet 调色盘：默认关；开了才出强调色/色彩风格/色彩标准。只影响设置页。 */
    private static final String KEY_MONET = "monet_enabled";
    /** 强调色下标：0=默认（系统 Monet 种子），1..15=KernelSU 同款色板。 */
    private static final String KEY_ACCENT = "accent_color";
    /** 色彩风格下标：0=TonalSpot 1=Neutral 2=Vibrant 3=Expressive 4=Rainbow 5=FruitSalad 6=Monochrome 7=Fidelity。 */
    private static final String KEY_COLOR_STYLE = "color_style";
    /** 色彩标准：0=SPEC_2021，1=SPEC_2025。 */
    private static final String KEY_COLOR_SPEC = "color_spec";
    /** 隐藏玻璃背景：只留图标，不画那块玻璃。 */
    private static final String KEY_HIDE_BG = "hide_glass_background";
    /** 底部背景透明：清掉原生底栏那一条的底色 / 渐变压暗层。 */
    private static final String KEY_BOTTOM_TRANSPARENT = "bottom_transparent";
    /** 原生弹层 / 菜单背景透明：底部菜单、分享面板这类宿主自己铺的那层底。 */
    /** 抓不到视频画面时，用界面主色垫底（不开就是原来的纯黑玻璃）。 */
    private static final String KEY_VIDEO_TINT = "video_tint_fallback";
    /** 消息防撤回：拦住把消息改写成「撤回了一条消息」的那次落库。 */
    /** 聊天页头像上方显示时分秒。 */
    /** 配置版本号：模块里的设置页写盘时打一个时间戳，宿主这边比它新才覆盖。 */
    private static final String KEY_REV = "settings_rev";

    /**
     * Dock 尺寸固定，不再是设置项（用户 2026-12-16：删掉尺寸调整）：
     * 高 64dp、四格左右留白 40dp、五格 24dp、离底 8dp，全宿主一致。
     */
    public static final int HEIGHT_DP = 64;
    public static final int SIDE_MARGIN_DP = 40;
    public static final int SIDE_MARGIN_5_DP = 24;
    public static final int BOTTOM_GAP_DP = 8;

    /** 按格子数选留白：五格（含以上）24dp，四格及以下 40dp。 */
    public static int sideMarginDp(int tabCount) {
        return tabCount >= 5 ? SIDE_MARGIN_5_DP : SIDE_MARGIN_DP;
    }

    static final int MIN_HEIGHT = 52;
    static final int MAX_HEIGHT = 88;
    static final int MIN_TAB_WIDTH = 60;
    static final int MAX_TAB_WIDTH = 100;
    static final int MIN_SIDE_MARGIN = 12;
    static final int MAX_SIDE_MARGIN = 40;
    static final int MIN_BOTTOM_GAP = 0;
    static final int MAX_BOTTOM_GAP = 28;

    private DockPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    /**
     * 状态卡判活时间戳：宿主进程每次经 SettingsProvider 读设置，
     * Provider 在模块进程里打这个戳（5 秒节流，不 bump settings_rev，
     * 不触发设置同步）。日志开关关着、日志被清时也能判活。
     * 只在模块进程调用（Provider/设置页）；宿主进程的同名 prefs 是宿主自己的。
     */
    public static void stampHostSeen(Context context) {
        try {
            long now = System.currentTimeMillis();
            SharedPreferences p = prefs(context);
            if (now - p.getLong(KEY_LAST_HOST_SEEN, 0L) < 5000L) return;
            p.edit().putLong(KEY_LAST_HOST_SEEN, now).apply();
        } catch (Throwable ignored) {
        }
    }

    public static long lastHostSeenMs(Context context) {
        try {
            return prefs(context).getLong(KEY_LAST_HOST_SEEN, 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    /** 微信开关：总开关 + 微信这一格。 */
    public static boolean wxEnabled(Context context) {
        return enabled(context) && hostEnabled(context, Hosts.WX);
    }

    /** QQ 开关：总开关 + QQ 这一格。 */
    public static boolean qqEnabled(Context context) {
        return enabled(context) && hostEnabled(context, Hosts.QQ);
    }

    /** 启用着玻璃 Dock 的宿主包名集合（默认全开）。 */
    public static java.util.Set<String> enabledHosts(Context context) {
        String raw = prefs(context).getString(KEY_HOSTS, null);
        java.util.Set<String> out = new java.util.LinkedHashSet<String>();
        if (raw == null) {
            out.addAll(java.util.Arrays.asList(Hosts.all()));
            rememberHostsRev(context);
            return out;
        }
        for (String part : raw.split("\n")) {
            String p = part.trim();
            if (!p.isEmpty()) out.add(p);
        }
        // 宿主清单升级：旧清单里没有的包 = 这次新加的宿主，默认开。
        // 用户自己关掉的那些本来就在旧清单里，不会被重新打开。
        String rev = prefs(context).getString(KEY_HOSTS_REV, "");
        java.util.Set<String> known = new java.util.LinkedHashSet<String>();
        for (String part : rev.split("\n")) {
            String p = part.trim();
            if (!p.isEmpty()) known.add(p);
        }
        boolean changed = false;
        for (String p : Hosts.all()) {
            if (!known.contains(p) && out.add(p)) changed = true;
        }
        if (changed || !rev.equals(revString())) {
            setEnabledHosts(context, out);
            rememberHostsRev(context);
        }
        return out;
    }

    private static String revString() {
        StringBuilder sb = new StringBuilder();
        for (String p : Hosts.all()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(p);
        }
        return sb.toString();
    }

    private static void rememberHostsRev(Context context) {
        writeString(context, KEY_HOSTS_REV, revString());
    }

    public static void setEnabledHosts(Context context, java.util.Set<String> hosts) {
        StringBuilder sb = new StringBuilder();
        if (hosts != null) {
            for (String p : hosts) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(p);
            }
        }
        writeString(context, KEY_HOSTS, sb.toString());
        rememberHostsRev(context);
    }

    public static boolean hostEnabled(Context context, String pkg) {
        return enabledHosts(context).contains(pkg);
    }

    /** 设置页里被展开的宿主分类。空集合 = 全部收起（默认）。 */
    public static java.util.Set<String> expandedCats(Context context) {
        java.util.Set<String> out = new java.util.LinkedHashSet<String>();
        try {
            String raw = prefs(context).getString(KEY_HOSTS_EXPANDED, "");
            if (raw == null) return out;
            for (String part : raw.split("\n")) {
                String p = part.trim();
                if (!p.isEmpty()) out.add(p);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void setExpandedCats(Context context, java.util.Set<String> cats) {
        StringBuilder sb = new StringBuilder();
        if (cats != null) {
            for (String c : cats) {
                if (c == null || c.trim().isEmpty()) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(c.trim());
            }
        }
        writeString(context, KEY_HOSTS_EXPANDED, sb.toString());
    }

    public static void setHostEnabled(Context context, String pkg, boolean value) {
        java.util.Set<String> set = enabledHosts(context);
        if (value) set.add(pkg); else set.remove(pkg);
        setEnabledHosts(context, set);
    }

    public static boolean enabled(Context context) {
        return readBool(context, KEY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean value) {
        writeBool(context, KEY_ENABLED, value);
    }

    public static boolean showPlusButton(Context context) {
        return readBool(context, KEY_SHOW_PLUS, true);
    }

    public static void setShowPlusButton(Context context, boolean value) {
        writeBool(context, KEY_SHOW_PLUS, value);
    }

    /** 设置入口在抖音设置页里往下挪多少（避开顶部标题栏）。 */
    public static int entryOffsetDp(Context context) {
        return clamp(readInt(context, KEY_ENTRY_OFFSET, 0), 0, 240);
    }

    /**
     * 日志开关（默认关）。
     *
     * 用户明确要求：他没开的时候不许悄悄记录任何宿主的日志。
     * 以前默认是开，所以设置页一打开就有一堆别人 App 的运行记录，看着很不舒服。
     * 现在默认关，只有他自己在设置里打开，才会开始收集（也才会写那个文件）。
     */
    public static boolean logEnabled(Context context) {
        if (readBool(context, KEY_LOG, false)) return true;
        // 0.2.0：宿主自己那份还是「关」时，再问一次模块进程的真实设置 ——
        // 联通 / 电信这类没收到过设置广播的宿主，以前就卡死在这里，一行日志都没有。
        // 0.2.12：先走 ContentProvider（Binder，不依赖文件权限），文件读作兜底。
        return moduleLogEnabled(context);
    }

    /**
     * 跨进程读一次「记录日志」开关（0.2.12，Provider 版）。
     *
     * 文件那条路（XSharedPreferences）写入是「临时文件 + rename」，权限会丢，
     * 冷启动的宿主经常读不到 —— 用户开了日志，某些 App 还是一行都没有。
     * Provider 走 Binder 由系统拉起模块进程回答，不受文件权限影响。
     * 3 秒缓存，避免每个页面都跨进程问一次。
     */
    private static volatile long providerLogAt;
    private static volatile boolean providerLogValue;

    public static boolean moduleLogEnabled(Context context) {
        // 模块自己的进程里不要 query 自己的 Provider：开关关着时会无限递归。
        if (context != null && Glass.PKG.equals(context.getPackageName())) {
            return readBool(context, KEY_LOG, false);
        }
        if (context != null) {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - providerLogAt < 3000L) return providerLogValue;
            try {
                android.database.Cursor c = context.getContentResolver().query(
                        SettingsProvider.STATE_URI,
                        new String[]{"verbose_log"}, null, null, null);
                if (c != null) {
                    try {
                        if (c.moveToFirst()) {
                            providerLogValue = c.getInt(0) != 0;
                            providerLogAt = now;
                            return providerLogValue;
                        }
                    } finally {
                        c.close();
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return moduleLogEnabled();
    }

    // ------------------------------------------------------------ 日志自动上传

    public static String githubToken(Context context) {
        try {
            String v = prefs(context).getString(KEY_GH_TOKEN, "");
            return v == null ? "" : v.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    public static void setGithubToken(Context context, String value) {
        writeString(context, KEY_GH_TOKEN, value == null ? "" : value.trim());
    }

    public static void setLogUploadAt(Context context, long at) {
        try {
            prefs(context).edit().putLong(KEY_LOG_UPLOAD_AT, at).apply();
        } catch (Throwable ignored) {
        }
    }

    public static String logUploadStatus(Context context) {
        try {
            String v = prefs(context).getString(KEY_LOG_UPLOAD_STATUS, "");
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    public static void setLogUploadStatus(Context context, String status) {
        try {
            prefs(context).edit()
                    .putString(KEY_LOG_UPLOAD_STATUS, status == null ? "" : status)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /**
     * 跨进程读一次「记录日志」开关（0.2.0）。
     *
     * 宿主进程里的配置是它自己那一份，设置页靠广播把值送过来。可要是这台宿主
     * 从来没收到过广播（联通 / 电信就是这样），它就永远认为用户没开日志 ——
     * 于是「装上去连一行日志都没有」。这里直接读模块进程那份配置。
     * 读不到就当没开，绝不擅自打开记录。
     */
    public static boolean moduleLogEnabled() {
        try {
            de.robv.android.xposed.XSharedPreferences p =
                    new de.robv.android.xposed.XSharedPreferences("com.hoverbar.app", NAME);
            p.reload();
            return p.getBoolean(KEY_LOG, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 0=跟随系统，1=浅色，2=深色。 */
    public static int themeMode(Context context) {
        return clamp(readInt(context, KEY_THEME_MODE, 0), 0, 2);
    }

    public static void setThemeMode(Context context, int value) {
        writeInt(context, KEY_THEME_MODE, clamp(value, 0, 2));
    }

    /** 设置页悬浮底栏：0=Miuix（默认），1=玻璃。旧版界面风格配置不再读取，升级后设置页直接是 Miuix。 */
    public static int floatingBarStyle(Context context) {
        return clamp(readInt(context, KEY_FLOATING_BAR, 0), 0, 1);
    }

    public static void setFloatingBarStyle(Context context, int value) {
        writeInt(context, KEY_FLOATING_BAR, clamp(value, 0, 1));
    }

    /** Monet 调色盘开关，默认关（同 KernelSU）。 */
    public static boolean monetEnabled(Context context) {
        return readBool(context, KEY_MONET, false);
    }

    public static void setMonetEnabled(Context context, boolean value) {
        writeBool(context, KEY_MONET, value);
    }

    /** 强调色下标 0..15，0=默认。 */
    public static int accentColor(Context context) {
        return clamp(readInt(context, KEY_ACCENT, 0), 0, 15);
    }

    public static void setAccentColor(Context context, int value) {
        writeInt(context, KEY_ACCENT, clamp(value, 0, 15));
    }

    /** 色彩风格下标 0..7，默认 TonalSpot。 */
    public static int colorStyle(Context context) {
        return clamp(readInt(context, KEY_COLOR_STYLE, 0), 0, 7);
    }

    public static void setColorStyle(Context context, int value) {
        writeInt(context, KEY_COLOR_STYLE, clamp(value, 0, 7));
    }

    /** 色彩标准 0=SPEC_2021，1=SPEC_2025（默认）。 */
    public static int colorSpec(Context context) {
        return clamp(readInt(context, KEY_COLOR_SPEC, 1), 0, 1);
    }

    public static void setColorSpec(Context context, int value) {
        writeInt(context, KEY_COLOR_SPEC, clamp(value, 0, 1));
    }

    /** 隐藏玻璃背景：只留图标和「＋」，不画那块玻璃。默认关。 */
    public static boolean hideGlassBackground(Context context) {
        return readBool(context, KEY_HIDE_BG, false);
    }

    public static void setHideGlassBackground(Context context, boolean value) {
        writeBool(context, KEY_HIDE_BG, value);
    }

    /** 底部背景透明。默认开；关掉就保留抖音原生那条底色。 */
    public static boolean bottomTransparent(Context context) {
        return readBool(context, KEY_BOTTOM_TRANSPARENT, true);
    }

    public static void setBottomTransparent(Context context, boolean value) {
        writeBool(context, KEY_BOTTOM_TRANSPARENT, value);
    }

    /** 视频画面抓不到时的主色兜底。默认开；关掉就是原来的黑玻璃。 */
    public static boolean videoTintFallback(Context context) {
        return readBool(context, KEY_VIDEO_TINT, true);
    }

    public static void setVideoTintFallback(Context context, boolean value) {
        writeBool(context, KEY_VIDEO_TINT, value);
    }

    public static void setLogEnabled(Context context, boolean value) {
        writeBool(context, KEY_LOG, value);
    }

    /**
     * 让抖音进程读得到这份配置。
     *
     * 设置界面跑在模块进程里，写的是模块包名下的 SharedPreferences；宿主进程用
     * XSharedPreferences 直接读这个文件。这里把文件和目录设成「其他用户可读/可进入」，
     * 不需要 Xposed API（模块进程里没有那个类），纯 java.io 就够。
     */
    public static void publish(Context context) {
        try {
            String dataDir = context.getApplicationInfo().dataDir;
            java.io.File file = new java.io.File(dataDir, "shared_prefs/" + NAME + ".xml");
            java.io.File dir = file.getParentFile();
            if (dir != null && dir.isDirectory()) dir.setExecutable(true, false);
            if (file.isFile()) file.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- 模块设置页

    private static long lastSyncAt;

    /**
     * 通过 ContentProvider 把模块设置同步进来（0.2.12）。
     *
     * 文件那条路（XSharedPreferences）权限会丢、冷启动经常读不到；
     * Provider 走 Binder，由系统拉起模块进程回答当前设置。
     * 版本号比本地新才覆盖，语义和文件版一致。
     *
     * @return 有变化返回 true
     */
    public static boolean syncFromProvider(Context context) {
        if (context == null) return false;
        // 模块自己的进程不需要（也不能）同步自己。
        if (Glass.PKG.equals(context.getPackageName())) return false;
        android.database.Cursor c = null;
        try {
            c = context.getContentResolver().query(
                    SettingsProvider.STATE_URI, null, null, null, null);
            if (c == null || !c.moveToFirst()) return false;
            long remoteRev = c.getLong(c.getColumnIndexOrThrow("settings_rev"));
            long localRev = prefs(context).getLong(KEY_REV, 0L);
            if (remoteRev <= localRev) return false;

            SharedPreferences.Editor editor = prefs(context).edit();
            editor.putBoolean(KEY_ENABLED, c.getInt(c.getColumnIndexOrThrow("enabled")) != 0);
            editor.putBoolean(KEY_SHOW_PLUS, c.getInt(c.getColumnIndexOrThrow("show_plus")) != 0);
            editor.putInt(KEY_ENTRY_OFFSET, c.getInt(c.getColumnIndexOrThrow("entry_offset")));
            boolean verbose = c.getInt(c.getColumnIndexOrThrow("verbose_log")) != 0;
            editor.putBoolean(KEY_LOG, verbose);
            editor.putInt(KEY_THEME_MODE, c.getInt(c.getColumnIndexOrThrow("theme_mode")));
            editor.putBoolean(KEY_HIDE_BG, c.getInt(c.getColumnIndexOrThrow("hide_bg")) != 0);
            editor.putBoolean(KEY_BOTTOM_TRANSPARENT,
                    c.getInt(c.getColumnIndexOrThrow("bottom_transparent")) != 0);
            editor.putBoolean(KEY_VIDEO_TINT, c.getInt(c.getColumnIndexOrThrow("video_tint")) != 0);
            String hostsRaw = c.getString(c.getColumnIndexOrThrow("hosts"));
            if (hostsRaw != null) editor.putString(KEY_HOSTS, hostsRaw);
            editor.putLong(KEY_REV, remoteRev);
            editor.apply();
            providerLogValue = verbose;
            providerLogAt = android.os.SystemClock.uptimeMillis();
            Glass.setVerbose(verbose);
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (c != null) {
                try { c.close(); } catch (Throwable ignored) { }
            }
        }
    }

    /**
     * 把模块自己那个设置页（桌面图标的设置）里改的东西同步进来。
     *
     * 设置页跑在模块进程里，写的是模块包名的 SharedPreferences；
     * 这边（抖音进程）用 XSharedPreferences 直接读那份文件，谁的版本号新用谁的。
     * 读不到（旧式框架/文件不可读）就什么也不做，Dock 继续用本地配置，不会崩。
     *
     * @return 有变化返回 true
     */
    public static boolean syncFromModule(Context context) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastSyncAt < 1000L) return false;
        lastSyncAt = now;
        // 0.2.12：先走 Provider（不依赖文件权限），读不到再退回文件那条路。
        if (syncFromProvider(context)) return true;
        try {
            de.robv.android.xposed.XSharedPreferences remote =
                    new de.robv.android.xposed.XSharedPreferences(Glass.PKG, NAME);
            remote.reload();
            long remoteRev = remote.getLong(KEY_REV, 0L);
            long localRev = prefs(context).getLong(KEY_REV, 0L);
            if (remoteRev <= localRev) return false;

            SharedPreferences.Editor editor = prefs(context).edit();
            editor.putBoolean(KEY_ENABLED, remote.getBoolean(KEY_ENABLED, true));
            editor.putBoolean(KEY_SHOW_PLUS, remote.getBoolean(KEY_SHOW_PLUS, true));
            editor.putInt(KEY_ENTRY_OFFSET, remote.getInt(KEY_ENTRY_OFFSET, 0));
            editor.putBoolean(KEY_LOG, remote.getBoolean(KEY_LOG, false));
            editor.putInt(KEY_THEME_MODE, remote.getInt(KEY_THEME_MODE, 0));
            editor.putBoolean(KEY_HIDE_BG, remote.getBoolean(KEY_HIDE_BG, false));
            editor.putBoolean(KEY_BOTTOM_TRANSPARENT,
                    remote.getBoolean(KEY_BOTTOM_TRANSPARENT, true));
            editor.putBoolean(KEY_VIDEO_TINT, remote.getBoolean(KEY_VIDEO_TINT, true));
            String hostsRaw = remote.getString(KEY_HOSTS, null);
            if (hostsRaw != null) editor.putString(KEY_HOSTS, hostsRaw);
            editor.putLong(KEY_REV, remoteRev);
            editor.apply();
            Glass.setVerbose(remote.getBoolean(KEY_LOG, false));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean readBool(Context context, String key, boolean def) {
        try {
            return prefs(context).getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static void writeBool(Context context, String key, boolean value) {
        try {
            // 用 commit()：设置界面（模块进程）写完马上要 publish 让宿主读得到，
            // apply() 是异步落盘，紧接着 publish 会作用在旧文件上，权限也就丢了。
            prefs(context).edit().putBoolean(key, value)
                    .putLong(KEY_REV, System.currentTimeMillis()).commit();
            publishIfModule(context);
        } catch (Throwable ignored) {
        }
    }

    /** 只有模块自己那个进程写盘时才需要把文件开放给宿主读。 */
    private static void publishIfModule(Context context) {
        try {
            if (context != null && Glass.PKG.equals(context.getPackageName())) {
                publish(context);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int readInt(Context context, String key, int def) {
        try {
            return prefs(context).getInt(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static void writeInt(Context context, String key, int value) {
        try {
            prefs(context).edit().putInt(key, value)
                    .putLong(KEY_REV, System.currentTimeMillis()).commit();
            publishIfModule(context);
        } catch (Throwable ignored) {
        }
    }

    private static void writeString(Context context, String key, String value) {
        try {
            prefs(context).edit().putString(key, value)
                    .putLong(KEY_REV, System.currentTimeMillis()).commit();
            publishIfModule(context);
        } catch (Throwable ignored) {
        }
    }

    public static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
