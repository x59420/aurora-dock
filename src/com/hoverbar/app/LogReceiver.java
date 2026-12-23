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
            String lines = intent.getStringExtra(LogBus.EXTRA_LINES);
            if (lines == null || lines.length() == 0) return;
            // 详细日志关着时，只有整批都是警告 / 错误（W/E）才落盘；
            // 带任何一条 I 级流水的批次仍然按开关拒掉（用户 2026-12-23 定）。
            if (!DockPrefs.logEnabled(context) && !LogBus.allCritical(lines)) return;
            if (!ReceiverGuard.fromHost(context, this, intent)) return;
            LogStore.append(context.getApplicationContext(), lines);
            // 用户 2026-12-22 定：不要自动上传，手动上传。自动上传
            // 会在判读中途把新片段顶上来，出现「没看见」。只落盘，
            // 上传只走设置页手动按钮。
        } catch (Throwable ignored) {
        }
    }
}
