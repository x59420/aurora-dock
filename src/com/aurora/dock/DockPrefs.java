package com.aurora.dock;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Aurora Dock 自己的配置。
 *
 * 存在抖音进程里的私有 SharedPreferences 中：模块的代码本来就跑在宿主进程里，
 * 设置页（注入在抖音设置页里的那个入口）和 Dock 用的是进程里的同一份，
 * 不需要跨进程、也不需要读写模块 APK 所在目录。
 */
public final class DockPrefs {

    static final String NAME = "aurora_dock_settings";

    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_HEIGHT = "dock_height_dp";
    private static final String KEY_TAB_WIDTH = "tab_width_dp";
    private static final String KEY_SIDE_MARGIN = "side_margin_dp_v3";
    /** 五格底栏（小红书 / 淘宝 / 拼多多 / YouTube / 得物）单独一套左右留白。 */
    private static final String KEY_SIDE_MARGIN_5 = "side_margin_5_dp_v1";
    private static final String KEY_BOTTOM_GAP = "bottom_gap_dp_v3";
    private static final String KEY_SHOW_PLUS = "show_plus";
    private static final String KEY_SHOW_LABELS = "show_labels";
    private static final String KEY_ENTRY_OFFSET = "entry_top_offset_dp";
    /** 日志开关：关掉之后只留警告/错误，LSPosed 里不再刷日常流程。 */
    private static final String KEY_LOG = "verbose_log";
    /** 日志自动上传用的 GitHub 令牌：只存模块自己的配置，不广播、不进 Provider。 */
    private static final String KEY_GH_TOKEN = "github_log_token";
    private static final String KEY_LOG_UPLOAD_AT = "log_upload_at";
    private static final String KEY_LOG_UPLOAD_STATUS = "log_upload_status";
    private static final String KEY_HIDE_DESKTOP = "hide_desktop_icon";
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
    private static final String KEY_HOSTS_COLLAPSED = "hosts_collapsed_cats";
    private static final String KEY_QQ_ENABLED = "qq_enabled";
    private static final String KEY_QQ_HEIGHT = "qq_height_dp";
    private static final String KEY_QQ_TAB_WIDTH = "qq_tab_width_dp";
    private static final String KEY_QQ_SIDE_MARGIN = "qq_side_margin_dp";
    private static final String KEY_QQ_BOTTOM_GAP = "qq_bottom_gap_dp";
    private static final String KEY_THEME_MODE = "theme_mode";
    /** 玻璃表面的不透明度（0-100，100 = 现在这套默认浓淡）。 */
    private static final String KEY_GLASS_ALPHA = "glass_alpha";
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

    /** 默认值就是 0.4.x 一直在用的那套参数：64dp 高、单格 76dp、左右各 24dp、离底 8dp。 */
    static final int DEF_HEIGHT = 64;
    static final int DEF_TAB_WIDTH = 76;
    static final int DEF_SIDE_MARGIN = 40;
    /** 五格底栏默认留白 24dp：四格那条按 40dp 显得空，五格再留 40 就挤了。 */
    static final int DEF_SIDE_MARGIN_5 = 24;
    static final int DEF_BOTTOM_GAP = 8;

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

    /** 微信开关：总开关 + 微信这一格。 */
    public static boolean wxEnabled(Context context) {
        return enabled(context) && hostEnabled(context, Hosts.WX);
    }

    /** QQ 开关：总开关 + QQ 这一格。 */
    public static boolean qqEnabled(Context context) {
        return enabled(context) && hostEnabled(context, Hosts.QQ);
    }

    public static void setQqEnabled(Context context, boolean value) {
        setHostEnabled(context, Hosts.QQ, value);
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

    /** 设置页里被收起的宿主分类。空集合 = 全部展开。 */
    public static java.util.Set<String> collapsedCats(Context context) {
        java.util.Set<String> out = new java.util.LinkedHashSet<String>();
        try {
            String raw = prefs(context).getString(KEY_HOSTS_COLLAPSED, "");
            if (raw == null) return out;
            for (String part : raw.split("\n")) {
                String p = part.trim();
                if (!p.isEmpty()) out.add(p);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void setCollapsedCats(Context context, java.util.Set<String> cats) {
        StringBuilder sb = new StringBuilder();
        if (cats != null) {
            for (String c : cats) {
                if (c == null || c.trim().isEmpty()) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(c.trim());
            }
        }
        writeString(context, KEY_HOSTS_COLLAPSED, sb.toString());
    }

    public static void setHostEnabled(Context context, String pkg, boolean value) {
        java.util.Set<String> set = enabledHosts(context);
        if (value) set.add(pkg); else set.remove(pkg);
        setEnabledHosts(context, set);
    }

    static int qqHeightDp(Context context) { return readInt(context, KEY_QQ_HEIGHT, DEF_HEIGHT); }
    static void setQqHeightDp(Context context, int value) { writeInt(context, KEY_QQ_HEIGHT, value); }
    static int qqTabWidthDp(Context context) { return readInt(context, KEY_QQ_TAB_WIDTH, DEF_TAB_WIDTH); }
    static void setQqTabWidthDp(Context context, int value) { writeInt(context, KEY_QQ_TAB_WIDTH, value); }
    static int qqSideMarginDp(Context context) { return readInt(context, KEY_QQ_SIDE_MARGIN, DEF_SIDE_MARGIN); }
    static void setQqSideMarginDp(Context context, int value) { writeInt(context, KEY_QQ_SIDE_MARGIN, value); }
    static int qqBottomGapDp(Context context) { return readInt(context, KEY_QQ_BOTTOM_GAP, DEF_BOTTOM_GAP); }
    static void setQqBottomGapDp(Context context, int value) { writeInt(context, KEY_QQ_BOTTOM_GAP, value); }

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

    public static boolean showLabels(Context context) {
        return readBool(context, KEY_SHOW_LABELS, true);
    }

    public static void setShowLabels(Context context, boolean value) {
        writeBool(context, KEY_SHOW_LABELS, value);
    }

    public static int heightDp(Context context) {
        return clamp(readInt(context, KEY_HEIGHT, DEF_HEIGHT), MIN_HEIGHT, MAX_HEIGHT);
    }

    public static void setHeightDp(Context context, int value) {
        writeInt(context, KEY_HEIGHT, clamp(value, MIN_HEIGHT, MAX_HEIGHT));
    }

    public static int tabWidthDp(Context context) {
        return clamp(readInt(context, KEY_TAB_WIDTH, DEF_TAB_WIDTH), MIN_TAB_WIDTH, MAX_TAB_WIDTH);
    }

    public static void setTabWidthDp(Context context, int value) {
        writeInt(context, KEY_TAB_WIDTH, clamp(value, MIN_TAB_WIDTH, MAX_TAB_WIDTH));
    }

    /** 四格底栏（微信 / QQ 四格）用的左右留白。 */
    public static int sideMarginDp(Context context) {
        return clamp(readInt(context, KEY_SIDE_MARGIN, DEF_SIDE_MARGIN),
                MIN_SIDE_MARGIN, MAX_SIDE_MARGIN);
    }

    public static void setSideMarginDp(Context context, int value) {
        writeInt(context, KEY_SIDE_MARGIN, clamp(value, MIN_SIDE_MARGIN, MAX_SIDE_MARGIN));
    }

    /** 五格底栏用的左右留白（默认 24dp）。 */
    public static int sideMargin5Dp(Context context) {
        return clamp(readInt(context, KEY_SIDE_MARGIN_5, DEF_SIDE_MARGIN_5),
                MIN_SIDE_MARGIN, MAX_SIDE_MARGIN);
    }

    public static void setSideMargin5Dp(Context context, int value) {
        writeInt(context, KEY_SIDE_MARGIN_5, clamp(value, MIN_SIDE_MARGIN, MAX_SIDE_MARGIN));
    }

    /**
     * 按格子数选留白：五格（含五格以上）走那一套 24dp 的，四格走 40dp 的。
     *
     * 用户要的是「五个 tab 的软件左右留白 24dp，四个 tab 的照旧 40dp」，
     * 而且设置页里两项分开调 —— 所以这里不接受「一个值管全部」。
     */
    public static int sideMarginDp(Context context, int tabCount) {
        return tabCount >= 5 ? sideMargin5Dp(context) : sideMarginDp(context);
    }

    public static int bottomGapDp(Context context) {
        return clamp(readInt(context, KEY_BOTTOM_GAP, DEF_BOTTOM_GAP),
                MIN_BOTTOM_GAP, MAX_BOTTOM_GAP);
    }

    public static void setBottomGapDp(Context context, int value) {
        writeInt(context, KEY_BOTTOM_GAP, clamp(value, MIN_BOTTOM_GAP, MAX_BOTTOM_GAP));
    }

    /** 设置入口在抖音设置页里往下挪多少（避开顶部标题栏）。 */
    public static int entryOffsetDp(Context context) {
        return clamp(readInt(context, KEY_ENTRY_OFFSET, 0), 0, 240);
    }

    /** 隐藏桌面图标；设置 Activity 仍可被微信入口调用。 */
    public static boolean hideDesktopIcon(Context context) {
        return readBool(context, KEY_HIDE_DESKTOP, false);
    }

    public static void setHideDesktopIcon(Context context, boolean value) {
        writeBool(context, KEY_HIDE_DESKTOP, value);
        DesktopIcon.apply(context, value);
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

    // ------------------------------------------------------------ 虚拟底栏学到的规格（0.2.15 前置）

    /**
     * 每个虚拟宿主「学到的」实际格数与标签（存在宿主自己的 prefs 里）。
     *
     * 用途：冷启动探不到时先按上次学到的规格摆 Dock，不再退回写死的
     * forcedTabs——会员状态增减 tab、宿主灰度换格子时，写死数量必错位。
     * 只在迟滞确认后的校准（连续多轮一致）时写入，单轮误探不污染记忆。
     */
    public static int learnedVirtualCount(Context context, String pkg) {
        try {
            int n = prefs(context).getInt("vbar_count_" + pkg, 0);
            return n >= 3 && n <= 7 ? n : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static String[] learnedVirtualLabels(Context context, String pkg) {
        try {
            String raw = prefs(context).getString("vbar_labels_" + pkg, null);
            if (raw == null || raw.isEmpty()) return null;
            return raw.split("\n", -1);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void setLearnedVirtual(Context context, String pkg,
                                         int count, String[] labels) {
        try {
            if (count < 3 || count > 7) return;
            SharedPreferences.Editor editor = prefs(context).edit();
            editor.putInt("vbar_count_" + pkg, count);
            if (labels != null) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < count; i++) {
                    if (i > 0) sb.append('\n');
                    String s = i < labels.length && labels[i] != null ? labels[i] : "";
                    sb.append(s.replace('\n', ' '));
                }
                editor.putString("vbar_labels_" + pkg, sb.toString());
            }
            editor.apply();
        } catch (Throwable ignored) {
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

    public static long logUploadAt(Context context) {
        try {
            return prefs(context).getLong(KEY_LOG_UPLOAD_AT, 0L);
        } catch (Throwable t) {
            return 0L;
        }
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
                    new de.robv.android.xposed.XSharedPreferences("com.aurora.dock", NAME);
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

    /** 玻璃表面不透明度，0-100。默认 100 = 和以前一模一样，不改外观。 */
    public static int glassAlpha(Context context) {
        return clamp(readInt(context, KEY_GLASS_ALPHA, 100), 0, 100);
    }

    public static void setGlassAlpha(Context context, int value) {
        writeInt(context, KEY_GLASS_ALPHA, clamp(value, 0, 100));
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

    public static void setEntryOffsetDp(Context context, int value) {
        writeInt(context, KEY_ENTRY_OFFSET, clamp(value, 0, 240));
    }

    public static void resetAll(Context context) {
        try {
            prefs(context).edit().clear()
                    .putLong(KEY_REV, System.currentTimeMillis()).apply();
        } catch (Throwable ignored) {
        }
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
            editor.putBoolean(KEY_SHOW_LABELS, c.getInt(c.getColumnIndexOrThrow("show_labels")) != 0);
            editor.putInt(KEY_HEIGHT, c.getInt(c.getColumnIndexOrThrow("height")));
            editor.putInt(KEY_TAB_WIDTH, c.getInt(c.getColumnIndexOrThrow("tab_width")));
            editor.putInt(KEY_SIDE_MARGIN, c.getInt(c.getColumnIndexOrThrow("side_margin")));
            editor.putInt(KEY_SIDE_MARGIN_5, c.getInt(c.getColumnIndexOrThrow("side_margin_5")));
            editor.putInt(KEY_BOTTOM_GAP, c.getInt(c.getColumnIndexOrThrow("bottom_gap")));
            editor.putInt(KEY_ENTRY_OFFSET, c.getInt(c.getColumnIndexOrThrow("entry_offset")));
            boolean verbose = c.getInt(c.getColumnIndexOrThrow("verbose_log")) != 0;
            editor.putBoolean(KEY_LOG, verbose);
            editor.putBoolean(KEY_HIDE_DESKTOP, c.getInt(c.getColumnIndexOrThrow("hide_desktop")) != 0);
            editor.putInt(KEY_THEME_MODE, c.getInt(c.getColumnIndexOrThrow("theme_mode")));
            editor.putInt(KEY_GLASS_ALPHA, c.getInt(c.getColumnIndexOrThrow("glass_alpha")));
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
            editor.putBoolean(KEY_SHOW_LABELS, remote.getBoolean(KEY_SHOW_LABELS, true));
            editor.putInt(KEY_HEIGHT, remote.getInt(KEY_HEIGHT, DEF_HEIGHT));
            editor.putInt(KEY_TAB_WIDTH, remote.getInt(KEY_TAB_WIDTH, DEF_TAB_WIDTH));
            editor.putInt(KEY_SIDE_MARGIN, remote.getInt(KEY_SIDE_MARGIN, DEF_SIDE_MARGIN));
            editor.putInt(KEY_SIDE_MARGIN_5,
                    remote.getInt(KEY_SIDE_MARGIN_5, DEF_SIDE_MARGIN_5));
            editor.putInt(KEY_BOTTOM_GAP, remote.getInt(KEY_BOTTOM_GAP, DEF_BOTTOM_GAP));
            editor.putInt(KEY_ENTRY_OFFSET, remote.getInt(KEY_ENTRY_OFFSET, 0));
            editor.putBoolean(KEY_LOG, remote.getBoolean(KEY_LOG, false));
            editor.putBoolean(KEY_HIDE_DESKTOP,
                    remote.getBoolean(KEY_HIDE_DESKTOP, false));
            editor.putInt(KEY_THEME_MODE, remote.getInt(KEY_THEME_MODE, 0));
            editor.putInt(KEY_GLASS_ALPHA, remote.getInt(KEY_GLASS_ALPHA, 100));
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
