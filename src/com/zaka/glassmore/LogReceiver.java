package com.zaka.glassmore;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 宿主进程把运行日志发到这里落盘，设置页才能看 / 导出。 */
public final class LogReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null) return;
            String lines = intent.getStringExtra(LogBus.EXTRA_LINES);
            if (lines == null) return;
            LogStore.append(context.getApplicationContext(), lines);
        } catch (Throwable ignored) {
        }
    }
}
