package com.hoverbar.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 模块进程侧的设置请求接收端（0.2.15 前置）。
 *
 * 宿主冷启动时发显式广播（com.hoverbar.app.SETTINGS_REQUEST，带 requester 包名）
 * 到这里，模块按当前设置回推一遍 SETTINGS_CHANGED 给请求方。
 * 这条路不依赖包可见性（部分宿主 Provider 查询读不到）
 * 和 prefs 文件权限（SELinux 挡文件读）。
 *
 * requester 只认 Hosts 清单里的宿主包名；回推内容是只读设置项（不含令牌），
 * 外来伪造最多让某个宿主多收一遍当前设置，没有别的副作用。
 */
public final class SettingsRequestReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (context == null || intent == null) return;
            if (!SettingsSync.REQUEST_ACTION.equals(intent.getAction())) return;
            String requester = intent.getStringExtra("requester");
            if (requester == null || !Hosts.isHost(requester)) return;
            // 广播兜底的宿主 Provider 查询读不到、打不了判活戳，
            // 这条路收到请求同样是模块在宿主里跑着，补打戳给状态卡
            // （2026-12-21 心跳改良，状态卡只动这一处）。
            DockPrefs.stampHostSeen(context);
            SettingsSync.pushCurrent(context, requester);
        } catch (Throwable ignored) {
        }
    }
}
