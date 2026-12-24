package com.hoverbar.app;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.WindowInsets;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

/**
 * HoverBar 的公共常量与日志。
 *
 * 这个模块只做一件事：把微信底部那一条原生导航栏换成悬浮液态玻璃 Dock。
 * 玻璃的形状、材质、参数全部沿用 Kyant AndroidLiquidGlass，
 * 点击仍然是转发给微信自己的原生导航项，模块不接管任何切换逻辑。
 */
public final class Glass {

    /** 模块自己的包名（设置界面在模块进程里跑）。 */
    public static final String PKG = "com.hoverbar.app";

    /** LSPosed 日志里搜索这个 tag。 */
    static final String TAG = "HoverBar";

    /**
     * 版本号。
     *
     * 以前这里是个手写常量，改版经常忘了同步 —— 日志里一直打印旧版本号（0.1.3），
     * 排查时根本分不清用户装的是哪一版。现在优先读模块 APK 自己的 versionName，
     * 读不到才用这个常量兜底；改版只需要改 build.gradle.kts 一处。
     */
    static final String VER_FALLBACK = "0.2.100";

    /**
     * Dock 上沿（窗口坐标），按实际定位公式：可见区底边（与屏底−导航栏
     * 取小）− 用户底边距 − 用户高度。旧「与原生栏同中心」公式在内容铺到
     * 物理屏底的宿主把上沿算低约 12dp，控件抬不够（贴吧真机反馈）。
     * 量不到可见区时返回 fallback（同中心公式值）。
     */
    public static int dockTop(Context ctx, View decor, int rootH, float d, int fallback) {
        try {
            if (ctx == null || decor == null) return fallback;
            Rect visible = new Rect();
            decor.getWindowVisibleDisplayFrame(visible);
            int visibleBottom = visible.bottom;
            int navBottom = 0;
            WindowInsets insets = decor.getRootWindowInsets();
            if (insets != null) {
                navBottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            }
            int hardBottom = navBottom > 0 && rootH > 0 ? rootH - navBottom : 0;
            if (hardBottom > 0 && (visibleBottom <= 0 || visibleBottom > hardBottom)) {
                visibleBottom = hardBottom;
            }
            if (visibleBottom > 0) {
                return visibleBottom
                        - (int) (DockPrefs.BOTTOM_GAP_DP * d)
                        - (int) (DockPrefs.HEIGHT_DP * d);
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static volatile String verCache;

    public static String ver(Context context) {
        String v = verCache;
        if (v != null) return v;
        // 1) 模块自己的进程里：直接问包管理器（最快也最准）。
        if (context != null) {
            try {
                android.content.pm.PackageInfo pi = context.getPackageManager()
                        .getPackageInfo(PKG, 0);
                if (pi != null && pi.versionName != null && pi.versionName.length() > 0) {
                    verCache = pi.versionName;
                    return pi.versionName;
                }
            } catch (Throwable ignored) {
            }
        }
        // 2) 宿主进程里：Android 11+ 的包可见性会挡住 getPackageInfo(别的包)，
        //    这条以前直接落到写死的常量上，于是日志里永远显示旧版本号
        //    （用户装的是 0.1.13，日志却报 0.1.8，排查时很容易被带偏）。
        //    这里改成顺着模块自己的 APK 路径解析版本，不依赖包可见性。
        String fromApk = versionFromApk();
        if (fromApk != null) {
            verCache = fromApk;
            return fromApk;
        }
        return VER_FALLBACK;
    }

    /**
     * 当前进程里「正在前台、没被暂停」的那个 Activity；拿不到返回 null。
     *
     * 热重载后要立刻把 Dock 挂回当前页面 —— 换代不会重放 onResume，
     * 不补这一下用户得切一次页面 Dock 才回来。
     * 反射 ActivityThread.mActivities（系统类，宿主改版改不到）；任一字段拿不到就返回 null，
     * 调用方按「没有」处理，不会崩。
     */
    public static android.app.Activity topActivity() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object at = thread.getMethod("currentActivityThread").invoke(null);
            if (at == null) return null;
            java.lang.reflect.Field recordsField = thread.getDeclaredField("mActivities");
            recordsField.setAccessible(true);
            Object records = recordsField.get(at);
            if (!(records instanceof java.util.Map)) return null;
            for (Object record : ((java.util.Map<?, ?>) records).values()) {
                if (record == null) continue;
                Class<?> recordClass = record.getClass();
                java.lang.reflect.Field pausedField = recordClass.getDeclaredField("paused");
                pausedField.setAccessible(true);
                if (Boolean.TRUE.equals(pausedField.get(record))) continue;
                java.lang.reflect.Field activityField = recordClass.getDeclaredField("activity");
                activityField.setAccessible(true);
                Object activity = activityField.get(record);
                if (activity instanceof android.app.Activity) {
                    return (android.app.Activity) activity;
                }
            }
        } catch (Throwable ignored) {
            // 拿不到就算了：Dock 会在下一次 onResume 挂回来。
        }
        return null;
    }

    /**
     * 当前进程的 Application（旧框架的 AndroidAppHelper.currentApplication 在 API 102 里没有）。
     *
     * 走 ActivityThread 的标准反射入口，和宿主自己拿 Application 是同一个对象；
     * 还没起来（进程刚起、Application 未 attach）就返回 null，调用方按「没有」处理。
     */
    public static Context currentApplication() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Method current = thread.getMethod("currentActivityThread");
            Object at = current.invoke(null);
            if (at == null) return null;
            java.lang.reflect.Method app = thread.getMethod("getApplication");
            Object value = app.invoke(at);
            return value instanceof Context ? (Context) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 从模块 APK 自己的 manifest 里读 versionName。 */
    private static String versionFromApk() {
        try {
            String path = null;
            java.security.CodeSource source = Glass.class.getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null) {
                path = android.net.Uri.decode(source.getLocation().getPath());
            }
            if (path == null || !path.endsWith(".apk")) return null;
            Context ctx = currentApplication();
            if (ctx == null) return null;
            android.content.pm.PackageInfo pi = ctx.getPackageManager()
                    .getPackageArchiveInfo(path, 0);
            if (pi != null && pi.versionName != null && pi.versionName.length() > 0) {
                return pi.versionName;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 宿主进程里没有现成 Context 时用这个：Xposed 给的当前 Application。 */
    public static String ver() {
        try {
            return ver(currentApplication());
        } catch (Throwable t) {
            return ver((Context) null);
        }
    }

    private static volatile boolean verbose = false;
    /**
     * 按家开关（2026-12-23 用户定）：非空时只有这些宿主的 I 级流水会记录，
     * 哪家出问题单独开哪家、修完关掉。空 = 全局开关说了算。
     */
    private static volatile Set<String> VERBOSE_APPS = null;
    private static volatile long appsReadAt;
    private static final Set<String> SAID = new HashSet<String>();

    private Glass() {
    }

    public static void setVerbose(boolean value) {
        verbose = value;
        LogBus.setEnabled(value);
        // 按家开关顺手在这里读一次：21 家入口 / 控制器设 verbose 都会走到这一处，
        // 不用每家各接一遍。5 秒节流，避免每拍都读一遍配置。
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - appsReadAt > 5000L) {
                appsReadAt = now;
                Context c = currentApplication();
                if (c != null) setVerboseApps(DockPrefs.logApps(c));
            }
        } catch (Throwable ignored) {
        }
    }

    /** 设置页「只记录这几家」的开关：传空集合表示不限制（回到全局开关）。 */
    public static void setVerboseApps(Set<String> pkgs) {
        VERBOSE_APPS = pkgs == null || pkgs.isEmpty()
                ? null : new HashSet<String>(pkgs);
    }

    public static boolean verbose() {
        return verbose;
    }

    /** 本进程宿主的包名（procTag 里已经解析过一次，这里复用）。 */
    public static String hostPkg() {
        procTag();
        return procPkg == null ? "" : procPkg;
    }

    /** 这家宿主这次要不要记 I 级流水。 */
    private static boolean appVerbose() {
        Set<String> only = VERBOSE_APPS;
        if (only == null) return true;
        String pkg = hostPkg();
        return pkg.length() > 0 && only.contains(pkg);
    }

    public static void log(String message) {
        if (!verbose || !appVerbose()) return;
        try {
            Log.i(TAG, tagged(message));
        } catch (Throwable ignored) {
        }
        LogBus.write("I " + tagged(message));
    }

    public static void warn(String message) {
        try {
            Log.w(TAG, tagged(message));
        } catch (Throwable ignored) {
        }
        // 警告不看详细开关：详细关掉只该省掉流水，不该把真正的异常一起吞了。
        LogBus.writeCritical("W " + tagged(message));
    }

    public static void error(String message, Throwable t) {
        try {
            Log.e(TAG, tagged(message), t);
        } catch (Throwable ignored) {
        }
        LogBus.writeCritical("E " + tagged(message) + (t == null ? "" : (" <- " + t)));
    }

    /** 当前进程的标签：模块装进了哪个 App，日志就带哪个名字。 */
    private static volatile String procTag;
    /** 解析 procTag 时顺手记下的宿主包名（按家开关要用）。 */
    private static volatile String procPkg;

    /**
     * 日志前面那个「哪个软件」的标记。
     *
     * 用户报「日志分不清是哪个 App 的」—— 模块是所有宿主共用一个 APK，日志导出在一份文件里，
     * 以前每行只有 `Dock:` 开头，七八个 App 混在一起根本看不出来是哪一家。
     * 这里按进程名取（模块在每个宿主进程里都跑，进程名就是包名），换成中文短名：
     * 微信 / QQ / YouTube / 小红书 / 淘宝 / 拼多多 / 得物；子进程保留后缀（QQ:MSF 这种）。
     */
    public static String procTag() {
        String cached = procTag;
        if (cached != null) return cached;
        String pkg = null;
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            try {
                java.lang.reflect.Method m = at.getDeclaredMethod("currentProcessName");
                Object v = m.invoke(null);
                if (v instanceof String) pkg = (String) v;
            } catch (Throwable ignored) {
            }
            if (pkg == null) {
                java.lang.reflect.Method m = at.getDeclaredMethod("currentPackageName");
                Object v = m.invoke(null);
                if (v instanceof String) pkg = (String) v;
            }
        } catch (Throwable ignored) {
        }
        if (pkg == null) {
            try {
                Context c = currentApplication();
                if (c != null) pkg = c.getPackageName();
            } catch (Throwable ignored) {
            }
        }
        if (pkg == null || pkg.length() == 0) {
            procTag = "";
            return "";
        }
        String main = pkg;
        String sub = "";
        int i = pkg.indexOf(':');
        if (i > 0) {
            main = pkg.substring(0, i);
            sub = pkg.substring(i);
        }
        String label;
        if (PKG.equals(main)) {
            label = "设置";
        } else {
            label = Hosts.label(main);
            if (label == null || label.length() == 0) label = main;
        }
        String tag = sub.length() > 0 ? label + sub : label;
        procPkg = main;
        procTag = tag;
        return tag;
    }

    private static String tagged(String message) {
        String tag = procTag();
        String msg = message == null ? "" : message;
        if (tag.length() == 0) return msg;
        String prefix = "[" + tag + "] ";
        return msg.startsWith(prefix) ? msg : prefix + msg;
    }

    /** 弹一条提示。只在主线程上、拿得到 Context 的时候弹，任何异常都吞掉。 */
    public static void toast(final Context context, final String message) {
        if (context == null) return;
        try {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    try {
                        Toast.makeText(context.getApplicationContext(), message,
                                Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** 宿主进程里拿不到现成 Context 时用：跟系统要当前 Application。 */
    public static void toast(final String message) {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object app = activityThread.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        toast((Context) app(), message);
                    }
                }, 1200L);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 宿主进程里拿当前 Application；拿来读配置、弹提示。拿不到返回 null。 */
    public static Context context() {
        try {
            Object app = app();
            return app instanceof Context ? (Context) app : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object app() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            return activityThread.getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 给同模块其它包用的日志入口（0.1.77）。
     *
     * `log` / `warnOnce` 是包内可见的，其它包调不到，
     * 结果就是整段静默：跑没跑、抛没抛异常，日志里一行都看不到。
     */
    public static void logPublic(String message) {
        log(message);
    }

    /** 同上，同一个 key 只记一次。 */
    public static void warnOncePublic(String key, String message) {
        warnOnce(key, message);
    }

    /** 同一个 key 只记一次，避免每秒刷屏把日志刷爆。 */
    public static void warnOnce(String key, String message) {
        synchronized (SAID) {
            if (!SAID.add(key)) return;
        }
        warn(message);
    }
}
