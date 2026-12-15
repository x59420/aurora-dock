package com.aurora.dock;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * 模块设置对外只读通道（0.2.12）。
 *
 * 为什么加这一条：宿主冷启动时读「记录日志」等开关，以前只能靠
 * XSharedPreferences 去读模块的 prefs 文件。文件写入是「临时文件 + rename」，
 * 权限会跟着丢（SettingsSync 的注释里写过），宿主经常读不到 ——
 * 表现就是用户明明开了日志，某些 App 一行日志都没有。
 *
 * ContentProvider 走 Binder：宿主进程 query 一次，系统把模块进程拉起来
 * 返回当前设置，不依赖文件权限、不依赖广播有没有送到。
 *
 * 只读、只给设置项（不含 GitHub 令牌等敏感值），写操作全部拒绝。
 */
public final class SettingsProvider extends ContentProvider {

    static final String AUTHORITY = "com.aurora.dock.settings";
    static final Uri STATE_URI = Uri.parse("content://" + AUTHORITY + "/state");

    private static final String[] COLUMNS = {
            "verbose_log", "settings_rev", "enabled", "show_plus", "show_labels",
            "height", "tab_width", "side_margin", "side_margin_5", "bottom_gap",
            "entry_offset", "hide_desktop", "theme_mode", "glass_alpha",
            "hide_bg", "bottom_transparent", "video_tint", "hosts"
    };

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        MatrixCursor cursor = new MatrixCursor(COLUMNS);
        try {
            android.content.Context ctx = getContext();
            if (ctx == null) return cursor;
            android.content.SharedPreferences p = ctx.getSharedPreferences(
                    DockPrefs.NAME, android.content.Context.MODE_PRIVATE);
            StringBuilder hosts = new StringBuilder();
            for (String pkg : DockPrefs.enabledHosts(ctx)) {
                if (hosts.length() > 0) hosts.append('\n');
                hosts.append(pkg);
            }
            // verbose_log 直接读本地值：走 DockPrefs.logEnabled 会在开关关着时
            // 反过来 query 自己这个 Provider，无限递归把模块进程拖崩（设置白屏）。
            cursor.addRow(new Object[]{
                    p.getBoolean("verbose_log", false) ? 1 : 0,
                    p.getLong("settings_rev", 0L),
                    DockPrefs.enabled(ctx) ? 1 : 0,
                    DockPrefs.showPlusButton(ctx) ? 1 : 0,
                    DockPrefs.showLabels(ctx) ? 1 : 0,
                    DockPrefs.heightDp(ctx),
                    DockPrefs.tabWidthDp(ctx),
                    DockPrefs.sideMarginDp(ctx),
                    DockPrefs.sideMargin5Dp(ctx),
                    DockPrefs.bottomGapDp(ctx),
                    DockPrefs.entryOffsetDp(ctx),
                    DockPrefs.hideDesktopIcon(ctx) ? 1 : 0,
                    DockPrefs.themeMode(ctx),
                    DockPrefs.glassAlpha(ctx),
                    DockPrefs.hideGlassBackground(ctx) ? 1 : 0,
                    DockPrefs.bottomTransparent(ctx) ? 1 : 0,
                    DockPrefs.videoTintFallback(ctx) ? 1 : 0,
                    hosts.toString()
            });
        } catch (Throwable ignored) {
        }
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.aurora.dock.settings";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        return 0;
    }
}
