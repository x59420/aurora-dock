package com.aurora.dock;

/**
 * 适配的宿主清单。
 *
 * 微信 / QQ 走各自那套专用识别（结构已知、页面语义明确），其余七个按几何 + 结构认：
 * 屏幕下方、整宽、够矮、里面有一排等宽可点格子。
 *
 * 这份清单是**唯一**的宿主来源：设置页按它生成、作用域按它写、注入按它放行。
 * 加宿主只改这里，三处不会走散（以前就是设置页少两个、作用域漏两个）。
 */
final class Hosts {

    static final String WX = "com.tencent.mm";
    static final String QQ = "com.tencent.mobileqq";

    static final String IG = "com.instagram.android";
    static final String YT = "com.google.android.youtube";
    static final String THREADS = "com.instagram.barcelona";
    static final String PLAY = "com.android.vending";
    static final String X = "com.twitter.android";
    static final String GH = "com.github.android";
    static final String SPOTIFY = "com.spotify.music";

    private static final String[] ALL = {
            WX, QQ, IG, YT, THREADS, PLAY, X, GH, SPOTIFY };

    private static final String[] LABELS = {
            "微信", "QQ", "Instagram", "YouTube", "Threads", "Play 商店", "X", "GitHub", "Spotify" };

    private Hosts() {
    }

    static String[] all() {
        return ALL.clone();
    }

    static int count() {
        return ALL.length;
    }

    static boolean isHost(String pkg) {
        if (pkg == null) return false;
        for (int i = 0; i < ALL.length; i++) if (ALL[i].equals(pkg)) return true;
        return false;
    }

    static boolean isWechat(String pkg) {
        return WX.equals(pkg);
    }

    static boolean isQq(String pkg) {
        return QQ.equals(pkg);
    }

    /** 微信 / QQ 有自己的专用控制器；其余走通用识别。 */
    static boolean isDedicated(String pkg) {
        return isWechat(pkg) || isQq(pkg);
    }

    static String label(String pkg) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].equals(pkg)) return LABELS[i];
        return pkg == null ? "" : pkg;
    }

    /** 设置页里每行右边那句小字：这个宿主的底栏长什么样。 */
    static String desc(String pkg) {
        if (isWechat(pkg)) return "原生四格";
        if (isQq(pkg)) return "原生底栏";
        if (IG.equals(pkg)) return "底部五格";
        if (YT.equals(pkg)) return "PivotBar 四格";
        if (THREADS.equals(pkg)) return "底部五格";
        if (PLAY.equals(pkg)) return "底部四格";
        if (X.equals(pkg)) return "底部五格";
        if (GH.equals(pkg)) return "底部四格";
        if (SPOTIFY.equals(pkg)) return "底部四格";
        return "";
    }

    /** 日志里用：包的短名。 */
    static String shortName(String pkg) {
        if (isWechat(pkg)) return "WX";
        if (isQq(pkg)) return "QQ";
        if (IG.equals(pkg)) return "IG";
        if (YT.equals(pkg)) return "YT";
        if (THREADS.equals(pkg)) return "TH";
        if (PLAY.equals(pkg)) return "PLAY";
        if (X.equals(pkg)) return "X";
        if (GH.equals(pkg)) return "GH";
        if (SPOTIFY.equals(pkg)) return "SP";
        return "?";
    }

    /** 作用域字符串（manifest 的 xposedscope 与 scope.list 用同一份，别手改）。 */
    static String scope() {
        StringBuilder sb = new StringBuilder();
        for (String p : ALL) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        return sb.toString();
    }
}
