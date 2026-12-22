package com.hoverbar.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 运行日志自动上传（0.2.12）。
 *
 * 用户的要求：每次更新后打开几个软件就行，日志自己送到仓库里，
 * 不用再进设置页导出、再手动发文件。这里把模块进程收到的日志
 * （LogStore 的 host.log）通过 GitHub Contents API 写到仓库
 * x59420/hoverbar 的 logs/device-log.txt，我在仓库里直接看。
 *
 * 令牌由用户在设置里填一次（细粒度令牌，只给这个仓库的 Contents 读写），
 * 只存在模块自己的私有配置里，不进仓库、不广播给宿主。
 * 没填令牌就不上传；日志开关关着也不上传（LogStore 本来就不会有新内容）。
 *
 * 触发：LogReceiver 收到新日志后防抖 15 秒上传一次；设置里也能手动立即上传。
 * 失败只记录状态，不打扰宿主、不弹窗。
 */
final class LogUploader {

    private static final String OWNER = "x59420";
    private static final String REPO = "hoverbar";
    private static final String PATH = "logs/device-log.txt";
    private static final String API =
            "https://api.github.com/repos/" + OWNER + "/" + REPO + "/contents/" + PATH;
    /** 上传内容上限：只带最近约 300KB，够排障又不让仓库文件无限长。 */
    private static final int MAX_UPLOAD_CHARS = 1536 * 1024;
    private static final long DEBOUNCE_MS = 10_000L;
    /** 失败重试：手机到 GitHub 的网络本就不稳（Release 资产都下不动），
     *  一次失败就放弃等于日志老是送不到。退避重试，sha 每轮重取。 */
    private static final long[] RETRY_BACKOFF_MS = {4_000L, 12_000L, 30_000L};

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean scheduled;
    private static volatile boolean running;
    /** 上传进行中新日志又来了：记一笔，传完自动补传，别把尾巴丢了。 */
    private static volatile boolean pending;
    private static volatile Context appCtx;

    /** 热重载：旧代把防抖任务和状态位清掉，避免换代后旧任务再跑一次（会重复上传）。 */
    static void resetForReload() {
        try {
            MAIN.removeCallbacks(TASK);
        } catch (Throwable ignored) {
        }
        scheduled = false;
        running = false;
        pending = false;
    }

    private static final Runnable TASK = new Runnable() {
        @Override
        public void run() {
            scheduled = false;
            uploadNow(appCtx);
        }
    };

    private LogUploader() {
    }

    /** 有新日志时调用：15 秒内只合并成一次上传。 */
    static void schedule(Context ctx) {
        if (ctx == null) return;
        appCtx = ctx.getApplicationContext();
        if (running) { pending = true; return; }
        if (scheduled) return;
        if (DockPrefs.githubToken(appCtx).isEmpty()) return;
        scheduled = true;
        MAIN.postDelayed(TASK, DEBOUNCE_MS);
    }

    /** 立即上传（设置页按钮 / 防抖到期）。结果写进 DockPrefs 给设置页显示。 */
    static void uploadNow(final Context ctx) {
        if (ctx == null) return;
        if (running) { pending = true; return; }
        final Context app = ctx.getApplicationContext();
        final String token = DockPrefs.githubToken(app);
        if (token.isEmpty()) {
            DockPrefs.setLogUploadStatus(app, "未填令牌");
            return;
        }
        running = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String status = "失败";
                for (int attempt = 0; ; attempt++) {
                    try {
                        status = doUpload(app, token);
                    } catch (Throwable t) {
                        status = "失败：" + t.getClass().getSimpleName()
                                + (t.getMessage() == null ? "" : " " + brief(t.getMessage()));
                    }
                    if (!status.startsWith("失败") || !retryable(status)
                            || attempt >= RETRY_BACKOFF_MS.length) break;
                    try {
                        Thread.sleep(RETRY_BACKOFF_MS[attempt]);
                    } catch (InterruptedException e) {
                        break;
                    }
                    // 重试前重读日志，顺带把等待期间的新行也带上。
                    pending = false;
                }
                DockPrefs.setLogUploadStatus(app, status);
                if (status.startsWith("成功")) {
                    DockPrefs.setLogUploadAt(app, System.currentTimeMillis());
                }
                running = false;
                if (pending) {
                    pending = false;
                    schedule(app);
                }
            }
        }, "hoverbar-log-upload").start();
    }

    private static String doUpload(Context app, String token) throws Exception {
        String text = LogStore.read(app);
        if (text == null || text.isEmpty()) return "暂无日志";
        if (text.length() > MAX_UPLOAD_CHARS) {
            text = text.substring(text.length() - MAX_UPLOAD_CHARS);
            int nl = text.indexOf('\n');
            if (nl >= 0) text = text.substring(nl + 1);
        }
        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(new Date());
        String content = "HoverBar " + Glass.ver(app) + " 设备日志 · 上传于 " + stamp
                + "\n（自动上传：用户打开软件后日志自动同步到仓库）\n\n" + text;

        String sha = fetchSha(token);
        JSONObject body = new JSONObject();
        body.put("message", "log: device log " + stamp);
        body.put("content", Base64.encodeToString(
                content.getBytes("UTF-8"), Base64.NO_WRAP));
        if (sha != null) body.put("sha", sha);

        HttpURLConnection conn = open("PUT", token);
        OutputStream out = conn.getOutputStream();
        try {
            out.write(body.toString().getBytes("UTF-8"));
        } finally {
            out.close();
        }
        int code = conn.getResponseCode();
        String resp = readBody(conn, code);
        conn.disconnect();
        if (code == 200 || code == 201) return "成功 " + stamp;
        return "失败 HTTP " + code + " " + brief(resp);
    }

    /** 令牌错（401）重试也没用；网络抖动、sha 冲突（409/422）、限流和 5xx 都值得重试。 */
    private static boolean retryable(String status) {
        if (status.contains("HTTP 401")) return false;
        return true;
    }

    /** 已有文件时 Contents API 要求带上当前 sha；404 才是真没有、走新建。
     *  以前 GET 一失败就返回 null、不带 sha 硬 PUT，文件明明存在必吃 422，
     *  一次网络抖动就整轮失败。现在 GET 非 200/404 直接抛给重试层。 */
    private static String fetchSha(String token) throws Exception {
        HttpURLConnection conn = open("GET", token);
        int code = conn.getResponseCode();
        String resp = readBody(conn, code);
        conn.disconnect();
        if (code == 404) return null;
        if (code != 200) throw new java.io.IOException("GET sha HTTP " + code);
        String sha = new JSONObject(resp).optString("sha", "");
        if (sha.isEmpty()) throw new java.io.IOException("GET sha empty");
        return sha;
    }

    private static HttpURLConnection open(String method, String token) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(API).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        conn.setRequestProperty("User-Agent", "HoverBar-LogUploader");
        if ("PUT".equals(method)) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        }
        return conn;
    }

    private static String readBody(HttpURLConnection conn, int code) {
        InputStream in = null;
        try {
            in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (in == null) return "";
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private static String brief(String s) {
        if (s == null) return "";
        String one = s.replaceAll("\\s+", " ").trim();
        return one.length() > 120 ? one.substring(0, 120) : one;
    }
}
