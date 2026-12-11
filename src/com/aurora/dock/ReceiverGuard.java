package com.aurora.dock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * 广播来源校验。
 *
 * LogReceiver 是 exported=true：发广播的是宿主进程（微信 / QQ / 抖音…），
 * 它们的 uid 与我们不同，所以「校验发送方是不是我们自己」这条路走不通
 * —— 我们的广播本来就来自别人。
 *
 * 能做的、也是唯一有意义的一条：只接受 14 个宿主 App 发来的广播。
 * 包名唯一，第三方应用无法伪装成 com.tencent.mm，足以挡掉「任意 App 灌日志」。
 *
 * 发送方 uid 取自 BroadcastReceiver.getSendingUid()（Android 14 / API 34 起），
 * 更老的系统上拿不到 —— 拿不到就放行，宁可放过也不误伤正常上报。
 */
final class ReceiverGuard {

    private ReceiverGuard() {
    }

    /** @return true = 放行（来源是已知宿主，或拿不到 uid 无法判定） */
    static boolean fromHost(Context ctx, BroadcastReceiver receiver, Intent intent) {
        if (ctx == null || intent == null) return false;
        int uid = -1;
        if (Build.VERSION.SDK_INT >= 34 && receiver != null) {
            try {
                uid = receiver.getSendingUid();
            } catch (Throwable t) {
                return true;
            }
        }
        if (uid < 0) return true;
        try {
            PackageManager pm = ctx.getPackageManager();
            String[] pkgs = pm.getPackagesForUid(uid);
            if (pkgs == null || pkgs.length == 0) return false;
            for (String p : pkgs) {
                if (Hosts.isHost(p)) return true;
            }
            return false;
        } catch (Throwable t) {
            return true;
        }
    }
}
