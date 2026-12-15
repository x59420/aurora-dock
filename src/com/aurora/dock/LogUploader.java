package com.aurora.dock;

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
 * （LogStore 的 host.log）通过 GitHub Contents API 写到私有仓库
 * x59420/aurora-dock 的 logs/device-log.txt，我在仓库里直接看。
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
    private static final String REPO = "aurora-dock";
    private static final String PATH = "logs/device-log.txt";
    private static final String API =
            "https://api.github.com/repos/" + OWNER + "/" + REPO + "/contents/" + PATH;
    /** 上传内容上限：只带最近约 300KB，够排障又不让仓库文件无限长。 */
    private static final int MAX_UPLOAD_CHARS = 300 * 1024;
    private static final long DEBOUNCE_MS = 15_000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean scheduled;
    private static volatile boolean running;
    private static volatile Context appCtx;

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
        if (scheduled || running) return;
        if (DockPrefs.githubToken(appCtx).isEmpty()) return;
        scheduled = true;
        MAIN.postDelayed(TASK, DEBOUNCE_MS);
    }

    /** 立即上传（设置页按钮 / 防抖到期）。结果写进 DockPrefs 给设置页显示。 */
    static void uploadNow(final Context ctx) {
        if (ctx == null || running) return;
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
                String status;
                try {
                    status = doUpload(app, token);
                } catch (Throwable t) {
                    status = "失败：" + t.getClass().getSimpleName();
                }
                DockPrefs.setLogUploadStatus(app, status);
                if (status.startsWith("成功")) {
                    DockPrefs.setLogUploadAt(app, System.currentTimeMillis());
                }
                running = false;
            }
        }, "aurora-log-upload").start();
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
        String content = "Aurora Dock " + Glass.ver(app) + " 设备日志 · 上传于 " + stamp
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

    /** 已有文件时 Contents API 要求带上当前 sha；没有就返回 null 走新建。 */
    private static String fetchSha(String token) {
        try {
            HttpURLConnection conn = open("GET", token);
            int code = conn.getResponseCode();
            String resp = readBody(conn, code);
            conn.disconnect();
            if (code != 200) return null;
            String sha = new JSONObject(resp).optString("sha", "");
            return sha.isEmpty() ? null : sha;
        } catch (Throwable t) {
            return null;
        }
    }

    private static HttpURLConnection open(String method, String token) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(API).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        conn.setRequestProperty("User-Agent", "AuroraDock-LogUploader");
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
