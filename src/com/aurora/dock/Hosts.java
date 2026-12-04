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

    /**
     * 这些宿主的界面整屏都是 Compose 画的，底栏不是 View。
     *
     * 视图树里只有一个 Compose 画布，「下面那一排格子」根本不存在 View 节点，
     * 所以几何判据在它们身上永远认不到东西 —— 用户看到的就是「这个 App 没生效」。
     * 这些宿主认不到 View 底栏时按屏幕底部那一条接管（虚拟底栏）。
     */
    static boolean needsVirtual(String pkg) {
        return PLAY.equals(pkg) || THREADS.equals(pkg) || X.equals(pkg)
                || GH.equals(pkg) || SPOTIFY.equals(pkg);
    }

    /** 虚拟底栏的默认格数（Compose 语义树读不到时用）。 */
    static int tabs(String pkg) {
        if (PLAY.equals(pkg)) return 4;
        if (X.equals(pkg)) return 5;
        if (THREADS.equals(pkg)) return 5;
        if (GH.equals(pkg)) return 4;
        if (SPOTIFY.equals(pkg)) return 4;
        return 4;
    }

    /** 虚拟底栏的默认文案（读不到宿主的真实文字时用）。 */
    static String[] tabLabels(String pkg) {
        if (PLAY.equals(pkg)) return new String[]{"游戏", "应用", "图书", "优惠"};
        if (X.equals(pkg)) return new String[]{"主页", "搜索", "社区", "通知", "私信"};
        if (THREADS.equals(pkg)) return new String[]{"主页", "搜索", "发布", "动态", "我的"};
        if (GH.equals(pkg)) return new String[]{"主页", "通知", "探索", "我的"};
        if (SPOTIFY.equals(pkg)) return new String[]{"主页", "搜索", "资料库", "创建"};
        return new String[]{"1", "2", "3", "4"};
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
