package com.aurora.dock;

/**
 * 适配的宿主清单。
 *
 * 这七个 App 的底栏都不是系统控件（Instagram / Threads 自绘、YouTube 是 PivotBar、
 * Play 商店是 BottomNavigationView、X 是自绘 tab bar），所以**不按类名认**，
 * 统一按几何 + 结构认：屏幕下方、整宽、够矮、里面有一排等宽可点格子。
 */
final class Hosts {

    static final String IG = "com.instagram.android";
    static final String YT = "com.google.android.youtube";
    static final String THREADS = "com.instagram.barcelona";
    static final String PLAY = "com.android.vending";
    static final String X = "com.twitter.android";
    static final String GH = "com.github.android";
    static final String SPOTIFY = "com.spotify.music";

    private static final String[] ALL = { IG, YT, THREADS, PLAY, X, GH, SPOTIFY };
    private static final String[] LABELS = {
            "Instagram", "YouTube", "Threads", "Play 商店", "X", "GitHub", "Spotify" };

    private Hosts() {
    }

    static String[] all() {
        return ALL.clone();
    }

    static boolean isHost(String pkg) {
        if (pkg == null) return false;
        for (int i = 0; i < ALL.length; i++) if (ALL[i].equals(pkg)) return true;
        return false;
    }

    static String label(String pkg) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].equals(pkg)) return LABELS[i];
        return pkg == null ? "" : pkg;
    }

    /** 设置页里每行右边那句小字：这个宿主的底栏长什么样。 */
    static String desc(String pkg) {
        if (IG.equals(pkg)) return "底部五格";
        if (YT.equals(pkg)) return "PivotBar 四格";
        if (THREADS.equals(pkg)) return "底部五格";
        if (PLAY.equals(pkg)) return "底部四格";
        if (X.equals(pkg)) return "底部五格";
        if (GH.equals(pkg)) return "底部四格";
        if (SPOTIFY.equals(pkg)) return "底部四格";
        return "";
    }

    static int count() {
        return ALL.length;
    }

    /** 日志里用：包的短名。 */
    static String shortName(String pkg) {
        if (IG.equals(pkg)) return "IG";
        if (YT.equals(pkg)) return "YT";
        if (THREADS.equals(pkg)) return "TH";
        if (PLAY.equals(pkg)) return "PLAY";
        if (X.equals(pkg)) return "X";
        if (GH.equals(pkg)) return "GH";
        if (SPOTIFY.equals(pkg)) return "SP";
        return "?";
    }
}
