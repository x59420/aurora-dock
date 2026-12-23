package com.hoverbar.app;

/**
 * 清单总规矩（0.2.89）：「各子项日志行格式」统一的证据日志。
 *
 * <pre>
 * 时间 级别 [应用名] 类别 结果=&lt;成功/失败&gt; 耗时=&lt;N&gt;ms 来源=&lt;钩子/信号名&gt; 详情=&lt;类名#资源id或页面类名&gt;
 * </pre>
 *
 * 时间 / 级别 / [应用名] 由 LogBus 与 Glass 的 procTag 前缀自动带上，这里只拼后面那一段。
 *
 * 级别口径照清单：失败记警告级（{@link Glass#warnOnce}，详细日志关着也进上传日志、同一 key
 * 一次运行只一条）；成功记详细级（{@link Glass#log}，受详细开关与按家开关管）。
 *
 * 纯日志，不改宿主任何东西；任何异常吞掉。
 */
public final class Evidence {

    private Evidence() {
    }

    /** 成功：详细级。 */
    public static void ok(String category, long ms, String source, String detail) {
        try {
            Glass.log(line(category, true, ms, source, detail));
        } catch (Throwable ignored) {
        }
    }

    /** 成功，同一 key 一次运行只记一条（高频路径用，避免刷屏）。 */
    public static void okOnce(String key, String category, long ms, String source, String detail) {
        try {
            if (!Glass.verbose()) return;
            if (!SEEN.add(key)) return;
            Glass.log(line(category, true, ms, source, detail));
        } catch (Throwable ignored) {
        }
    }

    /** 失败：警告级，不受详细日志开关限制。 */
    public static void fail(String category, long ms, String source, String detail) {
        try {
            Glass.warnOnce("ev|" + category + "|" + source + "|" + detail,
                    line(category, false, ms, source, detail));
        } catch (Throwable ignored) {
        }
    }

    private static final java.util.Set<String> SEEN =
            java.util.Collections.newSetFromMap(
                    new java.util.concurrent.ConcurrentHashMap<String, Boolean>());

    private static String line(String category, boolean ok, long ms, String source, String detail) {
        return nz(category) + " 结果=" + (ok ? "成功" : "失败")
                + " 耗时=" + (ms < 0L ? 0L : ms) + "ms"
                + " 来源=" + nz(source)
                + " 详情=" + nz(detail);
    }

    private static String nz(String s) {
        if (s == null) return "-";
        String t = s.replace('\n', ' ').trim();
        return t.length() == 0 ? "-" : t;
    }
}
