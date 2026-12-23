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
    /**
     * 按家日志开关（2026-12-23 用户定）：非空时只记这些宿主的 I 级流水，
     * 哪家出问题单独开哪家、修完关掉；警告/错误不受这个开关限制。
     */
    private static final String KEY_LOG_APPS = "verbose_apps";
    /** 日志自动上传用的 GitHub 令牌：只存模块自己的配置，不广播、不进 Provider。 */
    private static final String KEY_GH_TOKEN = "github_log_token";
    private static final String KEY_LOG_UPLOAD_AT = "log_upload_at";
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

    /**
     * 配置的统一入口（libxposed API 102 远程配置）。
     *
     * <ul>
     *   <li>模块自己的进程（设置页）：{@link ModulePrefs} 经框架服务读写，写完宿主立刻能读到；</li>
     *   <li>宿主进程：框架给的只读快照，1 秒缓存一次（读太频繁会一直走 Binder），
     *       设置页改完最多 1 秒生效 —— 与迁移前「广播即时 + 一秒轮询兜底」的体感一致。</li>
     * </ul>
     *
     * 快照拿不到（框架不支持远程配置 / 不是 LSPosed）时退回宿主自己的本地 prefs，
     * 保证任何情况下读配置都不抛、Dock 不会因为配置读不到而不画。
     */
    private static SharedPreferences prefs(Context context) {
        try {
            if (context != null && Glass.PKG.equals(context.getPackageName())) {
                return ModulePrefs.get(context);
            }
        } catch (Throwable ignored) {
        }
        SharedPreferences remote = remoteSnapshot(context);
        if (remote != null) return remote;
        return context.getApplicationContext()
                .getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    /** 远程配置快照的缓存（宿主进程侧只读）。 */
    private static volatile SharedPreferences snapshot;
    private static volatile long snapshotAt;
    private static volatile boolean snapshotUnsupported;
    private static final long SNAPSHOT_TTL_MS = 1000L;

    private static SharedPreferences remoteSnapshot(Context context) {
        long now = android.os.SystemClock.uptimeMillis();
        SharedPreferences cached = snapshot;
        if (cached != null && now - snapshotAt < SNAPSHOT_TTL_MS) return cached;
        if (snapshotUnsupported) return null;
        try {
            SharedPreferences remote = Hooks.api().getRemotePreferences(NAME);
            snapshot = remote;
            snapshotAt = now;
            return remote;
        } catch (UnsupportedOperationException e) {
            snapshotUnsupported = true;
            Glass.warnOnce("remote-prefs", "Dock:框架不支持远程配置，退回本地配置");
            return null;
        } catch (Throwable t) {
            // 框架还没就绪：这一轮用本地，下次再试。
            return cached;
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
        return readBool(context, KEY_LOG, false);
    }

    /**
     * 只问「记录日志」开关（入口阶段还没有 Context 时用）。
     *
     * 迁移到 API 102 后配置来自框架的远程仓库，不需要 Context 也能读；
     * 读不到就当没开 —— 绝不擅自打开记录。
     */
    public static boolean logEnabled() {
        try {
            SharedPreferences remote = remoteSnapshot(null);
            return remote != null && remote.getBoolean(KEY_LOG, false);
        } catch (Throwable t) {
            return false;
        }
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
     * 按家日志开关：勾了哪几家，就只记哪几家的 I 级流水（空 = 全部按总开关）。
     * 警告 / 错误不受这个开关限制，永远落盘（2026-12-23 用户定）。
     */
    public static java.util.Set<String> logApps(Context context) {
        try {
            java.util.Set<String> v = prefs(context).getStringSet(KEY_LOG_APPS, null);
            return v == null ? new java.util.HashSet<String>() : new java.util.HashSet<String>(v);
        } catch (Throwable t) {
            return new java.util.HashSet<String>();
        }
    }

    public static void setLogApps(Context context, java.util.Set<String> pkgs) {
        try {
            java.util.Set<String> copy = pkgs == null
                    ? new java.util.HashSet<String>() : new java.util.HashSet<String>(pkgs);
            prefs(context).edit().putStringSet(KEY_LOG_APPS, copy)
                    .putLong(KEY_REV, System.currentTimeMillis()).commit();
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- 实时生效

    private static volatile long lastAppliedRev = -1L;
    private static volatile long lastSyncAt;

    /**
     * 把模块设置页改的配置拉到本进程（宿主进程侧）。
     *
     * <p>迁移到 API 102 之后配置只有一份（框架的远程配置仓库）：设置页写、宿主读，
     * 不再需要「广播推一份 + 本地存一份」。这里只做两件事：
     * <ul>
     *   <li>把快照缓存作废，下一读就是新值；</li>
     *   <li>版本号（{@code settings_rev}）变了返回 true，让调用方把新值应用到正在跑的 Dock。</li>
     * </ul>
     * 1 秒节流：宿主各家的 tick 都是这个量级，设置页改完最迟一秒生效。
     *
     * @return 配置有变化返回 true
     */
    public static boolean syncFromModule(Context context) {
        if (context == null) return false;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastSyncAt < 1000L) return false;
        lastSyncAt = now;
        snapshot = null;
        try {
            long rev = prefs(context).getLong(KEY_REV, 0L);
            if (rev == lastAppliedRev) return false;
            lastAppliedRev = rev;
            Glass.setVerbose(prefs(context).getBoolean(KEY_LOG, false));
            Glass.setVerboseApps(logApps(context));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean readBool(Context context, String key, boolean def) {        try {
            return prefs(context).getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static void writeBool(Context context, String key, boolean value) {
        try {
            // 用 commit()：写完立刻返回，宿主下一秒读到的就是新值。
            prefs(context).edit().putBoolean(key, value)
                    .putLong(KEY_REV, System.currentTimeMillis()).commit();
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
        } catch (Throwable ignored) {
        }
    }

    private static void writeString(Context context, String key, String value) {
        try {
            prefs(context).edit().putString(key, value)
                    .putLong(KEY_REV, System.currentTimeMillis()).commit();
        } catch (Throwable ignored) {
        }
    }

    public static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
