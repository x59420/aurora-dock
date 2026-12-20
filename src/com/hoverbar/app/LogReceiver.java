package com.hoverbar.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 模块进程里的日志接收端。
 *
 * 微信进程（LogBus）把日志合并成一串发过来，这里落到模块自己的 files 目录。
 * 设置页直接读这个文件，所以「导出 / 清空」都不需要任何存储权限。
 */
public final class LogReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (context == null || intent == null) return;
            if (!LogBus.ACTION.equals(intent.getAction())) return;
            // 0.1.37：开关关掉以后，运行中的宿主进程可能还留着上一轮打开的 verbose，
            // 于是日志照样往这儿送、设置页照样能"获取到"。
            // 落盘这一端也认一下开关：关着就直接丢掉，不再写进文件。
            if (!DockPrefs.logEnabled(context)) return;
            if (!ReceiverGuard.fromHost(context, this, intent)) return;
            String lines = intent.getStringExtra(LogBus.EXTRA_LINES);
            if (lines == null || lines.length() == 0) return;
            LogStore.append(context.getApplicationContext(), lines);
            // 0.2.12：有新日志就安排一次自动上传（防抖合并，填了令牌才真正上传）。
            LogUploader.schedule(context);
        } catch (Throwable ignored) {
        }
    }
}
